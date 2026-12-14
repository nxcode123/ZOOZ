use super::buffer::EditorDocument;

pub fn find_all(doc: &EditorDocument, query: &str, case_sensitive: bool) -> Vec<(usize, usize, usize)> {
    let mut results = Vec::new();
    if query.is_empty() {
        return results;
    }

    let search_query = if case_sensitive {
        query.to_string()
    } else {
        query.to_lowercase()
    };

    for (line_idx, line) in doc.rope.lines().enumerate() {
        let line_str = line.to_string();
        let cmp_str = if case_sensitive {
            line_str.clone()
        } else {
            line_str.to_lowercase()
        };

        let mut start_byte = 0;
        while let Some(byte_idx) = cmp_str[start_byte..].find(&search_query) {
            let abs_byte_idx = start_byte + byte_idx;
            let char_idx = line_str[..abs_byte_idx].chars().count();
            let query_char_len = query.chars().count();
            let end_char_idx = char_idx + query_char_len;

            let start_utf16 = utf16_col_of_line(&line_str, char_idx);
            let end_utf16 = utf16_col_of_line(&line_str, end_char_idx);

            results.push((line_idx, start_utf16, end_utf16));
            start_byte = abs_byte_idx + search_query.len();
            if start_byte >= cmp_str.len() {
                break;
            }
        }
    }
    results
}

pub fn replace_all(doc: &mut EditorDocument, query: &str, replacement: &str, case_sensitive: bool) -> usize {
    let matches = find_all(doc, query, case_sensitive);
    let count = matches.len();
    if count == 0 {
        return 0;
    }
    for (line_idx, start_utf16, end_utf16) in matches.into_iter().rev() {
        let line_start_char = doc.rope.line_to_char(line_idx);
        let start_char_in_line = super::buffer::utf16_offset_to_char_index(&doc.rope, start_utf16);
        let end_char_in_line = super::buffer::utf16_offset_to_char_index(&doc.rope, end_utf16);

        let doc_start_utf16 = super::buffer::char_index_to_utf16_offset(&doc.rope, line_start_char + start_char_in_line);
        let doc_end_utf16 = super::buffer::char_index_to_utf16_offset(&doc.rope, line_start_char + end_char_in_line);

        doc.apply_edit_utf16(doc_start_utf16, doc_end_utf16, replacement);
    }
    count
}

fn utf16_col_of_line(line_str: &str, char_idx: usize) -> usize {
    let chars: Vec<char> = line_str.chars().collect();
    let limit = char_idx.min(chars.len());
    let mut utf16 = 0;
    for i in 0..limit {
        utf16 += chars[i].len_utf16();
    }
    utf16
}
