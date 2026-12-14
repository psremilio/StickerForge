package de.emilio.stickerforge.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchImportPlannerTest {

    @Test
    fun routePickerSelectionRoutesSingleAndMultiCleanly() {
        assertEquals(PickerRouteDecision.EMPTY, BatchImportPlanner.routePickerSelection(0, forceBatch = false))
        assertEquals(PickerRouteDecision.EMPTY, BatchImportPlanner.routePickerSelection(0, forceBatch = true))
        assertEquals(PickerRouteDecision.SINGLE_EDITOR, BatchImportPlanner.routePickerSelection(1, forceBatch = false))
        assertEquals(PickerRouteDecision.BATCH_IMPORT, BatchImportPlanner.routePickerSelection(1, forceBatch = true))
        assertEquals(PickerRouteDecision.BATCH_IMPORT, BatchImportPlanner.routePickerSelection(2, forceBatch = false))
        assertEquals(PickerRouteDecision.BATCH_IMPORT, BatchImportPlanner.routePickerSelection(30, forceBatch = false))
    }

    @Test
    fun mergeSelectionPreservesOrderDeduplicatesAndCapsAtThirty() {
        val existing = (1..26).map { "content://media/$it" }
        val incoming = listOf(
            "content://media/2",   // duplicate
            "content://media/27",  // added
            "content://media/28",  // added
            "content://media/28",  // duplicate in incoming
            "content://media/29",  // added
            "content://media/30",  // added (cap reached)
            "content://media/31",  // dropped over max
            "content://media/32"   // dropped over max
        )

        val result = BatchImportPlanner.mergeSelection(existing, incoming, maxItems = 30)

        assertEquals(30, result.merged.size)
        assertEquals("content://media/1", result.merged.first())
        assertEquals("content://media/30", result.merged.last())
        assertEquals(4, result.addedCount)
        assertEquals(2, result.duplicateCount)
        assertEquals(2, result.droppedOverMaxCount)
    }

    @Test
    fun planPackDistributionFitsWithoutOverflow() {
        val plan = BatchImportPlanner.planPackDistribution(
            totalItems = 8,
            existingStickersInPack = 22,
            createOverflowPack = true
        )

        assertEquals(8, plan.remainingSlotsInPrimary)
        assertEquals(8, plan.primaryPackCount)
        assertEquals(0, plan.overflowPackCount)
        assertEquals(0, plan.skippedCount)
        assertFalse(plan.needsOverflowPack)
        assertEquals(8, plan.totalPlannedImports)
    }

    @Test
    fun planPackDistributionSplitsIntoOverflowPackWhenEnabled() {
        val plan = BatchImportPlanner.planPackDistribution(
            totalItems = 10,
            existingStickersInPack = 26,
            createOverflowPack = true
        )

        assertEquals(4, plan.remainingSlotsInPrimary)
        assertEquals(4, plan.primaryPackCount)
        assertEquals(6, plan.overflowPackCount)
        assertEquals(0, plan.skippedCount)
        assertTrue(plan.needsOverflowPack)
        assertEquals(10, plan.totalPlannedImports)
    }

    @Test
    fun planPackDistributionSkipsExcessWhenOverflowDisabled() {
        val plan = BatchImportPlanner.planPackDistribution(
            totalItems = 10,
            existingStickersInPack = 26,
            createOverflowPack = false
        )

        assertEquals(4, plan.remainingSlotsInPrimary)
        assertEquals(4, plan.primaryPackCount)
        assertEquals(0, plan.overflowPackCount)
        assertEquals(6, plan.skippedCount)
        assertFalse(plan.needsOverflowPack)
        assertEquals(4, plan.totalPlannedImports)
    }

    @Test
    fun planPackDistributionHandlesAlreadyFullPack() {
        val withOverflow = BatchImportPlanner.planPackDistribution(
            totalItems = 5,
            existingStickersInPack = 30,
            createOverflowPack = true
        )
        assertEquals(0, withOverflow.primaryPackCount)
        assertEquals(5, withOverflow.overflowPackCount)
        assertTrue(withOverflow.needsOverflowPack)

        val withoutOverflow = BatchImportPlanner.planPackDistribution(
            totalItems = 5,
            existingStickersInPack = 30,
            createOverflowPack = false
        )
        assertEquals(0, withoutOverflow.totalPlannedImports)
        assertEquals(5, withoutOverflow.skippedCount)
        assertFalse(withoutOverflow.needsOverflowPack)
    }

    @Test
    fun buildContinuationPackNameAvoidsCollisionsAndRespectsMaxLength() {
        val first = BatchImportPlanner.buildContinuationPackName("Memes", setOf("Memes"))
        assertEquals("Memes (Teil 2)", first)

        val second = BatchImportPlanner.buildContinuationPackName(
            "Memes (Teil 2)",
            setOf("Memes", "Memes (Teil 2)")
        )
        assertEquals("Memes (Teil 3)", second)

        val longBase = "A".repeat(140)
        val clamped = BatchImportPlanner.buildContinuationPackName(longBase, emptySet())
        assertTrue(clamped.length <= BatchImportPlanner.MAX_PACK_NAME_LENGTH)
        assertTrue(clamped.endsWith(" (Teil 2)"))
    }

    @Test
    fun formatBatchSummaryCoversNormalOverflowAndErrors() {
        val normal = BatchImportPlanner.formatBatchSummary(
            addedPrimary = 6,
            primaryPackName = "Reaktionen"
        )
        assertEquals("6 Sticker in „Reaktionen“ eingefügt ✓", normal)

        val overflow = BatchImportPlanner.formatBatchSummary(
            addedPrimary = 4,
            primaryPackName = "Reaktionen",
            addedOverflow = 5,
            overflowPackName = "Reaktionen (Teil 2)",
            failedCount = 1
        )
        assertTrue(overflow.contains("9 Sticker eingefügt"))
        assertTrue(overflow.contains("4 in „Reaktionen“"))
        assertTrue(overflow.contains("5 in „Reaktionen (Teil 2)“"))
        assertTrue(overflow.contains("1 Bild konnte nicht geladen werden"))

        val skipped = BatchImportPlanner.formatBatchSummary(
            addedPrimary = 3,
            primaryPackName = "Voll",
            skippedCount = 2
        )
        assertTrue(skipped.contains("2 Bilder wegen 30er-Limit übersprungen"))
    }
}
