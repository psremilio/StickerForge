package de.emilio.stickerforge.engine

enum class PickerRouteDecision {
    EMPTY,
    SINGLE_EDITOR,
    BATCH_IMPORT
}

data class BatchMergeResult(
    val merged: List<String>,
    val addedCount: Int,
    val duplicateCount: Int,
    val droppedOverMaxCount: Int
)

data class BatchDistributionPlan(
    val totalItems: Int,
    val remainingSlotsInPrimary: Int,
    val primaryPackCount: Int,
    val overflowPackCount: Int,
    val skippedCount: Int,
    val needsOverflowPack: Boolean
) {
    val totalPlannedImports: Int get() = primaryPackCount + overflowPackCount
}

/**
 * Pure-Kotlin planning and routing rules for multi-image sticker selection and batch import.
 */
object BatchImportPlanner {

    const val MAX_PACK_STICKERS = 30
    const val MAX_PACK_NAME_LENGTH = 128

    /**
     * Routes gallery picker results:
     * - 0 images -> nothing
     * - 1 image via normal photo button -> full single StaticEditor
     * - 2+ images (or 1+ via explicit multi-image entry) -> BatchImport screen
     */
    fun routePickerSelection(selectedCount: Int, forceBatch: Boolean): PickerRouteDecision {
        return when {
            selectedCount <= 0 -> PickerRouteDecision.EMPTY
            selectedCount == 1 && !forceBatch -> PickerRouteDecision.SINGLE_EDITOR
            else -> PickerRouteDecision.BATCH_IMPORT
        }
    }

    /**
     * Appends newly picked image URIs to an existing batch selection while preserving order,
     * removing duplicates, and enforcing the WhatsApp pack cap (30).
     */
    fun mergeSelection(
        existing: List<String>,
        incoming: List<String>,
        maxItems: Int = MAX_PACK_STICKERS
    ): BatchMergeResult {
        val safeMax = maxItems.coerceAtLeast(1)
        val merged = existing.distinct().take(safeMax).toMutableList()
        val seen = merged.toMutableSet()

        var added = 0
        var duplicates = 0
        var dropped = 0

        for (uri in incoming) {
            if (uri.isBlank()) continue
            if (!seen.add(uri)) {
                duplicates++
                continue
            }
            if (merged.size < safeMax) {
                merged.add(uri)
                added++
            } else {
                dropped++
            }
        }

        return BatchMergeResult(
            merged = merged,
            addedCount = added,
            duplicateCount = duplicates,
            droppedOverMaxCount = dropped
        )
    }

    /**
     * Computes how many selected images fit into the target pack and whether
     * remaining images spill into a continuation pack or are skipped.
     */
    fun planPackDistribution(
        totalItems: Int,
        existingStickersInPack: Int,
        maxPerPack: Int = MAX_PACK_STICKERS,
        createOverflowPack: Boolean
    ): BatchDistributionPlan {
        val safeTotal = totalItems.coerceAtLeast(0)
        val safeMax = maxPerPack.coerceAtLeast(1)
        val remaining = (safeMax - existingStickersInPack.coerceAtLeast(0)).coerceAtLeast(0)
        val primaryCount = minOf(safeTotal, remaining)
        val overflowRaw = (safeTotal - primaryCount).coerceAtLeast(0)

        return if (createOverflowPack && overflowRaw > 0) {
            val overflowCount = minOf(overflowRaw, safeMax)
            val skipped = (overflowRaw - overflowCount).coerceAtLeast(0)
            BatchDistributionPlan(
                totalItems = safeTotal,
                remainingSlotsInPrimary = remaining,
                primaryPackCount = primaryCount,
                overflowPackCount = overflowCount,
                skippedCount = skipped,
                needsOverflowPack = overflowCount > 0
            )
        } else {
            BatchDistributionPlan(
                totalItems = safeTotal,
                remainingSlotsInPrimary = remaining,
                primaryPackCount = primaryCount,
                overflowPackCount = 0,
                skippedCount = overflowRaw,
                needsOverflowPack = false
            )
        }
    }

    /**
     * Generates a non-colliding continuation pack name such as "Memes (Teil 2)".
     */
    fun buildContinuationPackName(baseName: String, existingPackNames: Set<String>): String {
        val cleanedBase = baseName
            .trim()
            .replace(Regex("""\s*\(Teil\s+\d+\)$"""), "")
            .ifEmpty { "Sticker-Pack" }

        var part = 2
        while (part < 100) {
            val suffix = " (Teil $part)"
            val maxBaseLen = (MAX_PACK_NAME_LENGTH - suffix.length).coerceAtLeast(1)
            val candidate = cleanedBase.take(maxBaseLen).trimEnd() + suffix
            if (candidate !in existingPackNames) {
                return candidate
            }
            part++
        }
        return (cleanedBase.take(MAX_PACK_NAME_LENGTH - 5) + " (2)").take(MAX_PACK_NAME_LENGTH)
    }

    fun formatBatchSummary(
        addedPrimary: Int,
        primaryPackName: String,
        addedOverflow: Int = 0,
        overflowPackName: String? = null,
        failedCount: Int = 0,
        skippedCount: Int = 0
    ): String {
        val totalAdded = addedPrimary + addedOverflow
        val parts = mutableListOf<String>()

        when {
            totalAdded == 0 -> parts.add("Keine Sticker eingefügt")
            addedOverflow > 0 && addedPrimary > 0 && !overflowPackName.isNullOrBlank() -> {
                parts.add("$totalAdded Sticker eingefügt ($addedPrimary in „$primaryPackName“, $addedOverflow in „$overflowPackName“) ✓")
            }
            addedOverflow > 0 && addedPrimary == 0 && !overflowPackName.isNullOrBlank() -> {
                parts.add("$addedOverflow Sticker in neues Pack „$overflowPackName“ eingefügt ✓")
            }
            else -> {
                val noun = if (addedPrimary == 1) "Sticker" else "Sticker"
                parts.add("$addedPrimary $noun in „$primaryPackName“ eingefügt ✓")
            }
        }

        if (failedCount > 0) {
            val label = if (failedCount == 1) "1 Bild konnte nicht geladen werden" else "$failedCount Bilder konnten nicht geladen werden"
            parts.add(label)
        }
        if (skippedCount > 0) {
            val label = if (skippedCount == 1) "1 Bild wegen 30er-Limit übersprungen" else "$skippedCount Bilder wegen 30er-Limit übersprungen"
            parts.add(label)
        }

        return parts.joinToString(" · ")
    }
}
