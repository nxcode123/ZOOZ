use crate::error::{Result, ZoozError};
use std::path::{Path, PathBuf};

#[derive(Debug, Clone)]
pub struct ProotConfig {
    pub rootfs_dir: PathBuf,
    pub bind_mounts: Vec<(String, String)>,
    pub link2symlink: bool,
    pub sysvipc: bool,
    pub kill_on_exit: bool,
}

impl ProotConfig {
    pub fn new<P: AsRef<Path>>(rootfs_dir: P) -> Self {
        let root = rootfs_dir.as_ref().to_path_buf();
        Self {
            rootfs_dir: root,
            bind_mounts: vec![
                ("/proc".to_string(), "/proc".to_string()),
                ("/sys".to_string(), "/sys".to_string()),
                ("/dev".to_string(), "/dev".to_string()),
                ("/dev/pts".to_string(), "/dev/pts".to_string()),
                ("/sdcard".to_string(), "/sdcard".to_string()),
            ],
            link2symlink: true,
            sysvipc: true,
            kill_on_exit: true,
        }
    }

    pub fn add_bind<S: Into<String>>(&mut self, src: S, target: S) -> &mut Self {
        self.bind_mounts.push((src.into(), target.into()));
        self
    }

    /// Build command line arguments for launching PRoot binary
    pub fn build_proot_args(&self, shell_cmd: &str) -> Vec<String> {
        let mut args = Vec::new();

        args.push("-r".to_string());
        args.push(self.rootfs_dir.to_string_lossy().to_string());

        args.push("-0".to_string()); // root user emulation

        if self.link2symlink {
            args.push("--link2symlink".to_string());
        }

        if self.sysvipc {
            args.push("--sysvipc".to_string());
        }

        if self.kill_on_exit {
            args.push("--kill-on-exit".to_string());
        }

        for (src, target) in &self.bind_mounts {
            if Path::new(src).exists() {
                args.push("-b".to_string());
                args.push(format!("{src}:{target}"));
            }
        }

        args.push("-w".to_string());
        args.push("/root".to_string());

        args.push(shell_cmd.to_string());
        args.push("-l".to_string());

        args
    }
}

pub fn configure_proot<P: AsRef<Path>>(rootfs_dir: P) -> Result<ProotConfig> {
    let root = rootfs_dir.as_ref();
    if !root.exists() {
        return Err(ZoozError::Proot(format!(
            "Rootfs directory does not exist: {:?}",
            root
        )));
    }
    Ok(ProotConfig::new(root))
}
