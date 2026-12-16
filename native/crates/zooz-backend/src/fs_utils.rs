use std::fs::{self, File};
use std::io::{Read, Result as IoResult};
use std::path::Path;
use sha2::{Digest, Sha256};
use walkdir::WalkDir;

/// Deletes a directory tree recursively, handling read-only permissions and symlinks safely for PRoot.
pub fn delete_tree<P: AsRef<Path>>(path: P) -> IoResult<bool> {
    let path = path.as_ref();
    if !path.exists() && !path.is_symlink() {
        return Ok(true);
    }
    if path.is_symlink() || path.is_file() {
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            let _ = fs::set_permissions(path, fs::Permissions::from_mode(0o644));
        }
        return fs::remove_file(path).map(|_| true);
    }

    for entry in WalkDir::new(path).min_depth(1).sort_by_file_name() {
        if let Ok(ent) = entry {
            let p = ent.path();
            #[cfg(unix)]
            {
                use std::os::unix::fs::PermissionsExt;
                let mode = if p.is_dir() { 0o755 } else { 0o644 };
                let _ = fs::set_permissions(p, fs::Permissions::from_mode(mode));
            }
        }
    }

    fs::remove_dir_all(path).map(|_| true)
}

/// Calculates recursive directory size in bytes without JVM object allocations.
pub fn calculate_dir_size<P: AsRef<Path>>(path: P) -> u64 {
    let path = path.as_ref();
    if !path.exists() || path.is_symlink() {
        return 0;
    }
    if path.is_file() {
        return path.metadata().map(|m| m.len()).unwrap_or(0);
    }
    let mut total = 0u64;
    for entry in WalkDir::new(path).into_iter().filter_map(|e| e.ok()) {
        let p = entry.path();
        if p.is_file() && !p.is_symlink() {
            if let Ok(m) = p.metadata() {
                total += m.len();
            }
        }
    }
    total
}

/// Computes streaming SHA-256 hex digest for a file.
pub fn compute_sha256<P: AsRef<Path>>(path: P) -> Option<String> {
    let path = path.as_ref();
    let mut file = File::open(path).ok()?;
    let mut hasher = Sha256::new();
    let mut buffer = [0u8; 65536];
    loop {
        let count = file.read(&mut buffer).ok()?;
        if count == 0 {
            break;
        }
        hasher.update(&buffer[..count]);
    }
    let result = hasher.finalize();
    Some(hex::encode(result))
}

/// Inspects ELF binary header to determine architecture (EM_AARCH64, EM_ARM, EM_X86_64, EM_386).
pub fn inspect_elf<P: AsRef<Path>>(path: P) -> Option<String> {
    let path = path.as_ref();
    let mut file = File::open(path).ok()?;
    let mut header = [0u8; 20];
    if file.read(&mut header).ok()? < 20 {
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

/// Detects archive header magic bytes for .tar.gz, .tar.xz, .tar.zst, .zip, .tar.bz2, .tar.
pub fn inspect_archive_header<P: AsRef<Path>>(path: P) -> Option<String> {
    let path = path.as_ref();
    let mut file = File::open(path).ok()?;
    let mut magic = [0u8; 265];
    let n = file.read(&mut magic).unwrap_or(0);
    if n < 4 {
        return Some("unknown".to_string());
    }

    // Gzip: 1F 8B
    if magic[0] == 0x1F && magic[1] == 0x8B {
        return Some("tar.gz".to_string());
    }
    // XZ: FD 37 7A 58 5A 00
    if n >= 6 && magic[0] == 0xFD && magic[1] == 0x37 && magic[2] == 0x7A && magic[3] == 0x58 && magic[4] == 0x5A {
        return Some("tar.xz".to_string());
    }
    // Zstd: 28 B5 2F FD
    if n >= 4 && magic[0] == 0x28 && magic[1] == 0xB5 && magic[2] == 0x2F && magic[3] == 0xFD {
        return Some("tar.zst".to_string());
    }
    // Zip: 50 4B 03 04
    if magic[0] == 0x50 && magic[1] == 0x4B && magic[2] == 0x03 && magic[3] == 0x04 {
        return Some("zip".to_string());
    }
    // Bzip2: BZh (42 5A 68)
    if magic[0] == 0x42 && magic[1] == 0x5A && magic[2] == 0x68 {
        return Some("tar.bz2".to_string());
    }
    // Tar: ustar at offset 257
    if n >= 263 && &magic[257..262] == b"ustar" {
        return Some("tar".to_string());
    }

    Some("unknown".to_string())
}
