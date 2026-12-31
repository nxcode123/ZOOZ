use super::model::TokenSpan;

fn get_keywords(lang_id: &str) -> &'static [&'static str] {
    match lang_id {
        "rust" => &[
            "fn", "let", "mut", "pub", "struct", "enum", "impl", "trait", "match", "if", "else", "for", "while", "loop", "return", "use", "mod", "crate", "as", "ref", "self", "Self", "where", "async", "await", "dyn", "const", "static", "unsafe"
        ],
        "kotlin" => &[
            "fun", "val", "var", "class", "object", "interface", "package", "import", "if", "else", "when", "for", "while", "return", "true", "false", "null", "is", "as", "in", "by", "lazy", "companion", "constructor", "init", "override", "private", "public", "protected", "internal", "abstract", "open", "sealed", "data", "enum", "annotation", "tailrec", "suspend", "flow"
        ],
        "java" => &[
            "public", "private", "protected", "class", "interface", "enum", "extends", "implements", "static", "final", "void", "int", "boolean", "String", "if", "else", "switch", "case", "for", "while", "return", "new", "this", "super", "try", "catch", "finally", "throws", "import", "package"
        ],
        "python" => &[
            "def", "class", "import", "from", "if", "elif", "else", "for", "while", "return", "True", "False", "None", "and", "or", "not", "in", "is", "try", "except", "finally", "with", "as", "lambda", "yield", "global", "nonlocal", "pass", "break", "continue"
        ],
        _ => &[
            "fn", "let", "mut", "pub", "struct", "class", "def", "if", "else", "for", "while", "return", "import", "package", "var", "val"
        ],
    }
}

pub fn tokenize_line(line_str: &str, lang_id: &str) -> Vec<TokenSpan> {
    let mut tokens = Vec::new();
    let chars: Vec<char> = line_str.chars().collect();
    let len = chars.len();
    if len == 0 {
        return tokens;
    }

    let keywords = get_keywords(lang_id);

    let mut i = 0;
    while i < len {
        let c = chars[i];

        if c == '/' && i + 1 < len && chars[i + 1] == '/' {
            let start_col = utf16_col_of(&chars, i);
            let end_col = utf16_col_of(&chars, len);
            tokens.push(TokenSpan { start_col, end_col, token_type: 3 });
            break;
        }
        if c == '#' && (lang_id == "python" || lang_id == "shell" || lang_id == "bash" || lang_id == "yaml") {
            let start_col = utf16_col_of(&chars, i);
            let end_col = utf16_col_of(&chars, len);
            tokens.push(TokenSpan { start_col, end_col, token_type: 3 });
            break;
        }

        if c == '"' || c == '\'' {
            let start_idx = i;
            let quote = c;
            i += 1;
            while i < len {
                if chars[i] == '\\' && i + 1 < len {
                    i += 2;
                    continue;
                }
                if chars[i] == quote {
                    i += 1;
                    break;
                }
                i += 1;
            }
            let start_col = utf16_col_of(&chars, start_idx);
            let end_col = utf16_col_of(&chars, i);
            tokens.push(TokenSpan { start_col, end_col, token_type: 2 });
            continue;
        }

        if c.is_ascii_digit() {
            let start_idx = i;
            while i < len && (chars[i].is_ascii_digit() || chars[i] == '.' || chars[i] == 'x' || chars[i] == 'X' || (chars[i] >= 'a' && chars[i] <= 'f') || (chars[i] >= 'A' && chars[i] <= 'F')) {
                i += 1;
            }
            let start_col = utf16_col_of(&chars, start_idx);
            let end_col = utf16_col_of(&chars, i);
            tokens.push(TokenSpan { start_col, end_col, token_type: 4 });
            continue;
        }

        if c.is_ascii_alphabetic() || c == '_' {
            let start_idx = i;
            while i < len && (chars[i].is_ascii_alphanumeric() || chars[i] == '_') {
                i += 1;
            }
            let word: String = chars[start_idx..i].iter().collect();
            let start_col = utf16_col_of(&chars, start_idx);
            let end_col = utf16_col_of(&chars, i);

            let t_type = if keywords.contains(&word.as_str()) {
                1
            } else if word.chars().next().map_or(false, |ch| ch.is_ascii_uppercase()) {
                5
            } else if i < len && chars[i] == '(' {
                6
            } else {
                0
            };
            tokens.push(TokenSpan { start_col, end_col, token_type: t_type });
            continue;
        }

        if "+-*/%=<>!&|^~?:;,.{}()[]".contains(c) {
            let start_col = utf16_col_of(&chars, i);
            let end_col = utf16_col_of(&chars, i + 1);
            tokens.push(TokenSpan { start_col, end_col, token_type: 7 });
            i += 1;
            continue;
        }

        i += 1;
    }

    tokens
}

fn utf16_col_of(chars: &[char], char_idx: usize) -> usize {
    let limit = char_idx.min(chars.len());
    let mut utf16 = 0;
    for i in 0..limit {
        utf16 += chars[i].len_utf16();
    }
    utf16
}
