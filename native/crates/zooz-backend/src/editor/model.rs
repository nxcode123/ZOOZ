#[derive(Copy, Clone, Debug, PartialEq, Eq, Default)]
pub struct CursorPosition {
    pub line: usize,
    pub col: usize,
}

#[derive(Copy, Clone, Debug, PartialEq, Eq, Default)]
pub struct TextRange {
    pub start: CursorPosition,
    pub end: CursorPosition,
}

#[derive(Copy, Clone, Debug, PartialEq, Eq)]
pub struct TokenSpan {
    pub start_col: usize,
    pub end_col: usize,
    pub token_type: u8, // 0: plain, 1: keyword, 2: string, 3: comment, 4: number, 5: type, 6: function, 7: operator
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct SearchMatch {
    pub line: usize,
    pub start_col: usize,
    pub end_col: usize,
}

#[derive(Copy, Clone, Debug, PartialEq, Eq)]
pub enum LineEnding {
    Lf,
    Crlf,
}

#[derive(Clone, Debug)]
pub struct DocumentSnapshot {
    pub line_count: usize,
    pub is_dirty: bool,
    pub line_ending: LineEnding,
}
