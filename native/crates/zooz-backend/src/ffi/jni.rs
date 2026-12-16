use jni::sys::{jint, JNI_VERSION_1_6};
use jni::JavaVM;
use std::sync::OnceLock;

pub static JVM: OnceLock<JavaVM> = OnceLock::new();
pub static CALLBACK_OBJ: OnceLock<jni::objects::GlobalRef> = OnceLock::new();

#[no_mangle]
pub extern "system" fn JNI_OnLoad(vm: JavaVM, _reserved: *mut std::ffi::c_void) -> jint {
    let _ = JVM.set(vm);
    JNI_VERSION_1_6
}

pub fn dispatch_viewport_updated(session_id: &str, viewport_json: &str) {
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

pub fn dispatch_closed(session_id: &str, exit_code: i32) {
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
    println!("[{}] {}: {}", level, tag, message);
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
