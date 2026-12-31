use crate::rootfs::proot::ProotLaunchConfig;
use crate::sys::pty::{allocate_pty, resize_pty};
use crate::terminal::{AnsiHandler, TerminalGrid};
use libc::{dup2, ioctl, setsid, SIGKILL, SIGTERM, TIOCSCTTY};
use nix::sys::wait::{waitpid, WaitStatus};
use nix::unistd::Pid;
use std::collections::HashMap;
use std::ffi::CString;
use std::fs::File;
use std::io::{Read, Write};
use std::os::unix::io::{FromRawFd, RawFd};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::thread;

pub struct TerminalSession {
    pub session_id: String,
    pub pid: i32,
    pub master_fd: RawFd,
    pub is_running: Arc<AtomicBool>,
    pub grid: Arc<Mutex<TerminalGrid>>,
}

static SESSIONS: OnceLock<Mutex<HashMap<String, Arc<TerminalSession>>>> = OnceLock::new();

fn get_sessions() -> &'static Mutex<HashMap<String, Arc<TerminalSession>>> {
    SESSIONS.get_or_init(|| Mutex::new(HashMap::new()))
}

/// Spawns a new PRoot session using ProotLaunchConfig.
pub fn start_proot_session<F>(
    session_id: String,
    proot_config: ProotLaunchConfig,
    cols: u16,
    rows: u16,
    on_viewport: F,
    on_closed: impl Fn(String, i32) + Send + Sync + 'static + Clone,
) -> Result<i32, String>
where
    F: Fn(String, String) + Send + Sync + 'static + Clone,
{
    let launch_res = proot_config.build_launch();
    let executable = launch_res
        .command
        .first()
        .cloned()
        .unwrap_or_else(|| "libproot.so".to_string());

    let mut env_map = HashMap::new();
    for env_str in launch_res.environment {
        if let Some((k, v)) = env_str.split_once('=') {
            env_map.insert(k.to_string(), v.to_string());
        }
    }

    let working_dir = proot_config.rootfs_dir.clone();

    start_session(
        session_id,
        executable,
        launch_res.command,
        env_map,
        working_dir,
        cols,
        rows,
        on_viewport,
        on_closed,
    )
}

/// Spawns a new PRoot / shell session attached to a PTY.
pub fn start_session<F>(
    session_id: String,
    executable: String,
    argv: Vec<String>,
    envp: HashMap<String, String>,
    working_dir: String,
    cols: u16,
    rows: u16,
    on_viewport: F,
    on_closed: impl Fn(String, i32) + Send + Sync + 'static + Clone,
) -> Result<i32, String>
where
    F: Fn(String, String) + Send + Sync + 'static + Clone,
{
    let pty = allocate_pty(cols, rows)?;
    let master_fd = pty.master_fd;
    let slave_fd = pty.slave_fd;

    let c_exec = CString::new(executable.clone()).map_err(|e| e.to_string())?;
    let c_args: Vec<CString> = argv
        .iter()
        .map(|s| CString::new(s.as_str()).unwrap_or_default())
        .collect();
    let c_env: Vec<CString> = envp
        .iter()
        .map(|(k, v)| CString::new(format!("{k}={v}")).unwrap_or_default())
        .collect();
    let c_dir = CString::new(working_dir.clone()).map_err(|e| e.to_string())?;

    unsafe {
        let pid = libc::fork();
        if pid < 0 {
            let err = std::io::Error::last_os_error();
            let msg = format!("fork failed: {err}");
            libc::close(master_fd);
            libc::close(slave_fd);
            crate::ffi::dispatch_diagnostic_log("ERROR", "Session", &msg);
            return Err(msg);
        }

        if pid == 0 {
            // Child process setup
            close_all_unneeded_fds(slave_fd);
            setsid();
            ioctl(slave_fd, TIOCSCTTY, 0);

            dup2(slave_fd, 0);
            dup2(slave_fd, 1);
            dup2(slave_fd, 2);

            if slave_fd > 2 {
                libc::close(slave_fd);
            }
            if master_fd > 2 {
                libc::close(master_fd);
            }

            let _ = libc::chdir(c_dir.as_ptr());

            let mut arg_ptrs: Vec<*const libc::c_char> = c_args.iter().map(|s| s.as_ptr()).collect();
            arg_ptrs.push(std::ptr::null());

            let mut env_ptrs: Vec<*const libc::c_char> = c_env.iter().map(|s| s.as_ptr()).collect();
            env_ptrs.push(std::ptr::null());

            libc::execve(c_exec.as_ptr(), arg_ptrs.as_ptr(), env_ptrs.as_ptr());

            // If execve fails, exit immediately
            libc::_exit(127);
        }

        // Parent process
        libc::close(slave_fd);
        crate::ffi::dispatch_diagnostic_log("INFO", "Session", &format!("Session {} started (pid {}, exec: {})", session_id, pid, executable));

        let is_running = Arc::new(AtomicBool::new(true));
        let grid = Arc::new(Mutex::new(TerminalGrid::new(cols as usize, rows as usize)));

        let session = Arc::new(TerminalSession {
            session_id: session_id.clone(),
            pid,
            master_fd,
            is_running: is_running.clone(),
            grid: grid.clone(),
        });

        {
            let mut map = get_sessions().lock().unwrap();
            map.insert(session_id.clone(), session);
        }

        // Start non-blocking PTY reader loop with 60FPS throttling and timeout flush
        let s_id_read = session_id.clone();
        let is_running_read = is_running.clone();
        let grid_read = grid.clone();
        let on_viewport_cb = on_viewport.clone();
        thread::spawn(move || {
            use std::time::{Duration, Instant};
            use nix::poll::{poll, PollFd, PollFlags};

            let mut file = unsafe { File::from_raw_fd(master_fd) };
            let mut buffer = [0u8; 8192];
            let mut vte_parser = vte::Parser::new();
            let mut last_emit = Instant::now();
            let min_emit_interval = Duration::from_millis(16);
            let mut has_dirty = false;

            while is_running_read.load(Ordering::Relaxed) {
                let mut fds = [PollFd::new(&file, PollFlags::POLLIN)];
                let poll_res = poll(&mut fds, 16);

                match poll_res {
                    Ok(n) if n > 0 => {
                        let revents = fds[0].revents().unwrap_or(PollFlags::empty());
                        if revents.contains(PollFlags::POLLIN) {
                            match file.read(&mut buffer) {
                                Ok(bytes_read) if bytes_read > 0 => {
                                    let mut g = grid_read.lock().unwrap();
                                    let mut ansi_handler = AnsiHandler::new(&mut g);
                                    for byte in &buffer[..bytes_read] {
                                        vte_parser.advance(&mut ansi_handler, *byte);
                                    }
                                    drop(g);
                                    has_dirty = true;

                                    if last_emit.elapsed() >= min_emit_interval {
                                        let g = grid_read.lock().unwrap();
                                        let snapshot = g.export_viewport_snapshot();
                                        drop(g);
                                        if let Ok(json) = serde_json::to_string(&snapshot) {
                                            on_viewport_cb(s_id_read.clone(), json);
                                        }
                                        last_emit = Instant::now();
                                        has_dirty = false;
                                    }
                                }
                                _ => break,
                            }
                        } else if revents.intersects(PollFlags::POLLHUP | PollFlags::POLLERR) {
                            break;
                        }
                    }
                    Ok(_) => {
                        if has_dirty && last_emit.elapsed() >= min_emit_interval {
                            let g = grid_read.lock().unwrap();
                            let snapshot = g.export_viewport_snapshot();
                            drop(g);
                            if let Ok(json) = serde_json::to_string(&snapshot) {
                                on_viewport_cb(s_id_read.clone(), json);
                            }
                            last_emit = Instant::now();
                            has_dirty = false;
                        }
                    }
                    Err(nix::errno::Errno::EINTR) => continue,
                    Err(_) => break,
                }
            }

            if has_dirty {
                let g = grid_read.lock().unwrap();
                let snapshot = g.export_viewport_snapshot();
                drop(g);
                if let Ok(json) = serde_json::to_string(&snapshot) {
                    on_viewport_cb(s_id_read.clone(), json);
                }
            }

            std::mem::forget(file);
        });

        // Start background child process waiter
        let s_id_wait = session_id.clone();
        let is_running_wait = is_running.clone();
        let on_closed_cb = on_closed.clone();
        thread::spawn(move || {
            let child_pid = Pid::from_raw(pid);
            let mut exit_code = 0;

            loop {
                match waitpid(child_pid, None) {
                    Ok(WaitStatus::Exited(_, code)) => {
                        exit_code = code;
                        break;
                    }
                    Ok(WaitStatus::Signaled(_, sig, _)) => {
                        exit_code = 128 + sig as i32;
                        break;
                    }
                    Err(nix::errno::Errno::EINTR) => continue,
                    _ => break,
                }
            }

            let log_msg = if exit_code == 0 {
                format!("Session {} exited normally (code 0)", s_id_wait)
            } else if exit_code == 137 || exit_code == 128 + 9 {
                format!("Session {} terminated (signal 9 - Phantom Process Killer?)", s_id_wait)
            } else {
                format!("Session {} terminated with exit code {}", s_id_wait, exit_code)
            };
            let level = if exit_code == 0 { "INFO" } else { "ERROR" };
            crate::ffi::dispatch_diagnostic_log(level, "Session", &log_msg);

            is_running_wait.store(false, Ordering::SeqCst);
            remove_session(&s_id_wait);
            on_closed_cb(s_id_wait, exit_code);
        });

        Ok(pid)
    }
}

/// Write bytes to the master FD of a session.
pub fn write_input(session_id: &str, data: &[u8]) -> Result<(), String> {
    let session = get_session(session_id).ok_or("Session not found")?;
    if !session.is_running.load(Ordering::Relaxed) {
        return Err("Session stopped".to_string());
    }

    let mut file = unsafe { File::from_raw_fd(session.master_fd) };
    let res = file.write_all(data).map_err(|e| e.to_string());
    std::mem::forget(file);
    res
}

/// Resize terminal dimensions for a session.
pub fn resize_session(session_id: &str, cols: u16, rows: u16, xpixel: u16, ypixel: u16) -> Result<(), String> {
    let session = get_session(session_id).ok_or("Session not found")?;
    resize_pty(session.master_fd, cols, rows, xpixel, ypixel)?;
    {
        let mut g = session.grid.lock().unwrap();
        g.resize(cols as usize, rows as usize);
    }
    Ok(())
}

/// Closes session, kills process (SIGTERM -> SIGKILL) and cleans up orphan process.
pub fn close_session(session_id: &str) -> Result<(), String> {
    let session = remove_session(session_id).ok_or("Session not found")?;
    session.is_running.store(false, Ordering::SeqCst);

    unsafe {
        if session.pid > 0 {
            libc::kill(session.pid, SIGTERM);
            thread::sleep(std::time::Duration::from_millis(50));

            // Check if still running, if so SIGKILL
            if waitpid(Pid::from_raw(session.pid), Some(nix::sys::wait::WaitPidFlag::WNOHANG)).is_ok() {
                libc::kill(session.pid, SIGKILL);
                let _ = waitpid(Pid::from_raw(session.pid), None);
            }
        }
        if session.master_fd >= 0 {
            libc::close(session.master_fd);
        }
    }

    Ok(())
}

fn get_session(session_id: &str) -> Option<Arc<TerminalSession>> {
    let map = get_sessions().lock().unwrap();
    map.get(session_id).cloned()
}

fn remove_session(session_id: &str) -> Option<Arc<TerminalSession>> {
    let mut map = get_sessions().lock().unwrap();
    map.remove(session_id)
}

unsafe fn close_all_unneeded_fds(keep_fd: RawFd) {
    if let Ok(entries) = std::fs::read_dir("/proc/self/fd") {
        for entry in entries.flatten() {
            if let Ok(name) = entry.file_name().into_string() {
                if let Ok(fd) = name.parse::<RawFd>() {
                    if fd >= 3 && fd != keep_fd {
                        libc::close(fd);
                    }
                }
            }
        }
    } else {
        let max_fd = libc::sysconf(libc::_SC_OPEN_MAX).clamp(3, 1024) as RawFd;
        for fd in 3..max_fd {
            if fd != keep_fd {
                libc::close(fd);
            }
        }
    }
}
