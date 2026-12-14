use super::buffer::EditorDocument;

pub fn match_bracket(doc: &EditorDocument, utf16_offset: usize) -> Option<(usize, usize, usize, usize)> {
    let char_idx = super::buffer::utf16_offset_to_char_index(&doc.rope, utf16_offset);
    let ch = doc.rope.get_char(char_idx.min(doc.rope.len_chars().saturating_sub(1)))?;

    let (open_ch, close_ch, forward) = match ch {
        '(' => ('(', ')', true),
        '{' => ('{', '}', true),
        '[' => ('[', ']', true),
        ')' => ('(', ')', false),
        '}' => ('{', '}', false),
        ']' => ('[', ']', false),
        _ => return None,
    };

    let mut depth = 0;
    if forward {
        let mut curr = char_idx;
        let len = doc.rope.len_chars();
        while curr < len {
            let c = doc.rope.get_char(curr)?;
            if c == open_ch {
                depth += 1;
            } else if c == close_ch {
                depth -= 1;
                if depth == 0 {
                    let (s_line, s_col) = char_to_line_col(&doc.rope, char_idx);
                    let (e_line, e_col) = char_to_line_col(&doc.rope, curr);
                    return Some((s_line, s_col, e_line, e_col));
                }
            }
            curr += 1;
        }
    } else {
        let mut curr = char_idx as isize;
        while curr >= 0 {
            let c = doc.rope.get_char(curr as usize)?;
            if c == close_ch {
                depth += 1;
            } else if c == open_ch {
                depth -= 1;
                if depth == 0 {
                    let (s_line, s_col) = char_to_line_col(&doc.rope, curr as usize);
                    let (e_line, e_col) = char_to_line_col(&doc.rope, char_idx);
                    return Some((s_line, s_col, e_line, e_col));
                }
            }
            curr -= 1;
        }
    }

    None
}

fn char_to_line_col(rope: &ropey::Rope, char_idx: usize) -> (usize, usize) {
    let line_idx = rope.char_to_line(char_idx);
    let line_start_char = rope.line_to_char(line_idx);
    let col_char = char_idx - line_start_char;
    let line_slice = rope.line(line_idx);
    let line_str = line_slice.to_string();
    let utf16_col = utf16_col_of_line(&line_str, col_char);
    (line_idx, utf16_col)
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

pub fn collect_words_prefix(doc: &EditorDocument, prefix: &str, limit: usize) -> Vec<String> {
    use std::collections::HashSet;
    let mut words = HashSet::new();
    let full_text = doc.get_full_text();

    for word in full_text.split(|c: char| !c.is_alphanumeric() && c != '_') {
        if word.starts_with(prefix) && word != prefix && !word.is_empty() {
            words.insert(word.to_string());
            if words.len() >= limit * 2 {
                break;
            }
        }
    }

    let mut result: Vec<String> = words.into_iter().collect();
    result.sort();
    result.truncate(limit);
    result
}
