//! Rust core for Nyapaw WhatsApp by NotArice.
//!
//! The core owns the scanned media model, protection state, storage
//! calculations and deletion safety checks. Android integrates through the
//! JNI entry points in [`jni_api`].

pub mod classify;
pub mod engine;
pub mod jni_api;
pub mod model;

#[cfg(test)]
mod tests {
    use crate::engine::Engine;
    use crate::model::ManifestEntry;

    #[test]
    fn an_empty_scan_replaces_previous_state_and_has_no_empty_categories() {
        let mut engine = Engine::new();
        let entries = vec![ManifestEntry {
            uri: "content://tree/one".into(),
            name: "one.jpg".into(),
            relative_path: "Media/WhatsApp Images/one.jpg".into(),
            size: 5,
            modified: 0,
            mime: None,
        }];
        let first = engine.scan_manifest(&entries).unwrap();
        assert_eq!(first.total_count, 1);
        assert_eq!(first.categories.len(), 1);
        assert_eq!(first.categories[0].category, "WhatsApp Images");

        let empty = engine.scan_manifest(&[]).unwrap();
        assert_eq!(empty.total_count, 0);
        assert_eq!(empty.total_bytes, 0);
        assert!(empty.categories.is_empty());
    }
}
