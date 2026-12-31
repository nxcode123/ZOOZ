use super::model::LineEnding;

#[derive(Clone, Debug)]
pub struct EditDelta {
    pub start_char: usize,
    pub old_text: String,
    pub new_text: String,
}

pub struct EditorDocument {
    pub rope: ropey::Rope,
    pub undo_stack: Vec<EditDelta>,
    pub redo_stack: Vec<EditDelta>,
    pub dirty: bool,
    pub line_ending: LineEnding,
    pub max_history: usize,
}

impl EditorDocument {
    pub fn new() -> Self {
        Self {
            rope: ropey::Rope::new(),
            undo_stack: Vec::new(),
            redo_stack: Vec::new(),
            dirty: false,
            line_ending: LineEnding::Lf,
            max_history: 500,
        }
    }

    pub fn apply_edit_utf16(&mut self, start_utf16: usize, end_utf16: usize, new_text: &str) -> usize {
        let start_char = utf16_offset_to_char_index(&self.rope, start_utf16);
        let end_char = utf16_offset_to_char_index(&self.rope, end_utf16);

        let start_char = start_char.min(self.rope.len_chars());
        let end_char = end_char.min(self.rope.len_chars()).max(start_char);

        let old_text = self.rope.slice(start_char..end_char).to_string();

        self.rope.remove(start_char..end_char);
        self.rope.insert(start_char, new_text);

        let delta = EditDelta {
            start_char,
            old_text,
            new_text: new_text.to_string(),
        };

        self.undo_stack.push(delta);
        if self.undo_stack.len() > self.max_history {
            self.undo_stack.remove(0);
        }
        self.redo_stack.clear();
        self.dirty = true;

        let new_end_char = start_char + new_text.chars().count();
        char_index_to_utf16_offset(&self.rope, new_end_char)
    }

    pub fn undo(&mut self) -> Option<usize> {
        let delta = self.undo_stack.pop()?;
        let end_char = delta.start_char + delta.new_text.chars().count();
        let end_char = end_char.min(self.rope.len_chars());
        let start_char = delta.start_char.min(self.rope.len_chars());

        self.rope.remove(start_char..end_char);
        self.rope.insert(start_char, &delta.old_text);

        let old_text_str = delta.old_text.clone();

        let redo_delta = EditDelta {
            start_char,
            old_text: delta.new_text,
            new_text: delta.old_text,
        };
        self.redo_stack.push(redo_delta);
        if self.redo_stack.len() > self.max_history {
            self.redo_stack.remove(0);
        }
        self.dirty = true;

        let new_end_char = start_char + old_text_str.chars().count();
        Some(char_index_to_utf16_offset(&self.rope, new_end_char))
    }

    pub fn redo(&mut self) -> Option<usize> {
        let delta = self.redo_stack.pop()?;
        let end_char = delta.start_char + delta.old_text.chars().count();
        let end_char = end_char.min(self.rope.len_chars());
        let start_char = delta.start_char.min(self.rope.len_chars());

        self.rope.remove(start_char..end_char);
        self.rope.insert(start_char, &delta.new_text);

        let new_text_str = delta.new_text.clone();

        let undo_delta = EditDelta {
            start_char,
            old_text: delta.old_text,
            new_text: delta.new_text,
        };
        self.undo_stack.push(undo_delta);
        if self.undo_stack.len() > self.max_history {
            self.undo_stack.remove(0);
        }
        self.dirty = true;

        let new_end_char = start_char + new_text_str.chars().count();
        Some(char_index_to_utf16_offset(&self.rope, new_end_char))
    }

    pub fn line_count(&self) -> usize {
        self.rope.len_lines()
    }

    pub fn get_lines(&self, start_line: usize, count: usize) -> Vec<String> {
        let len_lines = self.rope.len_lines();
        if start_line >= len_lines {
            return Vec::new();
        }
        let end_line = (start_line + count).min(len_lines);
        let mut result = Vec::with_capacity(end_line - start_line);
        for l in start_line..end_line {
            let line_slice = self.rope.line(l);
            let mut s = line_slice.to_string();
            if s.ends_with("\r\n") {
                s.pop();
                s.pop();
            } else if s.ends_with('\n') {
                s.pop();
            }
            result.push(s);
        }
        result
    }

    pub fn get_full_text(&self) -> String {
        self.rope.to_string()
    }
}

pub fn utf16_offset_to_char_index(rope: &ropey::Rope, utf16_target: usize) -> usize {
    let mut utf16_curr = 0;
    let mut char_curr = 0;
    for ch in rope.chars() {
        if utf16_curr >= utf16_target {
            break;
        }
        utf16_curr += ch.len_utf16();
        char_curr += 1;
    }
    char_curr
}

pub fn char_index_to_utf16_offset(rope: &ropey::Rope, char_target: usize) -> usize {
    let mut utf16_curr = 0;
    for (i, ch) in rope.chars().enumerate() {
        if i >= char_target {
            break;
        }
        utf16_curr += ch.len_utf16();
    }
    utf16_curr
}
