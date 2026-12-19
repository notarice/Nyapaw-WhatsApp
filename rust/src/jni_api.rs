use crate::engine::Engine;
use crate::model::{ManifestEntry, MediaDirection};
use jni::objects::{JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use serde::Serialize;
use std::panic::AssertUnwindSafe;
use std::sync::{Mutex, OnceLock};

fn engine() -> &'static Mutex<Engine> {
    static ENGINE: OnceLock<Mutex<Engine>> = OnceLock::new();
    ENGINE.get_or_init(|| Mutex::new(Engine::new()))
}

fn error_json(message: impl AsRef<str>) -> String {
    serde_json::json!({
        "ok": false,
        "error": message.as_ref(),
    })
    .to_string()
}

fn json_or_error<T: Serialize>(result: Result<T, String>) -> String {
    match result {
        Ok(value) => serde_json::to_string(&value).unwrap_or_else(|error| error_json(error.to_string())),
        Err(error) => error_json(error),
    }
}

fn read_string(env: &mut JNIEnv<'_>, value: &JString<'_>) -> Result<String, String> {
    env.get_string(value)
        .map(|java_string| java_string.into())
        .map_err(|error| error.to_string())
}

fn return_string(env: &mut JNIEnv<'_>, value: String) -> jstring {
    match env.new_string(value) {
        Ok(java_string) => java_string.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn run_with_engine<F>(env: &mut JNIEnv<'_>, operation: F) -> jstring
where
    F: FnOnce(&mut Engine) -> String,
{
    let guarded = std::panic::catch_unwind(AssertUnwindSafe(|| {
        let Ok(mut guard) = engine().lock() else {
            return error_json("The cleaner core is unavailable. Please restart the app.");
        };
        operation(&mut guard)
    }));

    let response = match guarded {
        Ok(value) => value,
        Err(_) => error_json("The cleaner core hit an unexpected error."),
    };
    return_string(env, response)
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_scanDirect(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    roots_json: JString<'_>,
) -> jstring {
    let roots_json = match read_string(&mut env, &roots_json) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    run_with_engine(&mut env, move |engine| {
        let roots: Vec<String> = match serde_json::from_str(&roots_json) {
            Ok(roots) => roots,
            Err(error) => return error_json(format!("Invalid folder list: {error}")),
        };
        json_or_error(engine.scan_direct(&roots))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_scanManifest(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    entries_json: JString<'_>,
) -> jstring {
    let entries_json = match read_string(&mut env, &entries_json) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    run_with_engine(&mut env, move |engine| {
        let entries: Vec<ManifestEntry> = match serde_json::from_str(&entries_json) {
            Ok(entries) => entries,
            Err(error) => return error_json(format!("Invalid folder manifest: {error}")),
        };
        json_or_error(engine.scan_manifest(&entries))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_getState(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jstring {
    run_with_engine(&mut env, |engine| {
        serde_json::to_string(&engine.snapshot()).unwrap_or_else(|error| error_json(error.to_string()))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_setProtected(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    id: JString<'_>,
    keep: jni::sys::jboolean,
) -> jstring {
    let id = match read_string(&mut env, &id) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    run_with_engine(&mut env, move |engine| {
        let found = engine.set_protected(&id, keep != 0);
        serde_json::json!({"ok": true, "found": found}).to_string()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_setGroupProtected(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    category_key: JString<'_>,
    direction_key: JString<'_>,
    keep: jni::sys::jboolean,
) -> jstring {
    let category_key = match read_string(&mut env, &category_key) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    let direction_key = match read_string(&mut env, &direction_key) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    if category_key.is_empty() {
        return return_string(&mut env, error_json("Missing media category."));
    }
    run_with_engine(&mut env, move |engine| {
        let direction = if direction_key.eq_ignore_ascii_case("all") {
            None
        } else {
            match MediaDirection::from_key(&direction_key) {
                Some(direction) => Some(direction),
                None => {
                    return error_json(format!(
                        "Unknown media direction: {direction_key}"
                    ));
                }
            }
        };
        let snapshot = engine.set_group_protected(&category_key, direction, keep != 0);
        serde_json::to_string(&snapshot)
            .unwrap_or_else(|error| error_json(error.to_string()))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_getCleanupPlan(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jstring {
    run_with_engine(&mut env, |engine| {
        serde_json::to_string(&engine.cleanup_plan())
            .unwrap_or_else(|error| error_json(error.to_string()))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_deleteDirectBatch(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    ids_json: JString<'_>,
) -> jstring {
    let ids_json = match read_string(&mut env, &ids_json) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    run_with_engine(&mut env, move |engine| {
        let ids: Vec<String> = match serde_json::from_str(&ids_json) {
            Ok(ids) => ids,
            Err(error) => return error_json(format!("Invalid deletion batch: {error}")),
        };
        json_or_error(Ok(engine.delete_direct_batch(&ids)))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_markSafDeleted(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    ids_json: JString<'_>,
) -> jstring {
    let ids_json = match read_string(&mut env, &ids_json) {
        Ok(value) => value,
        Err(error) => return return_string(&mut env, error_json(error)),
    };
    run_with_engine(&mut env, move |engine| {
        let ids: Vec<String> = match serde_json::from_str(&ids_json) {
            Ok(ids) => ids,
            Err(error) => return error_json(format!("Invalid deletion batch: {error}")),
        };
        let removed = engine.mark_saf_deleted(&ids);
        serde_json::json!({"ok": true, "removed": removed}).to_string()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_notarice_nyapawwhatsapp_core_NativeCore_resetSession(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jstring {
    run_with_engine(&mut env, |engine| {
        engine.clear();
        serde_json::json!({"ok": true}).to_string()
    })
}
