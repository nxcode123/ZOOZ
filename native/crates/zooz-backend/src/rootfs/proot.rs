use crate::error::{Result, ZoozError};
use serde::{Deserialize, Serialize};
use std::path::{Path, PathBuf};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProotLaunchConfig {
    #[serde(default)]
    pub proot_binary: String,
    #[serde(default)]
    pub rootfs_dir: String,
    #[serde(default)]
    pub working_directory: String,
    #[serde(default)]
    pub effective_user: String,
    #[serde(default)]
    pub effective_home_dir: String,
    #[serde(default)]
    pub shell_path: String,
    #[serde(default = "default_true")]
    pub link2symlink: bool,
    #[serde(default = "default_true")]
    pub kill_on_exit: bool,
    #[serde(default = "default_kernel_release")]
    pub kernel_release: String,
    #[serde(default = "default_true")]
    pub mount_proc_sys_dev: bool,
    #[serde(default = "default_true")]
    pub mount_sdcard: bool,
    #[serde(default)]
    pub shm_dir: String,
    #[serde(default)]
    pub shared_storage_dir: Option<String>,
    #[serde(default)]
    pub tmp_dir: String,
    #[serde(default)]
    pub native_libs_dir: String,
    #[serde(default)]
    pub busybox_binary: Option<String>,
    #[serde(default)]
    pub loader_binary: Option<String>,
    #[serde(default)]
    pub hostname: String,
    #[serde(default)]
    pub dns_server: String,
    #[serde(default)]
    pub custom_command: Option<String>,
    #[serde(default)]
    pub extra_binds: Vec<(String, String)>,
    #[serde(default)]
    pub extra_env: Vec<(String, String)>,
}

fn default_true() -> bool {
    true
}

fn default_kernel_release() -> String {
    "5.15.0-zooz".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProotLaunchResult {
    pub command: Vec<String>,
    pub environment: Vec<String>,
}

impl ProotLaunchConfig {
    pub fn build_launch(&self) -> ProotLaunchResult {
        ProotLaunchResult {
            command: self.build_command(),
            environment: self.build_environment(),
        }
    }

    pub fn build_command(&self) -> Vec<String> {
        let mut cmd = Vec::new();

        let proot_bin = if self.proot_binary.is_empty() {
            "libproot.so".to_string()
        } else {
            self.proot_binary.clone()
        };
        cmd.push(proot_bin);

        cmd.push("-r".to_string());
        cmd.push(self.rootfs_dir.clone());

        let effective_user = if self.effective_user.is_empty() {
            "root".to_string()
        } else {
            self.effective_user.clone()
        };

        let effective_home = if self.effective_home_dir.is_empty() {
            if effective_user == "root" {
                "/root".to_string()
            } else {
                format!("/home/{effective_user}")
            }
        } else {
            self.effective_home_dir.clone()
        };

        let work_dir = if (self.working_directory == "/root" || self.working_directory.is_empty())
            && effective_user != "root"
        {
            effective_home.clone()
        } else if self.working_directory.is_empty() {
            "/root".to_string()
        } else {
            self.working_directory.clone()
        };

        cmd.push("-w".to_string());
        cmd.push(work_dir.clone());

        cmd.push("-0".to_string());

        if self.link2symlink {
            cmd.push("--link2symlink".to_string());
        }

        if self.kill_on_exit {
            cmd.push("--kill-on-exit".to_string());
        }

        let kernel_release = if self.kernel_release.is_empty() {
            "5.15.0-zooz".to_string()
        } else {
            self.kernel_release.clone()
        };
        cmd.push("-k".to_string());
        cmd.push(kernel_release);

        let rootfs_path = Path::new(&self.rootfs_dir);

        if self.mount_proc_sys_dev {
            cmd.push("-b".to_string());
            cmd.push("/dev".to_string());

            cmd.push("-b".to_string());
            cmd.push("/proc".to_string());

            cmd.push("-b".to_string());
            cmd.push("/sys".to_string());

            if !self.shm_dir.is_empty() {
                cmd.push("-b".to_string());
                cmd.push(format!("{}:/dev/shm", self.shm_dir));
            }

            let uuid_file = rootfs_path.join("etc/zooz_proc/uuid");
            if uuid_file.exists() {
                cmd.push("-b".to_string());
                cmd.push(format!("{}:/proc/sys/kernel/random/uuid", uuid_file.display()));
            }

            let boot_id_file = rootfs_path.join("etc/zooz_proc/boot_id");
            if boot_id_file.exists() {
                cmd.push("-b".to_string());
                cmd.push(format!("{}:/proc/sys/kernel/random/boot_id", boot_id_file.display()));
            }
        }

        if self.mount_sdcard {
            if let Some(ref shared_dir) = self.shared_storage_dir {
                if !shared_dir.is_empty() && Path::new(shared_dir).exists() {
                    cmd.push("-b".to_string());
                    cmd.push(format!("{shared_dir}:/mnt/sdcard"));
                    cmd.push("-b".to_string());
                    cmd.push(format!("{shared_dir}:/sdcard"));
                }
            }
        }

        let rootfs_tmp_dir = rootfs_path.join("tmp");
        if rootfs_tmp_dir.exists() {
            cmd.push("-b".to_string());
            cmd.push(format!("{}:/tmp", rootfs_tmp_dir.display()));
        }

        for (src, target) in &self.extra_binds {
            if Path::new(src).exists() {
                cmd.push("-b".to_string());
                cmd.push(format!("{src}:{target}"));
            }
        }

        let has_bash = rootfs_path.join("bin/bash").exists() || rootfs_path.join("usr/bin/bash").exists();

        let (shell_path, shell_arg) = if has_bash {
            ("/bin/bash", "--login")
        } else {
            ("/bin/sh", "-l")
        };

        if let Some(ref custom_cmd) = self.custom_command {
            if !custom_cmd.trim().is_empty() {
                cmd.push("/bin/sh".to_string());
                cmd.push("-c".to_string());
                cmd.push(custom_cmd.clone());
                return cmd;
            }
        }

        if effective_user != "root" {
            let user_shell = if self.shell_path.is_empty() {
                if has_bash {
                    "/bin/bash"
                } else {
                    "/bin/sh"
                }
            } else {
                &self.shell_path
            };

            let escape_single = |s: &str| format!("'{}'", s.replace('\'', "'\\''"));
            let inner_shell_cmd = format!(
                "cd {} 2>/dev/null || cd /; exec {} -l",
                escape_single(&work_dir),
                escape_single(user_shell)
            );
            let su_cmd = format!(
                "if command -v su >/dev/null 2>&1; then exec su - {} -c {}; else cd {} 2>/dev/null || cd /; exec {} -l; fi",
                escape_single(&effective_user),
                escape_single(&inner_shell_cmd),
                escape_single(&work_dir),
                escape_single(user_shell)
            );

            cmd.push("/bin/sh".to_string());
            cmd.push("-c".to_string());
            cmd.push(su_cmd);
        } else {
            let resolved_shell_path = if has_bash && rootfs_path.join("bin/bash").exists() {
                "/bin/bash".to_string()
            } else if has_bash && rootfs_path.join("usr/bin/bash").exists() {
                "/usr/bin/bash".to_string()
            } else if rootfs_path.join("bin/sh").exists() {
                "/bin/sh".to_string()
            } else if rootfs_path.join("usr/bin/sh").exists() {
                "/usr/bin/sh".to_string()
            } else if rootfs_path.join("bin/busybox").exists() {
                "/bin/busybox".to_string()
            } else if rootfs_path.join("usr/bin/busybox").exists() {
                "/usr/bin/busybox".to_string()
            } else if let Some(ref host_busybox) = self.busybox_binary {
                if Path::new(host_busybox).exists() {
                    cmd.push("-b".to_string());
                    cmd.push(format!("{host_busybox}:/tmp/busybox_host"));
                    "/tmp/busybox_host".to_string()
                } else {
                    shell_path.to_string()
                }
            } else {
                shell_path.to_string()
            };

            if resolved_shell_path.ends_with("busybox") || resolved_shell_path.ends_with("busybox_host") {
                cmd.push(resolved_shell_path);
                cmd.push("sh".to_string());
            } else {
                cmd.push(resolved_shell_path);
                cmd.push(shell_arg.to_string());
            }
        }

        cmd
    }

    pub fn build_environment(&self) -> Vec<String> {
        let rootfs_path = Path::new(&self.rootfs_dir);
        let has_bash = rootfs_path.join("bin/bash").exists() || rootfs_path.join("usr/bin/bash").exists();
        let env_shell = if has_bash { "/bin/bash" } else { "/bin/sh" };

        let effective_user = if self.effective_user.is_empty() {
            "root".to_string()
        } else {
            self.effective_user.clone()
        };

        let effective_home = if self.effective_home_dir.is_empty() {
            if effective_user == "root" {
                "/root".to_string()
            } else {
                format!("/home/{effective_user}")
            }
        } else {
            self.effective_home_dir.clone()
        };

        let hostname = if self.hostname.is_empty() {
            "zooz".to_string()
        } else {
            self.hostname.clone()
        };

        let mut env = vec![
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/system/bin".to_string(),
            "PYTHONPATH=/etc/zooz_py".to_string(),
            format!("HOME={effective_home}"),
            "TERM=xterm-256color".to_string(),
            format!("SHELL={env_shell}"),
            format!("USER={effective_user}"),
            "LANG=C.UTF-8".to_string(),
            format!("HOSTNAME={hostname}"),
            format!("DNS_SERVER={}", self.dns_server),
            format!("PROOT_TMP_DIR={}", self.tmp_dir),
            format!("LD_LIBRARY_PATH={}", self.native_libs_dir),
            "PULSE_SERVER=127.0.0.1:4714".to_string(),
            "PS1=\\u@\\h:\\w\\$ ".to_string(),
            "ENV=/etc/profile".to_string(),
        ];

        if let Some(ref loader) = self.loader_binary {
            if !loader.is_empty() && Path::new(loader).exists() {
                env.push(format!("PROOT_LOADER={loader}"));
            }
        }

        if self.kill_on_exit {
            env.push("PROOT_NO_SECCOMP=1".to_string());
        }

        for (k, v) in &self.extra_env {
            env.push(format!("{k}={v}"));
        }

        env
    }
}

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

    pub fn build_proot_args(&self, shell_cmd: &str) -> Vec<String> {
        let mut args = Vec::new();

        args.push("-r".to_string());
        args.push(self.rootfs_dir.to_string_lossy().to_string());

        args.push("-0".to_string());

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
