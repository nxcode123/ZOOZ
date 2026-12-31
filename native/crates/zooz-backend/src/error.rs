use thiserror::Error;

#[derive(Error, Debug)]
pub enum ZoozError {
    #[error("I/O error: {0}")]
    Io(#[from] std::io::Error),

    #[error("Serialization error: {0}")]
    Serialization(#[from] serde_json::Error),

    #[cfg(unix)]
    #[error("Nix error: {0}")]
    Nix(#[from] nix::Error),

    #[error("Archive error: {0}")]
    Archive(String),

    #[error("Proot error: {0}")]
    Proot(String),

    #[error("Session error: {0}")]
    Session(String),

    #[error("General error: {0}")]
    General(String),
}

pub type Result<T> = std::result::Result<T, ZoozError>;
