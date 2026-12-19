use crate::model::{CategoryInfo, CategoryKind, MediaDirection};

/// Folders that are never scanned. WhatsApp chat databases, account state and
/// backups live outside the media allow-list, but these guards make the rule
/// explicit even if a caller provides a wider tree. `wallpaper`, `wallpapers`
/// and `.links` are not media categories and must stay out of the sweep.
const BLOCKED_DIRS: &[&str] = &[
    "databases",
    "database",
    "backups",
    "backup",
    "cache",
    "caches",
    "tmp",
    "temp",
    "trash",
    ".trash",
    "thumbnails",
    ".thumbnails",
    "wallpaper",
    "wallpapers",
    ".links",
];

/// Account and chat artefacts that must never be considered media, even if a
/// filename extension happens to collide with a supported type.
fn is_blocked_file_name(file_name: &str) -> bool {
    let lower = file_name.to_ascii_lowercase();
    lower == "wa.db"
        || lower.starts_with("msgstore")
        || lower.starts_with("msgstore.db")
        || lower.starts_with("chatstorage")
        || lower.ends_with(".db.crypt")
        || lower.ends_with(".db.crypt1")
        || lower.ends_with(".db.crypt2")
        || lower.ends_with(".db.crypt3")
        || lower.ends_with(".db.crypt4")
        || lower.ends_with(".db.crypt5")
        || lower.ends_with(".db.crypt6")
        || lower.ends_with(".db.crypt7")
        || lower.ends_with(".db.crypt8")
        || lower.ends_with(".db.crypt9")
        || lower.ends_with(".db.crypt10")
        || lower.ends_with(".db.crypt11")
        || lower.ends_with(".db.crypt12")
        || lower.ends_with(".db.crypt13")
        || lower.ends_with(".db.crypt14")
        || lower.ends_with(".db.crypt15")
}

/// WhatsApp puts media the user sent into a nested `Sent` folder and leaves
/// media received from contacts directly in the category folder. This is the
/// only reliable direction signal available in the external media tree.
pub fn direction_for_path(relative_path: &str) -> MediaDirection {
    let lower = relative_path.replace('\\', "/").to_ascii_lowercase();
    let sent = lower
        .split('/')
        .map(str::trim)
        .any(|segment| segment.trim_start_matches('.') == "sent");
    if sent {
        MediaDirection::Sent
    } else {
        MediaDirection::Received
    }
}

pub fn is_blocked_dir_name(name: &str) -> bool {
    let lower = name.to_ascii_lowercase();
    BLOCKED_DIRS.iter().any(|blocked| *blocked == lower)
}

fn is_blocked_segment(segment: &str) -> bool {
    let lower = segment.to_ascii_lowercase();
    BLOCKED_DIRS.iter().any(|blocked| *blocked == lower)
}

pub fn extension_lower(file_name: &str) -> Option<String> {
    let dot = file_name.rfind('.')?;
    let ext = file_name[dot + 1..].to_ascii_lowercase();
    if ext.is_empty() || ext.len() > 12 || ext.contains(['/', '\\']) {
        return None;
    }
    Some(ext)
}

/// A supported media extension maps to a MIME type. Extensions only decide
/// whether a file is media and how it can be previewed; they never choose its
/// category. The containing WhatsApp folder is authoritative for that.
fn media_mime_for(ext: &str) -> Option<&'static str> {
    match ext {
        "jpg" | "jpeg" | "jfif" => Some("image/jpeg"),
        "png" => Some("image/png"),
        "webp" => Some("image/webp"),
        "heic" => Some("image/heic"),
        "heif" => Some("image/heif"),
        "bmp" => Some("image/bmp"),
        "gif" => Some("image/gif"),
        "svg" => Some("image/svg+xml"),
        "ico" => Some("image/x-icon"),
        "mp4" => Some("video/mp4"),
        "3gp" | "3gpp" => Some("video/3gpp"),
        "mkv" => Some("video/x-matroska"),
        "webm" => Some("video/webm"),
        "mov" => Some("video/quicktime"),
        "m4v" => Some("video/x-m4v"),
        "avi" => Some("video/x-msvideo"),
        "mpeg" | "mpg" => Some("video/mpeg"),
        "ts" => Some("video/mp2t"),
        "opus" | "ogg" | "oga" => Some("audio/ogg"),
        "mp3" => Some("audio/mpeg"),
        "m4a" => Some("audio/mp4"),
        "aac" => Some("audio/aac"),
        "amr" => Some("audio/amr"),
        "wav" => Some("audio/wav"),
        "flac" => Some("audio/flac"),
        "aiff" => Some("audio/aiff"),
        "pdf" => Some("application/pdf"),
        "doc" => Some("application/msword"),
        "docx" => Some("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        "xls" => Some("application/vnd.ms-excel"),
        "xlsx" => Some("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
        "ppt" => Some("application/vnd.ms-powerpoint"),
        "pptx" => Some("application/vnd.openxmlformats-officedocument.presentationml.presentation"),
        "txt" => Some("text/plain"),
        "csv" => Some("text/csv"),
        "rtf" => Some("application/rtf"),
        "odt" => Some("application/vnd.oasis.opendocument.text"),
        "ods" => Some("application/vnd.oasis.opendocument.spreadsheet"),
        "odp" => Some("application/vnd.oasis.opendocument.presentation"),
        "epub" => Some("application/epub+zip"),
        "zip" => Some("application/zip"),
        "rar" => Some("application/vnd.rar"),
        "7z" => Some("application/x-7z-compressed"),
        "tar" => Some("application/x-tar"),
        "gz" => Some("application/gzip"),
        "bz2" => Some("application/x-bzip2"),
        "xz" => Some("application/x-xz"),
        "ics" => Some("text/calendar"),
        "vcf" => Some("text/vcard"),
        _ => None,
    }
}

/// Validate a file name as supported media and return its MIME type. This is
/// the single extension allow-list used by both direct and SAF scans.
pub fn media_mime_for_file(file_name: &str) -> Option<&'static str> {
    if file_name.is_empty()
        || file_name.starts_with('.')
        || file_name.contains(['/', '\\', '\0'])
        || is_blocked_file_name(file_name)
    {
        return None;
    }
    let ext = extension_lower(file_name)?;
    media_mime_for(&ext)
}

/// Build a category from an original WhatsApp folder name.
///
/// Only folders named `WhatsApp *` and the special `.Statuses` folder are
/// categories. `WhatsApp Business` is a container, not a media folder. The
/// original folder name is kept as the key; the label strips the prefix (and
/// normalizes a few WhatsApp names such as `WhatsApp Video`).
pub fn category_info_for_folder(name: &str) -> Option<CategoryInfo> {
    let lower = name.to_ascii_lowercase();
    if lower == ".statuses" {
        return Some(CategoryInfo {
            key: name.to_owned(),
            label: "Statuses".to_owned(),
            kind: CategoryKind::Statuses,
        });
    }
    if lower == "whatsapp business" || !lower.starts_with("whatsapp ") {
        return None;
    }

    let prefix_len = "whatsapp ".len();
    let suffix = name.get(prefix_len..)?.trim();
    if suffix.is_empty() {
        return None;
    }

    let suffix_lower = suffix.to_ascii_lowercase();
    let (label, kind) = match suffix_lower.as_str() {
        "images" | "image" => ("Images", CategoryKind::Images),
        "profile photos" | "profile photo" => ("Profile Photos", CategoryKind::ProfilePhotos),
        "videos" | "video" => ("Videos", CategoryKind::Videos),
        "video notes" | "video note" => ("Video Notes", CategoryKind::VideoNotes),
        "audio" => ("Audio", CategoryKind::Audio),
        "voice notes" | "voice note" => ("Voice Notes", CategoryKind::VoiceNotes),
        "documents" | "document" => ("Documents", CategoryKind::Documents),
        "stickers" | "sticker" => ("Stickers", CategoryKind::Stickers),
        "backup excluded stickers" | "backup excluded sticker" => {
            ("Backup Excluded Stickers", CategoryKind::BackupExcludedStickers)
        }
        "statuses" | "status" | "status updates" => ("Statuses", CategoryKind::Statuses),
        "animated gifs" | "animated gif" => ("Animated GIFs", CategoryKind::AnimatedGifs),
        "ai media" => ("AI Media", CategoryKind::AiMedia),
        _ => (suffix, CategoryKind::Other),
    };

    Some(CategoryInfo {
        key: name.to_owned(),
        label: label.to_owned(),
        kind,
    })
}

fn path_segments(path: &str) -> Vec<&str> {
    path.split('/')
        .filter(|segment| !segment.is_empty())
        .collect()
}

/// Find the category folder in an Android path. WhatsApp media folders sit
/// directly below a `Media` directory. A selected category folder may also be
/// represented without the `Media` ancestor (its first segment is the folder).
fn category_segment<'a>(segments: &[&'a str]) -> Option<(usize, &'a str)> {
    let mut saw_media = false;
    for (index, segment) in segments.iter().enumerate() {
        if segment.eq_ignore_ascii_case("media") {
            saw_media = true;
            if let Some(next) = segments.get(index + 1) {
                if category_info_for_folder(next).is_some() {
                    return Some((index + 1, *next));
                }
            }
        }
    }
    if !saw_media {
        if let Some(first) = segments.first() {
            if category_info_for_folder(first).is_some() {
                return Some((0, *first));
            }
        }
    }
    None
}

fn segments_are_safe(segments: &[&str], category_index: usize, category: &str) -> bool {
    if segments.iter().any(|segment| *segment == ".." || *segment == ".") {
        return false;
    }
    if segments.iter().any(|segment| is_blocked_segment(segment)) {
        return false;
    }
    for (index, segment) in segments.iter().enumerate() {
        if segment.starts_with('.') {
            let is_category_statuses =
                index == category_index && category.eq_ignore_ascii_case(".statuses");
            if !is_category_statuses {
                return false;
            }
        }
    }
    true
}

/// Classify a media file from the WhatsApp folder that contains it.
///
/// `relative_path` should point inside a WhatsApp Media tree. The folder name
/// (the first folder below `Media`, or the first segment when a category folder
/// itself was selected) wins over the extension. Extensions only filter and
/// type the file.
pub fn classify(relative_path: &str, file_name: &str) -> Option<(CategoryInfo, &'static str)> {
    let mime = media_mime_for_file(file_name)?;
    let normalized = relative_path.replace('\\', "/");
    let segments = path_segments(&normalized);
    if segments.is_empty() {
        return None;
    }

    let (category_index, category_segment) = category_segment(&segments)?;
    let category = category_info_for_folder(category_segment)?;
    if !segments_are_safe(&segments, category_index, category_segment) {
        return None;
    }
    Some((category, mime))
}

/// Storage Access Framework scanning is restricted to WhatsApp media-shaped
/// paths. The Android caller filters folders before enumerating, and this is
/// the final guard inside the Rust core.
pub fn saf_relative_path_allowed(relative_path: &str) -> bool {
    let normalized = relative_path.replace('\\', "/");
    let segments = path_segments(&normalized);
    if segments.is_empty() {
        return false;
    }
    let Some((category_index, category_segment)) = category_segment(&segments) else {
        return false;
    };
    segments_are_safe(&segments, category_index, category_segment)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn category(relative_path: &str, file_name: &str) -> Option<CategoryInfo> {
        classify(relative_path, file_name).map(|(category, _)| category)
    }

    #[test]
    fn classifies_dynamic_whatsapp_folders() {
        let images = category("Media/WhatsApp Images/a.jpg", "a.jpg").unwrap();
        assert_eq!(images.key, "WhatsApp Images");
        assert_eq!(images.label, "Images");
        assert_eq!(images.kind, CategoryKind::Images);

        let videos = category("Media/WhatsApp Video/a.mp4", "a.mp4").unwrap();
        assert_eq!(videos.key, "WhatsApp Video");
        assert_eq!(videos.label, "Videos");
        assert_eq!(videos.kind, CategoryKind::Videos);

        let audio = category("Media/WhatsApp Audio/a.opus", "a.opus").unwrap();
        assert_eq!(audio.key, "WhatsApp Audio");
        assert_eq!(audio.label, "Audio");
        assert_eq!(audio.kind, CategoryKind::Audio);

        let documents = category("Media/WhatsApp Documents/a.pdf", "a.pdf").unwrap();
        assert_eq!(documents.key, "WhatsApp Documents");
        assert_eq!(documents.label, "Documents");
        assert_eq!(documents.kind, CategoryKind::Documents);

        let stickers = category("Media/WhatsApp Stickers/a.webp", "a.webp").unwrap();
        assert_eq!(stickers.key, "WhatsApp Stickers");
        assert_eq!(stickers.label, "Stickers");
        assert_eq!(stickers.kind, CategoryKind::Stickers);

        let backup_stickers =
            category("Media/WhatsApp Backup Excluded Stickers/a.webp", "a.webp").unwrap();
        assert_eq!(backup_stickers.key, "WhatsApp Backup Excluded Stickers");
        assert_eq!(backup_stickers.label, "Backup Excluded Stickers");
        assert_eq!(backup_stickers.kind, CategoryKind::BackupExcludedStickers);

        let gifs = category("Media/WhatsApp Animated Gifs/a.gif", "a.gif").unwrap();
        assert_eq!(gifs.key, "WhatsApp Animated Gifs");
        assert_eq!(gifs.label, "Animated GIFs");
        assert_eq!(gifs.kind, CategoryKind::AnimatedGifs);

        let ai_media = category("Media/WhatsApp AI Media/a.mp4", "a.mp4").unwrap();
        assert_eq!(ai_media.key, "WhatsApp AI Media");
        assert_eq!(ai_media.label, "AI Media");
        assert_eq!(ai_media.kind, CategoryKind::AiMedia);

        let video_notes = category("Media/WhatsApp Video Notes/a.mp4", "a.mp4").unwrap();
        assert_eq!(video_notes.key, "WhatsApp Video Notes");
        assert_eq!(video_notes.label, "Video Notes");
        assert_eq!(video_notes.kind, CategoryKind::VideoNotes);

        let statuses = category("Media/.Statuses/status.jpg", "status.jpg").unwrap();
        assert_eq!(statuses.key, ".Statuses");
        assert_eq!(statuses.label, "Statuses");
        assert_eq!(statuses.kind, CategoryKind::Statuses);

        let unknown = category("Media/WhatsApp New Folder/a.webp", "a.webp").unwrap();
        assert_eq!(unknown.key, "WhatsApp New Folder");
        assert_eq!(unknown.label, "New Folder");
        assert_eq!(unknown.kind, CategoryKind::Other);
    }

    #[test]
    fn folder_wins_over_extension_and_content_type() {
        // PNG and WebP in the backup-excluded folder must stay in that folder
        // instead of falling through to Images or Stickers.
        assert_eq!(
            category(
                "Media/WhatsApp Backup Excluded Stickers/photo.png",
                "photo.png"
            )
            .unwrap()
            .key,
            "WhatsApp Backup Excluded Stickers"
        );
        assert_eq!(
            category(
                "Media/WhatsApp Backup Excluded Stickers/sticker.webp",
                "sticker.webp"
            )
            .unwrap()
            .key,
            "WhatsApp Backup Excluded Stickers"
        );
        assert_eq!(
            category("Media/WhatsApp Images/a.webp", "a.webp")
                .unwrap()
                .key,
            "WhatsApp Images"
        );
    }

    #[test]
    fn ignores_unrelated_and_legacy_folders() {
        assert!(category("Media/WallPaper/a.jpg", "a.jpg").is_none());
        assert!(category("Media/.Links/a.jpg", "a.jpg").is_none());
        assert!(category("Media/.hidden/a.jpg", "a.jpg").is_none());
        assert!(category("Media/Images/a.jpg", "a.jpg").is_none());
        assert!(category("Media/WhatsApp Images/.Links/a.jpg", "a.jpg").is_none());
    }

    #[test]
    fn ignores_whatsapp_business_container_as_category() {
        assert!(category("WhatsApp Business/a.jpg", "a.jpg").is_none());
        assert_eq!(
            category(
                "WhatsApp Business/Media/WhatsApp Images/a.jpg",
                "a.jpg"
            )
            .unwrap()
            .key,
            "WhatsApp Images"
        );
    }

    #[test]
    fn identifies_sent_media_by_folder() {
        assert_eq!(
            direction_for_path("Media/WhatsApp Images/Sent/a.jpg"),
            MediaDirection::Sent
        );
        assert_eq!(
            direction_for_path("Media/WhatsApp Images/a.jpg"),
            MediaDirection::Received
        );
        assert_eq!(
            direction_for_path("Media/WhatsApp Documents/SENT/a.pdf"),
            MediaDirection::Sent
        );
        assert_eq!(
            direction_for_path("Media/WhatsApp Video/a.mp4"),
            MediaDirection::Received
        );
    }

    #[test]
    fn refuses_databases_backups_and_unknown_files() {
        assert!(category("Media/Backups/WhatsApp Images/photo.jpg", "photo.jpg").is_none());
        assert!(category("Media/WhatsApp Images/msgstore.db", "msgstore.db").is_none());
        assert!(
            category(
                "Media/WhatsApp Images/msgstore.db.crypt14",
                "msgstore.db.crypt14"
            )
            .is_none()
        );
        assert!(category("Media/WhatsApp Images/random.bin", "random.bin").is_none());
        assert!(category("Media/WhatsApp Images/photo.unknown", "photo.unknown").is_none());
    }

    #[test]
    fn saf_paths_need_a_dynamic_whatsapp_folder() {
        assert!(saf_relative_path_allowed("Media/WhatsApp Images/a.jpg"));
        assert!(saf_relative_path_allowed(
            "Media/WhatsApp Backup Excluded Stickers/a.webp"
        ));
        assert!(saf_relative_path_allowed("Media/.Statuses/a.jpg"));
        assert!(saf_relative_path_allowed("WhatsApp Images/a.jpg"));
        assert!(!saf_relative_path_allowed("Media/WallPaper/a.jpg"));
        assert!(!saf_relative_path_allowed("Media/.Links/a.jpg"));
        assert!(!saf_relative_path_allowed("Media/Images/a.jpg"));
        assert!(!saf_relative_path_allowed("Databases/msgstore.db"));
        assert!(!saf_relative_path_allowed("Backups/WhatsApp Images/a.jpg"));
        assert!(!saf_relative_path_allowed("Downloads/a.jpg"));
        assert!(!saf_relative_path_allowed("../Media/WhatsApp Images/a.jpg"));
    }
}
