use crate::error::{Result, ZoozError};
use flate2::read::GzDecoder;
use std::fs::File;
use std::io::BufReader;
use std::path::{Path, PathBuf};
use tar::Archive;
use xz2::read::XzDecoder;

/// Extract rootfs archive (.tar.gz, .tgz, .tar.xz, .tar) to target directory with SELinux hardlink fallback (copying target file).
pub fn extract_rootfs_archive<P: AsRef<Path>>(archive_path: P, target_dir: P) -> Result<()> {
    let archive_path = archive_path.as_ref();
    let target_dir = target_dir.as_ref();

    if !archive_path.exists() {
        return Err(ZoozError::Archive(format!(
            "Archive file does not exist: {:?}",
            archive_path
        )));
    }

    std::fs::create_dir_all(target_dir)?;

    let file = File::open(archive_path)?;
    let buf_reader = BufReader::new(file);

    let file_name = archive_path
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or_default()
        .to_lowercase();

    crate::jni_bridge::dispatch_diagnostic_log(
        "INFO",
        "Archive",
        &format!("Extracting {:?} to {:?}", archive_path, target_dir),
    );

    let unpack_result = if file_name.ends_with(".tar.gz") || file_name.ends_with(".tgz") {
        let gz = GzDecoder::new(buf_reader);
        let ar = Archive::new(gz);
        unpack_with_fallback(ar, target_dir)
    } else if file_name.ends_with(".tar.xz") || file_name.ends_with(".txz") {
        let xz = XzDecoder::new(buf_reader);
        let ar = Archive::new(xz);
        unpack_with_fallback(ar, target_dir)
    } else if file_name.ends_with(".tar") {
        let ar = Archive::new(buf_reader);
        unpack_with_fallback(ar, target_dir)
    } else {
        return Err(ZoozError::Archive(format!(
            "Unsupported archive format: {}",
            file_name
        )))
    };

    match unpack_result {
        Ok(_) => {
            crate::jni_bridge::dispatch_diagnostic_log(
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

fn unpack_with_fallback<R: std::io::Read>(
    mut ar: Archive<R>,
    target_dir: &Path,
) -> std::result::Result<(), std::io::Error> {
    ar.set_preserve_permissions(true);
    let entries = ar.entries()?;
    let mut pending_hardlinks: Vec<(PathBuf, PathBuf)> = Vec::new();

    for entry_res in entries {
        match entry_res {
            Ok(mut entry) => {
                let entry_type = entry.header().entry_type();
                let path = match entry.path() {
                    Ok(p) => p.into_owned(),
                    Err(_) => continue,
                };

                // Collect hardlinks for post-processing fallback
                if entry_type.is_hard_link() {
                    if let Ok(Some(link_target)) = entry.header().link_name() {
                        pending_hardlinks.push((path.clone(), link_target.into_owned()));
                    }
                }

                if let Err(e) = entry.unpack_in(target_dir) {
                    let is_link_error = entry_type.is_hard_link()
                        || e.raw_os_error() == Some(13) // EACCES
                        || e.raw_os_error() == Some(1)  // EPERM
                        || e.to_string().contains("link");

                    if is_link_error {
                        crate::jni_bridge::dispatch_diagnostic_log(
                            "WARN",
                            "Archive",
                            &format!("Hardlink blocked by SELinux, deferred to copy fallback: {:?}", path),
                        );
                    } else {
                        return Err(e);
                    }
                }
            }
            Err(e) => return Err(e),
        }
    }

    // Process pending hardlinks by copying the target file so binaries like perl, coreutils, dpkg aren't missing
    for (dest_rel, target_rel) in pending_hardlinks {
        let dest_path = target_dir.join(&dest_rel);
        // target_rel can be relative to parent directory or archive root
        let target_path = if target_rel.is_absolute() {
            target_dir.join(target_rel.strip_prefix("/").unwrap_or(&target_rel))
        } else {
            if let Some(parent) = dest_path.parent() {
                parent.join(&target_rel)
            } else {
                target_dir.join(&target_rel)
            }
        };

        if target_path.exists() && !dest_path.exists() {
            if let Some(parent) = dest_path.parent() {
                let _ = std::fs::create_dir_all(parent);
            }
            if std::fs::copy(&target_path, &dest_path).is_ok() {
                #[cfg(unix)]
                {
                    use std::os::unix::fs::PermissionsExt;
                    if let Ok(metadata) = std::fs::metadata(&target_path) {
                        let mode = metadata.permissions().mode();
                        let _ = std::fs::set_permissions(&dest_path, std::fs::Permissions::from_mode(mode));
                    }
                }
                crate::jni_bridge::dispatch_diagnostic_log(
                    "INFO",
                    "Archive",
                    &format!("Hardlink fallback copied: {:?} -> {:?}", target_path, dest_path),
                );
            }
        }
    }

    Ok(())
}

/// Inspect rootfs archive metadata (file count, format, total size).
pub fn inspect_archive<P: AsRef<Path>>(path: P) -> Result<String> {
    let path = path.as_ref();
    if !path.exists() {
        return Err(ZoozError::Archive(format!("File not found: {:?}", path)));
    }

    let metadata = std::fs::metadata(path)?;
    let file_size_mb = metadata.len() as f64 / (1024.0 * 1024.0);

    let file_name = path
        .file_name()
        .and_then(|n| n.to_str())
        .unwrap_or("unknown");

    let format_str = if file_name.ends_with(".tar.gz") || file_name.ends_with(".tgz") {
        "gzip compressed tarball (.tar.gz)"
    } else if file_name.ends_with(".tar.xz") || file_name.ends_with(".txz") {
        "xz compressed tarball (.tar.xz)"
    } else if file_name.ends_with(".tar") {
        "uncompressed tarball (.tar)"
    } else {
        "unknown archive format"
    };

    Ok(format!(
        "Archive: {}\nFormat: {}\nSize: {:.2} MB",
        file_name, format_str, file_size_mb
    ))
}
