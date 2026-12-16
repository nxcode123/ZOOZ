use jni::objects::{JObject, JString};
use jni::sys::jboolean;
use jni::JNIEnv;

use crate::adblock;

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeAdblockBridge_nativeInitAdblock(
    mut env: JNIEnv,
    _instance: JObject,
    rules: JString,
) -> jboolean {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let rules_str: String = match env.get_string(&rules) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        if adblock::init_adblock(&rules_str) { 1 } else { 0 }
    }));
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeAdblockBridge_nativeShouldBlockUrl(
    mut env: JNIEnv,
    _instance: JObject,
    url: JString,
    source_url: JString,
    resource_type: JString,
) -> jboolean {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let url_str: String = match env.get_string(&url) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        let source_url_str: String = match env.get_string(&source_url) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        let resource_type_str: String = match env.get_string(&resource_type) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        if adblock::check_request(&url_str, &source_url_str, &resource_type_str) { 1 } else { 0 }
    }));
    res.unwrap_or(0)
}
