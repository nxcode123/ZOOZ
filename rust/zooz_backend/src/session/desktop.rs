use crate::error::Result;
use std::collections::HashMap;

#[derive(Debug, Clone)]
pub struct DesktopSessionConfig {
    pub display: String,
    pub width: u32,
    pub height: u32,
    pub depth: u32,
    pub sound_enabled: bool,
}

impl Default for DesktopSessionConfig {
    fn default() -> Self {
        Self {
            display: ":0".to_string(),
            width: 1280,
            height: 720,
            depth: 24,
            sound_enabled: true,
        }
    }
}

pub fn configure_desktop_environment(config: &DesktopSessionConfig) -> HashMap<String, String> {
    let mut envs = HashMap::new();

    envs.insert("DISPLAY".to_string(), config.display.clone());
    envs.insert("XDG_RUNTIME_DIR".to_string(), "/tmp".to_string());
    envs.insert("LANG".to_string(), "en_US.UTF-8".to_string());
    envs.insert("LC_ALL".to_string(), "en_US.UTF-8".to_string());
    envs.insert("TERM".to_string(), "xterm-256color".to_string());
    envs.insert("COLORTERM".to_string(), "truecolor".to_string());

    if config.sound_enabled {
        envs.insert("PULSE_SERVER".to_string(), "127.0.0.1:4713".to_string());
    }

    crate::jni_bridge::dispatch_diagnostic_log(
        "INFO",
        "Desktop",
        &format!("Configured desktop environment for display {}", config.display),
    );

    envs
}

pub fn start_desktop() -> Result<()> {
    crate::jni_bridge::dispatch_diagnostic_log(
        "INFO",
        "Desktop",
        "Desktop session environment helper initialized.",
    );
    Ok(())
}
