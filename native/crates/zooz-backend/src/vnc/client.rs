use std::collections::HashMap;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, Mutex, OnceLock, RwLock};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;
use tokio::runtime::Runtime;
use tokio::sync::mpsc;

use crate::vnc::framebuffer::VncFramebuffer;

static NEXT_CLIENT_ID: AtomicI64 = AtomicI64::new(1);

type SessionMap = RwLock<HashMap<i64, Arc<VncClientSession>>>;

fn sessions() -> &'static SessionMap {
    static SESSIONS: OnceLock<SessionMap> = OnceLock::new();
    SESSIONS.get_or_init(|| RwLock::new(HashMap::new()))
}

fn get_runtime() -> &'static Runtime {
    static RUNTIME: OnceLock<Runtime> = OnceLock::new();
    RUNTIME.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .enable_all()
            .thread_name("zooz-vnc-worker")
            .build()
            .unwrap_or_else(|_| {
                tokio::runtime::Builder::new_current_thread()
                    .enable_all()
                    .build()
                    .expect("Failed to create fallback Tokio runtime for VNC engine")
            })
    })
}

#[cfg(target_os = "android")]
extern "C" {
    fn __android_log_write(prio: std::os::raw::c_int, tag: *const std::os::raw::c_char, text: *const std::os::raw::c_char) -> std::os::raw::c_int;
}

fn log_vnc(msg: &str) {
    #[cfg(target_os = "android")]
    {
        use std::ffi::CString;
        if let Ok(c_tag) = CString::new("zooz_vnc") {
            if let Ok(c_msg) = CString::new(msg) {
                unsafe {
                    __android_log_write(4, c_tag.as_ptr(), c_msg.as_ptr());
                }
            }
        }
    }
    #[cfg(not(target_os = "android"))]
    {
        println!("[zooz_vnc] {}", msg);
    }
}

fn log_vnc_err(msg: &str) {
    #[cfg(target_os = "android")]
    {
        use std::ffi::CString;
        if let Ok(c_tag) = CString::new("zooz_vnc") {
            if let Ok(c_msg) = CString::new(msg) {
                unsafe {
                    __android_log_write(6, c_tag.as_ptr(), c_msg.as_ptr());
                }
            }
        }
    }
    #[cfg(not(target_os = "android"))]
    {
        eprintln!("[zooz_vnc ERROR] {}", msg);
    }
}

#[derive(Debug, Clone)]
pub enum VncInputEvent {
    PointerEvent { x: u16, y: u16, button_mask: u8 },
    KeyEvent { keysym: u32, down: bool },
    Disconnect,
}

#[derive(Clone)]
pub struct VncClientConfig {
    pub host: String,
    pub port: u16,
    pub password: Option<String>,
}

pub struct VncClientSession {
    pub id: i64,
    pub host: String,
    pub port: u16,
    pub framebuffer: VncFramebuffer,
    pub sender: mpsc::UnboundedSender<VncInputEvent>,
    pub last_error: Arc<Mutex<Option<String>>>,
    pub is_connected: Arc<Mutex<bool>>,
}

pub struct VncManager;

impl VncManager {
    pub fn connect(host: String, port: u16, password: Option<String>) -> i64 {
        let client_id = NEXT_CLIENT_ID.fetch_add(1, Ordering::Relaxed);
        let framebuffer = VncFramebuffer::new(800, 600);
        let (tx, rx) = mpsc::unbounded_channel::<VncInputEvent>();
        let last_error = Arc::new(Mutex::new(None));
        let is_connected = Arc::new(Mutex::new(true));

        let session = Arc::new(VncClientSession {
            id: client_id,
            host: host.clone(),
            port,
            framebuffer: framebuffer.clone(),
            sender: tx,
            last_error: last_error.clone(),
            is_connected: is_connected.clone(),
        });

        if let Ok(mut map) = sessions().write() {
            map.insert(client_id, session);
        }

        let config = VncClientConfig {
            host,
            port,
            password,
        };

        let err_clone = last_error.clone();
        let conn_clone = is_connected.clone();
        let fb_clone = framebuffer.clone();

        get_runtime().spawn(async move {
            match run_vnc_loop(client_id, config, fb_clone, rx).await {
                Ok(()) => {
                    log_vnc("VNC loop finished successfully");
                }
                Err(e) => {
                    log_vnc_err(&format!("VNC loop error: {}", e));
                    if let Ok(mut guard) = err_clone.lock() {
                        *guard = Some(e);
                    }
                }
            }
            if let Ok(mut guard) = conn_clone.lock() {
                *guard = false;
            }
        });

        client_id
    }

    pub fn disconnect(client_id: i64) {
        if let Ok(mut map) = sessions().write() {
            if let Some(session) = map.remove(&client_id) {
                let _ = session.sender.send(VncInputEvent::Disconnect);
                if let Ok(mut guard) = session.is_connected.lock() {
                    *guard = false;
                }
            }
        }
    }

    pub fn get_resolution(client_id: i64) -> i64 {
        if let Ok(map) = sessions().read() {
            if let Some(session) = map.get(&client_id) {
                let (w, h) = session.framebuffer.resolution();
                if w > 0 && h > 0 {
                    return ((w as i64) << 32) | (h as i64);
                }
            }
        }
        0
    }

    pub fn copy_framebuffer_if_dirty(client_id: i64, dest: &mut [u8]) -> Result<bool, String> {
        if let Ok(map) = sessions().read() {
            if let Some(session) = map.get(&client_id) {
                return session.framebuffer.copy_to_buffer(dest);
            }
        }
        Err("Client ID not found".to_string())
    }

    pub fn copy_framebuffer_if_dirty_with_rect(
        client_id: i64,
        dest: &mut [u8],
    ) -> Result<Option<(u32, u32, u32, u32)>, String> {
        if let Ok(map) = sessions().read() {
            if let Some(session) = map.get(&client_id) {
                return Ok(session.framebuffer.copy_dirty_rect_rgba(dest));
            }
        }
        Err("Client ID not found".to_string())
    }

    pub fn send_pointer_event(client_id: i64, x: i32, y: i32, button_mask: i32) {
        if let Ok(map) = sessions().read() {
            if let Some(session) = map.get(&client_id) {
                let _ = session.sender.send(VncInputEvent::PointerEvent {
                    x: x.max(0) as u16,
                    y: y.max(0) as u16,
                    button_mask: (button_mask & 0xFF) as u8,
                });
            }
        }
    }

    pub fn send_key_event(client_id: i64, keysym: i32, down: bool) {
        if let Ok(map) = sessions().read() {
            if let Some(session) = map.get(&client_id) {
                let _ = session.sender.send(VncInputEvent::KeyEvent {
                    keysym: keysym as u32,
                    down,
                });
            }
        }
    }

    pub fn get_last_error(client_id: i64) -> Option<String> {
        if let Ok(map) = sessions().read() {
            if let Some(session) = map.get(&client_id) {
                if let Ok(guard) = session.last_error.lock() {
                    return guard.clone();
                }
            }
        }
        None
    }
}

async fn run_vnc_loop(
    client_id: i64,
    config: VncClientConfig,
    framebuffer: VncFramebuffer,
    mut rx: mpsc::UnboundedReceiver<VncInputEvent>,
) -> Result<(), String> {
    let addr = format!("{}:{}", config.host, config.port);
    log_vnc(&format!("Connecting to VNC server at {}", addr));
    let mut stream = match TcpStream::connect(&addr).await {
        Ok(s) => s,
        Err(e) => {
            let err = format!("Failed to connect to {}: {}", addr, e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    };

    if let Err(e) = stream.set_nodelay(true) {
        log_vnc_err(&format!("Failed to set TCP_NODELAY: {}", e));
    } else {
        log_vnc("TCP_NODELAY enabled for VNC socket");
    }

    // 1. ProtocolVersion handshake
    let mut ver_buf = [0u8; 12];
    if let Err(e) = stream.read_exact(&mut ver_buf).await {
        let err = format!("Error reading RFB version: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    if let Err(e) = stream.write_all(b"RFB 003.008\n").await {
        let err = format!("Error sending RFB version: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    // 2. Security Handshake
    let sec_count = match stream.read_u8().await {
        Ok(c) => c,
        Err(e) => {
            let err = format!("Error reading security count: {}", e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    };

    if sec_count == 0 {
        let reason_len = stream.read_u32().await.unwrap_or(0) as usize;
        let mut reason_buf = vec![0u8; reason_len];
        stream.read_exact(&mut reason_buf).await.ok();
        let reason = String::from_utf8_lossy(&reason_buf);
        let err = format!("VNC connection rejected: {}", reason);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    let mut sec_types = vec![0u8; sec_count as usize];
    if let Err(e) = stream.read_exact(&mut sec_types).await {
        let err = format!("Error reading security types: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    let selected_sec = if sec_types.contains(&1) && config.password.is_none() {
        1
    } else if sec_types.contains(&2) && config.password.is_some() {
        2
    } else if sec_types.contains(&1) {
        1
    } else if sec_types.contains(&2) {
        2
    } else {
        let err = format!("No supported security type found in {:?}", sec_types);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    };

    if let Err(e) = stream.write_u8(selected_sec).await {
        let err = format!("Error sending security type: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    if selected_sec == 2 {
        let password = config
            .password
            .as_deref()
            .ok_or_else(|| {
                let err = "Password required for VNC auth".to_string();
                log_vnc_err(&err);
                if let Ok(mut map) = sessions().write() {
                    map.remove(&client_id);
                }
                err
            })?;

        let mut challenge = [0u8; 16];
        if let Err(e) = stream.read_exact(&mut challenge).await {
            let err = format!("Error reading VncAuth challenge: {}", e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }

        let response = encrypt_vnc_auth(password, &challenge);
        if let Err(e) = stream.write_all(&response).await {
            let err = format!("Error sending VncAuth response: {}", e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }

        let sec_result = match stream.read_u32().await {
            Ok(r) => r,
            Err(e) => {
                let err = format!("Error reading security result: {}", e);
                log_vnc_err(&err);
                if let Ok(mut map) = sessions().write() {
                    map.remove(&client_id);
                }
                return Err(err);
            }
        };

        if sec_result != 0 {
            let err = "VNC Authentication failed".to_string();
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    } else if selected_sec == 1 {
        let sec_result = match stream.read_u32().await {
            Ok(r) => r,
            Err(e) => {
                let err = format!("Error reading security result: {}", e);
                log_vnc_err(&err);
                if let Ok(mut map) = sessions().write() {
                    map.remove(&client_id);
                }
                return Err(err);
            }
        };
        if sec_result != 0 {
            let err = "VNC Security check failed".to_string();
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    }

    // 3. ClientInit (Shared flag = 1)
    if let Err(e) = stream.write_u8(1).await {
        let err = format!("Error sending ClientInit: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    // 4. ServerInit
    let width = match stream.read_u16().await {
        Ok(w) => w,
        Err(e) => {
            let err = format!("Error reading width: {}", e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    };
    let height = match stream.read_u16().await {
        Ok(h) => h,
        Err(e) => {
            let err = format!("Error reading height: {}", e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    };

    let mut pf_buf = [0u8; 16];
    if let Err(e) = stream.read_exact(&mut pf_buf).await {
        let err = format!("Error reading pixel format: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    let name_len = match stream.read_u32().await {
        Ok(l) => l as usize,
        Err(e) => {
            let err = format!("Error reading name len: {}", e);
            log_vnc_err(&err);
            if let Ok(mut map) = sessions().write() {
                map.remove(&client_id);
            }
            return Err(err);
        }
    };
    let mut name_buf = vec![0u8; name_len];
    if let Err(e) = stream.read_exact(&mut name_buf).await {
        let err = format!("Error reading name: {}", e);
        log_vnc_err(&err);
        if let Ok(mut map) = sessions().write() {
            map.remove(&client_id);
        }
        return Err(err);
    }

    framebuffer.resize(width as u32, height as u32);
    log_vnc(&format!("VNC ServerInit: {}x{}", width, height));

    // 5. SetPixelFormat (RGBA8888 Little Endian 32-bit)
    let mut set_pf_msg = vec![0u8; 20];
    set_pf_msg[0] = 0; // message type: SetPixelFormat
    set_pf_msg[4] = 32; // bits-per-pixel
    set_pf_msg[5] = 24; // depth
    set_pf_msg[6] = 0;  // big-endian-flag (0 = LE)
    set_pf_msg[7] = 1;  // true-color-flag (1)
    set_pf_msg[8..10].copy_from_slice(&255u16.to_be_bytes());
    set_pf_msg[10..12].copy_from_slice(&255u16.to_be_bytes());
    set_pf_msg[12..14].copy_from_slice(&255u16.to_be_bytes());
    set_pf_msg[14] = 0;  // red-shift
    set_pf_msg[15] = 8;  // green-shift
    set_pf_msg[16] = 16; // blue-shift

    if let Err(e) = stream.write_all(&set_pf_msg).await {
        let err = format!("Error sending SetPixelFormat: {}", e);
        log_vnc_err(&err);
        return Err(err);
    }

    // 6. SetEncodings: Raw (0), CopyRect (1), DesktopSize (-223 / 0xFFFFFF21)
    let encodings: [i32; 3] = [0, 1, -223];
    let mut enc_msg = vec![0u8; 4 + encodings.len() * 4];
    enc_msg[0] = 2;
    enc_msg[1] = 0;
    enc_msg[2..4].copy_from_slice(&(encodings.len() as u16).to_be_bytes());
    for (i, &enc) in encodings.iter().enumerate() {
        enc_msg[4 + i * 4..8 + i * 4].copy_from_slice(&enc.to_be_bytes());
    }

    if let Err(e) = stream.write_all(&enc_msg).await {
        let err = format!("Error sending SetEncodings: {}", e);
        log_vnc_err(&err);
        return Err(err);
    }

    // 7. Initial FramebufferUpdateRequest (incremental = 0)
    send_fb_update_req(&mut stream, 0, 0, 0, width, height).await?;

    // 8. Event Loop with periodic refresh fallback (every 100ms)
    let mut interval = tokio::time::interval(std::time::Duration::from_millis(100));
    let mut raw_buffer: Vec<u8> = Vec::with_capacity(1280 * 720 * 4);

    loop {
        tokio::select! {
            _ = interval.tick() => {
                let (w, h) = framebuffer.resolution();
                if w > 0 && h > 0 {
                    let _ = send_fb_update_req(&mut stream, 1, 0, 0, w as u16, h as u16).await;
                }
            }
            event = rx.recv() => {
                match event {
                    Some(VncInputEvent::PointerEvent { x, y, button_mask }) => {
                        let mut msg = [0u8; 6];
                        msg[0] = 5;
                        msg[1] = button_mask;
                        msg[2..4].copy_from_slice(&x.to_be_bytes());
                        msg[4..6].copy_from_slice(&y.to_be_bytes());
                        if let Err(e) = stream.write_all(&msg).await {
                            let err = format!("Error sending PointerEvent: {}", e);
                            log_vnc_err(&err);
                            return Err(err);
                        }
                    }
                    Some(VncInputEvent::KeyEvent { keysym, down }) => {
                        let mut msg = [0u8; 8];
                        msg[0] = 4;
                        msg[1] = if down { 1 } else { 0 };
                        msg[4..8].copy_from_slice(&keysym.to_be_bytes());
                        if let Err(e) = stream.write_all(&msg).await {
                            let err = format!("Error sending KeyEvent: {}", e);
                            log_vnc_err(&err);
                            return Err(err);
                        }
                    }
                    Some(VncInputEvent::Disconnect) | None => {
                        log_vnc("VNC client loop received disconnect event");
                        break;
                    }
                }
            }
            msg_type = stream.read_u8() => {
                let msg_type = match msg_type {
                    Ok(t) => t,
                    Err(e) => {
                        let err = format!("RFB connection read error: {}", e);
                        log_vnc_err(&err);
                        return Err(err);
                    }
                };
                match msg_type {
                    0 => { // FramebufferUpdate
                        let _pad = stream.read_u8().await.map_err(|e| {
                            let err = format!("Error reading FBUpdate pad: {}", e);
                            log_vnc_err(&err);
                            err
                        })?;
                        let num_rects = stream.read_u16().await.map_err(|e| {
                            let err = format!("Error reading num_rects: {}", e);
                            log_vnc_err(&err);
                            err
                        })?;

                        let mut new_resolution = None;

                        for _ in 0..num_rects {
                            let rx = stream.read_u16().await.map_err(|e| e.to_string())? as u32;
                            let ry = stream.read_u16().await.map_err(|e| e.to_string())? as u32;
                            let rw = stream.read_u16().await.map_err(|e| e.to_string())? as u32;
                            let rh = stream.read_u16().await.map_err(|e| e.to_string())? as u32;
                            let enc = stream.read_i32().await.map_err(|e| e.to_string())?;

                            match enc {
                                0 => { // RawImage
                                    let pixel_bytes = (rw as usize) * (rh as usize) * 4;
                                    if raw_buffer.len() < pixel_bytes {
                                        raw_buffer.resize(pixel_bytes, 0);
                                    }
                                    let tile_slice = &mut raw_buffer[..pixel_bytes];
                                    stream.read_exact(tile_slice).await.map_err(|e| e.to_string())?;

                                    for i in (3..pixel_bytes).step_by(4) {
                                        tile_slice[i] = 255;
                                    }

                                    framebuffer.update_rect(rx, ry, rw, rh, tile_slice);
                                }
                                1 => { // CopyRect
                                    let src_x = stream.read_u16().await.map_err(|e| e.to_string())? as u32;
                                    let src_y = stream.read_u16().await.map_err(|e| e.to_string())? as u32;
                                    framebuffer.copy_rect(src_x, src_y, rx, ry, rw, rh);
                                }
                                -223 | 0x574D5669 => { // DesktopSize pseudo-encoding (SetResolution)
                                    new_resolution = Some((rw, rh));
                                }
                                _ => {
                                    let pixel_bytes = (rw as usize) * (rh as usize) * 4;
                                    let chunk_size = pixel_bytes.min(65536);
                                    if raw_buffer.len() < chunk_size {
                                        raw_buffer.resize(chunk_size, 0);
                                    }
                                    let mut remaining = pixel_bytes;
                                    while remaining > 0 {
                                        let chunk = remaining.min(chunk_size);
                                        stream.read_exact(&mut raw_buffer[..chunk]).await.map_err(|e| e.to_string())?;
                                        remaining -= chunk;
                                    }
                                    framebuffer.set_dirty();
                                }
                            }
                        }

                        if let Some((w, h)) = new_resolution {
                            framebuffer.resize(w, h);
                            framebuffer.set_dirty();
                            log_vnc(&format!("DesktopSize (SetResolution) updated to {}x{}", w, h));
                            // Langsung mengirim FramebufferUpdateRequest(incremental = false) untuk ukuran layar baru
                            if let Err(e) = send_fb_update_req(&mut stream, 0, 0, 0, w as u16, h as u16).await {
                                log_vnc_err(&e);
                                return Err(e);
                            }
                        } else {
                            let (w, h) = framebuffer.resolution();
                            // Segera kirim FramebufferUpdateRequest(incremental = true) berikutnya (Commit / Refresh)
                            if let Err(e) = send_fb_update_req(&mut stream, 1, 0, 0, w as u16, h as u16).await {
                                log_vnc_err(&e);
                                return Err(e);
                            }
                        }
                    }
                    2 => { // Bell
                    }
                    3 => { // ServerCutText
                        let _pad = stream.read_u8().await.ok();
                        let _pad2 = stream.read_u16().await.ok();
                        let len = stream.read_u32().await.unwrap_or(0) as usize;
                        let mut text_buf = vec![0u8; len];
                        stream.read_exact(&mut text_buf).await.ok();
                    }
                    other => {
                        log_vnc(&format!("Ignored server message type: {}", other));
                    }
                }
            }
        }
    }

    log_vnc("VNC loop terminated");
    Ok(())
}

async fn send_fb_update_req(
    stream: &mut TcpStream,
    incremental: u8,
    x: u16,
    y: u16,
    width: u16,
    height: u16,
) -> Result<(), String> {
    let mut msg = [0u8; 10];
    msg[0] = 3;
    msg[1] = incremental;
    msg[2..4].copy_from_slice(&x.to_be_bytes());
    msg[4..6].copy_from_slice(&y.to_be_bytes());
    msg[6..8].copy_from_slice(&width.to_be_bytes());
    msg[8..10].copy_from_slice(&height.to_be_bytes());
    stream
        .write_all(&msg)
        .await
        .map_err(|e| {
            let err = format!("Error sending FramebufferUpdateRequest: {}", e);
            log_vnc_err(&err);
            err
        })
}

fn reverse_bits(b: u8) -> u8 {
    let mut b = b;
    b = (b & 0xF0) >> 4 | (b & 0x0F) << 4;
    b = (b & 0xCC) >> 2 | (b & 0x33) << 2;
    b = (b & 0xAA) >> 1 | (b & 0x55) << 1;
    b
}

fn encrypt_vnc_auth(password: &str, challenge: &[u8; 16]) -> [u8; 16] {
    let mut key = [0u8; 8];
    let pw_bytes = password.as_bytes();
    for i in 0..8 {
        if i < pw_bytes.len() {
            key[i] = reverse_bits(pw_bytes[i]);
        } else {
            key[i] = 0;
        }
    }

    let mut response = [0u8; 16];
    let b1 = des_encrypt_block(&key, &challenge[0..8]);
    let b2 = des_encrypt_block(&key, &challenge[8..16]);
    response[0..8].copy_from_slice(&b1);
    response[8..16].copy_from_slice(&b2);
    response
}

fn des_encrypt_block(key: &[u8; 8], block: &[u8]) -> [u8; 8] {
    if block.len() < 8 {
        return [0u8; 8];
    }
    let key_u64 = u64::from_be_bytes(*key);
    let block_u64 = match block[0..8].try_into() {
        Ok(b) => u64::from_be_bytes(b),
        Err(_) => 0,
    };

    let ip_block = permute64(block_u64, &IP);
    let mut left = (ip_block >> 32) as u32;
    let mut right = ip_block as u32;

    let subkeys = generate_des_subkeys(key_u64);

    for i in 0..16 {
        let prev_left = left;
        left = right;
        right = prev_left ^ des_f(right, subkeys[i]);
    }

    let pre_fp = ((right as u64) << 32) | (left as u64);
    let fp_block = permute64(pre_fp, &FP);
    fp_block.to_be_bytes()
}

fn des_f(right: u32, subkey: u64) -> u32 {
    let expanded = permute32_to_64(right, &E_TABLE) ^ subkey;
    let mut s_out = 0u32;
    for i in 0..8 {
        let chunk = ((expanded >> (42 - i * 6)) & 0x3F) as usize;
        let row = ((chunk & 0x20) >> 4) | (chunk & 0x01);
        let col = (chunk >> 1) & 0x0F;
        let val = S_BOXES[i][row * 16 + col];
        s_out = (s_out << 4) | (val as u32);
    }
    permute32(s_out, &P_TABLE)
}

fn generate_des_subkeys(key: u64) -> [u64; 16] {
    let pc1_key = permute64_to_56(key, &PC1);
    let mut c = ((pc1_key >> 28) & 0x0FFFFFFF) as u32;
    let mut d = (pc1_key & 0x0FFFFFFF) as u32;

    let shifts = [1, 1, 2, 2, 2, 2, 2, 2, 1, 2, 2, 2, 2, 2, 2, 1];
    let mut subkeys = [0u64; 16];

    for i in 0..16 {
        c = ((c << shifts[i]) | (c >> (28 - shifts[i]))) & 0x0FFFFFFF;
        d = ((d << shifts[i]) | (d >> (28 - shifts[i]))) & 0x0FFFFFFF;
        let cd = ((c as u64) << 28) | (d as u64);
        subkeys[i] = permute56_to_48(cd, &PC2);
    }
    subkeys
}

fn permute64(val: u64, table: &[u8; 64]) -> u64 {
    let mut res = 0u64;
    for (i, &bit) in table.iter().enumerate() {
        if (val & (1u64 << (64 - bit))) != 0 {
            res |= 1u64 << (63 - i);
        }
    }
    res
}

fn permute32_to_64(val: u32, table: &[u8; 48]) -> u64 {
    let mut res = 0u64;
    for (i, &bit) in table.iter().enumerate() {
        if (val & (1u32 << (32 - bit))) != 0 {
            res |= 1u64 << (47 - i);
        }
    }
    res
}

fn permute32(val: u32, table: &[u8; 32]) -> u32 {
    let mut res = 0u32;
    for (i, &bit) in table.iter().enumerate() {
        if (val & (1u32 << (32 - bit))) != 0 {
            res |= 1u32 << (31 - i);
        }
    }
    res
}

fn permute64_to_56(val: u64, table: &[u8; 56]) -> u64 {
    let mut res = 0u64;
    for (i, &bit) in table.iter().enumerate() {
        if (val & (1u64 << (64 - bit))) != 0 {
            res |= 1u64 << (55 - i);
        }
    }
    res
}

fn permute56_to_48(val: u64, table: &[u8; 48]) -> u64 {
    let mut res = 0u64;
    for (i, &bit) in table.iter().enumerate() {
        if (val & (1u64 << (56 - bit))) != 0 {
            res |= 1u64 << (47 - i);
        }
    }
    res
}

static IP: [u8; 64] = [
    58, 50, 42, 34, 26, 18, 10, 2, 60, 52, 44, 36, 28, 20, 12, 4,
    62, 54, 46, 38, 30, 22, 14, 6, 64, 56, 48, 40, 32, 24, 16, 8,
    57, 49, 41, 33, 25, 17, 9, 1, 59, 51, 43, 35, 27, 19, 11, 3,
    61, 53, 45, 37, 29, 21, 13, 5, 63, 55, 47, 39, 31, 23, 15, 7,
];

static FP: [u8; 64] = [
    40, 8, 48, 16, 56, 24, 64, 32, 39, 7, 47, 15, 55, 23, 63, 31,
    38, 6, 46, 14, 54, 22, 62, 30, 37, 5, 45, 13, 53, 21, 61, 29,
    36, 4, 44, 12, 52, 20, 60, 28, 35, 3, 43, 11, 51, 19, 59, 27,
    34, 2, 42, 10, 50, 18, 58, 26, 33, 1, 41, 9, 49, 17, 57, 25,
];

static E_TABLE: [u8; 48] = [
    32, 1, 2, 3, 4, 5, 4, 5, 6, 7, 8, 9,
    8, 9, 10, 11, 12, 13, 12, 13, 14, 15, 16, 17,
    16, 17, 18, 19, 20, 21, 20, 21, 22, 23, 24, 25,
    24, 25, 26, 27, 28, 29, 28, 29, 30, 31, 32, 1,
];

static P_TABLE: [u8; 32] = [
    16, 7, 20, 21, 29, 12, 28, 17, 1, 15, 23, 26, 5, 18, 31, 10,
    2, 8, 24, 14, 32, 27, 3, 9, 19, 13, 30, 6, 22, 11, 4, 25,
];

static PC1: [u8; 56] = [
    57, 49, 41, 33, 25, 17, 9, 1, 49, 41, 33, 25, 17, 9,
    1, 58, 50, 42, 34, 26, 18, 10, 2, 59, 51, 43, 35, 27,
    63, 55, 47, 39, 31, 23, 15, 7, 62, 54, 46, 38, 30, 22,
    14, 6, 61, 53, 45, 37, 29, 21, 13, 5, 28, 20, 12, 4,
];

static PC2: [u8; 48] = [
    14, 17, 11, 24, 1, 5, 3, 28, 15, 6, 21, 10,
    23, 19, 12, 4, 26, 8, 16, 7, 27, 20, 13, 2,
    41, 52, 31, 37, 47, 55, 30, 40, 51, 45, 33, 48,
    44, 49, 39, 56, 34, 53, 46, 42, 50, 36, 29, 32,
];

static S_BOXES: [[u8; 64]; 8] = [
    [
        14, 4, 13, 1, 2, 15, 11, 8, 3, 10, 6, 12, 5, 9, 0, 7,
        0, 15, 7, 4, 14, 2, 13, 1, 10, 6, 12, 11, 9, 5, 3, 8,
        4, 1, 14, 8, 13, 6, 2, 11, 15, 12, 9, 7, 3, 10, 5, 0,
        15, 12, 8, 2, 4, 9, 1, 7, 5, 11, 3, 14, 10, 0, 6, 13,
    ],
    [
        15, 1, 8, 14, 6, 11, 3, 4, 9, 7, 2, 13, 12, 0, 5, 10,
        3, 13, 4, 7, 15, 2, 8, 14, 12, 0, 1, 10, 6, 9, 11, 5,
        0, 14, 7, 11, 10, 4, 13, 1, 5, 8, 12, 6, 9, 3, 2, 15,
        13, 8, 10, 1, 3, 15, 4, 2, 11, 6, 7, 12, 0, 5, 14, 9,
    ],
    [
        10, 0, 9, 14, 6, 3, 15, 5, 1, 13, 12, 7, 11, 4, 2, 8,
        13, 7, 0, 9, 3, 4, 6, 10, 2, 8, 5, 14, 12, 11, 15, 1,
        13, 6, 4, 9, 8, 15, 3, 0, 11, 1, 2, 12, 5, 10, 14, 7,
        1, 10, 13, 0, 6, 9, 8, 7, 4, 15, 14, 3, 11, 5, 2, 12,
    ],
    [
        7, 13, 14, 3, 0, 6, 9, 10, 1, 2, 8, 5, 11, 12, 4, 15,
        13, 8, 11, 5, 6, 15, 0, 3, 4, 7, 2, 12, 1, 10, 14, 9,
        10, 6, 9, 0, 12, 11, 7, 13, 15, 1, 3, 14, 5, 2, 8, 4,
        3, 15, 0, 6, 10, 1, 13, 8, 9, 4, 5, 11, 12, 7, 2, 14,
    ],
    [
        2, 12, 4, 1, 7, 10, 11, 6, 8, 5, 3, 15, 13, 0, 14, 9,
        14, 11, 2, 12, 4, 7, 13, 1, 5, 0, 15, 10, 3, 9, 8, 6,
        4, 2, 1, 11, 10, 13, 7, 8, 15, 9, 12, 5, 6, 3, 0, 14,
        11, 8, 12, 7, 1, 14, 2, 13, 6, 15, 0, 9, 10, 4, 5, 3,
    ],
    [
        12, 1, 10, 15, 9, 2, 6, 8, 0, 13, 3, 4, 14, 7, 5, 11,
        10, 15, 4, 2, 7, 12, 9, 5, 6, 1, 13, 14, 0, 11, 3, 8,
        9, 14, 15, 5, 2, 8, 12, 3, 7, 0, 4, 10, 1, 13, 11, 6,
        4, 3, 2, 12, 9, 5, 15, 10, 11, 14, 1, 7, 6, 0, 8, 13,
    ],
    [
        4, 11, 2, 14, 15, 0, 8, 13, 3, 12, 9, 7, 5, 10, 6, 1,
        13, 0, 11, 7, 4, 9, 1, 10, 14, 3, 5, 12, 2, 15, 8, 6,
        1, 4, 11, 13, 12, 3, 7, 14, 10, 15, 6, 8, 0, 5, 9, 2,
        6, 11, 13, 8, 1, 4, 10, 7, 9, 5, 0, 15, 14, 2, 3, 12,
    ],
    [
        13, 2, 8, 4, 6, 15, 11, 1, 10, 9, 3, 14, 5, 0, 12, 7,
        1, 15, 13, 8, 10, 3, 7, 4, 12, 5, 6, 11, 0, 14, 9, 2,
        7, 11, 4, 1, 9, 12, 14, 2, 0, 6, 10, 13, 15, 3, 5, 8,
        2, 1, 14, 7, 4, 10, 8, 13, 15, 12, 9, 0, 3, 5, 6, 11,
    ],
];
