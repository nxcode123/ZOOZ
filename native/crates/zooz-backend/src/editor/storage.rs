use std::fs::File;
use std::io::{BufReader, BufWriter, Read, Write};
use std::path::Path;
use super::buffer::EditorDocument;
use super::model::LineEnding;

pub fn open_file_streaming(path_str: &str) -> Result<EditorDocument, String> {
    if path_str.trim().is_empty() {
        return Err("Path cannot be empty".to_string());
    }
    let path = Path::new(path_str);
    if !path.exists() {
        return Err(format!("File does not exist: {}", path_str));
    }
    let file = File::open(path).map_err(|e| format!("Failed to open file: {}", e))?;
    let mut reader = BufReader::new(file);

    let mut buffer = [0u8; 8192];
    let n = match std::io::Read::read(&mut reader, &mut buffer) {
        Ok(n) => n,
        Err(e) => return Err(format!("Failed to read file: {}", e)),
    };

    if buffer[..n].contains(&0x00) {
        return Err("Binary file detected (contains null bytes)".to_string());
    }

    let cursor = std::io::Cursor::new(buffer[..n].to_vec());
    let chained = cursor.chain(reader);

    let mut line_ending = LineEnding::Lf;
    if buffer[..n].windows(2).any(|w| w == b"\r\n") {
        line_ending = LineEnding::Crlf;
    }

    let rope = ropey::Rope::from_reader(chained).map_err(|e| format!("Failed to load rope: {}", e))?;

    let mut doc = EditorDocument::new();
    doc.rope = rope;
    doc.line_ending = line_ending;
    doc.dirty = false;
    Ok(doc)
}

pub fn save_file_atomic(path_str: &str, doc: &EditorDocument) -> Result<(), String> {
    if path_str.trim().is_empty() {
        return Err("Path cannot be empty".to_string());
    }
    let path = Path::new(path_str);
    let parent = path.parent().unwrap_or_else(|| Path::new("."));
    let temp_name = format!(".{}.tmp", path.file_name().unwrap_or_default().to_string_lossy());
    let temp_path = parent.join(temp_name);

    let tmp_file = File::create(&temp_path).map_err(|e| format!("Failed to create temp file: {}", e))?;
    let mut writer = BufWriter::new(tmp_file);

    if let Ok(metadata) = std::fs::metadata(path) {
        #[cfg(unix)]
        {
            let _ = std::fs::set_permissions(&temp_path, metadata.permissions());
        }
    }

    let ending_str = match doc.line_ending {
        LineEnding::Crlf => "\r\n",
        LineEnding::Lf => "\n",
    };

    let len_lines = doc.rope.len_lines();
    for (i, line) in doc.rope.lines().enumerate() {
        let line_str = line.to_string();
        let trimmed = line_str.trim_end_matches(|c| c == '\r' || c == '\n');
        if i == len_lines.saturating_sub(1) && trimmed.is_empty() && len_lines > 1 {
            break;
        }
        writer.write_all(format!("{}{}", trimmed, ending_str).as_bytes()).map_err(|e| format!("Failed to write: {}", e))?;
    }

    writer.flush().map_err(|e| format!("Failed to flush writer: {}", e))?;
    let tmp_file = writer.into_inner().map_err(|e| format!("Failed to unwrap writer: {}", e))?;
    tmp_file.sync_all().map_err(|e| format!("Failed to sync temp file: {}", e))?;
    drop(tmp_file);

    std::fs::rename(&temp_path, path).map_err(|e| format!("Failed to atomic rename: {}", e))?;
    Ok(())
}
