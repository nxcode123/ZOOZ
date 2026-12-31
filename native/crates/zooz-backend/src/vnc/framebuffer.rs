use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, RwLock};

#[derive(Debug, Clone)]
struct FramebufferBuffer {
    width: u32,
    height: u32,
    pixels: Vec<u8>,
    dirty_rect: Option<(u32, u32, u32, u32)>, // (min_x, min_y, max_x_excl, max_y_excl)
}

impl FramebufferBuffer {
    fn mark_dirty(&mut self, x: u32, y: u32, w: u32, h: u32) {
        if w == 0 || h == 0 || self.width == 0 || self.height == 0 {
            return;
        }
        if x >= self.width || y >= self.height {
            return;
        }

        let min_x = x.min(self.width);
        let min_y = y.min(self.height);
        let max_x = x.saturating_add(w).min(self.width);
        let max_y = y.saturating_add(h).min(self.height);

        if min_x >= max_x || min_y >= max_y {
            return;
        }

        match self.dirty_rect {
            Some((u_min_x, u_min_y, u_max_x, u_max_y)) => {
                self.dirty_rect = Some((
                    u_min_x.min(min_x),
                    u_min_y.min(min_y),
                    u_max_x.max(max_x),
                    u_max_y.max(max_y),
                ));
            }
            None => {
                self.dirty_rect = Some((min_x, min_y, max_x, max_y));
            }
        }
    }
}

#[derive(Clone)]
pub struct VncFramebuffer {
    inner: Arc<RwLock<FramebufferBuffer>>,
    dirty: Arc<AtomicBool>,
}

impl VncFramebuffer {
    pub fn new(width: u32, height: u32) -> Self {
        let size = (width as usize)
            .checked_mul(height as usize)
            .and_then(|p| p.checked_mul(4))
            .unwrap_or(0);

        let mut pixels = vec![0u8; size];
        for i in (3..size).step_by(4) {
            pixels[i] = 255;
        }

        Self {
            inner: Arc::new(RwLock::new(FramebufferBuffer {
                width,
                height,
                pixels,
                dirty_rect: Some((0, 0, width, height)),
            })),
            dirty: Arc::new(AtomicBool::new(true)),
        }
    }

    pub fn is_dirty(&self) -> bool {
        self.dirty.load(Ordering::Acquire)
    }

    pub fn set_dirty(&self) {
        if let Ok(mut guard) = self.inner.write() {
            let w = guard.width;
            let h = guard.height;
            guard.mark_dirty(0, 0, w, h);
        }
        self.dirty.store(true, Ordering::Release);
    }

    pub fn clear_dirty(&self) {
        if let Ok(mut guard) = self.inner.write() {
            guard.dirty_rect = None;
        }
        self.dirty.store(false, Ordering::Release);
    }

    pub fn resolution(&self) -> (u32, u32) {
        if let Ok(guard) = self.inner.read() {
            (guard.width, guard.height)
        } else {
            (0, 0)
        }
    }

    pub fn resize(&self, new_width: u32, new_height: u32) {
        if new_width == 0 || new_height == 0 {
            return;
        }

        if let Ok(mut guard) = self.inner.write() {
            if guard.width == new_width && guard.height == new_height {
                return;
            }

            guard.width = new_width;
            guard.height = new_height;

            let new_size = (new_width as usize)
                .checked_mul(new_height as usize)
                .and_then(|p| p.checked_mul(4))
                .unwrap_or(0);

            let mut new_pixels = vec![0u8; new_size];
            for i in (3..new_size).step_by(4) {
                new_pixels[i] = 255;
            }

            guard.pixels = new_pixels;
            guard.dirty_rect = Some((0, 0, new_width, new_height));
            self.dirty.store(true, Ordering::Release);
        }
    }

    pub fn update_rect(&self, rx: u32, ry: u32, rw: u32, rh: u32, rgba_data: &[u8]) {
        if let Ok(mut guard) = self.inner.write() {
            let fb_w = guard.width;
            let fb_h = guard.height;

            if rx >= fb_w || ry >= fb_h {
                return;
            }

            let draw_w = rw.min(fb_w - rx);
            let draw_h = rh.min(fb_h - ry);

            if draw_w == 0 || draw_h == 0 {
                return;
            }

            for row in 0..draw_h {
                let src_offset = row as usize * rw as usize * 4;
                let dst_y = ry + row;
                let dst_offset = (dst_y * fb_w + rx) as usize * 4;

                let src_end = src_offset + (draw_w as usize * 4);
                let dst_end = dst_offset + (draw_w as usize * 4);

                if src_end <= rgba_data.len() && dst_end <= guard.pixels.len() {
                    let slice = &mut guard.pixels[dst_offset..dst_end];
                    slice.copy_from_slice(&rgba_data[src_offset..src_end]);
                    for i in (3..slice.len()).step_by(4) {
                        slice[i] = 255;
                    }
                }
            }
            guard.mark_dirty(rx, ry, draw_w, draw_h);
            self.dirty.store(true, Ordering::Release);
        }
    }

    pub fn copy_rect(&self, src_x: u32, src_y: u32, rx: u32, ry: u32, rw: u32, rh: u32) {
        if let Ok(mut guard) = self.inner.write() {
            let fb_w = guard.width;
            let fb_h = guard.height;

            if src_x >= fb_w || src_y >= fb_h || rx >= fb_w || ry >= fb_h {
                return;
            }

            let draw_w = rw.min(fb_w - rx).min(fb_w - src_x);
            let draw_h = rh.min(fb_h - ry).min(fb_h - src_y);

            if draw_w == 0 || draw_h == 0 {
                return;
            }

            let stride = draw_w as usize * 4;
            let pixels_len = guard.pixels.len();

            for row in 0..draw_h {
                let sy = src_y + row;
                let dy = ry + row;
                let src_off = (sy * fb_w + src_x) as usize * 4;
                let dst_off = (dy * fb_w + rx) as usize * 4;

                if src_off + stride <= pixels_len && dst_off + stride <= pixels_len {
                    guard.pixels.copy_within(src_off..src_off + stride, dst_off);
                }
            }
            guard.mark_dirty(rx, ry, draw_w, draw_h);
            self.dirty.store(true, Ordering::Release);
        }
    }

    pub fn copy_to_buffer(&self, dest: &mut [u8]) -> Result<bool, String> {
        if !self.dirty.load(Ordering::Acquire) {
            return Ok(false);
        }

        if let Ok(mut guard) = self.inner.write() {
            let req_len = guard.pixels.len();
            if dest.len() < req_len {
                return Err(format!(
                    "Target buffer size {} is smaller than required {}",
                    dest.len(),
                    req_len
                ));
            }

            dest[..req_len].copy_from_slice(&guard.pixels[..req_len]);
            guard.dirty_rect = None;
            self.dirty.store(false, Ordering::Release);
            Ok(true)
        } else {
            Err("Failed to acquire write lock on framebuffer".to_string())
        }
    }

    pub fn copy_dirty_rect_rgba(&self, out: &mut [u8]) -> Option<(u32, u32, u32, u32)> {
        if !self.dirty.load(Ordering::Acquire) {
            return None;
        }

        if let Ok(mut guard) = self.inner.write() {
            let (min_x, min_y, max_x, max_y) = guard.dirty_rect?;
            let w = max_x.saturating_sub(min_x);
            let h = max_y.saturating_sub(min_y);

            if w == 0 || h == 0 || guard.width == 0 || guard.height == 0 {
                guard.dirty_rect = None;
                self.dirty.store(false, Ordering::Release);
                return None;
            }

            let screen_area = (guard.width as u64) * (guard.height as u64);
            let dirty_area = (w as u64) * (h as u64);

            let result_rect = if dirty_area * 100 > screen_area * 70 {
                let full_len = (guard.width as usize) * (guard.height as usize) * 4;
                if out.len() < full_len {
                    return None;
                }
                out[..full_len].copy_from_slice(&guard.pixels[..full_len]);
                (0, 0, guard.width, guard.height)
            } else {
                let req_len = (w as usize) * (h as usize) * 4;
                if out.len() < req_len {
                    return None;
                }
                let mut out_offset = 0;
                let row_bytes = (w as usize) * 4;
                let fb_w = guard.width as usize;
                for row in 0..(h as usize) {
                    let src_y = (min_y as usize) + row;
                    let src_offset = (src_y * fb_w + (min_x as usize)) * 4;
                    out[out_offset..out_offset + row_bytes]
                        .copy_from_slice(&guard.pixels[src_offset..src_offset + row_bytes]);
                    out_offset += row_bytes;
                }
                (min_x, min_y, w, h)
            };

            guard.dirty_rect = None;
            self.dirty.store(false, Ordering::Release);
            Some(result_rect)
        } else {
            None
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_mark_dirty_union() {
        let fb = VncFramebuffer::new(100, 100);
        fb.clear_dirty();
        assert!(!fb.is_dirty());

        fb.update_rect(10, 10, 20, 20, &vec![255u8; 20 * 20 * 4]);
        fb.update_rect(50, 50, 20, 20, &vec![255u8; 20 * 20 * 4]);

        let mut out = vec![0u8; 100 * 100 * 4];
        let rect = fb.copy_dirty_rect_rgba(&mut out);
        // Union of (10,10,30,30) and (50,50,70,70) -> min=(10,10), max=(70,70) -> w=60, h=60
        assert_eq!(rect, Some((10, 10, 60, 60)));
    }

    #[test]
    fn test_mark_dirty_clamping() {
        let fb = VncFramebuffer::new(100, 100);
        fb.clear_dirty();

        fb.update_rect(80, 80, 50, 50, &vec![255u8; 50 * 50 * 4]);

        let mut out = vec![0u8; 100 * 100 * 4];
        let rect = fb.copy_dirty_rect_rgba(&mut out);
        // Clamped to screen bounds 100x100 -> min=(80,80), max=(100,100) -> w=20, h=20
        assert_eq!(rect, Some((80, 80, 20, 20)));
    }

    #[test]
    fn test_copy_dirty_rect_full_frame_fallback() {
        let fb = VncFramebuffer::new(100, 100); // 10,000 pixels
        fb.clear_dirty();

        // 90x90 = 8,100 pixels (81% of screen area > 70%)
        fb.update_rect(0, 0, 90, 90, &vec![255u8; 90 * 90 * 4]);

        let mut out = vec![0u8; 100 * 100 * 4];
        let rect = fb.copy_dirty_rect_rgba(&mut out);
        // Fallback to full frame (0, 0, 100, 100)
        assert_eq!(rect, Some((0, 0, 100, 100)));
    }

    #[test]
    fn test_copy_dirty_rect_partial_and_reset() {
        let fb = VncFramebuffer::new(100, 100);
        fb.clear_dirty();

        // 10x10 = 100 pixels (1% <= 70%)
        fb.update_rect(10, 10, 10, 10, &vec![255u8; 10 * 10 * 4]);
        assert!(fb.is_dirty());

        let mut out = vec![0u8; 100 * 100 * 4];
        let rect = fb.copy_dirty_rect_rgba(&mut out);
        assert_eq!(rect, Some((10, 10, 10, 10)));

        // Reset check: subsequent call returns None
        assert!(!fb.is_dirty());
        let second_rect = fb.copy_dirty_rect_rgba(&mut out);
        assert_eq!(second_rect, None);
    }
}
