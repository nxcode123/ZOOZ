use jni::objects::{JObject, JString};
use jni::sys::{jboolean, jlong, jstring};
use jni::JNIEnv;

use crate::fs_utils;

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeFsBridge_nativeDeleteTree(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
) -> jboolean {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        match fs_utils::delete_tree(&path_str) {
            Ok(success) => if success { 1 } else { 0 },
            Err(_) => 0,
        }
    }));
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeFsBridge_nativeCalculateDirSize(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
) -> jlong {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return -1,
        };
        fs_utils::calculate_dir_size(&path_str) as jlong
    }));
    res.unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeFsBridge_nativeComputeSha256(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
) -> jstring {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        if let Some(hash) = fs_utils::compute_sha256(&path_str) {
            if let Ok(jstr) = env.new_string(hash) {
                return jstr.into_raw();
            }
        }
        std::ptr::null_mut()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeFsBridge_nativeExtractRootfs(
    mut env: JNIEnv,
    _instance: JObject,
    archive_path: JString,
    dest_dir: JString,
    expected_total_bytes: jlong,
    callback: JObject,
) -> jstring {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let archive_str: String = match env.get_string(&archive_path) {
            Ok(s) => s.into(),
            Err(e) => {
                let err_msg = format!("Failed to get archive_path string: {e}");
                return env.new_string(err_msg).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut());
            }
        };
        let dest_str: String = match env.get_string(&dest_dir) {
            Ok(s) => s.into(),
            Err(e) => {
                let err_msg = format!("Failed to get dest_dir string: {e}");
                return env.new_string(err_msg).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut());
            }
        };

        let expected_bytes = if expected_total_bytes > 0 { expected_total_bytes as u64 } else { 0 };

        let has_callback = !callback.is_null();
        let callback_ref = if has_callback { Some(&callback) } else { None };

        let progress_fn = |processed: u64, total: u64| {
            if let Some(cb) = callback_ref {
                let _ = env.call_method(
                    cb,
                    "onProgress",
                    "(JJ)V",
                    &[
                        jni::objects::JValue::Long(processed as i64),
                        jni::objects::JValue::Long(total as i64),
                    ],
                );
                if env.exception_check().unwrap_or(false) {
                    let _ = env.exception_clear();
                }
            }
        };

        match crate::rootfs::archive::extract_rootfs_archive_with_progress(
            &archive_str,
            &dest_str,
            expected_bytes,
            progress_fn,
        ) {
            Ok(_) => {
                let _ = crate::rootfs::install::post_install_configure(std::path::Path::new(&dest_str));
                std::ptr::null_mut()
            }
            Err(e) => {
                let err_msg = format!("extract_rootfs_archive failed: {e}");
                crate::ffi::dispatch_diagnostic_log(
                    "ERROR",
                    "NativeFsBridge",
                    &err_msg,
                );
                env.new_string(err_msg).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
            }
        }
    }));
    match res {
        Ok(ptr) => ptr,
        Err(e) => {
            let err_msg = format!("Panic in nativeExtractRootfs: {:?}", e);
            crate::ffi::dispatch_diagnostic_log(
                "ERROR",
                "NativeFsBridge",
                &err_msg,
            );
            env.new_string(err_msg).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeFsBridge_nativeCreateBackup(
    mut env: JNIEnv,
    _instance: JObject,
    source_dir: JString,
    output_archive_path: JString,
    callback: JObject,
) -> jboolean {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let source_str: String = match env.get_string(&source_dir) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        let output_str: String = match env.get_string(&output_archive_path) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };

        let has_callback = !callback.is_null();
        let callback_ref = if has_callback { Some(&callback) } else { None };

        let progress_fn = |processed: u64, total: u64| {
            if let Some(cb) = callback_ref {
                let _ = env.call_method(
                    cb,
                    "onProgress",
                    "(JJ)V",
                    &[
                        jni::objects::JValue::Long(processed as i64),
                        jni::objects::JValue::Long(total as i64),
                    ],
                );
                if env.exception_check().unwrap_or(false) {
                    let _ = env.exception_clear();
                }
            }
        };

        match crate::rootfs::backup::create_backup_with_progress(
            &source_str,
            &output_str,
            progress_fn,
        ) {
            Ok(_) => 1,
            Err(e) => {
                crate::ffi::dispatch_diagnostic_log(
                    "ERROR",
                    "NativeFsBridge",
                    &format!("nativeCreateBackup failed: {}", e),
                );
                0
            }
        }
    }));
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeInspectorBridge_nativeInspectElf(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
) -> jstring {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        if let Some(arch) = fs_utils::inspect_elf(&path_str) {
            if let Ok(jstr) = env.new_string(arch) {
                return jstr.into_raw();
            }
        }
        std::ptr::null_mut()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeInspectorBridge_nativeInspectArchiveHeader(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
) -> jstring {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        if let Some(format) = fs_utils::inspect_archive_header(&path_str) {
            if let Ok(jstr) = env.new_string(format) {
                return jstr.into_raw();
            }
        }
        std::ptr::null_mut()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeInspectorBridge_nativeInspectArchive(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
    expected_total_bytes: jlong,
    callback: JObject,
) -> jstring {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };

        let expected_bytes = if expected_total_bytes > 0 { expected_total_bytes as u64 } else { 0 };
        let has_callback = !callback.is_null();
        let callback_ref = if has_callback { Some(&callback) } else { None };

        let progress_fn = |processed: u64, total: u64| {
            if let Some(cb) = callback_ref {
                let _ = env.call_method(
                    cb,
                    "onProgress",
                    "(JJ)V",
                    &[
                        jni::objects::JValue::Long(processed as i64),
                        jni::objects::JValue::Long(total as i64),
                    ],
                );
                if env.exception_check().unwrap_or(false) {
                    let _ = env.exception_clear();
                }
            }
        };

        match crate::rootfs::archive::inspect_archive_json_with_progress(&path_str, expected_bytes, progress_fn) {
            Ok(json_str) => {
                if let Ok(jstr) = env.new_string(json_str) {
                    return jstr.into_raw();
                }
            }
            Err(e) => {
                crate::ffi::dispatch_diagnostic_log("ERROR", "Archive", &format!("inspect_archive_json_with_progress failed: {e}"));
            }
        }
        std::ptr::null_mut()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeFsBridge_nativeAuditRootfs(
    mut env: JNIEnv,
    _instance: JObject,
    rootfs_dir: JString,
) -> jstring {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let dir_str: String = match env.get_string(&rootfs_dir) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        match crate::rootfs::audit::audit_system(&dir_str) {
            Ok(report) => {
                if let Ok(json_str) = serde_json::to_string(&report) {
                    if let Ok(jstr) = env.new_string(json_str) {
                        return jstr.into_raw();
                    }
                }
            }
            Err(e) => {
                crate::ffi::dispatch_diagnostic_log(
                    "ERROR",
                    "NativeFsBridge",
                    &format!("nativeAuditRootfs failed: {e}"),
                );
            }
        }
        std::ptr::null_mut()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

