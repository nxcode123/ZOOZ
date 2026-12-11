use libc::{c_ushort, ioctl, winsize, TIOCSWINSZ};
use nix::pty::{openpty, Winsize};
use std::os::unix::io::RawFd;

pub struct PtyPair {
    pub master_fd: RawFd,
    pub slave_fd: RawFd,
}

/// Allocate a new PTY master/slave pair with given initial dimensions (cols x rows).
pub fn allocate_pty(cols: u16, rows: u16) -> Result<PtyPair, String> {
    let ws = Winsize {
        ws_row: rows as c_ushort,
        ws_col: cols as c_ushort,
        ws_xpixel: 0,
        ws_ypixel: 0,
    };

    match openpty(None, Some(&ws)) {
        Ok(res) => {
            use std::os::unix::io::IntoRawFd;
            Ok(PtyPair {
                master_fd: res.master.into_raw_fd(),
                slave_fd: res.slave.into_raw_fd(),
            })
        }
        Err(e) => {
            let msg = format!("Failed to allocate PTY: {e}");
            crate::jni_bridge::dispatch_diagnostic_log("ERROR", "PTY", &msg);
            Err(msg)
        }
    }
}

/// Update terminal size via TIOCSWINSZ ioctl on master_fd.
/// Sends SIGWINCH signal automatically to child processes.
pub fn resize_pty(master_fd: RawFd, cols: u16, rows: u16, xpixel: u16, ypixel: u16) -> Result<(), String> {
    if master_fd < 0 {
        return Err("Invalid master FD".to_string());
    }

    let ws = winsize {
        ws_row: rows as c_ushort,
        ws_col: cols as c_ushort,
        ws_xpixel: xpixel as c_ushort,
        ws_ypixel: ypixel as c_ushort,
    };

    unsafe {
        let res = ioctl(master_fd, TIOCSWINSZ, &ws);
        if res < 0 {
            let err = std::io::Error::last_os_error();
            let msg = format!("TIOCSWINSZ ioctl failed: {err}");
            crate::jni_bridge::dispatch_diagnostic_log("WARN", "PTY", &msg);
            return Err(msg);
        }
    }

    Ok(())
}
