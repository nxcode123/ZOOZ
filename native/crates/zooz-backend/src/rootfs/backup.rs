use crate::error::{Result, ZoozError};
use flate2::write::GzEncoder;
use flate2::Compression;
use std::fs::{self, File};
use std::path::Path;
use tar::Builder;
use walkdir::WalkDir;

#[cfg(unix)]
use std::os::unix::fs::FileTypeExt;

/// Pack rootfs directory into a compressed .tar.gz backup archive.
pub fn create_backup<P: AsRef<Path>>(rootfs_dir: P, output_archive_path: P) -> Result<()> {
    create_backup_with_progress(rootfs_dir, output_archive_path, |_, _| {})
}

/// Pack rootfs directory into a compressed .tar.gz backup archive with progress callback.
pub fn create_backup_with_progress<P, F>(
    rootfs_dir: P,
    output_archive_path: P,
    mut progress_cb: F,
) -> Result<()>
where
    P: AsRef<Path>,
    F: FnMut(u64, u64),
{
    let root = rootfs_dir.as_ref();
    let out_path = output_archive_path.as_ref();

    if !root.exists() || !root.is_dir() {
        return Err(ZoozError::General(format!(
            "Invalid rootfs directory to backup: {:?}",
            root
        )));
    }

    if let Some(parent) = out_path.parent() {
        fs::create_dir_all(parent)?;
    }

    crate::ffi::dispatch_diagnostic_log(
        "INFO",
        "Backup",
        &format!("Creating backup of {:?} into {:?}", root, out_path),
    );

    let entries_list: Vec<_> = WalkDir::new(root)
        .follow_links(false)
        .into_iter()
        .filter_map(|e| e.ok())
        .collect();

    let total_entries = entries_list.len() as u64;
    progress_cb(0, total_entries.max(1));

    let file = File::create(out_path)?;
    let enc = GzEncoder::new(file, Compression::default());
    let mut builder = Builder::new(enc);

    // Ensure Linux symlinks are preserved intact as symlinks
    builder.follow_symlinks(false);

    let mut processed_entries = 0u64;

    for entry in entries_list {
        let entry_path = entry.path();
        if entry_path == root {
            continue;
        }

        let rel_path = match entry_path.strip_prefix(root) {
            Ok(p) => p,
            Err(_) => continue,
        };

        let file_type = entry.file_type();

        // Skip non-regular special files (sockets, FIFOs, block/char devices)
        #[cfg(unix)]
        let is_special = file_type.is_socket()
            || file_type.is_fifo()
            || file_type.is_block_device()
            || file_type.is_char_device();

        #[cfg(not(unix))]
        let is_special = false;

        if is_special {
            crate::ffi::dispatch_diagnostic_log(
                "WARN",
                "Backup",
                &format!("Skipping non-regular special file during backup: {:?}", rel_path),
            );
            processed_entries += 1;
            continue;
        }

        if let Err(e) = builder.append_path_with_name(entry_path, rel_path) {
            crate::ffi::dispatch_diagnostic_log(
                "WARN",
                "Backup",
                &format!("Failed to archive item {:?}: {}", rel_path, e),
            );
        }

        processed_entries += 1;
        if processed_entries % 100 == 0 || processed_entries == total_entries {
            progress_cb(processed_entries, total_entries.max(1));
        }
    }

    builder
        .finish()
        .map_err(|e| ZoozError::Archive(format!("Failed to finish backup archive: {e}")))?;

    progress_cb(total_entries.max(1), total_entries.max(1));

    crate::ffi::dispatch_diagnostic_log(
        "INFO",
        "Backup",
        &format!("Backup created successfully at {:?}", out_path),
    );

    Ok(())
}
