package com.drliki.MusicLi.data.video

import kotlin.math.ceil

internal data class StoryboardTile(
    val sheetUrl: String,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val sheetWidth: Int,
    val sheetHeight: Int,
)

internal data class StoryboardLevel(
    val index: Int,
    val templateUrl: String,
    val thumbnailWidth: Int,
    val thumbnailHeight: Int,
    val thumbnailCount: Int,
    val columns: Int,
    val rows: Int,
    val intervalMs: Long,
    val name: String,
    val sigh: String,
) {
    fun tileFor(positionMs: Long): StoryboardTile? {
        if (thumbnailCount <= 0 || columns <= 0 || rows <= 0 || intervalMs <= 0L) return null
        val frameIndex = (positionMs.coerceAtLeast(0L) / intervalMs).toInt()
            .coerceIn(0, thumbnailCount - 1)
        val perSheet = columns * rows
        val sheetIndex = frameIndex / perSheet
        val indexInSheet = frameIndex % perSheet
        val col = indexInSheet % columns
        val row = indexInSheet / columns

        val totalSheets = ceil(thumbnailCount.toDouble() / perSheet).toInt()
        val itemsOnThisSheet = if (sheetIndex == totalSheets - 1) {
            thumbnailCount - sheetIndex * perSheet
        } else {
            perSheet
        }
        val actualRows = ceil(itemsOnThisSheet.toDouble() / columns).toInt().coerceAtLeast(1)
        val url = templateUrl
            .replace("\$L", index.toString())
            .replace("\$N", name)
            .replace("\$M", sheetIndex.toString())
            .let { base ->
                if (sigh.isBlank()) base
                else if (base.contains('?')) "$base&sigh=$sigh"
                else "$base?sigh=$sigh"
            }

        return StoryboardTile(
            sheetUrl = url,
            left = col * thumbnailWidth,
            top = row * thumbnailHeight,
            width = thumbnailWidth,
            height = thumbnailHeight,
            sheetWidth = columns * thumbnailWidth,
            sheetHeight = actualRows * thumbnailHeight,
        )
    }
}

/**
 * Parses YouTube's `playerStoryboardSpecRenderer.spec` pipe-delimited string into scrub-preview
 * sprite-sheet descriptors (adapted from Flow's `StoryboardSpec`).
 */
internal class StoryboardSpec(
    val levels: List<StoryboardLevel>,
) {
    fun bestLevel(maxThumbWidth: Int = 200): StoryboardLevel? =
        levels.filter { it.thumbnailWidth <= maxThumbWidth && it.thumbnailWidth > 0 }
            .maxByOrNull { it.thumbnailWidth }
            ?: levels.minByOrNull { it.thumbnailWidth }

    fun tileAt(positionMs: Long, maxThumbWidth: Int = 200): StoryboardTile? =
        bestLevel(maxThumbWidth)?.tileFor(positionMs)

    companion object {
        fun parse(spec: String?): StoryboardSpec? {
            if (spec.isNullOrBlank()) return null
            val parts = spec.split('|')
            if (parts.size < 2) return null
            val baseTemplate = parts[0].trim()
            if (baseTemplate.isBlank()) return null

            val parsed = ArrayList<StoryboardLevel>(parts.size - 1)
            for (i in 1 until parts.size) {
                val fields = parts[i].split('#')
                if (fields.size < 8) continue
                val width = fields[0].toIntOrNull() ?: continue
                val height = fields[1].toIntOrNull() ?: continue
                val count = fields[2].toIntOrNull() ?: continue
                val cols = fields[3].toIntOrNull() ?: continue
                val rows = fields[4].toIntOrNull() ?: continue
                val intervalMs = fields[5].toLongOrNull() ?: continue
                val name = fields[6]
                val sigh = fields[7]
                if (width <= 0 || height <= 0 || count <= 0 || cols <= 0 || rows <= 0 || intervalMs <= 0L) {
                    continue
                }
                parsed.add(
                    StoryboardLevel(
                        index = i - 1,
                        templateUrl = baseTemplate,
                        thumbnailWidth = width,
                        thumbnailHeight = height,
                        thumbnailCount = count,
                        columns = cols,
                        rows = rows,
                        intervalMs = intervalMs,
                        name = name,
                        sigh = sigh,
                    )
                )
            }
            return parsed.takeIf { it.isNotEmpty() }?.let(::StoryboardSpec)
        }
    }
}
