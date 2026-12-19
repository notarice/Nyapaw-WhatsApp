package com.notarice.nyapawwhatsapp.core

import com.notarice.nyapawwhatsapp.data.CategorySummary
import com.notarice.nyapawwhatsapp.data.CleanupPlan
import com.notarice.nyapawwhatsapp.data.DeleteFailure
import com.notarice.nyapawwhatsapp.data.DirectDeleteResult
import com.notarice.nyapawwhatsapp.data.MediaCategory
import com.notarice.nyapawwhatsapp.data.MediaCategoryKind
import com.notarice.nyapawwhatsapp.data.MediaDirection
import com.notarice.nyapawwhatsapp.data.MediaItem
import com.notarice.nyapawwhatsapp.data.MediaSource
import com.notarice.nyapawwhatsapp.data.ScanSnapshot
import org.json.JSONArray
import org.json.JSONObject

class CoreException(message: String) : Exception(message)

/** Parses the small JSON protocol spoken by the Rust core. */
internal object CoreJson {
    fun parseSnapshot(json: String): ScanSnapshot {
        val root = JSONObject(json).also { it.requireOk() }
        val items = root.getJSONArray("items").objects().map(::parseItem)
        val categories = root.getJSONArray("categories").objects().map { obj ->
            CategorySummary(
                category = parseCategory(obj),
                count = obj.getInt("count"),
                bytes = obj.getLong("bytes"),
            )
        }
        return ScanSnapshot(
            items = items,
            categories = categories,
            totalCount = root.getInt("totalCount"),
            totalBytes = root.getLong("totalBytes"),
            protectedCount = root.getInt("protectedCount"),
            protectedBytes = root.getLong("protectedBytes"),
            candidateCount = root.getInt("candidateCount"),
            candidateBytes = root.getLong("candidateBytes"),
        )
    }

    fun parseCleanupPlan(json: String): CleanupPlan {
        val root = JSONObject(json).also { it.requireOk() }
        return CleanupPlan(
            candidates = root.getJSONArray("candidates").objects().map(::parseItem),
            candidateCount = root.getInt("candidateCount"),
            candidateBytes = root.getLong("candidateBytes"),
            protectedCount = root.getInt("protectedCount"),
            protectedBytes = root.getLong("protectedBytes"),
        )
    }

    fun parseDirectDeleteResult(json: String): DirectDeleteResult {
        val root = JSONObject(json).also { it.requireOk() }
        val deletedArray = root.getJSONArray("deleted")
        val deleted = List(deletedArray.length()) { index -> deletedArray.getString(index) }
        val failed = root.getJSONArray("failed").objects().map { obj ->
            DeleteFailure(
                id = obj.optString("id"),
                message = obj.optString("message"),
            )
        }
        return DirectDeleteResult(
            deleted = deleted,
            failed = failed,
            freedBytes = root.optLong("freedBytes", 0),
            deletedCount = root.optInt("deletedCount", deleted.size),
        )
    }

    fun parseSetProtected(json: String): Boolean {
        val root = JSONObject(json).also { it.requireOk() }
        return root.optBoolean("found", false)
    }

    fun parseRemovedCount(json: String): Int {
        val root = JSONObject(json).also { it.requireOk() }
        return root.optInt("removed", 0)
    }

    private fun parseItem(obj: JSONObject): MediaItem {
        val source = when (obj.getString("source")) {
            "direct" -> MediaSource.DIRECT
            "saf" -> MediaSource.SAF
            else -> throw CoreException("Unknown media source: ${obj.optString("source")}")
        }
        val category = parseCategory(obj)
        val direction = MediaDirection.fromKey(obj.optString("direction", "received"))
            ?: throw CoreException("Unknown direction: ${obj.optString("direction")}")
        return MediaItem(
            id = obj.getString("id"),
            name = obj.getString("name"),
            category = category,
            direction = direction,
            size = obj.getLong("size"),
            modified = obj.getLong("modified"),
            mime = obj.optString("mime"),
            source = source,
            path = if (obj.has("path") && !obj.isNull("path")) obj.getString("path") else null,
            uri = if (obj.has("uri") && !obj.isNull("uri")) obj.getString("uri") else null,
            protected = obj.optBoolean("protected", false),
        )
    }

    private fun parseCategory(obj: JSONObject): MediaCategory {
        val key = obj.optString("category")
        if (key.isBlank()) {
            throw CoreException("The cleaner core returned a media folder without a name.")
        }
        val kind = MediaCategoryKind.fromKey(obj.optString("categoryKind"))
            ?: throw CoreException(
                "Unknown media folder type: ${obj.optString("categoryKind")}",
            )
        val label = obj.optString("categoryLabel").ifBlank { key }
        return MediaCategory(
            key = key,
            label = label,
            kind = kind,
        )
    }

    private fun JSONObject.requireOk() {
        if (!optBoolean("ok", false)) {
            throw CoreException(optString("error").ifBlank { "The cleaner core returned an error." })
        }
    }

    private fun JSONArray.objects(): List<JSONObject> =
        List(length()) { index -> getJSONObject(index) }
}
