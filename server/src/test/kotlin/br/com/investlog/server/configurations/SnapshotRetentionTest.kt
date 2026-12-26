package br.com.investlog.server.configurations

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SnapshotRetentionTest {

    private val today: LocalDate = LocalDate.of(2026, 1, 31)

    @Test
    fun `the cutoff is the first day of the current month minus the chosen months`() {
        assertEquals(LocalDate.of(2025, 11, 1), SnapshotRetention.TWO_MONTHS.cutoffOn(today))
        assertEquals(LocalDate.of(2025, 7, 1), SnapshotRetention.SIX_MONTHS.cutoffOn(today))
        assertEquals(LocalDate.of(2025, 1, 1), SnapshotRetention.ONE_YEAR.cutoffOn(today))
    }

    @Test
    fun `keeping the history forever has no cutoff`() {
        assertNull(SnapshotRetention.FOREVER.cutoffOn(today))
    }
}
