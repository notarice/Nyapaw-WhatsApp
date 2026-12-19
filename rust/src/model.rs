use serde::{Deserialize, Serialize};
use std::cmp::Ordering;
use std::path::PathBuf;

/// Media family derived from a discovered WhatsApp folder. The folder name is
/// the category identity; this kind only drives ordering and UI behaviour.
#[derive(Clone, Copy, Debug, Serialize, Deserialize, PartialEq, Eq, Hash)]
#[serde(rename_all = "snake_case")]
pub enum CategoryKind {
    Images,
    Videos,
    Audio,
    Documents,
    Stickers,
    Statuses,
    AnimatedGifs,
    VoiceNotes,
    VideoNotes,
    AiMedia,
    BackupExcludedStickers,
    ProfilePhotos,
    Other,
}

impl CategoryKind {
    /// Known files first, in the familiar order used by the app, with unknown
    /// WhatsApp folders after them. The exact numeric values are not persisted.
    pub fn rank(self) -> u8 {
        match self {
            CategoryKind::Images => 0,
            CategoryKind::ProfilePhotos => 1,
            CategoryKind::Videos => 2,
            CategoryKind::VideoNotes => 3,
            CategoryKind::Audio => 4,
            CategoryKind::VoiceNotes => 5,
            CategoryKind::Documents => 6,
            CategoryKind::Stickers => 7,
            CategoryKind::BackupExcludedStickers => 8,
            CategoryKind::Statuses => 9,
            CategoryKind::AnimatedGifs => 10,
            CategoryKind::AiMedia => 11,
            CategoryKind::Other => 12,
        }
    }
}

/// Metadata for one dynamic media folder. `key` is the original folder name
/// from the WhatsApp Media tree and stays the stable identifier passed to JNI.
/// `label` is the display name with the `WhatsApp ` prefix removed.
#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq, Hash)]
#[serde(rename_all = "camelCase")]
pub struct CategoryInfo {
    pub key: String,
    pub label: String,
    pub kind: CategoryKind,
}

impl CategoryInfo {
    pub fn compare(&self, other: &Self) -> Ordering {
        self.kind
            .rank()
            .cmp(&other.kind.rank())
            .then_with(|| self.label.to_lowercase().cmp(&other.label.to_lowercase()))
            .then_with(|| self.key.cmp(&other.key))
    }
}

/// WhatsApp stores sent media beneath a nested `Sent` directory, while media
/// received from other people sits directly in the category folder.
#[derive(Clone, Copy, Debug, Serialize, Deserialize, PartialEq, Eq, Hash)]
#[serde(rename_all = "lowercase")]
pub enum MediaDirection {
    Sent,
    Received,
}

impl MediaDirection {
    pub fn key(self) -> &'static str {
        match self {
            MediaDirection::Sent => "sent",
            MediaDirection::Received => "received",
        }
    }

    pub fn from_key(key: &str) -> Option<Self> {
        match key.to_ascii_lowercase().as_str() {
            "sent" => Some(MediaDirection::Sent),
            "received" => Some(MediaDirection::Received),
            _ => None,
        }
    }
}

#[derive(Clone, Debug)]
pub struct DirectSource {
    pub path: PathBuf,
    pub root: PathBuf,
}

#[derive(Clone, Debug)]
pub enum ItemSource {
    Direct(DirectSource),
    Saf { uri: String },
}

/// The engine's authoritative record for one scanned media file.
#[derive(Clone, Debug)]
pub struct Item {
    pub id: String,
    pub name: String,
    pub category: CategoryInfo,
    pub direction: MediaDirection,
    pub size: u64,
    pub modified: u64,
    pub mime: String,
    pub source: ItemSource,
    /// A protected file is kept. The UI checkbox means "select this file for
    /// deletion", so the UI shows `!protected`. Protection is cleared only by
    /// explicit selection; new scans start with every file protected.
    pub protected: bool,
}

impl Item {
    pub fn view(&self) -> ItemView {
        match &self.source {
            ItemSource::Direct(direct) => ItemView {
                id: self.id.clone(),
                name: self.name.clone(),
                category: self.category.key.clone(),
                category_label: self.category.label.clone(),
                category_kind: self.category.kind,
                direction: self.direction,
                size: self.size,
                modified: self.modified,
                mime: self.mime.clone(),
                source: "direct".to_owned(),
                path: Some(direct.path.to_string_lossy().into_owned()),
                uri: None,
                protected: self.protected,
            },
            ItemSource::Saf { uri } => ItemView {
                id: self.id.clone(),
                name: self.name.clone(),
                category: self.category.key.clone(),
                category_label: self.category.label.clone(),
                category_kind: self.category.kind,
                direction: self.direction,
                size: self.size,
                modified: self.modified,
                mime: self.mime.clone(),
                source: "saf".to_owned(),
                path: None,
                uri: Some(uri.clone()),
                protected: self.protected,
            },
        }
    }
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ItemView {
    pub id: String,
    pub name: String,
    /// Original WhatsApp folder name, e.g. `WhatsApp Backup Excluded Stickers`.
    pub category: String,
    /// English display label with the `WhatsApp ` prefix removed.
    pub category_label: String,
    pub category_kind: CategoryKind,
    pub direction: MediaDirection,
    pub size: u64,
    pub modified: u64,
    pub mime: String,
    /// "direct" or "saf".
    pub source: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub path: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub uri: Option<String>,
    pub protected: bool,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CategorySummary {
    /// Original WhatsApp folder name.
    pub category: String,
    /// English display label with the `WhatsApp ` prefix removed.
    pub category_label: String,
    pub category_kind: CategoryKind,
    pub count: usize,
    pub bytes: u64,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Snapshot {
    pub ok: bool,
    pub session_id: u64,
    pub items: Vec<ItemView>,
    pub categories: Vec<CategorySummary>,
    pub total_count: usize,
    pub total_bytes: u64,
    pub protected_count: usize,
    pub protected_bytes: u64,
    pub candidate_count: usize,
    pub candidate_bytes: u64,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CleanupPlan {
    pub ok: bool,
    pub candidates: Vec<ItemView>,
    pub candidate_count: usize,
    pub candidate_bytes: u64,
    pub protected_count: usize,
    pub protected_bytes: u64,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeleteFailure {
    pub id: String,
    pub message: String,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DirectDeleteResult {
    pub ok: bool,
    pub deleted: Vec<String>,
    pub failed: Vec<DeleteFailure>,
    pub freed_bytes: u64,
    pub deleted_count: usize,
}

/// Manifest emitted by the Android Storage Access Framework layer. The Rust
/// engine still applies all allow-listing and categorisation rules itself.
#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ManifestEntry {
    pub uri: String,
    pub name: String,
    pub relative_path: String,
    #[serde(default)]
    pub size: u64,
    #[serde(default)]
    pub modified: u64,
    #[serde(default)]
    pub mime: Option<String>,
}
