package com.github.melancholic.fintrace.importer.service

import com.github.melancholic.fintrace.importer.domain.*
import com.github.melancholic.fintrace.importer.exception.InvalidChronicleException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OffsetConversionTest {

    @Test
    fun `a time takes the offset in force on its own date`() {
        assertEquals(OffsetDateTime.parse("2026-07-15T23:59:59-04:00"), LocalDateTime.parse("2026-07-15T23:59:59").toOffset(ZONE))
        assertEquals(OffsetDateTime.parse("2026-01-15T23:59:59-05:00"), LocalDateTime.parse("2026-01-15T23:59:59").toOffset(ZONE))
    }

    @Test
    fun `a time in the spring gap moves forward by the gap`() {
        assertEquals(OffsetDateTime.parse("2026-03-08T03:30-04:00"), LocalDateTime.parse("2026-03-08T02:30").toOffset(ZONE))
    }

    @Test
    fun `a time in the autumn overlap takes the earlier offset`() {
        assertEquals(OffsetDateTime.parse("2026-11-01T01:30-04:00"), LocalDateTime.parse("2026-11-01T01:30").toOffset(ZONE))
    }

    @Test
    fun `an account whose order survives the conversion passes`() {
        val snapshot = account(
            operations = listOf(operation(1, "2026-03-08T01:59:59"), operation(2, "2026-11-01T01:30")),
            anchors = listOf(anchor("2026-03-08T03:00"), anchor("2026-11-01T01:45")),
        )

        assertDoesNotThrow { snapshot.checkOrderSurvives(ZONE) }
    }

    @Test
    fun `an operation moved past a later anchor fails, naming the entry`() {
        val snapshot = account(
            operations = listOf(operation(42, "2026-03-08T02:59:59.999999")),
            anchors = listOf(anchor("2026-03-08T03:00")),
        )

        val e = assertFailsWith<InvalidChronicleException> { snapshot.checkOrderSurvives(ZONE) }
        assertTrue(e.message!!.contains("entry 42"), e.message)
    }

    @Test
    fun `an operation moved onto an anchor's instant fails`() {
        val snapshot = account(
            operations = listOf(operation(7, "2026-03-08T02:00")),
            anchors = listOf(anchor("2026-03-08T03:00")),
        )

        assertFailsWith<InvalidChronicleException> { snapshot.checkOrderSurvives(ZONE) }
    }

    @Test
    fun `a transfer leg moved past an anchor fails too`() {
        val snapshot = account(
            transfers = listOf(
                SnapshotTransfer(
                    UUID.randomUUID(),
                    9,
                    LocalDateTime.parse("2026-03-08T02:30"),
                    SnapshotTransferLeg(UUID.randomUUID(), BigDecimal.ONE),
                    SnapshotTransferLeg(ACCOUNT_ID, BigDecimal.ONE),
                    null,
                )
            ),
            anchors = listOf(anchor("2026-03-08T03:15")),
        )

        val e = assertFailsWith<InvalidChronicleException> { snapshot.checkOrderSurvives(ZONE) }
        assertTrue(e.message!!.contains("entry 9"), e.message)
    }

    @Test
    fun `an opening balance overtaken by its account's first operation fails`() {
        val snapshot = account(
            openedAt = "2026-03-08T03:00",
            operations = listOf(operation(5, "2026-03-08T02:30")),
        )

        assertFailsWith<InvalidChronicleException> { snapshot.checkOrderSurvives(ZONE) }
    }

    private fun account(
        openedAt: String = "2026-01-01T00:00",
        operations: List<SnapshotOperation> = emptyList(),
        transfers: List<SnapshotTransfer> = emptyList(),
        anchors: List<SnapshotAnchor> = emptyList(),
    ) = ChronicleSnapshot(
        accounts = listOf(SnapshotAccount(ACCOUNT_ID, 1, "Cash", "EUR", BigDecimal.ZERO, LocalDateTime.parse(openedAt), false)),
        categories = emptyList(),
        operations = operations,
        transfers = transfers,
        anchors = anchors,
        diagnostics = emptyList(),
        renumbering = null,
    )

    private fun operation(uid: Long, at: String) = SnapshotOperation(
        UUID.randomUUID(),
        uid,
        LocalDateTime.parse(at),
        BigDecimal.ONE,
        CategoryType.EXPENSE,
        ACCOUNT_ID,
        null,
        null
    )

    private fun anchor(at: String) = SnapshotAnchor(UUID.randomUUID(), ACCOUNT_ID, LocalDateTime.parse(at), BigDecimal.ONE)

    private companion object {
        val ZONE: ZoneId = ZoneId.of("America/New_York")
        val ACCOUNT_ID: UUID = UUID.randomUUID()
    }
}
