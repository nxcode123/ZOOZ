use crate::error::Result;
use std::fs;
use std::path::Path;

pub fn post_install_configure(rootfs_dir: &Path) -> std::io::Result<()> {
    crate::ffi::dispatch_diagnostic_log("INFO", "Rootfs", "Configuring rootfs (resolv.conf, hosts, apt sandbox, sources.list)...");
    // 1. Pastikan DNS tersedia agar apt/curl langsung terhubung ke internet
    let resolv = rootfs_dir.join("etc/resolv.conf");
    if let Some(parent) = resolv.parent() {
        fs::create_dir_all(parent)?;
    }
    if fs::symlink_metadata(&resolv).is_ok() {
        let _ = fs::remove_file(&resolv);
    }
    fs::write(&resolv, "nameserver 1.1.1.1\nnameserver 8.8.8.8\n")?;

    // 2. Pastikan localhost terdefinisi agar sudo & local server tidak error
    let hosts = rootfs_dir.join("etc/hosts");
    if !hosts.exists() || !fs::read_to_string(&hosts).unwrap_or_default().contains("localhost") {
        fs::write(&hosts, "127.0.0.1 localhost\n::1 localhost\n")?;
    }

    // 3. Nonaktifkan user sandbox _apt di PRoot (sering gagal permission di Android)
    let apt_conf_dir = rootfs_dir.join("etc/apt/apt.conf.d");
    if rootfs_dir.join("etc/apt").exists() {
        fs::create_dir_all(&apt_conf_dir)?;
        fs::write(
            apt_conf_dir.join("99no-sandbox"),
            "APT::Sandbox::User \"root\";\nAcquire::AllowUnauthenticated \"true\";\n",
        )?;
    }

    // 4. Perbaiki repo Ubuntu ARM (arm64 / armhf) -> ports.ubuntu.com + universe
    let os_release = fs::read_to_string(rootfs_dir.join("etc/os-release")).unwrap_or_default();
    let is_ubuntu = os_release.lines().any(|l| l.trim() == "ID=ubuntu");
    let is_arm = cfg!(target_arch = "aarch64") || cfg!(target_arch = "arm");

    if is_ubuntu && is_arm {
        let codename = os_release
            .lines()
            .find_map(|l| {
                l.strip_prefix("VERSION_CODENAME=")
                    .or_else(|| l.strip_prefix("UBUNTU_CODENAME="))
            })
            .map(|s| s.trim().trim_matches('"'))
            .filter(|s| !s.is_empty());

        if let Some(code) = codename {
            let sources_d = rootfs_dir.join("etc/apt/sources.list.d");
            let ubuntu_sources = sources_d.join("ubuntu.sources");
            let sources_list = rootfs_dir.join("etc/apt/sources.list");

            if ubuntu_sources.exists() {
                let content = format!(
                    "Types: deb\n\
                     URIs: http://ports.ubuntu.com/ubuntu-ports\n\
                     Suites: {code} {code}-updates {code}-backports {code}-security\n\
                     Components: main restricted universe multiverse\n\
                     Signed-By: /usr/share/keyrings/ubuntu-archive-keyring.gpg\n"
                );
                fs::write(&ubuntu_sources, content)?;
                if sources_list.exists() {
                    fs::write(&sources_list, "")?;
                }
            } else {
                let content = format!(
                    "deb http://ports.ubuntu.com/ubuntu-ports {code} main restricted universe multiverse\n\
                     deb http://ports.ubuntu.com/ubuntu-ports {code}-updates main restricted universe multiverse\n\
                     deb http://ports.ubuntu.com/ubuntu-ports {code}-security main restricted universe multiverse\n"
                );
                fs::write(&sources_list, content)?;
            }
        }
    }

    Ok(())
}

pub fn install_rootfs<P: AsRef<Path>>(archive_path: P, target_dir: P) -> Result<()> {
    let archive = archive_path.as_ref();
    let target = target_dir.as_ref();

    crate::rootfs::archive::extract_rootfs_archive(archive, target)?;
    post_install_configure(target)?;

    crate::ffi::dispatch_diagnostic_log(
        "INFO",
        "Rootfs",
        &format!("Rootfs successfully installed at {:?}", target),
    );
    Ok(())
}

