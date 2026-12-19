package com.notarice.nyapawwhatsapp.core

import com.notarice.nyapawwhatsapp.data.MediaCategoryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreJsonTest {
    @Test
    fun parsesDynamicFolderCategoriesAndItems() {
        val json = """
            {
              "ok": true,
              "sessionId": 3,
              "items": [
                {
                  "id": "content://tree/1",
                  "name": "photo.webp",
                  "category": "WhatsApp Backup Excluded Stickers",
                  "categoryLabel": "Backup Excluded Stickers",
                  "categoryKind": "backup_excluded_stickers",
                  "direction": "received",
                  "size": 123,
                  "modified": 10,
                  "mime": "image/webp",
                  "source": "saf",
                  "uri": "content://tree/1",
                  "protected": true
                }
              ],
              "categories": [
                {
                  "category": "WhatsApp Backup Excluded Stickers",
                  "categoryLabel": "Backup Excluded Stickers",
                  "categoryKind": "backup_excluded_stickers",
                  "count": 1,
                  "bytes": 123
                },
                {
                  "category": ".Statuses",
                  "categoryLabel": "Statuses",
                  "categoryKind": "statuses",
                  "count": 2,
                  "bytes": 456
                }
              ],
              "totalCount": 1,
              "totalBytes": 123,
              "protectedCount": 1,
              "protectedBytes": 123,
              "candidateCount": 0,
              "candidateBytes": 0
            }
        """.trimIndent()

        val snapshot = CoreJson.parseSnapshot(json)

        assertEquals(2, snapshot.categories.size)
        assertEquals(1, snapshot.items.size)
        val item = snapshot.items.single()
        assertEquals("WhatsApp Backup Excluded Stickers", item.category.key)
        assertEquals("Backup Excluded Stickers", item.category.label)
        assertEquals(MediaCategoryKind.BACKUP_EXCLUDED_STICKERS, item.category.kind)
        assertTrue(item.protected)
        assertEquals("content://tree/1", item.uri)

        val backup = snapshot.categories[0]
        assertEquals("WhatsApp Backup Excluded Stickers", backup.category.key)
        assertEquals(MediaCategoryKind.BACKUP_EXCLUDED_STICKERS, backup.category.kind)
        assertEquals(1, backup.count)
        assertEquals(123L, backup.bytes)

        val statuses = snapshot.categories[1]
        assertEquals(".Statuses", statuses.category.key)
        assertEquals("Statuses", statuses.category.label)
        assertEquals(MediaCategoryKind.STATUSES, statuses.category.kind)
        assertEquals(2, statuses.count)
        assertEquals(456L, statuses.bytes)
    }

    @Test
    fun parsesUnknownWhatsAppFolderWithPrefixStrippedLabel() {
        val json = """
            {
              "ok": true,
              "sessionId": 4,
              "items": [
                {
                  "id": "/storage/emulated/0/Media/WhatsApp New Folder/a.jpg",
                  "name": "a.jpg",
                  "category": "WhatsApp New Folder",
                  "categoryLabel": "New Folder",
                  "categoryKind": "other",
                  "direction": "sent",
                  "size": 5,
                  "modified": 0,
                  "mime": "image/jpeg",
                  "source": "direct",
                  "path": "/storage/emulated/0/Media/WhatsApp New Folder/a.jpg",
                  "protected": false
                }
              ],
              "categories": [
                {
                  "category": "WhatsApp New Folder",
                  "categoryLabel": "New Folder",
                  "categoryKind": "other",
                  "count": 1,
                  "bytes": 5
                }
              ],
              "totalCount": 1,
              "totalBytes": 5,
              "protectedCount": 0,
              "protectedBytes": 0,
              "candidateCount": 1,
              "candidateBytes": 5
            }
        """.trimIndent()

        val snapshot = CoreJson.parseSnapshot(json)
        val category = snapshot.items.single().category

        assertEquals("WhatsApp New Folder", category.key)
        assertEquals("New Folder", category.label)
        assertEquals(MediaCategoryKind.OTHER, category.kind)
        assertFalse(snapshot.items.single().protected)
    }
}
