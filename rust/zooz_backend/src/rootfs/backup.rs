use crate::error::{Result, ZoozError};
use flate2::write::GzEncoder;
use flate2::Compression;
use std::fs::File;
use std::path::Path;
use tar::Builder;

/// Pack rootfs directory into a compressed .tar.gz backup archive.
pub fn create_backup<P: AsRef<Path>>(rootfs_dir: P, output_archive_path: P) -> Result<()> {
    let root = rootfs_dir.as_ref();
    let out_path = output_archive_path.as_ref();

    if !root.exists() || !root.is_dir() {
        return Err(ZoozError::General(format!(
            "Invalid rootfs directory to backup: {:?}",
            root
        )));
    }

    if let Some(parent) = out_path.parent() {
        std::fs::create_dir_all(parent)?;
    }

    crate::jni_bridge::dispatch_diagnostic_log(
        "INFO",
        "Backup",
        &format!("Creating backup of {:?} into {:?}", root, out_path),
    );

    let file = File::create(out_path)?;
    let enc = GzEncoder::new(file, Compression::default());
    let mut builder = Builder::new(enc);

    builder
        .append_dir_all(".", root)
        .map_err(|e| ZoozError::Archive(format!("Failed to archive directory: {e}")))?;

    builder
        .finish()
        .map_err(|e| ZoozError::Archive(format!("Failed to finish backup archive: {e}")))?;

    crate::jni_bridge::dispatch_diagnostic_log(
        "INFO",
        "Backup",
        &format!("Backup created successfully at {:?}", out_path),
    );

    Ok(())
}
