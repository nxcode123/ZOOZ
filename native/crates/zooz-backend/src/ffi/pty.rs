use jni::objects::{JObject, JString};
use jni::sys::{jbyteArray, jint, jobject};
use jni::JNIEnv;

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
) -> jobject {
    let make_spawn_res = |env: &mut JNIEnv, pid: i32, master_fd: i32, err: i32| -> jobject {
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
                return obj.into_raw();
            }
        }
        std::ptr::null_mut()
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
                        let s: String = env.get_string(&jstr).map(|js| js.into()).unwrap_or_default();
                        if !s.is_empty() {
                            args_vec.push(s);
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
                        let s: String = env.get_string(&jstr).map(|js| js.into()).unwrap_or_default();
                        if !s.is_empty() {
                            env_vec.push(s);
                        }
                    }
                }
            }
        }
    }

    let pty = match crate::sys::pty::allocate_pty(cols as u16, rows as u16) {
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
    let j_bytes = unsafe { jni::objects::JByteArray::from_raw(buffer) };
    let array_len = match env.get_array_length(&j_bytes) {
        Ok(l) => l as jint,
        Err(_) => return -1,
    };
    if offset + length > array_len {
        return -1;
    }

    let mut temp_buf = vec![0u8; length as usize];
    let res = unsafe { libc::read(master_fd, temp_buf.as_mut_ptr() as *mut _, length as usize) };
    if res > 0 {
        let i8_slice: &[i8] = unsafe { std::slice::from_raw_parts(temp_buf.as_ptr() as *const i8, res as usize) };
        if env.set_byte_array_region(&j_bytes, offset, i8_slice).is_err() {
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
    let j_bytes = unsafe { jni::objects::JByteArray::from_raw(buffer) };
    let bytes = match env.convert_byte_array(&j_bytes) {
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
    match crate::sys::pty::resize_pty(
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
) -> jobject {
    let make_wait_res = |env: &mut JNIEnv, exited: bool, exit_code: i32, status: i32| -> jobject {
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
                return obj.into_raw();
            }
        }
        std::ptr::null_mut()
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
