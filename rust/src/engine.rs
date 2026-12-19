use crate::classify::{
    category_info_for_folder, classify, direction_for_path, is_blocked_dir_name,
    media_mime_for_file, saf_relative_path_allowed,
};
use crate::model::*;
use std::collections::{HashMap, HashSet};
use std::fs;
use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

/// Stateful scanning engine. Everything that decides which files can be
/// deleted lives here so the Android layer cannot accidentally bypass it.
#[derive(Default)]
pub struct Engine {
    session: u64,
    items: Vec<Item>,
    index: HashMap<String, usize>,
}

struct WalkJob {
    category_root: PathBuf,
    base_root: PathBuf,
    category: CategoryInfo,
}

impl Engine {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn snapshot(&self) -> Snapshot {
        struct Group {
            category: CategoryInfo,
            count: usize,
            bytes: u64,
        }

        let mut groups: HashMap<String, Group> = HashMap::new();
        let mut total_bytes = 0u64;
        let mut protected_count = 0usize;
        let mut protected_bytes = 0u64;

        for item in &self.items {
            let group = groups
                .entry(item.category.key.clone())
                .or_insert_with(|| Group {
                    category: item.category.clone(),
                    count: 0,
                    bytes: 0,
                });
            group.count += 1;
            group.bytes += item.size;
            total_bytes += item.size;
            if item.protected {
                protected_count += 1;
                protected_bytes += item.size;
            }
        }

        // Only folders that currently contain accessible media are emitted.
        // Empty or missing folders must never become placeholder cards.
        let mut categories: Vec<CategorySummary> = groups
            .into_values()
            .filter(|group| group.count > 0)
            .map(|group| CategorySummary {
                category: group.category.key,
                category_label: group.category.label,
                category_kind: group.category.kind,
                count: group.count,
                bytes: group.bytes,
            })
            .collect();
        categories.sort_by(|a, b| {
            a.category_kind
                .rank()
                .cmp(&b.category_kind.rank())
                .then_with(|| a.category_label.to_lowercase().cmp(&b.category_label.to_lowercase()))
                .then_with(|| a.category.cmp(&b.category))
        });

        Snapshot {
            ok: true,
            session_id: self.session,
            items: self.items.iter().map(Item::view).collect(),
            categories,
            total_count: self.items.len(),
            total_bytes,
            protected_count,
            protected_bytes,
            candidate_count: self.items.len().saturating_sub(protected_count),
            candidate_bytes: total_bytes.saturating_sub(protected_bytes),
        }
    }

    fn replace_items(&mut self, mut items: Vec<Item>) {
        self.session = self.session.wrapping_add(1);
        items.sort_by(|a, b| {
            a.category
                .compare(&b.category)
                .then_with(|| b.modified.cmp(&a.modified))
                .then_with(|| a.name.cmp(&b.name))
                .then_with(|| a.id.cmp(&b.id))
        });
        self.items = items;
        self.rebuild_index();
    }

    fn rebuild_index(&mut self) {
        self.index = self
            .items
            .iter()
            .enumerate()
            .map(|(index, item)| (item.id.clone(), index))
            .collect();
    }

    pub fn clear(&mut self) {
        self.session = self.session.wrapping_add(1);
        self.items.clear();
        self.index.clear();
    }

    pub fn scan_direct(&mut self, roots: &[String]) -> Result<Snapshot, String> {
        let mut jobs: Vec<WalkJob> = Vec::new();

        for raw_root in roots {
            let raw_root = raw_root.trim();
            if raw_root.is_empty() {
                continue;
            }
            let raw_path = PathBuf::from(raw_root);
            if !raw_path.exists() {
                continue;
            }
            let root = fs::canonicalize(&raw_path)
                .map_err(|error| format!("Could not open {}: {error}", raw_path.display()))?;
            if !root.is_dir() {
                continue;
            }

            // Direct roots are normally a WhatsApp Media directory. Supporting
            // a selected category folder too keeps the scanner consistent with
            // SAF's ability to start at a single media folder.
            let root_name = root
                .file_name()
                .map(|name| name.to_string_lossy().into_owned())
                .unwrap_or_default();
            if let Some(category) = category_info_for_folder(&root_name) {
                jobs.push(WalkJob {
                    category_root: root.clone(),
                    base_root: root,
                    category,
                });
                continue;
            }

            let entries = fs::read_dir(&root)
                .map_err(|error| format!("Could not read {}: {error}", root.display()))?;
            for entry in entries {
                let entry = entry.map_err(|error| {
                    format!("Could not read an entry in {}: {error}", root.display())
                })?;
                let file_type = entry.file_type().map_err(|error| {
                    format!("Could not inspect {}: {error}", entry.path().display())
                })?;
                if file_type.is_symlink() || !file_type.is_dir() {
                    continue;
                }
                let name = entry.file_name().to_string_lossy().into_owned();
                if is_blocked_dir_name(&name) {
                    continue;
                }
                let Some(category) = category_info_for_folder(&name) else {
                    continue;
                };
                jobs.push(WalkJob {
                    category_root: entry.path(),
                    base_root: root.clone(),
                    category,
                });
            }
        }

        // Each category is an independent directory walk. Run them on separate
        // workers, then merge in a stable order and let replace_items sort the
        // result exactly as before.
        let results: Vec<Result<Vec<Item>, String>> = std::thread::scope(|scope| {
            let handles: Vec<_> = jobs
                .into_iter()
                .map(|job| {
                    scope.spawn(move || -> Result<Vec<Item>, String> {
                        let mut items = Vec::new();
                        let mut seen = HashSet::new();
                        walk_category(
                            &job.category_root,
                            &job.base_root,
                            &job.category,
                            &mut items,
                            &mut seen,
                        )?;
                        Ok(items)
                    })
                })
                .collect();
            handles
                .into_iter()
                .map(|handle| {
                    handle.join().unwrap_or_else(|_| {
                        Err("A storage scan worker stopped unexpectedly.".to_owned())
                    })
                })
                .collect()
        });

        let mut items = Vec::new();
        let mut seen = HashSet::new();
        for result in results {
            for item in result? {
                if seen.insert(item.id.clone()) {
                    items.push(item);
                }
            }
        }

        self.replace_items(items);
        Ok(self.snapshot())
    }

    pub fn scan_manifest(&mut self, entries: &[ManifestEntry]) -> Result<Snapshot, String> {
        let worker_count = std::thread::available_parallelism()
            .map(|count| count.get())
            .unwrap_or(1)
            .min(entries.len().max(1));

        let batches: Vec<Result<Vec<Item>, String>> =
            if entries.len() < 512 || worker_count <= 1 {
                vec![Ok(manifest_items(entries))]
            } else {
                let chunk_size = (entries.len() + worker_count - 1) / worker_count;
                std::thread::scope(|scope| {
                    let handles: Vec<_> = entries
                        .chunks(chunk_size)
                        .map(|chunk| scope.spawn(move || manifest_items(chunk)))
                        .collect();
                    handles
                        .into_iter()
                        .map(|handle| {
                            handle.join().map_err(|_| {
                                "A manifest scan worker stopped unexpectedly.".to_owned()
                            })
                        })
                        .collect()
                })
            };

        let mut items = Vec::new();
        let mut seen = HashSet::new();
        for batch in batches {
            for item in batch? {
                if seen.insert(item.id.clone()) {
                    items.push(item);
                }
            }
        }

        self.replace_items(items);
        Ok(self.snapshot())
    }

    pub fn set_protected(&mut self, id: &str, protected: bool) -> bool {
        let Some(index) = self.index.get(id).copied() else {
            return false;
        };
        self.items[index].protected = protected;
        true
    }

    /// Select a folder group for deletion (`protected = false`) or clear that
    /// selection (`protected = true`). Passing `direction = None` targets the
    /// whole folder (used for Stickers, Backup Excluded Stickers and Statuses,
    /// which have no Sent/Received split); passing a direction targets only
    /// that group. Other folders and the other direction stay untouched.
    /// Returns the updated snapshot so the UI gets authoritative counts and
    /// item flags in one call.
    pub fn set_group_protected(
        &mut self,
        category_key: &str,
        direction: Option<MediaDirection>,
        protected: bool,
    ) -> Snapshot {
        for item in &mut self.items {
            let in_category = item.category.key == category_key;
            let in_direction = direction.map_or(true, |wanted| item.direction == wanted);
            if in_category && in_direction {
                item.protected = protected;
            }
        }
        self.snapshot()
    }

    pub fn cleanup_plan(&self) -> CleanupPlan {
        let candidates: Vec<ItemView> = self
            .items
            .iter()
            .filter(|item| !item.protected)
            .map(Item::view)
            .collect();
        let candidate_count = candidates.len();
        let candidate_bytes = candidates.iter().map(|item| item.size).sum();
        let protected = self.items.iter().filter(|item| item.protected);
        let protected_count = protected.clone().count();
        let protected_bytes = protected.map(|item| item.size).sum();
        CleanupPlan {
            ok: true,
            candidates,
            candidate_count,
            candidate_bytes,
            protected_count,
            protected_bytes,
        }
    }

    /// Deletes a batch of direct-file candidates. IDs are looked up in the
    /// engine state; arbitrary paths from the caller are never trusted.
    pub fn delete_direct_batch(&mut self, ids: &[String]) -> DirectDeleteResult {
        let mut result = DirectDeleteResult {
            ok: true,
            deleted: Vec::new(),
            failed: Vec::new(),
            freed_bytes: 0,
            deleted_count: 0,
        };
        let mut deleted_ids = HashSet::new();
        let mut handled = HashSet::new();

        for id in ids {
            if !handled.insert(id.clone()) {
                continue;
            }
            let Some(index) = self.index.get(id).copied() else {
                result.failed.push(DeleteFailure {
                    id: id.clone(),
                    message: "This file is no longer in the scan results.".to_owned(),
                });
                continue;
            };
            let item = &self.items[index];
            if item.protected {
                result.failed.push(DeleteFailure {
                    id: id.clone(),
                    message: "This file is protected.".to_owned(),
                });
                continue;
            }
            match &item.source {
                ItemSource::Direct(direct) => {
                    match delete_direct_file(&direct.path, &direct.root) {
                        Ok(freed) => {
                            result.freed_bytes += freed;
                            result.deleted.push(id.clone());
                            deleted_ids.insert(id.clone());
                        }
                        Err(message) => result.failed.push(DeleteFailure {
                            id: id.clone(),
                            message,
                        }),
                    }
                }
                ItemSource::Saf { .. } => result.failed.push(DeleteFailure {
                    id: id.clone(),
                    message: "This file must be deleted through folder access.".to_owned(),
                }),
            }
        }

        if !deleted_ids.is_empty() {
            self.items.retain(|item| !deleted_ids.contains(&item.id));
            self.rebuild_index();
        }

        result.deleted_count = result.deleted.len();
        result
    }

    /// Removes SAF entries that Android has already successfully deleted. Only
    /// unprotected, SAF-backed files can be marked as deleted.
    pub fn mark_saf_deleted(&mut self, ids: &[String]) -> usize {
        let deleted: HashSet<&str> = ids.iter().map(String::as_str).collect();
        let before = self.items.len();
        self.items.retain(|item| {
            let requested = deleted.contains(item.id.as_str());
            if !requested {
                return true;
            }
            match &item.source {
                ItemSource::Saf { .. } if !item.protected => false,
                _ => true,
            }
        });
        let removed = before.saturating_sub(self.items.len());
        if removed > 0 {
            self.rebuild_index();
        }
        removed
    }
}

fn read_modified(metadata: &fs::Metadata) -> u64 {
    metadata
        .modified()
        .ok()
        .and_then(|time| time.duration_since(UNIX_EPOCH).ok())
        .map(|duration| duration.as_secs())
        .unwrap_or(0)
}

fn manifest_items(entries: &[ManifestEntry]) -> Vec<Item> {
    let mut items = Vec::new();
    for entry in entries {
        let uri = entry.uri.trim();
        if !uri.starts_with("content://") || entry.name.is_empty() {
            continue;
        }
        if entry.name.contains(['/', '\\', '\0']) {
            continue;
        }
        if !saf_relative_path_allowed(&entry.relative_path) {
            continue;
        }
        let Some((category, default_mime)) = classify(&entry.relative_path, &entry.name) else {
            continue;
        };
        let mime = match entry.mime.as_deref() {
            Some(mime) if default_mime == "application/octet-stream" && !mime.is_empty() => {
                mime.to_owned()
            }
            _ => default_mime.to_owned(),
        };
        items.push(Item {
            id: uri.to_owned(),
            name: entry.name.clone(),
            category,
            direction: direction_for_path(&entry.relative_path),
            size: entry.size,
            modified: entry.modified,
            mime,
            source: ItemSource::Saf { uri: uri.to_owned() },
            protected: true,
        });
    }
    items
}

/// Walk a single category folder. The folder identity is fixed for the whole
/// walk, so PNG/WebP files inside Backup Excluded Stickers can never drift into
/// Images or Stickers because of their extension.
fn walk_category(
    category_root: &Path,
    base_root: &Path,
    category: &CategoryInfo,
    items: &mut Vec<Item>,
    seen: &mut HashSet<String>,
) -> Result<(), String> {
    let mut stack: Vec<PathBuf> = vec![category_root.to_path_buf()];

    while let Some(directory) = stack.pop() {
        let entries = fs::read_dir(&directory)
            .map_err(|error| format!("Could not read {}: {error}", directory.display()))?;
        for entry in entries {
            let entry = entry.map_err(|error| {
                format!("Could not read an entry in {}: {error}", directory.display())
            })?;
            let file_type = entry.file_type().map_err(|error| {
                format!("Could not inspect {}: {error}", entry.path().display())
            })?;
            if file_type.is_symlink() {
                // Never follow links. Deleting through a link could escape the
                // WhatsApp media root.
                continue;
            }
            let name = entry.file_name().to_string_lossy().into_owned();
            if file_type.is_dir() {
                if is_blocked_dir_name(&name) || name.starts_with('.') {
                    continue;
                }
                stack.push(entry.path());
                continue;
            }
            if !file_type.is_file() {
                continue;
            }

            let Some(mime) = media_mime_for_file(&name) else {
                continue;
            };
            let path = entry.path();
            let relative_path = path
                .strip_prefix(base_root)
                .map(|relative| relative.to_string_lossy().into_owned())
                .unwrap_or_else(|_| path.to_string_lossy().into_owned());
            let Ok(metadata) = entry.metadata() else {
                continue;
            };
            if !metadata.is_file() {
                continue;
            }
            let path_string = path.to_string_lossy().into_owned();
            if !seen.insert(path_string.clone()) {
                continue;
            }
            items.push(Item {
                id: path_string,
                name,
                category: category.clone(),
                direction: direction_for_path(&relative_path),
                size: metadata.len(),
                modified: read_modified(&metadata),
                mime: mime.to_owned(),
                source: ItemSource::Direct(DirectSource {
                    path,
                    root: base_root.to_path_buf(),
                }),
                // A scan never selects anything for deletion. The user opts
                // files in explicitly (individually or with Select all).
                protected: true,
            });
        }
    }
    Ok(())
}

fn delete_direct_file(path: &Path, root: &Path) -> Result<u64, String> {
    let link_metadata = fs::symlink_metadata(path).map_err(|error| error.to_string())?;
    if link_metadata.file_type().is_symlink() || !link_metadata.file_type().is_file() {
        return Err("Refusing to delete something that is not a regular file.".to_owned());
    }

    let canonical = fs::canonicalize(path).map_err(|error| error.to_string())?;
    if !canonical.starts_with(root) {
        return Err("Refusing to delete outside the WhatsApp media folder.".to_owned());
    }

    let freed = link_metadata.len();
    fs::remove_file(path).map_err(|error| error.to_string())?;
    Ok(freed)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicU64, Ordering};
    use std::time::{SystemTime, UNIX_EPOCH};

    static TEMP_COUNTER: AtomicU64 = AtomicU64::new(0);

    struct TempTree {
        path: PathBuf,
    }

    impl TempTree {
        fn new() -> Self {
            let sequence = TEMP_COUNTER.fetch_add(1, Ordering::SeqCst);
            let nanos = SystemTime::now()
                .duration_since(UNIX_EPOCH)
                .map(|duration| duration.as_nanos())
                .unwrap_or(0);
            let path = std::env::temp_dir().join(format!(
                "whatsapp-cleaner-test-{}-{}-{}",
                std::process::id(),
                nanos,
                sequence
            ));
            fs::create_dir_all(&path).expect("create temp tree");
            Self { path }
        }

        fn write(&self, relative: &str, bytes: usize) -> PathBuf {
            let path = self.path.join(relative);
            if let Some(parent) = path.parent() {
                fs::create_dir_all(parent).expect("create fixture directory");
            }
            fs::write(&path, vec![b'x'; bytes]).expect("write fixture file");
            path
        }
    }

    impl Drop for TempTree {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.path);
        }
    }

    fn category(snapshot: &Snapshot, key: &str) -> CategorySummary {
        snapshot
            .categories
            .iter()
            .find(|summary| summary.category == key)
            .cloned()
            .unwrap_or_else(|| panic!("category {key} should be present"))
    }

    fn manifest(
        uri: &str,
        name: &str,
        relative_path: &str,
        size: u64,
        modified: u64,
        mime: Option<&str>,
    ) -> ManifestEntry {
        ManifestEntry {
            uri: uri.into(),
            name: name.into(),
            relative_path: relative_path.into(),
            size,
            modified,
            mime: mime.map(str::to_owned),
        }
    }

    #[test]
    fn direct_scan_discovers_only_populated_whatsapp_folders() {
        let tree = TempTree::new();
        tree.write("Media/WhatsApp Images/photo.jpg", 11);
        tree.write("Media/WhatsApp Images/photo.webp", 12);
        tree.write("Media/WhatsApp Video/clip.mp4", 21);
        tree.write("Media/WhatsApp Audio/voice.opus", 31);
        tree.write("Media/WhatsApp Documents/report.pdf", 41);
        tree.write("Media/WhatsApp Stickers/sticker.webp", 51);
        tree.write("Media/WhatsApp Backup Excluded Stickers/sticker.webp", 52);
        tree.write("Media/WhatsApp Backup Excluded Stickers/photo.png", 53);
        tree.write("Media/WhatsApp Animated Gifs/fun.gif", 61);
        tree.write("Media/WhatsApp AI Media/ai.jpg", 62);
        tree.write("Media/WhatsApp Video Notes/note.mp4", 63);
        tree.write("Media/WhatsApp Voice Notes/voice.opus", 64);
        tree.write("Media/.Statuses/status.jpg", 65);
        tree.write("Media/WhatsApp Profile Photos/me.jpg", 66);
        tree.write("Media/WallPaper/wall.jpg", 70);
        tree.write("Media/.Links/link.jpg", 71);
        tree.write("Media/.hidden/secret.jpg", 72);
        tree.write("Media/Images/legacy.jpg", 73);
        tree.write("Media/Databases/msgstore.db", 74);
        tree.write("Media/Backups/photo.jpg", 75);
        tree.write("Media/WhatsApp Images/notes.unknown", 76);
        tree.write("Media/WhatsApp Empty/README.unknown", 77);

        let root = tree.path.join("Media");
        let snapshot = Engine::new()
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan should succeed");

        assert_eq!(snapshot.total_count, 14);
        assert_eq!(snapshot.total_bytes, 653);
        assert_eq!(snapshot.protected_count, 14);
        assert_eq!(snapshot.candidate_count, 0);
        assert!(snapshot.items.iter().all(|item| item.protected));
        assert!(snapshot.categories.iter().all(|summary| summary.count > 0));

        assert_eq!(category(&snapshot, "WhatsApp Images").count, 2);
        assert_eq!(category(&snapshot, "WhatsApp Images").bytes, 23);
        assert_eq!(category(&snapshot, "WhatsApp Video").category_label, "Videos");
        assert_eq!(
            category(&snapshot, "WhatsApp Video").category_kind,
            CategoryKind::Videos
        );
        assert_eq!(category(&snapshot, "WhatsApp Audio").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Documents").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Stickers").count, 1);
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").bytes,
            105
        );
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").category_label,
            "Backup Excluded Stickers"
        );
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").category_kind,
            CategoryKind::BackupExcludedStickers
        );
        assert_eq!(category(&snapshot, "WhatsApp Animated Gifs").category_label, "Animated GIFs");
        assert_eq!(category(&snapshot, "WhatsApp AI Media").category_label, "AI Media");
        assert_eq!(category(&snapshot, "WhatsApp Video Notes").category_label, "Video Notes");
        assert_eq!(category(&snapshot, "WhatsApp Voice Notes").category_label, "Voice Notes");
        assert_eq!(category(&snapshot, "WhatsApp Profile Photos").category_label, "Profile Photos");
        assert_eq!(category(&snapshot, ".Statuses").category_label, "Statuses");
        assert_eq!(
            category(&snapshot, ".Statuses").category_kind,
            CategoryKind::Statuses
        );

        let keys: Vec<&str> = snapshot
            .categories
            .iter()
            .map(|summary| summary.category.as_str())
            .collect();
        assert_eq!(
            keys,
            vec![
                "WhatsApp Images",
                "WhatsApp Profile Photos",
                "WhatsApp Video",
                "WhatsApp Video Notes",
                "WhatsApp Audio",
                "WhatsApp Voice Notes",
                "WhatsApp Documents",
                "WhatsApp Stickers",
                "WhatsApp Backup Excluded Stickers",
                ".Statuses",
                "WhatsApp Animated Gifs",
                "WhatsApp AI Media",
            ]
        );

        for excluded in [
            "WallPaper",
            ".Links",
            ".hidden",
            "Images",
            "Databases",
            "Backups",
            "WhatsApp Empty",
        ] {
            assert!(
                snapshot
                    .categories
                    .iter()
                    .all(|summary| summary.category != excluded),
                "excluded folder {excluded} must not become a category"
            );
        }

        // The WebP/PNG files in the backup-excluded folder keep their folder
        // identity and their original path.
        let backup_png = snapshot
            .items
            .iter()
            .find(|item| item.name == "photo.png")
            .expect("backup-excluded PNG");
        assert_eq!(backup_png.category, "WhatsApp Backup Excluded Stickers");
        assert!(backup_png
            .path
            .as_deref()
            .expect("direct path")
            .contains("WhatsApp Backup Excluded Stickers"));
        assert_eq!(backup_png.mime, "image/png");
    }

    #[test]
    fn protected_files_are_excluded_from_cleanup_and_safe_deletion() {
        let tree = TempTree::new();
        tree.write("Media/WhatsApp Images/keep.jpg", 10);
        tree.write("Media/WhatsApp Images/remove.jpg", 20);
        tree.write("Media/WhatsApp Video/remove.mp4", 30);
        let root = tree.path.join("Media");

        let mut engine = Engine::new();
        let snapshot = engine
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan");
        assert_eq!(snapshot.candidate_count, 0);
        assert!(snapshot.items.iter().all(|item| item.protected));

        // Selection-for-deletion in the UI maps to `protected = false` in the
        // core. Keep keep.jpg protected and select the other two.
        let keep = snapshot
            .items
            .iter()
            .find(|item| item.name == "keep.jpg")
            .expect("keep.jpg");
        assert!(engine.set_protected(&keep.id, true));
        for name in ["remove.jpg", "remove.mp4"] {
            let selected = snapshot
                .items
                .iter()
                .find(|item| item.name == name)
                .expect("removable fixture");
            assert!(engine.set_protected(&selected.id, false));
        }

        let plan = engine.cleanup_plan();
        assert_eq!(plan.candidate_count, 2);
        assert_eq!(plan.candidate_bytes, 50);
        assert_eq!(plan.protected_count, 1);
        assert_eq!(plan.protected_bytes, 10);

        let all_ids: Vec<String> = snapshot.items.iter().map(|item| item.id.clone()).collect();
        let result = engine.delete_direct_batch(&all_ids);
        assert_eq!(result.deleted_count, 2);
        assert_eq!(result.freed_bytes, 50);
        assert_eq!(result.failed.len(), 1);
        assert!(result.failed[0].message.contains("protected"));
        assert!(tree.path.join("Media/WhatsApp Images/keep.jpg").exists());
        assert!(!tree.path.join("Media/WhatsApp Images/remove.jpg").exists());
        assert!(!tree.path.join("Media/WhatsApp Video/remove.mp4").exists());

        let after = engine.snapshot();
        assert_eq!(after.total_count, 1);
        assert_eq!(after.total_bytes, 10);
        assert_eq!(after.protected_count, 1);
        assert_eq!(after.candidate_count, 0);
        assert_eq!(after.categories.len(), 1);
        assert_eq!(category(&after, "WhatsApp Images").count, 1);
        assert!(after.categories.iter().all(|summary| summary.count > 0));
        assert!(after
            .categories
            .iter()
            .all(|summary| summary.category != "WhatsApp Video"));
    }

    #[test]
    fn saf_manifest_discovers_dynamic_folders_and_recalculates_after_removal() {
        let entries = vec![
            manifest(
                "content://tree/photo",
                "photo.webp",
                "Media/WhatsApp Images/photo.webp",
                100,
                1_700_000_000,
                Some("image/webp"),
            ),
            manifest(
                "content://tree/sticker",
                "sticker.webp",
                "Media/WhatsApp Stickers/sticker.webp",
                200,
                1_700_000_001,
                None,
            ),
            manifest(
                "content://tree/backup-sticker",
                "photo.png",
                "Media/WhatsApp Backup Excluded Stickers/photo.png",
                250,
                1_700_000_002,
                None,
            ),
            manifest(
                "content://tree/audio",
                "voice.opus",
                "Media/WhatsApp Audio/Sent/voice.opus",
                300,
                1_700_000_003,
                None,
            ),
            manifest(
                "content://tree/document",
                "report.pdf",
                "Media/WhatsApp Documents/report.pdf",
                400,
                1_700_000_004,
                None,
            ),
            manifest(
                "content://tree/status",
                "status.jpg",
                "Media/.Statuses/status.jpg",
                450,
                1_700_000_005,
                None,
            ),
            manifest(
                "content://tree/database",
                "msgstore.db",
                "Databases/msgstore.db",
                500,
                0,
                None,
            ),
            manifest(
                "content://tree/backup",
                "photo.jpg",
                "Media/Backups/WhatsApp Images/photo.jpg",
                600,
                0,
                None,
            ),
            manifest(
                "content://tree/downloads",
                "photo.jpg",
                "Downloads/photo.jpg",
                700,
                0,
                None,
            ),
            manifest(
                "https://example.com/photo.jpg",
                "photo.jpg",
                "Media/WhatsApp Images/photo.jpg",
                800,
                0,
                None,
            ),
            manifest(
                "content://tree/legacy",
                "photo.jpg",
                "Media/Images/photo.jpg",
                900,
                0,
                None,
            ),
            manifest(
                "content://tree/wallpaper",
                "photo.jpg",
                "Media/WallPaper/photo.jpg",
                1000,
                0,
                None,
            ),
            manifest(
                "content://tree/links",
                "photo.jpg",
                "Media/.Links/photo.jpg",
                1100,
                0,
                None,
            ),
            manifest(
                "content://tree/unknown",
                "photo.unknown",
                "Media/WhatsApp Images/photo.unknown",
                1200,
                0,
                None,
            ),
            manifest(
                "content://tree/hidden-file",
                ".photo.jpg",
                "Media/WhatsApp Images/.photo.jpg",
                1300,
                0,
                None,
            ),
        ];

        let mut engine = Engine::new();
        let snapshot = engine.scan_manifest(&entries).expect("manifest");
        assert_eq!(snapshot.total_count, 6);
        assert_eq!(snapshot.total_bytes, 1700);
        assert_eq!(snapshot.protected_count, 6);
        assert_eq!(snapshot.candidate_count, 0);
        assert_eq!(snapshot.categories.len(), 6);
        assert!(snapshot.categories.iter().all(|summary| summary.count > 0));

        assert_eq!(category(&snapshot, "WhatsApp Images").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Stickers").count, 1);
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").bytes,
            250
        );
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").category_kind,
            CategoryKind::BackupExcludedStickers
        );
        assert_eq!(category(&snapshot, "WhatsApp Audio").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Documents").count, 1);
        assert_eq!(category(&snapshot, ".Statuses").category_kind, CategoryKind::Statuses);
        assert!(snapshot
            .categories
            .iter()
            .all(|summary| summary.category != "WhatsApp AI Media" && summary.category != "WallPaper"));

        assert_eq!(
            snapshot
                .items
                .iter()
                .find(|item| item.name == "photo.webp")
                .expect("photo")
                .direction,
            MediaDirection::Received
        );
        assert_eq!(
            snapshot
                .items
                .iter()
                .find(|item| item.name == "voice.opus")
                .expect("voice")
                .direction,
            MediaDirection::Sent
        );

        // The Android layer reads these exact JSON fields.
        let json = serde_json::to_string(&snapshot).expect("snapshot JSON");
        assert!(json.contains("\"category\":\"WhatsApp Backup Excluded Stickers\""));
        assert!(json.contains("\"categoryLabel\":\"Backup Excluded Stickers\""));
        assert!(json.contains("\"categoryKind\":\"backup_excluded_stickers\""));
        assert!(json.contains("\"category\":\".Statuses\""));
        assert!(json.contains("\"categoryKind\":\"statuses\""));

        assert!(engine.set_protected("content://tree/photo", true));
        for id in [
            "content://tree/sticker",
            "content://tree/backup-sticker",
            "content://tree/audio",
            "content://tree/document",
            "content://tree/status",
        ] {
            assert!(engine.set_protected(id, false));
        }
        let plan = engine.cleanup_plan();
        assert_eq!(plan.candidate_count, 5);
        assert_eq!(plan.candidate_bytes, 1600);
        assert_eq!(plan.protected_count, 1);

        let removed = engine.mark_saf_deleted(&[
            "content://tree/photo".into(),
            "content://tree/audio".into(),
        ]);
        assert_eq!(removed, 1, "protected media must not be removed from state");
        let after = engine.snapshot();
        assert_eq!(after.total_count, 5);
        assert_eq!(after.protected_count, 1);
        assert_eq!(after.candidate_count, 4);
        assert_eq!(after.candidate_bytes, 1300);
        assert_eq!(after.categories.len(), 5);
        assert!(after.categories.iter().all(|summary| summary.count > 0));
        assert!(after
            .categories
            .iter()
            .all(|summary| summary.category != "WhatsApp Audio"));
        assert!(after.items.iter().any(|item| item.id == "content://tree/photo"));
        assert!(!after.items.iter().any(|item| item.id == "content://tree/audio"));
    }

    #[test]
    fn statuses_folder_media_gets_its_own_category() {
        let tree = TempTree::new();
        tree.write("Media/.Statuses/status.jpg", 15);
        tree.write("Media/WhatsApp Images/normal.webp", 35);
        let root = tree.path.join("Media");

        let snapshot = Engine::new()
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan");

        assert_eq!(snapshot.total_count, 2);
        assert_eq!(snapshot.total_bytes, 50);
        assert_eq!(category(&snapshot, ".Statuses").count, 1);
        assert_eq!(category(&snapshot, ".Statuses").bytes, 15);
        assert_eq!(category(&snapshot, ".Statuses").category_label, "Statuses");
        assert_eq!(category(&snapshot, "WhatsApp Images").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Images").bytes, 35);
        assert!(snapshot
            .items
            .iter()
            .filter(|item| item.category == ".Statuses")
            .all(|item| item.name.starts_with("status.")));

        let json = serde_json::to_string(&snapshot).expect("snapshot JSON");
        assert!(json.contains("\"category\":\".Statuses\""));
        assert!(json.contains("\"categoryLabel\":\"Statuses\""));
        assert!(json.contains("\"categoryKind\":\"statuses\""));
    }

    #[test]
    fn backup_excluded_stickers_stay_separate_from_images_and_stickers() {
        let tree = TempTree::new();
        tree.write("Media/WhatsApp Stickers/sticker.webp", 15);
        tree.write("Media/WhatsApp Backup Excluded Stickers/sticker.webp", 25);
        tree.write("Media/WhatsApp Images/photo.webp", 10);
        let root = tree.path.join("Media");

        let snapshot = Engine::new()
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan");

        assert_eq!(snapshot.total_count, 3);
        assert_eq!(snapshot.total_bytes, 50);
        assert_eq!(category(&snapshot, "WhatsApp Stickers").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Stickers").bytes, 15);
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").count,
            1
        );
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").bytes,
            25
        );
        assert_eq!(category(&snapshot, "WhatsApp Images").count, 1);
        assert_eq!(category(&snapshot, "WhatsApp Images").bytes, 10);
    }

    #[test]
    fn sent_and_received_are_separate_groups() {
        let tree = TempTree::new();
        tree.write("Media/WhatsApp Images/received.jpg", 10);
        tree.write("Media/WhatsApp Images/Sent/sent.jpg", 20);
        tree.write("Media/WhatsApp Video/Sent/sent.mp4", 30);
        tree.write("Media/WhatsApp Audio/received.opus", 40);
        let root = tree.path.join("Media");

        let mut engine = Engine::new();
        let snapshot = engine
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan");
        let direction_of = |name: &str| {
            snapshot
                .items
                .iter()
                .find(|item| item.name == name)
                .expect("fixture file")
                .direction
        };
        assert_eq!(direction_of("received.jpg"), MediaDirection::Received);
        assert_eq!(direction_of("sent.jpg"), MediaDirection::Sent);
        assert_eq!(direction_of("sent.mp4"), MediaDirection::Sent);
        assert_eq!(direction_of("received.opus"), MediaDirection::Received);

        let json = serde_json::to_string(&snapshot).expect("snapshot JSON");
        assert!(json.contains("\"direction\":\"sent\""));
        assert!(json.contains("\"direction\":\"received\""));

        // Selecting the Sent group in one folder must not select received
        // media or any other folder.
        let selected = engine.set_group_protected(
            "WhatsApp Images",
            Some(MediaDirection::Sent),
            false,
        );
        assert_eq!(selected.candidate_count, 1);
        assert_eq!(selected.protected_count, 3);
        assert!(!selected
            .items
            .iter()
            .find(|item| item.name == "sent.jpg")
            .expect("sent image")
            .protected);
        assert!(selected
            .items
            .iter()
            .find(|item| item.name == "received.jpg")
            .expect("received image")
            .protected);
        assert!(selected
            .items
            .iter()
            .find(|item| item.name == "sent.mp4")
            .expect("sent video")
            .protected);

        let both = engine.set_group_protected(
            "WhatsApp Images",
            Some(MediaDirection::Received),
            false,
        );
        assert_eq!(both.candidate_count, 2);
        assert_eq!(both.protected_count, 2);
    }

    #[test]
    fn folder_select_all_only_changes_that_folder() {
        let tree = TempTree::new();
        tree.write("Media/WhatsApp Images/a.jpg", 10);
        tree.write("Media/WhatsApp Images/b.jpg", 20);
        tree.write("Media/WhatsApp Backup Excluded Stickers/c.webp", 30);
        let root = tree.path.join("Media");

        let mut engine = Engine::new();
        let initial = engine
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan");
        assert_eq!(initial.candidate_count, 0);

        let images_selected =
            engine.set_group_protected("WhatsApp Images", None, false);
        assert_eq!(images_selected.protected_count, 1);
        assert_eq!(images_selected.candidate_count, 2);
        assert_eq!(images_selected.candidate_bytes, 30);
        assert!(images_selected
            .items
            .iter()
            .filter(|item| item.category == "WhatsApp Images")
            .all(|item| !item.protected));
        assert!(images_selected
            .items
            .iter()
            .filter(|item| item.category == "WhatsApp Backup Excluded Stickers")
            .all(|item| item.protected));
        assert_eq!(category(&images_selected, "WhatsApp Images").count, 2);

        let images_cleared = engine.set_group_protected("WhatsApp Images", None, true);
        assert_eq!(images_cleared.candidate_count, 0);
        assert_eq!(images_cleared.protected_count, 3);
        assert!(images_cleared.items.iter().all(|item| item.protected));

        let unknown = engine.set_group_protected("WhatsApp Missing", None, false);
        assert_eq!(unknown.candidate_count, 0);
        assert_eq!(unknown.protected_count, 3);
    }

    #[test]
    fn direct_scan_can_start_at_a_selected_category_folder() {
        let tree = TempTree::new();
        tree.write("Media/WhatsApp Backup Excluded Stickers/a.webp", 10);
        tree.write("Media/WhatsApp Backup Excluded Stickers/Sent/b.webp", 20);
        let root = tree.path.join("Media/WhatsApp Backup Excluded Stickers");

        let snapshot = Engine::new()
            .scan_direct(&[root.to_string_lossy().into_owned()])
            .expect("scan");

        assert_eq!(snapshot.total_count, 2);
        assert_eq!(snapshot.categories.len(), 1);
        assert_eq!(
            category(&snapshot, "WhatsApp Backup Excluded Stickers").bytes,
            30
        );
        let received = snapshot
            .items
            .iter()
            .find(|item| item.name == "a.webp")
            .expect("received sticker");
        let sent = snapshot
            .items
            .iter()
            .find(|item| item.name == "b.webp")
            .expect("sent sticker");
        assert_eq!(received.direction, MediaDirection::Received);
        assert_eq!(sent.direction, MediaDirection::Sent);
    }

    #[test]
    fn large_manifest_scan_keeps_every_entry_and_deduplicates() {
        let mut entries = Vec::new();
        for index in 0..600u64 {
            let name = format!("image-{index}.jpg");
            entries.push(ManifestEntry {
                uri: format!("content://test/{index}"),
                name: name.clone(),
                relative_path: format!("Media/WhatsApp Images/{name}"),
                size: index,
                modified: index,
                mime: Some("image/jpeg".to_owned()),
            });
        }
        let duplicate = entries[0].clone();
        entries.push(duplicate);

        let snapshot = Engine::new()
            .scan_manifest(&entries)
            .expect("manifest scan");

        assert_eq!(snapshot.total_count, 600);
        assert_eq!(snapshot.categories.len(), 1);
        assert_eq!(snapshot.categories[0].count, 600);
    }
}
