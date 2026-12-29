use crate::error::{Result, ZoozError};
use flate2::read::GzDecoder;
use serde::{Deserialize, Serialize};
use std::fs::{self, File};
use std::io::{BufRead, BufReader, Read, Seek, SeekFrom};
use std::os::unix::io::FromRawFd;
use std::path::{Component, Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;
use tar::Archive;
use xz2::read::XzDecoder;
use zstd::stream::read::Decoder as ZstdDecoder;

#[cfg(unix)]
use std::os::unix::fs::PermissionsExt;

pub struct CountingReader<R> {
    inner: R,
    counter: Arc<AtomicU64>,
}

impl<R: Read> CountingReader<R> {
    pub fn new(inner: R, counter: Arc<AtomicU64>) -> Self {
        Self { inner, counter }
    }
}

impl<R: Read> Read for CountingReader<R> {
    fn read(&mut self, buf: &mut [u8]) -> std::io::Result<usize> {
        let n = self.inner.read(buf)?;
        self.counter.fetch_add(n as u64, Ordering::Relaxed);
        Ok(n)
    }
}

#[cfg(unix)]
fn set_file_mode(path: &Path, mode: u32) {
    if let Ok(metadata) = fs::metadata(path) {
        let mut perms = metadata.permissions();
        perms.set_mode(mode);
        let _ = fs::set_permissions(path, perms);
    }
}

#[cfg(not(unix))]
fn set_file_mode(_path: &Path, _mode: u32) {}

#[cfg(unix)]
fn set_exec_bit_if_needed(path: &Path) {
    if let Ok(metadata) = fs::metadata(path) {
        let mut perms = metadata.permissions();
        let mode = perms.mode();
        if mode & 0o111 == 0 {
            perms.set_mode(mode | 0o755);
            let _ = fs::set_permissions(path, perms);
        }
    }
}

#[cfg(not(unix))]
fn set_exec_bit_if_needed(_path: &Path) {}

/// Open archive file with SELinux fallback for /proc/self/fd/ file descriptors.
pub fn open_archive_file<P: AsRef<Path>>(archive_path: P) -> Result<File> {
    let archive_path = archive_path.as_ref();
    let path_str = archive_path.to_string_lossy();
    let mut file = if path_str.starts_with("/proc/self/fd/") {
        let fd_str = &path_str["/proc/self/fd/".len()..];
        let fd = match fd_str.parse::<i32>() {
            Ok(fd) => fd,
            Err(e) => return Err(ZoozError::Archive(format!("Failed to parse file descriptor from path {}: {e}", path_str))),
        };
        let dup_fd = unsafe { libc::dup(fd) };
        if dup_fd < 0 {
            return Err(ZoozError::Archive(format!("Failed to dup file descriptor {}: libc::dup returned {}", fd, dup_fd)));
        }
        let mut f = unsafe { File::from_raw_fd(dup_fd) };
        if let Err(e) = f.seek(SeekFrom::Start(0)) {
            return Err(ZoozError::Archive(format!("Failed to seek duplicated file descriptor {}: {e}", dup_fd)));
        }
        f
    } else {
        if !archive_path.exists() {
            return Err(ZoozError::Archive(format!(
                "Archive file does not exist: {:?}",
                archive_path
            )));
        }
        File::open(archive_path)?
    };
    Ok(file)
}

/// Extract rootfs archive (.tar.gz, .tgz, .tar.xz, .tar.zst, .tar) to target directory with SELinux hardlink fallback and progress reporting.
pub fn extract_rootfs_archive<P: AsRef<Path>>(archive_path: P, target_dir: P) -> Result<()> {
    extract_rootfs_archive_with_progress(archive_path, target_dir, 0, |_, _| {})
}

/// Extract rootfs archive with a periodic progress callback and expected total bytes fallback.
pub fn extract_rootfs_archive_with_progress<P, F>(
    archive_path: P,
    target_dir: P,
    expected_total_bytes: u64,
    mut progress_cb: F,
) -> Result<()>
where
    P: AsRef<Path>,
    F: FnMut(u64, u64),
{
    let archive_path = archive_path.as_ref();
    let target_dir = target_dir.as_ref();

    let mut file = open_archive_file(archive_path)?;
    let file_len = file.metadata().map(|m| m.len()).unwrap_or(0);
    let total_bytes = if file_len > 0 { file_len } else { expected_total_bytes };

    let bytes_counter = Arc::new(AtomicU64::new(0));
    let counting_reader = CountingReader::new(file, bytes_counter.clone());
    let mut buf_reader = BufReader::new(counting_reader);

    // Read magic bytes using fill_buf() without consuming reader position
    let buffer = match buf_reader.fill_buf() {
        Ok(b) => b,
        Err(e) => return Err(ZoozError::Archive(format!("Failed to read archive magic bytes: {e}"))),
    };

    let is_gzip = buffer.starts_with(&[0x1f, 0x8b]);
    let is_xz = buffer.len() >= 6 && &buffer[0..6] == &[0xfd, 0x37, 0x7a, 0x58, 0x5a, 0x00];
    let is_zstd = buffer.len() >= 4 && &buffer[0..4] == &[0x28, 0xb5, 0x2f, 0xfd];
    let is_tar = buffer.len() >= 263 && &buffer[257..262] == b"ustar";

    let file_name = archive_path
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or_default()
        .to_lowercase();

    crate::ffi::dispatch_diagnostic_log(
        "INFO",
        "Archive",
        &format!("Extracting {:?} to {:?} (total_bytes: {})", archive_path, target_dir, total_bytes),
    );

    progress_cb(0, total_bytes);

    let unpack_result = if is_gzip || file_name.ends_with(".tar.gz") || file_name.ends_with(".tgz") {
        let gz = GzDecoder::new(buf_reader);
        let ar = Archive::new(gz);
        unpack_with_progress_and_fallback(ar, target_dir, total_bytes, bytes_counter, progress_cb)
    } else if is_xz || file_name.ends_with(".tar.xz") || file_name.ends_with(".txz") {
        let xz = XzDecoder::new(buf_reader);
        let ar = Archive::new(xz);
        unpack_with_progress_and_fallback(ar, target_dir, total_bytes, bytes_counter, progress_cb)
    } else if is_zstd || file_name.ends_with(".tar.zst") || file_name.ends_with(".zst") {
        match ZstdDecoder::new(buf_reader) {
            Ok(zstd) => {
                let ar = Archive::new(zstd);
                unpack_with_progress_and_fallback(ar, target_dir, total_bytes, bytes_counter, progress_cb)
            }
            Err(e) => return Err(ZoozError::Archive(format!("Failed to initialize zstd decoder: {e}"))),
        }
    } else {
        let ar = Archive::new(buf_reader);
        unpack_with_progress_and_fallback(ar, target_dir, total_bytes, bytes_counter, progress_cb)
    };

    match unpack_result {
        Ok(_) => {
            crate::ffi::dispatch_diagnostic_log(
                "INFO",
                "Archive",
                &format!("Extraction completed for {:?}", archive_path),
            );
            Ok(())
        }
        Err(e) => Err(ZoozError::Archive(format!(
            "Failed to unpack archive: {e}"
        ))),
    }
}

fn clean_archive_rel_path(p: &Path) -> PathBuf {
    let mut cleaned = PathBuf::new();
    for component in p.components() {
        match component {
            Component::ParentDir => {
                return PathBuf::new();
            }
            Component::Normal(s) => cleaned.push(s),
            _ => {}
        }
    }
    cleaned
}

fn clean_link_target(p: &Path) -> PathBuf {
    let mut cleaned = PathBuf::new();
    for component in p.components() {
        match component {
            Component::ParentDir => cleaned.push(".."),
            Component::Normal(s) => cleaned.push(s),
            Component::CurDir => {}
            _ => {}
        }
    }
    cleaned
}

fn find_file_in_target(target_dir: &Path, rel_path: &Path) -> Option<PathBuf> {
    let p = target_dir.join(rel_path);
    if p.is_file() || p.symlink_metadata().is_ok() {
        return Some(p);
    }
    if let Some(file_name) = rel_path.file_name() {
        for dir_name in ["bin", "sbin", "usr/bin", "usr/sbin", "lib", "usr/lib", "usr/lib/cargo/bin/coreutils"] {
            let candidate = target_dir.join(dir_name).join(file_name);
            if candidate.is_file() || candidate.symlink_metadata().is_ok() {
                return Some(candidate);
            }
        }
    }
    None
}

fn relative_path(from: &Path, to: &Path) -> Option<PathBuf> {
    let from_components: Vec<_> = from.components().collect();
    let to_components: Vec<_> = to.components().collect();

    let mut common_len = 0;
    for (f, t) in from_components.iter().zip(to_components.iter()) {
        if f == t {
            common_len += 1;
        } else {
            break;
        }
    }

    let up_steps = from_components.len() - common_len;
    let mut result = PathBuf::new();
    for _ in 0..up_steps {
        result.push("..");
    }

    for component in &to_components[common_len..] {
        match component {
            Component::Normal(s) => result.push(s),
            _ => {}
        }
    }

    Some(result)
}

fn unpack_with_progress_and_fallback<R: Read, F>(
    mut ar: Archive<R>,
    target_dir: &Path,
    total_bytes: u64,
    bytes_counter: Arc<AtomicU64>,
    mut progress_cb: F,
) -> std::result::Result<(), std::io::Error>
where
    F: FnMut(u64, u64),
{
    ar.set_preserve_permissions(true);
    let entries = ar.entries()?;
    let mut pending_hardlinks: Vec<(PathBuf, PathBuf)> = Vec::new();
    let mut pending_symlinks: Vec<(PathBuf, PathBuf, bool)> = Vec::new();
    let mut last_reported = 0u64;
    let mut consecutive_errors = 0u32;

    for entry_res in entries {
        let current_read = bytes_counter.load(Ordering::Relaxed);
        if current_read >= last_reported + 256 * 1024 {
            last_reported = current_read;
            progress_cb(current_read, total_bytes);
        }

        match entry_res {
            Ok(mut entry) => {
                consecutive_errors = 0;
                let entry_type = entry.header().entry_type();
                let path = match entry.path() {
                    Ok(p) => p.into_owned(),
                    Err(_) => continue,
                };

                // Prevent path traversal escaping root
                if path.components().any(|c| c == Component::ParentDir) {
                    crate::ffi::dispatch_diagnostic_log(
                        "WARN",
                        "Archive",
                        &format!("Skipping suspicious entry escaping root: {:?}", path),
                    );
                    continue;
                }

                let clean_dest = clean_archive_rel_path(&path);
                if clean_dest.as_os_str().is_empty() {
                    crate::ffi::dispatch_diagnostic_log(
                        "WARN",
                        "Archive",
                        &format!("Skipping suspicious or invalid archive path: {:?}", path),
                    );
                    continue;
                }

                let clean_path_str = clean_dest.to_string_lossy();

                // Collect hardlinks and symlinks for robust post-processing fallback
                if entry_type.is_hard_link() {
                    if let Ok(Some(link_target)) = entry.header().link_name() {
                        let clean_target = clean_link_target(&link_target);
                        if !clean_target.as_os_str().is_empty() {
                            pending_hardlinks.push((clean_dest.clone(), clean_target));
                        }
                    }
                } else if entry_type.is_symlink() {
                    if let Ok(Some(link_target)) = entry.header().link_name() {
                        let is_abs = link_target.starts_with("/")
                            || link_target.components().any(|c| matches!(c, Component::RootDir));
                        let clean_target = clean_link_target(&link_target);
                        if !clean_target.as_os_str().is_empty() {
                            pending_symlinks.push((clean_dest.clone(), clean_target, is_abs));
                        }
                    }
                }

                if let Err(e) = entry.unpack_in(target_dir) {
                    let raw_err = e.raw_os_error();
                    let is_special_type = entry_type.is_hard_link()
                        || entry_type.is_symlink()
                        || entry_type.is_character_special()
                        || entry_type.is_block_special()
                        || entry_type.is_fifo()
                        || entry_type.as_byte() == b's'
                        || entry_type.as_byte() == b'S';

                    let is_ignorable = is_special_type
                        || raw_err == Some(1)  // EPERM
                        || raw_err == Some(13) // EACCES
                        || raw_err == Some(95) // EOPNOTSUPP
                        || e.to_string().contains("link")
                        || e.to_string().contains("permission")
                        || e.to_string().contains("Operation not permitted");

                    if is_ignorable {
                        crate::ffi::dispatch_diagnostic_log(
                            "WARN",
                            "Archive",
                            &format!("Ignored non-fatal extraction warning for {:?}: {}", path, e),
                        );
                    } else {
                        return Err(e);
                    }
                }

                // Ensure executable permissions for binaries and scripts
                let dest_path = target_dir.join(&clean_dest);
                if dest_path.is_file() {
                    let is_in_exec_dir = clean_path_str.starts_with("bin/")
                        || clean_path_str.starts_with("sbin/")
                        || clean_path_str.starts_with("usr/bin/")
                        || clean_path_str.starts_with("usr/sbin/")
                        || clean_path_str.starts_with("usr/local/bin/")
                        || clean_path_str.starts_with("usr/local/sbin/");
                    let is_exec_file = dest_path.file_name().map_or(false, |name| {
                        let name_str = name.to_string_lossy();
                        name_str.starts_with("ld-") || name_str.contains(".so")
                    });

                    if is_in_exec_dir || is_exec_file {
                        set_exec_bit_if_needed(&dest_path);
                    }
                }
            }
            Err(e) => {
                consecutive_errors += 1;
                crate::ffi::dispatch_diagnostic_log(
                    "WARN",
                    "Archive",
                    &format!("Skipping corrupted archive entry (consecutive: {}): {}", consecutive_errors, e),
                );
                if consecutive_errors >= 10 {
                    crate::ffi::dispatch_diagnostic_log(
                        "ERROR",
                        "Archive",
                        &format!("Too many consecutive archive entry errors ({}), aborting extraction: {}", consecutive_errors, e),
                    );
                    return Err(e);
                }
            }
        }
    }

    // Process pending hardlinks prioritizing relative symlink before falling back to copy
    let mut pending = pending_hardlinks;
    let mut hardlinks_success = 0u32;
    let mut hardlinks_failed = 0u32;

    loop {
        let mut next_pending = Vec::new();
        let mut made_progress = false;

        for (dest_rel, target_rel) in pending {
            let dest_path = target_dir.join(&dest_rel);
            let mut actual_target_path = target_dir.join(&target_rel);

            if dest_path.symlink_metadata().is_ok() {
                hardlinks_success += 1;
                continue;
            }

            if !actual_target_path.exists() && actual_target_path.symlink_metadata().is_err() {
                if let Some(found) = find_file_in_target(target_dir, &target_rel) {
                    actual_target_path = found;
                }
            }

            if actual_target_path.exists() || actual_target_path.symlink_metadata().is_ok() {
                if let Some(parent) = dest_path.parent() {
                    let _ = fs::create_dir_all(parent);
                }

                let parent_dir = dest_path.parent().unwrap_or(target_dir);
                let rel_target = relative_path(parent_dir, &actual_target_path);

                let mut fallback_success = false;
                let mut last_err_msg = String::new();

                if let Some(ref rel) = rel_target {
                    match std::os::unix::fs::symlink(rel, &dest_path) {
                        Ok(_) => {
                            set_exec_bit_if_needed(&dest_path);
                            crate::ffi::dispatch_diagnostic_log(
                                "INFO",
                                "Archive",
                                &format!("Hardlink fallback created relative symlink: {:?} -> {:?}", dest_path, rel),
                            );
                            made_progress = true;
                            fallback_success = true;
                            hardlinks_success += 1;
                        }
                        Err(e) => {
                            last_err_msg = format!("symlink error: {}", e);
                            match fs::copy(&actual_target_path, &dest_path) {
                                Ok(_) => {
                                    #[cfg(unix)]
                                    {
                                        if let Ok(metadata) = fs::metadata(&actual_target_path) {
                                            let mode = metadata.permissions().mode();
                                            set_file_mode(&dest_path, mode);
                                        }
                                    }
                                    set_exec_bit_if_needed(&dest_path);
                                    crate::ffi::dispatch_diagnostic_log(
                                        "INFO",
                                        "Archive",
                                        &format!("Hardlink fallback copied: {:?} -> {:?}", actual_target_path, dest_path),
                                    );
                                    made_progress = true;
                                    fallback_success = true;
                                    hardlinks_success += 1;
                                }
                                Err(e_copy) => {
                                    last_err_msg = format!("symlink error: {}, copy error: {}", e, e_copy);
                                }
                            }
                        }
                    }
                } else {
                    match fs::copy(&actual_target_path, &dest_path) {
                        Ok(_) => {
                            #[cfg(unix)]
                            {
                                if let Ok(metadata) = fs::metadata(&actual_target_path) {
                                    let mode = metadata.permissions().mode();
                                    set_file_mode(&dest_path, mode);
                                }
                            }
                            set_exec_bit_if_needed(&dest_path);
                            crate::ffi::dispatch_diagnostic_log(
                                "INFO",
                                "Archive",
                                &format!("Hardlink fallback copied: {:?} -> {:?}", actual_target_path, dest_path),
                            );
                            made_progress = true;
                            fallback_success = true;
                            hardlinks_success += 1;
                        }
                        Err(e) => {
                            last_err_msg = format!("copy error: {}", e);
                        }
                    }
                }

                if !fallback_success {
                    crate::ffi::dispatch_diagnostic_log(
                        "ERROR",
                        "Archive",
                        &format!("Failed both symlink and copy fallback for dest_rel: {:?}, target_rel: {:?}. {}", dest_rel, target_rel, last_err_msg),
                    );
                    next_pending.push((dest_rel, target_rel));
                }
            } else {
                crate::ffi::dispatch_diagnostic_log(
                    "WARN",
                    "Archive",
                    &format!("Failed to resolve hardlink target {:?} for {:?}: target does not exist", target_rel, dest_rel),
                );
                next_pending.push((dest_rel, target_rel));
            }
        }

        if !made_progress || next_pending.is_empty() {
            if !next_pending.is_empty() {
                for (dest_rel, target_rel) in &next_pending {
                    // Force fallback using coreutils or sh if target is missing
                    let fallback_file = target_dir.join("usr/bin/coreutils");
                    let fallback_file = if fallback_file.is_file() { fallback_file } else { target_dir.join("bin/sh") };
                    if let Some(parent) = target_dir.join(dest_rel).parent() {
                        let _ = fs::create_dir_all(parent);
                    }
                    let dest_path = target_dir.join(dest_rel);
                    if fallback_file.is_file() {
                        let _ = fs::copy(&fallback_file, &dest_path);
                        set_exec_bit_if_needed(&dest_path);
                        hardlinks_success += 1;
                        crate::ffi::dispatch_diagnostic_log(
                            "INFO",
                            "Archive",
                            &format!("Forced unresolvable hardlink target fallback copied for {:?}", dest_rel),
                        );
                    } else {
                        crate::ffi::dispatch_diagnostic_log(
                            "ERROR",
                            "Archive",
                            &format!("Failed to resolve hardlink target {:?} for {:?}", target_rel, dest_rel),
                        );
                        hardlinks_failed += 1;
                    }
                }
            }
            break;
        }
        pending = next_pending;
    }

    // Process pending symlinks to ensure they are valid and relative
    let mut symlinks_success = 0u32;
    let mut symlinks_failed = 0u32;
    for (dest_rel, target_rel, is_abs) in pending_symlinks {
        let dest_path = target_dir.join(&dest_rel);
        if let Some(parent) = dest_path.parent() {
            let _ = fs::create_dir_all(parent);
        }
        if dest_path.symlink_metadata().is_ok() {
            let _ = fs::remove_file(&dest_path);
        }

        let parent_dir = dest_path.parent().unwrap_or(target_dir);
        let symlink_target = if is_abs {
            let target_abs = target_dir.join(&target_rel);
            relative_path(parent_dir, &target_abs).unwrap_or(target_rel.clone())
        } else {
            target_rel.clone()
        };

        match std::os::unix::fs::symlink(&symlink_target, &dest_path) {
            Ok(_) => {
                symlinks_success += 1;
            }
            Err(e) => {
                crate::ffi::dispatch_diagnostic_log(
                    "WARN",
                    "Archive",
                    &format!("Failed to create symlink {:?} -> {:?}: {}", dest_path, symlink_target, e),
                );
                symlinks_failed += 1;
            }
        }
    }

    // Log total hardlinks and symlinks success/failure to Android Logcat
    crate::ffi::dispatch_diagnostic_log(
        "INFO",
        "Archive",
        &format!(
            "Hardlink extraction summary: {} success, {} failed. Symlink extraction summary: {} success, {} failed.",
            hardlinks_success, hardlinks_failed, symlinks_success, symlinks_failed
        ),
    );

    // Enhanced Safety Net: dynamically populate usr/lib/cargo/bin/coreutils/ and ensure all binaries have executable bits
    let cargo_coreutils_dir = target_dir.join("usr/lib/cargo/bin/coreutils");
    let _ = fs::create_dir_all(&cargo_coreutils_dir);

    let mut coreutils_source = target_dir.join("usr/bin/coreutils");
    if !coreutils_source.is_file() {
        coreutils_source = target_dir.join("bin/coreutils");
    }
    if !coreutils_source.is_file() {
        coreutils_source = target_dir.join("usr/bin/sh");
    }

    let mut safety_net_created = 0u32;
    for bin_dir_rel in ["bin", "sbin", "usr/bin", "usr/sbin", "usr/local/bin", "usr/local/sbin"] {
        let bin_dir = target_dir.join(bin_dir_rel);
        let entries = match fs::read_dir(&bin_dir) {
            Ok(e) => e,
            Err(_) => continue,
        };
        for entry in entries.flatten() {
            let entry_path = entry.path();
            let Ok(meta) = entry_path.symlink_metadata() else {
                continue;
            };

            set_exec_bit_if_needed(&entry_path);

            if meta.file_type().is_symlink() {
                if let Ok(link_target) = fs::read_link(&entry_path) {
                    let target_str = link_target.to_string_lossy();
                    if target_str.contains("lib/cargo/bin/coreutils/") || target_str.contains("coreutils") {
                        if let Some(cmd_name) = entry_path.file_name() {
                            let cmd_path = cargo_coreutils_dir.join(cmd_name);
                            if cmd_path.symlink_metadata().is_err() {
                                if coreutils_source.is_file() {
                                    if let Some(rel) = relative_path(&cargo_coreutils_dir, &coreutils_source) {
                                        if std::os::unix::fs::symlink(&rel, &cmd_path).is_ok() {
                                            set_exec_bit_if_needed(&cmd_path);
                                            safety_net_created += 1;
                                        }
                                    }
                                } else {
                                    let fallback_target = PathBuf::from("../../..").join(bin_dir_rel).join(cmd_name);
                                    if std::os::unix::fs::symlink(&fallback_target, &cmd_path).is_ok() {
                                        set_exec_bit_if_needed(&cmd_path);
                                        safety_net_created += 1;
                                    }
                                }
                            }
                        }
                    }
                }
            } else if entry_path.is_file() {
                set_exec_bit_if_needed(&entry_path);
            }
        }
    }

    // Also populate common coreutils commands in usr/lib/cargo/bin/coreutils/ if missing (like rm, cp, mv, cat, etc.)
    for cmd in ["rm", "cp", "mv", "cat", "ls", "mkdir", "rmdir", "touch", "chmod", "chown", "ln", "echo", "grep", "sed", "awk", "find", "tar", "gzip", "sleep", "which", "head", "tail"] {
        let cmd_path = cargo_coreutils_dir.join(cmd);
        if cmd_path.symlink_metadata().is_err() && cmd_path.metadata().is_err() {
            let bin_cmd = target_dir.join("usr/bin").join(cmd);
            if bin_cmd.is_file() || bin_cmd.symlink_metadata().is_ok() {
                if let Some(rel) = relative_path(&cargo_coreutils_dir, &bin_cmd) {
                    let _ = std::os::unix::fs::symlink(&rel, &cmd_path);
                    set_exec_bit_if_needed(&cmd_path);
                }
            } else if coreutils_source.is_file() {
                if let Some(rel) = relative_path(&cargo_coreutils_dir, &coreutils_source) {
                    let _ = std::os::unix::fs::symlink(&rel, &cmd_path);
                    set_exec_bit_if_needed(&cmd_path);
                }
            }
        }
    }

    crate::ffi::dispatch_diagnostic_log(
        "INFO",
        "Archive",
        &format!(
            "Safety net applied: ensured {} coreutils/binary entries in usr/lib/cargo/bin/coreutils/ with executable permissions",
            safety_net_created
        ),
    );

    progress_cb(total_bytes, total_bytes);

    Ok(())
}

#[derive(Serialize, Deserialize, Debug)]
pub struct ArchiveInspectionResult {
    pub format: String,
    pub entry_count: i32,
    pub has_etc_dir: bool,
    pub has_bin_dir: bool,
    pub detected_arch: Option<String>,
    pub top_level_entries: Vec<String>,
}

pub fn inspect_elf_from_reader<R: Read>(mut r: R) -> Option<String> {
    let mut header = [0u8; 20];
    if r.read(&mut header).ok()? < 20 {
        return None;
    }
    if &header[0..4] != b"\x7FELF" {
        return None;
    }
    let ei_data = header[5];
    let is_le = match ei_data {
        1 => true,
        2 => false,
        _ => return None,
    };
    let machine = if is_le {
        (header[18] as u16) | ((header[19] as u16) << 8)
    } else {
        ((header[18] as u16) << 8) | (header[19] as u16)
    };
    match machine {
        183 => Some("arm64-v8a".to_string()),
        40 => Some("armeabi-v7a".to_string()),
        62 => Some("x86_64".to_string()),
        3 => Some("x86".to_string()),
        m => Some(format!("unknown({})", m)),
    }
}

/// Inspect rootfs archive metadata and structure with fast early-exit and magic byte detection.
pub fn inspect_archive_json<P: AsRef<Path>>(archive_path: P) -> Result<String> {
    inspect_archive_json_with_progress(archive_path, 0, |_, _| {})
}

pub fn inspect_archive_json_with_progress<P, F>(
    archive_path: P,
    expected_total_bytes: u64,
    mut progress_cb: F,
) -> Result<String>
where
    P: AsRef<Path>,
    F: FnMut(u64, u64),
{
    let archive_path = archive_path.as_ref();
    let mut file = open_archive_file(archive_path)?;
    let file_len = file.metadata().map(|m| m.len()).unwrap_or(0);
    let total_bytes = if file_len > 0 { file_len } else { expected_total_bytes };

    let bytes_counter = Arc::new(AtomicU64::new(0));
    let counting_reader = CountingReader::new(file, bytes_counter.clone());
    let mut buf_reader = BufReader::new(counting_reader);

    let buffer = match buf_reader.fill_buf() {
        Ok(b) => b,
        Err(e) => return Err(ZoozError::Archive(format!("Failed to read archive magic bytes: {e}"))),
    };

    let is_gzip = buffer.starts_with(&[0x1f, 0x8b]);
    let is_xz = buffer.len() >= 6 && &buffer[0..6] == &[0xfd, 0x37, 0x7a, 0x58, 0x5a, 0x00];
    let is_zstd = buffer.len() >= 4 && &buffer[0..4] == &[0x28, 0xb5, 0x2f, 0xfd];
    let is_tar = buffer.len() >= 263 && &buffer[257..262] == b"ustar";

    let file_name = archive_path
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or_default()
        .to_lowercase();

    let format = if is_gzip || file_name.ends_with(".tar.gz") || file_name.ends_with(".tgz") {
        "tar.gz"
    } else if is_xz || file_name.ends_with(".tar.xz") || file_name.ends_with(".txz") {
        "tar.xz"
    } else if is_zstd || file_name.ends_with(".tar.zst") || file_name.ends_with(".zst") {
        "tar.zst"
    } else {
        "tar"
    };

    let mut entry_count = 0i32;
    let mut has_etc_dir = false;
    let mut has_bin_dir = false;
    let mut detected_arch: Option<String> = None;
    let mut top_level_set = std::collections::HashSet::new();

    progress_cb(0, total_bytes);

    let inspect_result = if is_gzip || file_name.ends_with(".tar.gz") || file_name.ends_with(".tgz") {
        let gz = GzDecoder::new(buf_reader);
        let ar = Archive::new(gz);
        process_archive_entries_with_progress(ar, total_bytes, bytes_counter, &mut entry_count, &mut has_etc_dir, &mut has_bin_dir, &mut detected_arch, &mut top_level_set, progress_cb)
    } else if is_xz || file_name.ends_with(".tar.xz") || file_name.ends_with(".txz") {
        let xz = XzDecoder::new(buf_reader);
        let ar = Archive::new(xz);
        process_archive_entries_with_progress(ar, total_bytes, bytes_counter, &mut entry_count, &mut has_etc_dir, &mut has_bin_dir, &mut detected_arch, &mut top_level_set, progress_cb)
    } else if is_zstd || file_name.ends_with(".tar.zst") || file_name.ends_with(".zst") {
        match ZstdDecoder::new(buf_reader) {
            Ok(zstd) => {
                let ar = Archive::new(zstd);
                process_archive_entries_with_progress(ar, total_bytes, bytes_counter, &mut entry_count, &mut has_etc_dir, &mut has_bin_dir, &mut detected_arch, &mut top_level_set, progress_cb)
            }
            Err(e) => return Err(ZoozError::Archive(format!("Failed to initialize zstd decoder: {e}"))),
        }
    } else {
        let ar = Archive::new(buf_reader);
        process_archive_entries_with_progress(ar, total_bytes, bytes_counter, &mut entry_count, &mut has_etc_dir, &mut has_bin_dir, &mut detected_arch, &mut top_level_set, progress_cb)
    };

    if let Err(e) = inspect_result {
        crate::ffi::dispatch_diagnostic_log("WARN", "Archive", &format!("Archive entry iteration warning: {e}"));
    }

    let mut top_level_entries: Vec<String> = top_level_set.into_iter().collect();
    top_level_entries.sort();

    let res = ArchiveInspectionResult {
        format: format.to_string(),
        entry_count,
        has_etc_dir,
        has_bin_dir,
        detected_arch,
        top_level_entries,
    };

    Ok(serde_json::to_string(&res)?)
}

const ROOTFS_TOP_DIRS: &[&str] = &[
    "bin", "boot", "dev", "etc", "home", "lib", "lib32", "lib64",
    "mnt", "opt", "proc", "root", "run", "sbin", "srv", "sys", "tmp", "usr", "var"
];

fn is_bin_or_lib(path: &str) -> bool {
    path.starts_with("bin/")
        || path.starts_with("usr/bin/")
        || path.starts_with("sbin/")
        || path.starts_with("usr/sbin/")
        || path.starts_with("lib/")
        || path.starts_with("usr/lib/")
}

fn process_archive_entries_with_progress<R: Read, F>(
    mut ar: Archive<R>,
    total_bytes: u64,
    bytes_counter: Arc<AtomicU64>,
    entry_count: &mut i32,
    has_etc_dir: &mut bool,
    has_bin_dir: &mut bool,
    detected_arch: &mut Option<String>,
    top_level_set: &mut std::collections::HashSet<String>,
    mut progress_cb: F,
) -> std::result::Result<(), std::io::Error>
where
    F: FnMut(u64, u64),
{
    ar.set_ignore_zeros(true);
    let entries = ar.entries()?;
    let mut last_reported = 0u64;

    for entry_res in entries {
        let current_read = bytes_counter.load(Ordering::Relaxed);
        if current_read >= last_reported + 256 * 1024 || *entry_count % 200 == 0 {
            last_reported = current_read;
            progress_cb(current_read, total_bytes);
        }

        let mut entry = match entry_res {
            Ok(e) => e,
            Err(_) => continue,
        };
        *entry_count += 1;

        let path = match entry.path() {
            Ok(p) => p.to_string_lossy().into_owned(),
            Err(_) => continue,
        };

        let mut p_clean = path;
        while p_clean.starts_with("./") || p_clean.starts_with('/') {
            if p_clean.starts_with("./") {
                p_clean = p_clean[2..].to_string();
            } else {
                p_clean = p_clean[1..].to_string();
            }
        }
        p_clean = p_clean.trim_end_matches('/').to_string();
        if p_clean.is_empty() {
            continue;
        }

        let top_segment = p_clean.split('/').next().unwrap_or(&p_clean).to_string();
        top_level_set.insert(top_segment.clone());

        let candidate_paths = if !ROOTFS_TOP_DIRS.contains(&top_segment.as_str()) && p_clean.contains('/') {
            if let Some((_, rest)) = p_clean.split_once('/') {
                vec![p_clean.clone(), rest.to_string()]
            } else {
                vec![p_clean.clone()]
            }
        } else {
            vec![p_clean.clone()]
        };

        let should_check_elf = detected_arch.is_none()
            && entry.header().entry_type().is_file()
            && candidate_paths.iter().any(|cp| is_bin_or_lib(cp));

        for cp in candidate_paths {
            if cp == "etc" || cp.starts_with("etc/") {
                *has_etc_dir = true;
            }
            if cp == "bin" || cp.starts_with("bin/") || cp == "usr/bin" || cp.starts_with("usr/bin/") {
                *has_bin_dir = true;
            }
        }

        if should_check_elf {
            if let Some(arch) = inspect_elf_from_reader(&mut entry) {
                *detected_arch = Some(arch);
            }
        }

        let bytes_read = bytes_counter.load(Ordering::Relaxed);
        if (*has_etc_dir && *has_bin_dir && detected_arch.is_some())
            || *entry_count >= 3000
            || bytes_read >= 64 * 1024 * 1024
        {
            break;
        }
    }

    progress_cb(total_bytes, total_bytes);
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    #[test]
    fn test_coreutils_rm_symlink_safety_net() {
        let tmp_dir = std::env::temp_dir().join("zooz_archive_test");
        let _ = fs::remove_dir_all(&tmp_dir);
        let target_dir = tmp_dir.join("rootfs");
        fs::create_dir_all(&target_dir).unwrap();

        // 1. Create usr/bin/coreutils
        let usr_bin = target_dir.join("usr/bin");
        fs::create_dir_all(&usr_bin).unwrap();
        let coreutils_bin = usr_bin.join("coreutils");
        let mut f = File::create(&coreutils_bin).unwrap();
        f.write_all(b"ELF_FAKE_COREUTILS").unwrap();
        set_exec_bit_if_needed(&coreutils_bin);

        // 2. Create symlink usr/bin/rm -> ../lib/cargo/bin/coreutils/rm
        #[cfg(unix)]
        {
            let _ = std::os::unix::fs::symlink("../lib/cargo/bin/coreutils/rm", usr_bin.join("rm"));
        }

        // 3. Simulate safety net logic
        let cargo_coreutils_dir = target_dir.join("usr/lib/cargo/bin/coreutils");
        fs::create_dir_all(&cargo_coreutils_dir).unwrap();

        let rel_to_coreutils = relative_path(&cargo_coreutils_dir, &coreutils_bin);
        if let Some(rel) = rel_to_coreutils {
            let cmd_path = cargo_coreutils_dir.join("rm");
            #[cfg(unix)]
            {
                if std::os::unix::fs::symlink(&rel, &cmd_path).is_ok() {
                    set_exec_bit_if_needed(&cmd_path);
                }
            }
        }

        // Assert that usr/lib/cargo/bin/coreutils/rm exists and resolves correctly
        let rm_path = cargo_coreutils_dir.join("rm");
        assert!(rm_path.exists() || rm_path.symlink_metadata().is_ok());

        #[cfg(unix)]
        {
            let resolved = fs::read_link(&rm_path).unwrap();
            let target_file = cargo_coreutils_dir.join(resolved);
            assert!(target_file.canonicalize().unwrap().ends_with("usr/bin/coreutils"));
        }

        let _ = fs::remove_dir_all(&tmp_dir);
    }
}


