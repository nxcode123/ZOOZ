use jni::objects::{JObject, JString};
use jni::sys::{jboolean, jint, jlong, jobjectArray, jintArray};
use jni::JNIEnv;

use crate::editor;

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeCreateEmptyBuffer(
    _env: JNIEnv,
    _instance: JObject,
) -> jlong {
    let res = std::panic::catch_unwind(|| {
        editor::create_empty_buffer()
    });
    res.unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeOpenFile(
    mut env: JNIEnv,
    _instance: JObject,
    path: JString,
) -> jlong {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return -1,
        };

        match editor::open_file(&path_str) {
            Ok(id) => id,
            Err(e) => {
                let _ = env.throw_new("java/lang/Exception", e);
                -1
            }
        }
    }));
    res.unwrap_or(-1)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeSaveFile(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    path: JString,
) -> jboolean {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };

        if editor::save_file(buffer_id, &path_str) {
            1
        } else {
            0
        }
    }));
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeCloseBuffer(
    _env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
) {
    let _ = std::panic::catch_unwind(|| {
        editor::close_buffer(buffer_id);
    });
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeGetLineCount(
    _env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
) -> jint {
    let res = std::panic::catch_unwind(|| {
        editor::with_doc(buffer_id, |doc| doc.line_count() as jint).unwrap_or(0)
    });
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeGetLines(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    start_line: jint,
    count: jint,
) -> jobjectArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let safe_start = start_line.max(0) as usize;
        let safe_count = count.max(0) as usize;
        let lines = editor::with_doc(buffer_id, |doc| {
            doc.get_lines(safe_start, safe_count)
        }).unwrap_or_default();

        let string_class = match env.find_class("java/lang/String") {
            Ok(c) => c,
            Err(_) => return std::ptr::null_mut(),
        };

        let initial_val = match env.new_string("") {
            Ok(s) => s,
            Err(_) => return std::ptr::null_mut(),
        };

        let arr = match env.new_object_array(lines.len() as jint, &string_class, &initial_val) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };

        for (i, line) in lines.iter().enumerate() {
            let jstr = match env.new_string(line) {
                Ok(s) => s,
                Err(_) => continue,
            };
            if env.set_object_array_element(&arr, i as jint, &jstr).is_err() {
                break;
            }
        }

        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeApplyEdit(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    start_utf16: jint,
    end_utf16: jint,
    new_text: JString,
) -> jboolean {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let text_str: String = match env.get_string(&new_text) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };

        let safe_start = start_utf16.max(0) as usize;
        let safe_end = end_utf16.max(0) as usize;

        let res = editor::with_doc_mut(buffer_id, |doc| {
            doc.apply_edit_utf16(safe_start, safe_end, &text_str);
            true
        }).unwrap_or(false);

        if res { 1 } else { 0 }
    }));
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeUndo(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
) -> jintArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let cursor_opt = editor::with_doc_mut(buffer_id, |doc| doc.undo());
        let mut data = vec![0i32; 2];
        if let Some(Some(new_cursor)) = cursor_opt {
            data[0] = 1;
            data[1] = new_cursor as jint;
        } else {
            data[0] = 0;
            data[1] = 0;
        }

        let arr = match env.new_int_array(2) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if env.set_int_array_region(&arr, 0, &data).is_err() {
            return std::ptr::null_mut();
        }
        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeRedo(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
) -> jintArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let cursor_opt = editor::with_doc_mut(buffer_id, |doc| doc.redo());
        let mut data = vec![0i32; 2];
        if let Some(Some(new_cursor)) = cursor_opt {
            data[0] = 1;
            data[1] = new_cursor as jint;
        } else {
            data[0] = 0;
            data[1] = 0;
        }

        let arr = match env.new_int_array(2) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if env.set_int_array_region(&arr, 0, &data).is_err() {
            return std::ptr::null_mut();
        }
        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeTokenizeLines(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    lang_id: JString,
    start_line: jint,
    count: jint,
) -> jintArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let lang_str: String = match env.get_string(&lang_id) {
            Ok(s) => s.into(),
            Err(_) => "text".to_string(),
        };

        let flat_tokens = editor::with_doc(buffer_id, |doc| {
            let mut tokens_flat = Vec::new();
            let len_lines = doc.line_count();
            if len_lines == 0 {
                return tokens_flat;
            }
            let safe_start = (start_line.max(0) as usize).min(len_lines);
            let safe_count = count.max(0) as usize;
            let end_line = (safe_start + safe_count).min(len_lines);
            if safe_start >= end_line {
                return tokens_flat;
            }
            for l in safe_start..end_line {
                let line_slice = doc.rope.line(l);
                let line_str = line_slice.to_string();
                let spans = editor::lexer::tokenize_line(&line_str, &lang_str);
                for span in spans {
                    tokens_flat.push(l as jint);
                    tokens_flat.push(span.start_col as jint);
                    tokens_flat.push(span.end_col as jint);
                    tokens_flat.push(span.token_type as jint);
                }
            }
            tokens_flat
        }).unwrap_or_default();

        let arr = match env.new_int_array(flat_tokens.len() as jint) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if !flat_tokens.is_empty() {
            if env.set_int_array_region(&arr, 0, &flat_tokens).is_err() {
                return std::ptr::null_mut();
            }
        }
        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeSearch(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    query: JString,
    case_sensitive: jboolean,
) -> jintArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let query_str: String = match env.get_string(&query) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        let case_sens = case_sensitive != 0;

        let matches = editor::with_doc(buffer_id, |doc| {
            editor::search::find_all(doc, &query_str, case_sens)
        }).unwrap_or_default();

        let mut flat = Vec::with_capacity(matches.len() * 3);
        for (line, start_col, end_col) in matches {
            flat.push(line as jint);
            flat.push(start_col as jint);
            flat.push(end_col as jint);
        }

        let arr = match env.new_int_array(flat.len() as jint) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if !flat.is_empty() {
            if env.set_int_array_region(&arr, 0, &flat).is_err() {
                return std::ptr::null_mut();
            }
        }
        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeSuggestWords(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    prefix: JString,
    limit: jint,
) -> jobjectArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let prefix_str: String = match env.get_string(&prefix) {
            Ok(s) => s.into(),
            Err(_) => "".to_string(),
        };

        let safe_limit = limit.max(0) as usize;

        let words = editor::with_doc(buffer_id, |doc| {
            editor::analysis::collect_words_prefix(doc, &prefix_str, safe_limit)
        }).unwrap_or_default();

        let string_class = match env.find_class("java/lang/String") {
            Ok(c) => c,
            Err(_) => return std::ptr::null_mut(),
        };

        let initial_val = match env.new_string("") {
            Ok(s) => s,
            Err(_) => return std::ptr::null_mut(),
        };

        let arr = match env.new_object_array(words.len() as jint, &string_class, &initial_val) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };

        for (i, word) in words.iter().enumerate() {
            let jstr = match env.new_string(word) {
                Ok(s) => s,
                Err(_) => continue,
            };
            if env.set_object_array_element(&arr, i as jint, &jstr).is_err() {
                break;
            }
        }

        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_nxc_zooz_data_nativebridge_NativeEditorBridge_nativeMatchBracket(
    mut env: JNIEnv,
    _instance: JObject,
    buffer_id: jlong,
    utf16_offset: jint,
) -> jintArray {
    let res = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let safe_offset = utf16_offset.max(0) as usize;
        let bracket_match = editor::with_doc(buffer_id, |doc| {
            editor::analysis::match_bracket(doc, safe_offset)
        }).flatten();

        let mut data = vec![0i32; 5];
        if let Some((s_line, s_col, e_line, e_col)) = bracket_match {
            data[0] = 1;
            data[1] = s_line as jint;
            data[2] = s_col as jint;
            data[3] = e_line as jint;
            data[4] = e_col as jint;
        } else {
            data[0] = 0;
        }

        let arr = match env.new_int_array(5) {
            Ok(a) => a,
            Err(_) => return std::ptr::null_mut(),
        };
        if env.set_int_array_region(&arr, 0, &data).is_err() {
            return std::ptr::null_mut();
        }
        arr.into_raw()
    }));
    res.unwrap_or(std::ptr::null_mut())
}
