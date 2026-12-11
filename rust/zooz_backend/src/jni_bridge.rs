use crate::session::runner::{close_session, resize_session, start_session, write_input};
use jni::objects::{JClass, JObject, JString};
use jni::sys::{jbyteArray, jint, JNI_VERSION_1_6};
use jni::{JNIEnv, JavaVM};
use std::collections::HashMap;
use std::sync::OnceLock;

static JVM: OnceLock<JavaVM> = OnceLock::new();
static CALLBACK_OBJ: OnceLock<jni::objects::GlobalRef> = OnceLock::new();

#[no_mangle]
pub extern "system" fn JNI_OnLoad(vm: JavaVM, _reserved: *mut std::ffi::c_void) -> jint {
    let _ = JVM.set(vm);
    JNI_VERSION_1_6
}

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
                        if let Ok(s) = env.get_string(&jstr) {
                            args_vec.push(String::from(s));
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
                    if let (Ok(k), Ok(v)) = (env.get_string(&k_str), env.get_string(&v_str)) {
                        env_map.insert(String::from(k), String::from(v));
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
    let bytes = match env.convert_byte_array(data) {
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

fn dispatch_viewport_updated(session_id: &str, viewport_json: &str) {
    let vm = match JVM.get() {
        Some(vm) => vm,
        None => return,
    };
    let cb_obj = match CALLBACK_OBJ.get() {
        Some(obj) => obj,
        None => return,
    };

    let mut env = match vm.attach_current_thread() {
        Ok(env) => env,
        Err(_) => return,
    };

    let j_sid = match env.new_string(session_id) {
        Ok(s) => s,
        Err(_) => {
            let _ = env.exception_clear();
            return;
        }
    };
    let j_json = match env.new_string(viewport_json) {
        Ok(s) => s,
        Err(_) => {
            let _ = env.exception_clear();
            return;
        }
    };

    let res = env.call_method(
        cb_obj,
        "onViewportUpdated",
        "(Ljava/lang/String;Ljava/lang/String;)V",
        &[
            jni::objects::JValue::Object(j_sid.as_ref()),
            jni::objects::JValue::Object(j_json.as_ref()),
        ],
    );

    if res.is_err() || env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

fn dispatch_closed(session_id: &str, exit_code: i32) {
    let vm = match JVM.get() {
        Some(vm) => vm,
        None => return,
    };
    let cb_obj = match CALLBACK_OBJ.get() {
        Some(obj) => obj,
        None => return,
    };

    let mut env = match vm.attach_current_thread() {
        Ok(env) => env,
        Err(_) => return,
    };

    let j_sid = match env.new_string(session_id) {
        Ok(s) => s,
        Err(_) => {
            let _ = env.exception_clear();
            return;
        }
    };

    let res = env.call_method(
        cb_obj,
        "onSessionClosed",
        "(Ljava/lang/String;I)V",
        &[
            jni::objects::JValue::Object(j_sid.as_ref()),
            jni::objects::JValue::Int(exit_code),
        ],
    );

    if res.is_err() || env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

pub fn dispatch_diagnostic_log(level: &str, tag: &str, message: &str) {
    let vm = match JVM.get() {
        Some(vm) => vm,
        None => return,
    };
    let cb_obj = match CALLBACK_OBJ.get() {
        Some(obj) => obj,
        None => return,
    };

    let mut env = match vm.attach_current_thread() {
        Ok(env) => env,
        Err(_) => return,
    };

    let j_level = match env.new_string(level) {
        Ok(s) => s,
        Err(_) => {
            let _ = env.exception_clear();
            return;
        }
    };
    let j_tag = match env.new_string(tag) {
        Ok(s) => s,
        Err(_) => {
            let _ = env.exception_clear();
            return;
        }
    };
    let j_msg = match env.new_string(message) {
        Ok(s) => s,
        Err(_) => {
            let _ = env.exception_clear();
            return;
        }
    };

    let res = env.call_method(
        cb_obj,
        "onDiagnosticLog",
        "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
        &[
            jni::objects::JValue::Object(j_level.as_ref()),
            jni::objects::JValue::Object(j_tag.as_ref()),
            jni::objects::JValue::Object(j_msg.as_ref()),
        ],
    );

    if res.is_err() || env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

// ============================================================================
// NativePtyBridge JNI exports
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_spawn(
    mut env: JNIEnv,
    _instance: JObject,
    executable: JString,
    argv: jni::objects::JObjectArray,
    envp: jni::objects::JObjectArray,
    working_dir: JString,
    cols: jint,
    rows: jint,
) -> JObject<'static> {
    let make_spawn_res = |env: &mut JNIEnv, pid: i32, master_fd: i32, err: i32| -> JObject<'static> {
        if let Ok(cls) = env.find_class("com/nxc/zooz/data/nativebridge/NativePtyBridge$SpawnResult") {
            if let Ok(obj) = env.new_object(
                cls,
                "(III)V",
                &[
                    jni::objects::JValue::Int(pid),
                    jni::objects::JValue::Int(master_fd),
                    jni::objects::JValue::Int(err),
                ],
            ) {
                return obj;
            }
        }
        JObject::null()
    };

    let exec: String = match env.get_string(&executable) {
        Ok(s) => s.into(),
        Err(_) => return make_spawn_res(&mut env, -1, -1, 22),
    };
    let w_dir: String = if !working_dir.is_null() {
        env.get_string(&working_dir).map(|s| s.into()).unwrap_or_default()
    } else {
        String::new()
    };

    let mut args_vec = Vec::new();
    if !argv.is_null() {
        if let Ok(argc) = env.get_array_length(&argv) {
            for i in 0..argc {
                if let Ok(obj) = env.get_object_array_element(&argv, i) {
                    if !obj.is_null() {
                        let jstr: JString = obj.into();
                        if let Ok(s) = env.get_string(&jstr) {
                            args_vec.push(String::from(s));
                        }
                    }
                }
            }
        }
    }

    let mut env_vec = Vec::new();
    if !envp.is_null() {
        if let Ok(envc) = env.get_array_length(&envp) {
            for i in 0..envc {
                if let Ok(obj) = env.get_object_array_element(&envp, i) {
                    if !obj.is_null() {
                        let jstr: JString = obj.into();
                        if let Ok(s) = env.get_string(&jstr) {
                            env_vec.push(String::from(s));
                        }
                    }
                }
            }
        }
    }

    let pty = match crate::pty::allocate_pty(cols as u16, rows as u16) {
        Ok(p) => p,
        Err(_) => return make_spawn_res(&mut env, -1, -1, 5),
    };
    let master_fd = pty.master_fd;
    let slave_fd = pty.slave_fd;

    use std::ffi::CString;
    let c_exec = match CString::new(exec) {
        Ok(c) => c,
        Err(_) => return make_spawn_res(&mut env, -1, -1, 22),
    };
    let c_args: Vec<CString> = args_vec.iter().map(|s| CString::new(s.as_str()).unwrap_or_default()).collect();
    let c_env: Vec<CString> = env_vec.iter().map(|s| CString::new(s.as_str()).unwrap_or_default()).collect();
    let c_dir = CString::new(w_dir).unwrap_or_default();

    let mut arg_ptrs: Vec<*const libc::c_char> = c_args.iter().map(|s| s.as_ptr()).collect();
    arg_ptrs.push(std::ptr::null());

    let mut env_ptrs: Vec<*const libc::c_char> = c_env.iter().map(|s| s.as_ptr()).collect();
    env_ptrs.push(std::ptr::null());

    unsafe {
        let pid = libc::fork();
        if pid < 0 {
            let err = std::io::Error::last_os_error().raw_os_error().unwrap_or(1);
            libc::close(master_fd);
            libc::close(slave_fd);
            return make_spawn_res(&mut env, -1, -1, err);
        }

        if pid == 0 {
            libc::setsid();
            libc::ioctl(slave_fd, libc::TIOCSCTTY as _, 0);

            libc::dup2(slave_fd, 0);
            libc::dup2(slave_fd, 1);
            libc::dup2(slave_fd, 2);

            if slave_fd > 2 { libc::close(slave_fd); }
            if master_fd > 2 { libc::close(master_fd); }

            if !c_dir.to_bytes().is_empty() {
                libc::chdir(c_dir.as_ptr());
            }

            libc::execve(c_exec.as_ptr(), arg_ptrs.as_ptr(), env_ptrs.as_ptr());
            libc::_exit(127);
        }

        libc::close(slave_fd);
        make_spawn_res(&mut env, pid, master_fd, 0)
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_read(
    mut env: JNIEnv,
    _instance: JObject,
    master_fd: jint,
    buffer: jbyteArray,
    offset: jint,
    length: jint,
) -> jint {
    if master_fd < 0 || buffer.is_null() || length <= 0 || offset < 0 {
        return -1;
    }
    let array_len = match env.get_array_length(&buffer) {
        Ok(l) => l as jint,
        Err(_) => return -1,
    };
    if offset + length > array_len {
        return -1;
    }

    let mut temp_buf = vec![0u8; length as usize];
    let res = unsafe { libc::read(master_fd, temp_buf.as_mut_ptr() as *mut _, length as usize) };
    if res > 0 {
        if env.set_byte_array_region(&buffer, offset, &temp_buf[..res as usize]).is_err() {
            return -1;
        }
    }
    res as jint
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_write(
    mut env: JNIEnv,
    _instance: JObject,
    master_fd: jint,
    buffer: jbyteArray,
    offset: jint,
    length: jint,
) -> jint {
    if master_fd < 0 || buffer.is_null() || length <= 0 || offset < 0 {
        return -1;
    }
    let bytes = match env.convert_byte_array(&buffer) {
        Ok(b) => b,
        Err(_) => return -1,
    };
    if (offset as usize) + (length as usize) > bytes.len() {
        return -1;
    }
    let slice = &bytes[offset as usize..(offset + length) as usize];
    let res = unsafe { libc::write(master_fd, slice.as_ptr() as *const _, slice.len()) };
    res as jint
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_resize(
    _env: JNIEnv,
    _instance: JObject,
    master_fd: jint,
    cols: jint,
    rows: jint,
    xpixel: jint,
    ypixel: jint,
) -> jint {
    match crate::pty::resize_pty(
        master_fd,
        cols as u16,
        rows as u16,
        xpixel as u16,
        ypixel as u16,
    ) {
        Ok(_) => 0,
        Err(_) => -1,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_waitForChild(
    mut env: JNIEnv,
    _instance: JObject,
    pid: jint,
    non_blocking: bool,
) -> JObject<'static> {
    let make_wait_res = |env: &mut JNIEnv, exited: bool, exit_code: i32, status: i32| -> JObject<'static> {
        if let Ok(cls) = env.find_class("com/nxc/zooz/data/nativebridge/NativePtyBridge$WaitResult") {
            if let Ok(obj) = env.new_object(
                cls,
                "(ZII)V",
                &[
                    jni::objects::JValue::Bool(if exited { 1 } else { 0 }),
                    jni::objects::JValue::Int(exit_code),
                    jni::objects::JValue::Int(status),
                ],
            ) {
                return obj;
            }
        }
        JObject::null()
    };

    if pid <= 0 {
        return make_wait_res(&mut env, true, -1, -1);
    }

    let options = if non_blocking { nix::sys::wait::WaitPidFlag::WNOHANG } else { nix::sys::wait::WaitPidFlag::empty() };
    match nix::sys::wait::waitpid(nix::unistd::Pid::from_raw(pid), Some(options)) {
        Ok(nix::sys::wait::WaitStatus::Exited(_, code)) => {
            make_wait_res(&mut env, true, code, 0)
        }
        Ok(nix::sys::wait::WaitStatus::Signaled(_, sig, _)) => {
            make_wait_res(&mut env, true, 128 + sig as i32, sig as i32)
        }
        Ok(nix::sys::wait::WaitStatus::StillAlive) => {
            make_wait_res(&mut env, false, 0, 0)
        }
        Ok(_) => {
            make_wait_res(&mut env, false, 0, 0)
        }
        Err(_) => {
            make_wait_res(&mut env, true, -1, -1)
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_closeFd(
    _env: JNIEnv,
    _instance: JObject,
    fd: jint,
) {
    if fd >= 0 {
        unsafe { libc::close(fd) };
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativePtyBridge_kill(
    _env: JNIEnv,
    _instance: JObject,
    pid: jint,
    signal: jint,
) -> jint {
    if pid <= 0 {
        return -1;
    }
    unsafe { libc::kill(pid, signal) }
}
