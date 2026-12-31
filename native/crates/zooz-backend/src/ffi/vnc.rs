use jni::objects::{JObject, JString};
use jni::sys::{jboolean, jint, jlong, jstring};
use jni::JNIEnv;

use crate::vnc::VncManager;

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeConnect(
    mut env: JNIEnv,
    _instance: JObject,
    host: JString,
    port: jint,
    password: JString,
) -> jlong {
    let host_str: String = match env.get_string(&host) {
        Ok(s) => s.into(),
        Err(_) => return -1,
    };

    let password_opt: Option<String> = if !password.is_null() {
        match env.get_string(&password) {
            Ok(s) => Some(s.into()),
            Err(_) => None,
        }
    } else {
        None
    };

    let p = if port <= 0 { 5900 } else { port as u16 };

    VncManager::connect(host_str, p, password_opt)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeDisconnect(
    _env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
) {
    VncManager::disconnect(client_id);
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeGetResolution(
    _env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
) -> jlong {
    VncManager::get_resolution(client_id)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeCopyFramebufferIfDirty(
    mut env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
    target_buffer: JObject,
) -> jboolean {
    if target_buffer.is_null() {
        return 0; // false
    }

    let target_byte_buf: jni::objects::JByteBuffer = target_buffer.into();
    let ptr = match env.get_direct_buffer_address(&target_byte_buf) {
        Ok(p) => p,
        Err(_) => return 0,
    };

    let capacity = match env.get_direct_buffer_capacity(&target_byte_buf) {
        Ok(cap) => cap,
        Err(_) => return 0,
    };

    let slice = unsafe { std::slice::from_raw_parts_mut(ptr, capacity) };

    match VncManager::copy_framebuffer_if_dirty(client_id, slice) {
        Ok(copied) => if copied { 1 } else { 0 },
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeCopyFramebufferIfDirtyWithRect(
    mut env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
    target_buffer: JObject,
    out_rect: JObject,
) -> jboolean {
    if target_buffer.is_null() || out_rect.is_null() {
        return 0; // false
    }

    let j_int_array: jni::objects::JIntArray = out_rect.into();
    let array_len = match env.get_array_length(&j_int_array) {
        Ok(len) => len,
        Err(_) => return 0,
    };
    if array_len < 4 {
        return 0;
    }

    let target_byte_buf: jni::objects::JByteBuffer = target_buffer.into();
    let ptr = match env.get_direct_buffer_address(&target_byte_buf) {
        Ok(p) => p,
        Err(_) => return 0,
    };

    let capacity = match env.get_direct_buffer_capacity(&target_byte_buf) {
        Ok(cap) => cap,
        Err(_) => return 0,
    };

    let slice = unsafe { std::slice::from_raw_parts_mut(ptr, capacity) };

    match VncManager::copy_framebuffer_if_dirty_with_rect(client_id, slice) {
        Ok(Some((x, y, w, h))) => {
            let rect_buf = [x as jint, y as jint, w as jint, h as jint];
            if env.set_int_array_region(&j_int_array, 0, &rect_buf).is_ok() {
                1 // true
            } else {
                0 // false
            }
        }
        Ok(None) => 0,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeSendPointerEvent(
    _env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
    x: jint,
    y: jint,
    button_mask: jint,
) {
    VncManager::send_pointer_event(client_id, x, y, button_mask);
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeSendKeyEvent(
    _env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
    keysym: jint,
    down: jboolean,
) {
    let is_down = down != 0;
    VncManager::send_key_event(client_id, keysym, is_down);
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeVncBridge_nativeGetLastError(
    env: JNIEnv,
    _instance: JObject,
    client_id: jlong,
) -> jstring {
    if let Some(err_str) = VncManager::get_last_error(client_id) {
        if let Ok(jstr) = env.new_string(err_str) {
            return jstr.into_raw();
        }
    }
    std::ptr::null_mut()
}
