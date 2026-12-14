pub mod model;
pub mod buffer;
pub mod storage;
pub mod lexer;
pub mod analysis;
pub mod search;

use std::collections::HashMap;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Mutex, OnceLock};
use buffer::EditorDocument;

static NEXT_BUFFER_ID: AtomicI64 = AtomicI64::new(1);
static EDITOR_REGISTRY: OnceLock<Mutex<HashMap<i64, EditorDocument>>> = OnceLock::new();

fn registry() -> &'static Mutex<HashMap<i64, EditorDocument>> {
    EDITOR_REGISTRY.get_or_init(|| Mutex::new(HashMap::new()))
}

pub fn create_empty_buffer() -> i64 {
    let id = NEXT_BUFFER_ID.fetch_add(1, Ordering::SeqCst);
    let doc = EditorDocument::new();
    let mut reg = registry().lock().unwrap_or_else(|e| e.into_inner());
    reg.insert(id, doc);
    id
}

pub fn open_file(path: &str) -> Result<i64, String> {
    let doc = storage::open_file_streaming(path)?;
    let id = NEXT_BUFFER_ID.fetch_add(1, Ordering::SeqCst);
    let mut reg = registry().lock().unwrap_or_else(|e| e.into_inner());
    reg.insert(id, doc);
    Ok(id)
}

pub fn save_file(id: i64, path: &str) -> bool {
    let mut reg = registry().lock().unwrap_or_else(|e| e.into_inner());
    if let Some(doc) = reg.get_mut(&id) {
        storage::save_file_atomic(path, doc).is_ok()
    } else {
        false
    }
}

pub fn close_buffer(id: i64) {
    let mut reg = registry().lock().unwrap_or_else(|e| e.into_inner());
    reg.remove(&id);
}

pub fn with_doc_mut<F, T>(id: i64, f: F) -> Option<T>
where
    F: FnOnce(&mut EditorDocument) -> T,
{
    let mut reg = registry().lock().unwrap_or_else(|e| e.into_inner());
    reg.get_mut(&id).map(f)
}

pub fn with_doc<F, T>(id: i64, f: F) -> Option<T>
where
    F: FnOnce(&EditorDocument) -> T,
{
    let reg = registry().lock().unwrap_or_else(|e| e.into_inner());
    reg.get(&id).map(f)
}
