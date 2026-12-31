use crate::terminal::grid::TerminalGrid;
use vte::Perform;

pub struct AnsiHandler<'a> {
    pub grid: &'a mut TerminalGrid,
}

impl<'a> AnsiHandler<'a> {
    pub fn new(grid: &'a mut TerminalGrid) -> Self {
        Self { grid }
    }
}

impl<'a> Perform for AnsiHandler<'a> {
    fn print(&mut self, c: char) {
        self.grid.write_char(c);
    }

    fn execute(&mut self, byte: u8) {
        match byte {
            b'\n' | 0x0b | 0x0c => self.grid.new_line(),
            b'\r' => self.grid.carriage_return(),
            8 => self.grid.backspace(),
            b'\t' => self.grid.tab(),
            7 => {} // Bell - ignore or trigger haptic
            _ => {}
        }
    }

    fn csi_dispatch(
        &mut self,
        params: &vte::Params,
        intermediates: &[u8],
        _ignore: bool,
        action: char,
    ) {
        let mut param_buf = [0i64; 32];
        let mut count = 0;
        for param in params {
            for val in param {
                if count < 32 {
                    param_buf[count] = *val as i64;
                    count += 1;
                }
            }
        }
        let param_list = &param_buf[..count];

        let first_param = |default_val: i64| -> i64 {
            if let Some(&val) = param_list.first() {
                if val > 0 {
                    val
                } else {
                    default_val
                }
            } else {
                default_val
            }
        };

        let is_private = intermediates.first() == Some(&b'?');

        match action {
            'A' => {
                // Cursor Up (CUU)
                let n = first_param(1) as i32;
                self.grid.move_cursor_relative(-n, 0);
            }
            'B' => {
                // Cursor Down (CUD)
                let n = first_param(1) as i32;
                self.grid.move_cursor_relative(n, 0);
            }
            'C' => {
                // Cursor Forward (CUF)
                let n = first_param(1) as i32;
                self.grid.move_cursor_relative(0, n);
            }
            'D' => {
                // Cursor Backward (CUB)
                let n = first_param(1) as i32;
                self.grid.move_cursor_relative(0, -n);
            }
            'E' => {
                // Cursor Next Line (CNL)
                let n = first_param(1) as i32;
                self.grid.move_cursor_relative(n, 0);
                self.grid.carriage_return();
            }
            'F' => {
                // Cursor Previous Line (CPL)
                let n = first_param(1) as i32;
                self.grid.move_cursor_relative(-n, 0);
                self.grid.carriage_return();
            }
            'G' | '`' => {
                // CHA / HPA - Cursor Horizontal Absolute (1-indexed)
                let col = if first_param(1) > 0 {
                    first_param(1) - 1
                } else {
                    0
                } as usize;
                self.grid.move_cursor(self.grid.cursor_y, col);
            }
            'd' => {
                // VPA - Line Position Absolute (1-indexed)
                let row = if first_param(1) > 0 {
                    first_param(1) - 1
                } else {
                    0
                } as usize;
                self.grid.move_cursor(row, self.grid.cursor_x);
            }
            'H' | 'f' => {
                // Cursor Position (CUP / HVP) (1-indexed)
                let row = if param_list.first().copied().unwrap_or(1) > 0 {
                    param_list.first().copied().unwrap_or(1) - 1
                } else {
                    0
                } as usize;

                let col = if param_list.get(1).copied().unwrap_or(1) > 0 {
                    param_list.get(1).copied().unwrap_or(1) - 1
                } else {
                    0
                } as usize;

                self.grid.move_cursor(row, col);
            }
            'J' => {
                // Erase in Display (ED)
                let mode = param_list.first().copied().unwrap_or(0) as usize;
                self.grid.erase_in_display(mode);
            }
            'K' => {
                // Erase in Line (EL)
                let mode = param_list.first().copied().unwrap_or(0) as usize;
                self.grid.erase_in_line(mode);
            }
            'L' => {
                // Insert Line (IL)
                let n = first_param(1) as usize;
                self.grid.scroll_down(n);
            }
            'M' => {
                // Delete Line (DL)
                let n = first_param(1) as usize;
                self.grid.scroll_up(n);
            }
            'X' => {
                // Erase Character (ECH)
                let n = first_param(1) as usize;
                self.grid.erase_characters(n);
            }
            'm' => {
                // Select Graphic Rendition (SGR)
                self.grid.apply_sgr(&param_list);
            }
            'r' => {
                // Set Scroll Margins
                let top = if param_list.first().copied().unwrap_or(1) > 0 {
                    param_list.first().copied().unwrap_or(1) - 1
                } else {
                    0
                } as usize;

                let bottom = if param_list.get(1).copied().unwrap_or(self.grid.rows as i64) > 0 {
                    param_list.get(1).copied().unwrap_or(self.grid.rows as i64) - 1
                } else {
                    self.grid.rows.saturating_sub(1) as i64
                } as usize;

                self.grid.set_scroll_margins(top, bottom);
            }
            's' => {
                // Save Cursor
                self.grid.save_cursor();
            }
            'u' => {
                // Restore Cursor
                self.grid.restore_cursor();
            }
            'h' => {
                // Set Mode
                if is_private {
                    for &p in param_list {
                        match p {
                            25 => self.grid.is_cursor_visible = true,
                            47 | 1049 => self.grid.use_alternate_screen(true),
                            _ => {}
                        }
                    }
                }
            }
            'l' => {
                // Reset Mode
                if is_private {
                    for &p in param_list {
                        match p {
                            25 => self.grid.is_cursor_visible = false,
                            47 | 1049 => self.grid.use_alternate_screen(false),
                            _ => {}
                        }
                    }
                }
            }
            _ => {}
        }
    }

    fn esc_dispatch(&mut self, _intermediates: &[u8], _ignore: bool, byte: u8) {
        match byte {
            b'7' => self.grid.save_cursor(),
            b'8' => self.grid.restore_cursor(),
            b'M' => self.grid.move_cursor_relative(-1, 0),
            b'E' => {
                self.grid.carriage_return();
                self.grid.new_line();
            }
            _ => {}
        }
    }

    fn osc_dispatch(&mut self, _params: &[&[u8]], _bell_terminated: bool) {}
}
