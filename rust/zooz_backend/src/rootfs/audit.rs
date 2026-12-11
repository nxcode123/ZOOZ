use crate::error::{Result, ZoozError};
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::Path;
use walkdir::WalkDir;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AuditReport {
    pub is_valid: bool,
    pub os_name: String,
    pub has_sh: bool,
    pub has_etc_passwd: bool,
    pub has_resolv_conf: bool,
    pub total_file_count: usize,
    pub issue_messages: Vec<String>,
}

pub fn audit_system<P: AsRef<Path>>(rootfs_dir: P) -> Result<AuditReport> {
    let root = rootfs_dir.as_ref();
    if !root.exists() || !root.is_dir() {
        return Err(ZoozError::General(format!(
            "Invalid rootfs directory: {:?}",
            root
        )));
    }

    let mut issues = Vec::new();
    let bin_sh = root.join("bin/sh");
    let has_sh = bin_sh.exists() || fs::symlink_metadata(&bin_sh).is_ok();
    if !has_sh {
        issues.push("Missing /bin/sh binary".to_string());
    }

    let passwd = root.join("etc/passwd");
    let has_etc_passwd = passwd.exists();
    if !has_etc_passwd {
        issues.push("Missing /etc/passwd file".to_string());
    }

    let resolv = root.join("etc/resolv.conf");
    let has_resolv_conf = resolv.exists() || fs::symlink_metadata(&resolv).is_ok();
    if !has_resolv_conf {
        issues.push("Missing /etc/resolv.conf configuration".to_string());
    }

    let os_release = root.join("etc/os-release");
    let os_name = if os_release.exists() {
        let content = fs::read_to_string(os_release).unwrap_or_default();
        content
            .lines()
            .find_map(|l| l.strip_prefix("PRETTY_NAME="))
            .map(|s| s.trim().trim_matches('"').to_string())
            .unwrap_or_else(|| "Linux (Unknown Distro)".to_string())
    } else {
        "Unknown Linux Rootfs".to_string()
    };

    let total_file_count = WalkDir::new(root)
        .max_depth(3)
        .into_iter()
        .filter_map(|e| e.ok())
        .count();

    let is_valid = has_sh && has_etc_passwd;

    Ok(AuditReport {
        is_valid,
        os_name,
        has_sh,
        has_etc_passwd,
        has_resolv_conf,
        total_file_count,
        issue_messages: issues,
    })
}
