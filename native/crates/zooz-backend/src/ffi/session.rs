use super::jni::{dispatch_closed, dispatch_viewport_updated, CALLBACK_OBJ, JVM};
use crate::session::runner::{close_session, resize_session, start_session, write_input};
use jni::objects::{JClass, JObject, JString};
use jni::sys::{jbyteArray, jint, jstring};
use jni::JNIEnv;
use std::collections::HashMap;

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    callback: JObject,
) -> jint {
    if let Ok(vm) = env.get_java_vm() {
        let _ = JVM.set(vm);
    }
    if !callback.is_null() {
        if let Ok(global) = env.new_global_ref(callback) {
            let _ = CALLBACK_OBJ.set(global);
        }
    }
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
    0
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_startSession(
    mut env: JNIEnv,
    _class: JClass,
    session_id: JString,
    executable: JString,
    argv: jni::objects::JObjectArray,
    envp_keys: jni::objects::JObjectArray,
    envp_vals: jni::objects::JObjectArray,
    working_dir: JString,
    cols: jint,
    rows: jint,
) -> jint {
    let s_id: String = match env.get_string(&session_id) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return -1;
        }
    };
    let exec: String = match env.get_string(&executable) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return -2;
        }
    };
    let w_dir: String = match env.get_string(&working_dir) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return -3;
        }
    };

    let mut args_vec = Vec::new();
    if !argv.is_null() {
        if let Ok(argc) = env.get_array_length(&argv) {
            for i in 0..argc {
                if let Ok(obj) = env.get_object_array_element(&argv, i) {
                    if !obj.is_null() {
                        let jstr: JString = obj.into();
                        let s: String = env.get_string(&jstr).map(|js| js.into()).unwrap_or_default();
                        if !s.is_empty() {
                            args_vec.push(s);
                        } else {
                            let _ = env.exception_clear();
                        }
                    }
                } else {
                    let _ = env.exception_clear();
                }
            }
        } else {
            let _ = env.exception_clear();
        }
    }

    let mut env_map = HashMap::new();
    if !envp_keys.is_null() && !envp_vals.is_null() {
        let keys_len = env.get_array_length(&envp_keys).unwrap_or(0);
        let vals_len = env.get_array_length(&envp_vals).unwrap_or(0);
        let env_count = keys_len.min(vals_len);
        for i in 0..env_count {
            if let (Ok(k_obj), Ok(v_obj)) = (
                env.get_object_array_element(&envp_keys, i),
                env.get_object_array_element(&envp_vals, i),
            ) {
                if !k_obj.is_null() && !v_obj.is_null() {
                    let k_str: JString = k_obj.into();
                    let v_str: JString = v_obj.into();
                    let k: String = env.get_string(&k_str).map(|js| js.into()).unwrap_or_default();
                    let v: String = env.get_string(&v_str).map(|js| js.into()).unwrap_or_default();
                    if !k.is_empty() && !v.is_empty() {
                        env_map.insert(k, v);
                    } else {
                        let _ = env.exception_clear();
                    }
                }
            } else {
                let _ = env.exception_clear();
            }
        }
    }

    let on_viewport = move |s_id: String, viewport_json: String| {
        dispatch_viewport_updated(&s_id, &viewport_json);
    };

    let on_closed = move |s_id: String, exit_code: i32| {
        dispatch_closed(&s_id, exit_code);
    };

    let result = start_session(
        s_id,
        exec,
        args_vec,
        env_map,
        w_dir,
        cols as u16,
        rows as u16,
        on_viewport,
        on_closed,
    );

    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }

    match result {
        Ok(pid) => pid,
        Err(_) => -4,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_writeInput(
    mut env: JNIEnv,
    _class: JClass,
    session_id: JString,
    data: jbyteArray,
) -> jint {
    let s_id: String = match env.get_string(&session_id) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return -1;
        }
    };
    let j_bytes = unsafe { jni::objects::JByteArray::from_raw(data) };
    let bytes = match env.convert_byte_array(&j_bytes) {
        Ok(b) => b,
        Err(_) => {
            let _ = env.exception_clear();
            return -2;
        }
    };

    let res = match write_input(&s_id, &bytes) {
        Ok(_) => 0,
        Err(_) => -3,
    };

    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }

    res
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_resizeTerminal(
    mut env: JNIEnv,
    _class: JClass,
    session_id: JString,
    cols: jint,
    rows: jint,
    xpixel: jint,
    ypixel: jint,
) -> jint {
    let s_id: String = match env.get_string(&session_id) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return -1;
        }
    };

    let res = match resize_session(&s_id, cols as u16, rows as u16, xpixel as u16, ypixel as u16) {
        Ok(_) => 0,
        Err(_) => -2,
    };

    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }

    res
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_closeSession(
    mut env: JNIEnv,
    _class: JClass,
    session_id: JString,
) -> jint {
    let s_id: String = match env.get_string(&session_id) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return -1;
        }
    };

    let res = match close_session(&s_id) {
        Ok(_) => 0,
        Err(_) => -2,
    };

    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }

    res
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_buildProotLaunchConfig(
    mut env: JNIEnv,
    _class: JClass,
    config_json: JString,
) -> jstring {
    let json_str: String = match env.get_string(&config_json) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return std::ptr::null_mut();
        }
    };

    let cfg: crate::rootfs::proot::ProotLaunchConfig = match serde_json::from_str(&json_str) {
        Ok(c) => c,
        Err(e) => {
            let msg = format!("Failed to parse ProotLaunchConfig JSON: {e}");
            super::jni::dispatch_diagnostic_log("ERROR", "Proot", &msg);
            let _ = env.exception_clear();
            return std::ptr::null_mut();
        }
    };

    let launch_res = cfg.build_launch();
    let res_json = match serde_json::to_string(&launch_res) {
        Ok(j) => j,
        Err(_) => {
            let _ = env.exception_clear();
            return std::ptr::null_mut();
        }
    };

    match env.new_string(res_json) {
        Ok(jstr) => jstr.into_raw(),
        Err(_) => {
            let _ = env.exception_clear();
            std::ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_ZoozNativeBridge_parseAnsiToViewport(
    mut env: JNIEnv,
    _class: JClass,
    raw_text: JString,
    cols: jint,
    rows: jint,
) -> jstring {
    let text: String = match env.get_string(&raw_text) {
        Ok(s) => s.into(),
        Err(_) => {
            let _ = env.exception_clear();
            return std::ptr::null_mut();
        }
    };

    let viewport_state = crate::terminal::grid::parse_ansi_to_viewport(
        &text,
        cols.max(1) as usize,
        rows.max(1) as usize,
    );

    let res_json = match serde_json::to_string(&viewport_state) {
        Ok(j) => j,
        Err(_) => {
            let _ = env.exception_clear();
            return std::ptr::null_mut();
        }
    };

    match env.new_string(res_json) {
        Ok(jstr) => jstr.into_raw(),
        Err(_) => {
            let _ = env.exception_clear();
            std::ptr::null_mut()
        }
    }
}

