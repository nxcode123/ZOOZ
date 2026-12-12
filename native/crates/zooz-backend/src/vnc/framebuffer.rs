use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, RwLock};

#[derive(Debug, Clone)]
struct FramebufferBuffer {
    width: u32,
    height: u32,
    pixels: Vec<u8>,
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
            })),
            dirty: Arc::new(AtomicBool::new(true)),
        }
    }

    pub fn is_dirty(&self) -> bool {
        self.dirty.load(Ordering::Acquire)
    }

    pub fn set_dirty(&self) {
        self.dirty.store(true, Ordering::Release);
    }

    pub fn clear_dirty(&self) {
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

            let stride = draw_w as usize * 4;
            let pixels_len = guard.pixels.len();

            for row in 0..draw_h {
                let sy = src_y + row;
                let dy = ry + row;
                let src_off = (sy * fb_w + src_x) as usize * 4;
                let dst_off = (dy * fb_w + rx) as usize * 4;

                if src_off + stride <= pixels_len && dst_off + stride <= pixels_len {
                    let mut row_buf = vec![0u8; stride];
                    row_buf.copy_from_slice(&guard.pixels[src_off..src_off + stride]);
                    for i in (3..row_buf.len()).step_by(4) {
                        row_buf[i] = 255;
                    }
                    guard.pixels[dst_off..dst_off + stride].copy_from_slice(&row_buf);
                }
            }
            self.dirty.store(true, Ordering::Release);
        }
    }

    pub fn copy_to_buffer(&self, dest: &mut [u8]) -> Result<bool, String> {
        if !self.dirty.load(Ordering::Acquire) {
            return Ok(false);
        }

        if let Ok(guard) = self.inner.read() {
            let req_len = guard.pixels.len();
            if dest.len() < req_len {
                return Err(format!(
                    "Target buffer size {} is smaller than required {}",
                    dest.len(),
                    req_len
                ));
            }

            dest[..req_len].copy_from_slice(&guard.pixels[..req_len]);
            self.dirty.store(false, Ordering::Release);
            Ok(true)
        } else {
            Err("Failed to acquire read lock on framebuffer".to_string())
        }
    }
}
