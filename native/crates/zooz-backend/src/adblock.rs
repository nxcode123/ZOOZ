use std::sync::{OnceLock, Mutex};
use adblock::engine::Engine;
use adblock::request::Request;

struct SafeEngine(Engine);
unsafe impl Send for SafeEngine {}
unsafe impl Sync for SafeEngine {}

static ENGINE: OnceLock<Mutex<SafeEngine>> = OnceLock::new();

pub fn init_adblock(rules_content: &str) -> bool {
    let engine = Engine::new_with_list_text(rules_content);
    let safe_engine = SafeEngine(engine);

    if let Some(mutex) = ENGINE.get() {
        if let Ok(mut guard) = mutex.lock() {
            *guard = safe_engine;
            return true;
        }
        false
    } else {
        ENGINE.set(Mutex::new(safe_engine)).is_ok()
    }
}

pub fn check_request(url: &str, source_url: &str, resource_type: &str) -> bool {
    let mutex = match ENGINE.get() {
        Some(m) => m,
        None => return false,
    };
    let engine = match mutex.lock() {
        Ok(g) => g,
        Err(_) => return false,
    };

    let source = if source_url.is_empty() {
        url
    } else {
        source_url
    };

    let request = match Request::new(url, source, resource_type, "GET") {
        Ok(req) => req,
        Err(_) => return false,
    };

    let result = engine.0.check_network_request(&request);
    result.filter.is_some()
}
