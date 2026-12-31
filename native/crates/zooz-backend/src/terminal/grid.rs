use serde::{Deserialize, Serialize};
use std::collections::VecDeque;

pub const DEFAULT_FG_COLOR: u32 = 0xFFCCCCCC; // Light Gray
pub const DEFAULT_BG_COLOR: u32 = 0x00000000; // Transparent / Surface Default
pub const MAX_SCROLLBACK: usize = 3000;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Cell {
    pub c: char,
    pub fg: u32,
    pub bg: u32,
    pub bold: bool,
    pub underline: bool,
    pub inverse: bool,
    pub dim: bool,
}

impl Default for Cell {
    fn default() -> Self {
        Self {
            c: ' ',
            fg: DEFAULT_FG_COLOR,
            bg: DEFAULT_BG_COLOR,
            bold: false,
            underline: false,
            inverse: false,
            dim: false,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Row {
    pub cells: Vec<Cell>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TerminalViewportState {
    pub cols: usize,
    pub rows: usize,
    pub cursor_x: usize,
    pub cursor_y: usize,
    pub cursor_visible: bool,
    pub lines: Vec<Row>,
    pub scrollback_lines_count: usize,
}

pub struct TerminalGrid {
    pub cols: usize,
    pub rows: usize,
    main_screen: Vec<Vec<Cell>>,
    alternate_screen: Option<Vec<Vec<Cell>>>,
    scrollback_history: VecDeque<Vec<Cell>>,
    pub cursor_x: usize,
    pub cursor_y: usize,
    saved_cursor_x: usize,
    saved_cursor_y: usize,
    pub is_cursor_visible: bool,
    pub current_fg: u32,
    pub current_bg: u32,
    pub is_bold: bool,
    pub is_underline: bool,
    pub is_inverse: bool,
    pub is_dim: bool,
    top_margin: usize,
    bottom_margin: usize,
    pub pending_wrap: bool,
}

pub fn char_width(c: char) -> usize {
    let code = c as u32;
    if c.is_control() {
        0
    } else if (code >= 0x1100 && code <= 0x11FF)
        || (code >= 0x2E80 && code <= 0xA4CF && code != 0x303F)
        || (code >= 0xAC00 && code <= 0xD7A3)
        || (code >= 0xF900 && code <= 0xFAFF)
        || (code >= 0xFF01 && code <= 0xFF60)
        || (code >= 0xFFE0 && code <= 0xFFE6)
        || (code >= 0x20000 && code <= 0x2FA1F)
        || (code >= 0x1F300 && code <= 0x1FAFF)
    {
        2
    } else {
        1
    }
}

impl TerminalGrid {
    pub fn new(cols: usize, rows: usize) -> Self {
        let c = cols.max(10);
        let r = rows.max(4);
        Self {
            cols: c,
            rows: r,
            main_screen: vec![vec![Cell::default(); c]; r],
            alternate_screen: None,
            scrollback_history: VecDeque::with_capacity(MAX_SCROLLBACK),
            cursor_x: 0,
            cursor_y: 0,
            saved_cursor_x: 0,
            saved_cursor_y: 0,
            is_cursor_visible: true,
            current_fg: DEFAULT_FG_COLOR,
            current_bg: DEFAULT_BG_COLOR,
            is_bold: false,
            is_underline: false,
            is_inverse: false,
            is_dim: false,
            top_margin: 0,
            bottom_margin: r.saturating_sub(1),
            pending_wrap: false,
        }
    }

    fn active_screen(&mut self) -> &mut Vec<Vec<Cell>> {
        if let Some(ref mut alt) = self.alternate_screen {
            alt
        } else {
            &mut self.main_screen
        }
    }

    pub fn is_alternate_screen(&self) -> bool {
        self.alternate_screen.is_some()
    }

    pub fn resize(&mut self, new_cols: usize, new_rows: usize) {
        let c = new_cols.max(10);
        let r = new_rows.max(4);
        if c == self.cols && r == self.rows {
            return;
        }

        self.cols = c;
        self.rows = r;

        let resize_grid = |grid: Vec<Vec<Cell>>| -> Vec<Vec<Cell>> {
            let mut new_grid = vec![vec![Cell::default(); c]; r];
            for (y, row) in grid.into_iter().enumerate().take(r) {
                for (x, cell) in row.into_iter().enumerate().take(c) {
                    new_grid[y][x] = cell;
                }
            }
            new_grid
        };

        self.main_screen = resize_grid(std::mem::take(&mut self.main_screen));
        if let Some(alt) = self.alternate_screen.take() {
            self.alternate_screen = Some(resize_grid(alt));
        }

        self.cursor_x = self.cursor_x.min(c.saturating_sub(1));
        self.cursor_y = self.cursor_y.min(r.saturating_sub(1));
        self.pending_wrap = false;
        self.top_margin = 0;
        self.bottom_margin = r.saturating_sub(1);
    }

    pub fn write_char(&mut self, ch: char) {
        let width = char_width(ch);
        if width == 0 {
            return;
        }

        if self.pending_wrap {
            self.cursor_x = 0;
            self.cursor_y += 1;
            if self.cursor_y > self.bottom_margin {
                self.scroll_up(1);
                self.cursor_y = self.bottom_margin;
            }
            self.pending_wrap = false;
        }

        if self.cursor_x + width > self.cols {
            self.cursor_x = 0;
            self.cursor_y += 1;
            if self.cursor_y > self.bottom_margin {
                self.scroll_up(1);
                self.cursor_y = self.bottom_margin;
            }
        }

        let cell = Cell {
            c: ch,
            fg: self.current_fg,
            bg: self.current_bg,
            bold: self.is_bold,
            underline: self.is_underline,
            inverse: self.is_inverse,
            dim: self.is_dim,
        };

        let x = self.cursor_x;
        let y = self.cursor_y;
        let screen = self.active_screen();
        if y < screen.len() && x < screen[y].len() {
            screen[y][x] = cell;
            if width == 2 && x + 1 < screen[y].len() {
                screen[y][x + 1] = Cell::default();
            }
            self.cursor_x += width;
            if self.cursor_x >= self.cols {
                self.cursor_x = self.cols.saturating_sub(1);
                self.pending_wrap = true;
            }
        }
    }

    pub fn new_line(&mut self) {
        self.cursor_y += 1;
        if self.cursor_y > self.bottom_margin {
            self.scroll_up(1);
            self.cursor_y = self.bottom_margin;
        }
        self.pending_wrap = false;
    }

    pub fn carriage_return(&mut self) {
        self.cursor_x = 0;
        self.pending_wrap = false;
    }

    pub fn backspace(&mut self) {
        if self.cursor_x > 0 {
            self.cursor_x -= 1;
        }
        self.pending_wrap = false;
    }

    pub fn tab(&mut self) {
        let next_tab = (self.cursor_x + 8) & !7;
        self.cursor_x = next_tab.min(self.cols.saturating_sub(1));
        self.pending_wrap = false;
    }

    pub fn scroll_up(&mut self, count: usize) {
        let top = self.top_margin;
        let bottom = self.bottom_margin;
        if top >= bottom || bottom >= self.rows {
            return;
        }

        let is_alt = self.is_alternate_screen();
        let cols = self.cols;
        let screen = match self.alternate_screen {
            Some(ref mut alt) => alt,
            None => &mut self.main_screen,
        };

        for _ in 0..count {
            if top <= bottom && bottom < screen.len() {
                if !is_alt && top == 0 {
                    let removed_row = screen[top].clone();
                    if self.scrollback_history.len() >= MAX_SCROLLBACK {
                        self.scrollback_history.pop_front();
                    }
                    self.scrollback_history.push_back(removed_row);
                }
                screen[top..=bottom].rotate_left(1);
                screen[bottom].fill(Cell::default());
                if screen[bottom].len() < cols {
                    screen[bottom].resize(cols, Cell::default());
                }
            }
        }
    }

    pub fn scroll_down(&mut self, count: usize) {
        let top = self.top_margin;
        let bottom = self.bottom_margin;
        if top >= bottom || bottom >= self.rows {
            return;
        }

        let cols = self.cols;
        let screen = match self.alternate_screen {
            Some(ref mut alt) => alt,
            None => &mut self.main_screen,
        };

        for _ in 0..count {
            if top <= bottom && bottom < screen.len() {
                screen[top..=bottom].rotate_right(1);
                screen[top].fill(Cell::default());
                if screen[top].len() < cols {
                    screen[top].resize(cols, Cell::default());
                }
            }
        }
    }

    pub fn move_cursor(&mut self, row: usize, col: usize) {
        self.cursor_y = row.min(self.rows.saturating_sub(1));
        self.cursor_x = col.min(self.cols.saturating_sub(1));
        self.pending_wrap = false;
    }

    pub fn move_cursor_relative(&mut self, d_row: i32, d_col: i32) {
        let new_r = (self.cursor_y as i32 + d_row).clamp(0, self.rows.saturating_sub(1) as i32);
        let new_c = (self.cursor_x as i32 + d_col).clamp(0, self.cols.saturating_sub(1) as i32);
        self.cursor_y = new_r as usize;
        self.cursor_x = new_c as usize;
        self.pending_wrap = false;
    }

    pub fn save_cursor(&mut self) {
        self.saved_cursor_x = self.cursor_x;
        self.saved_cursor_y = self.cursor_y;
    }

    pub fn restore_cursor(&mut self) {
        self.cursor_x = self.saved_cursor_x.min(self.cols.saturating_sub(1));
        self.cursor_y = self.saved_cursor_y.min(self.rows.saturating_sub(1));
        self.pending_wrap = false;
    }

    pub fn set_scroll_margins(&mut self, top: usize, bottom: usize) {
        if top < bottom && bottom < self.rows {
            self.top_margin = top;
            self.bottom_margin = bottom;
        } else {
            self.top_margin = 0;
            self.bottom_margin = self.rows.saturating_sub(1);
        }
    }

    pub fn use_alternate_screen(&mut self, enable: bool) {
        if enable {
            if self.alternate_screen.is_none() {
                self.alternate_screen = Some(vec![vec![Cell::default(); self.cols]; self.rows]);
            }
        } else {
            self.alternate_screen = None;
        }
    }

    pub fn erase_in_display(&mut self, mode: usize) {
        let cols = self.cols;
        let rows = self.rows;
        let cx = self.cursor_x;
        let cy = self.cursor_y;

        let screen = self.active_screen();
        match mode {
            0 => {
                for x in cx..cols {
                    if cy < screen.len() && x < screen[cy].len() {
                        screen[cy][x] = Cell::default();
                    }
                }
                for y in (cy + 1)..rows {
                    if y < screen.len() {
                        screen[y].fill(Cell::default());
                        if screen[y].len() < cols {
                            screen[y].resize(cols, Cell::default());
                        }
                    }
                }
            }
            1 => {
                for y in 0..cy {
                    if y < screen.len() {
                        screen[y].fill(Cell::default());
                        if screen[y].len() < cols {
                            screen[y].resize(cols, Cell::default());
                        }
                    }
                }
                for x in 0..=cx {
                    if cy < screen.len() && x < screen[cy].len() {
                        screen[cy][x] = Cell::default();
                    }
                }
            }
            2 => {
                for y in 0..rows {
                    if y < screen.len() {
                        screen[y].fill(Cell::default());
                        if screen[y].len() < cols {
                            screen[y].resize(cols, Cell::default());
                        }
                    }
                }
            }
            3 => {
                self.scrollback_history.clear();
            }
            _ => {}
        }
    }

    pub fn erase_in_line(&mut self, mode: usize) {
        let cols = self.cols;
        let cx = self.cursor_x;
        let cy = self.cursor_y;

        let screen = self.active_screen();
        if cy >= screen.len() {
            return;
        }

        match mode {
            0 => {
                for x in cx..cols {
                    if x < screen[cy].len() {
                        screen[cy][x] = Cell::default();
                    }
                }
            }
            1 => {
                for x in 0..=cx {
                    if x < screen[cy].len() {
                        screen[cy][x] = Cell::default();
                    }
                }
            }
            2 => {
                screen[cy].fill(Cell::default());
                if screen[cy].len() < cols {
                    screen[cy].resize(cols, Cell::default());
                }
            }
            _ => {}
        }
        self.pending_wrap = false;
    }

    pub fn erase_characters(&mut self, count: usize) {
        let cols = self.cols;
        let cx = self.cursor_x;
        let cy = self.cursor_y;
        let screen = self.active_screen();
        if cy < screen.len() {
            let end = (cx + count).min(cols);
            for x in cx..end {
                if x < screen[cy].len() {
                    screen[cy][x] = Cell::default();
                }
            }
        }
        self.pending_wrap = false;
    }

    pub fn reset_sgr(&mut self) {
        self.current_fg = DEFAULT_FG_COLOR;
        self.current_bg = DEFAULT_BG_COLOR;
        self.is_bold = false;
        self.is_underline = false;
        self.is_inverse = false;
        self.is_dim = false;
    }

    pub fn apply_sgr(&mut self, params: &[i64]) {
        if params.is_empty() {
            self.reset_sgr();
            return;
        }

        let mut i = 0;
        while i < params.len() {
            let p = params[i];
            match p {
                0 => self.reset_sgr(),
                1 => self.is_bold = true,
                2 => self.is_dim = true,
                4 => self.is_underline = true,
                7 => self.is_inverse = true,
                22 => {
                    self.is_bold = false;
                    self.is_dim = false;
                }
                24 => self.is_underline = false,
                27 => self.is_inverse = false,
                30..=37 => self.current_fg = ansi_16_color((p - 30) as u8, false),
                38 => {
                    if i + 2 < params.len() && params[i + 1] == 5 {
                        let idx = params[i + 2] as u8;
                        self.current_fg = ansi_256_color(idx);
                        i += 2;
                    } else if i + 4 < params.len() && params[i + 1] == 2 {
                        let r = params[i + 2] as u8;
                        let g = params[i + 3] as u8;
                        let b = params[i + 4] as u8;
                        self.current_fg = rgb_to_argb(r, g, b);
                        i += 4;
                    }
                }
                39 => self.current_fg = DEFAULT_FG_COLOR,
                40..=47 => self.current_bg = ansi_16_color((p - 40) as u8, false),
                48 => {
                    if i + 2 < params.len() && params[i + 1] == 5 {
                        let idx = params[i + 2] as u8;
                        self.current_bg = ansi_256_color(idx);
                        i += 2;
                    } else if i + 4 < params.len() && params[i + 1] == 2 {
                        let r = params[i + 2] as u8;
                        let g = params[i + 3] as u8;
                        let b = params[i + 4] as u8;
                        self.current_bg = rgb_to_argb(r, g, b);
                        i += 4;
                    }
                }
                49 => self.current_bg = DEFAULT_BG_COLOR,
                90..=97 => self.current_fg = ansi_16_color((p - 90) as u8, true),
                100..=107 => self.current_bg = ansi_16_color((p - 100) as u8, true),
                _ => {}
            }
            i += 1;
        }
    }

    pub fn export_viewport_snapshot(&self) -> TerminalViewportState {
        let is_alt = self.is_alternate_screen();
        let screen = if let Some(ref alt) = self.alternate_screen {
            alt
        } else {
            &self.main_screen
        };

        let mut lines = Vec::new();
        let mut scrollback_count = 0;

        if !is_alt {
            let max_history = 500;
            let history_len = self.scrollback_history.len();
            let skip_count = history_len.saturating_sub(max_history);
            for row in self.scrollback_history.iter().skip(skip_count) {
                lines.push(Row { cells: row.clone() });
            }
            scrollback_count = lines.len();
        }

        for row in screen {
            lines.push(Row { cells: row.clone() });
        }

        TerminalViewportState {
            cols: self.cols,
            rows: self.rows,
            cursor_x: self.cursor_x,
            cursor_y: self.cursor_y,
            cursor_visible: self.is_cursor_visible,
            lines,
            scrollback_lines_count: scrollback_count,
        }
    }
}

pub fn rgb_to_argb(r: u8, g: u8, b: u8) -> u32 {
    0xFF000000 | ((r as u32) << 16) | ((g as u32) << 8) | (b as u32)
}

fn ansi_16_color(code: u8, bright: bool) -> u32 {
    let base_colors: [u32; 8] = [
        0xFF000000, // Black
        0xFFCD0000, // Red
        0xFF00CD00, // Green
        0xFFCDCD00, // Yellow
        0xFF0000EE, // Blue
        0xFFCD00CD, // Magenta
        0xFF00CDCD, // Cyan
        0xFFE5E5E5, // White
    ];

    let bright_colors: [u32; 8] = [
        0xFF7F7F7F, // Bright Black (Gray)
        0xFFFF0000, // Bright Red
        0xFF00FF00, // Bright Green
        0xFFFFFF00, // Bright Yellow
        0xFF5C5CFF, // Bright Blue
        0xFFFF00FF, // Bright Magenta
        0xFF00FFFF, // Bright Cyan
        0xFFFFFFFF, // Bright White
    ];

    let idx = (code & 7) as usize;
    if bright {
        bright_colors[idx]
    } else {
        base_colors[idx]
    }
}

fn ansi_256_color(idx: u8) -> u32 {
    if idx < 16 {
        return ansi_16_color(idx & 7, idx >= 8);
    }

    if idx >= 232 {
        let gray = 8 + (idx - 232) * 10;
        return rgb_to_argb(gray, gray, gray);
    }

    let val = idx - 16;
    let r_idx = val / 36;
    let g_idx = (val % 36) / 6;
    let b_idx = val % 6;

    let steps = [0u8, 95, 135, 175, 215, 255];
    rgb_to_argb(steps[r_idx as usize], steps[g_idx as usize], steps[b_idx as usize])
}

pub fn parse_ansi_to_viewport(raw_text: &str, cols: usize, rows: usize) -> TerminalViewportState {
    let mut grid = TerminalGrid::new(cols, rows);
    let mut handler = crate::terminal::ansi::AnsiHandler::new(&mut grid);
    let mut vte_parser = vte::Parser::new();
    for byte in raw_text.as_bytes() {
        vte_parser.advance(&mut handler, *byte);
    }
    grid.export_viewport_snapshot()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn get_line_string(vp: &TerminalViewportState, row: usize) -> String {
        if row >= vp.lines.len() {
            return String::new();
        }
        vp.lines[row]
            .cells
            .iter()
            .map(|cell| cell.c)
            .collect::<String>()
    }

    #[test]
    fn test_spinner_cr_overwriting() {
        let input = "⠋\r⠙\r⠹\rDone";
        let vp = parse_ansi_to_viewport(input, 80, 24);
        let line = get_line_string(&vp, 0);
        assert_eq!(line.trim(), "Done");
    }

    #[test]
    fn test_spinner_cub_el_overwriting() {
        let input = "⠋\u{1b}[1D⠙\u{1b}[2KDone";
        let vp = parse_ansi_to_viewport(input, 80, 24);
        let line = get_line_string(&vp, 0);
        assert_eq!(line.trim(), "Done");
    }

    #[test]
    fn test_spinner_cha_overwriting() {
        let input = "⠋\u{1b}[1G⠙\u{1b}[1G⠹\u{1b}[1GDone";
        let vp = parse_ansi_to_viewport(input, 80, 24);
        let line = get_line_string(&vp, 0);
        assert_eq!(line.trim(), "Done");
    }
}


