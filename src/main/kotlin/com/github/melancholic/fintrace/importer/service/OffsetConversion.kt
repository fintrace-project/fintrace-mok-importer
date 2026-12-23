package com.github.melancholic.fintrace.importer.service

import com.github.melancholic.fintrace.importer.domain.ChronicleSnapshot
import com.github.melancholic.fintrace.importer.exception.InvalidChronicleException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.*

// That date's rules: a time in a spring-forward gap moves forward, one in an autumn overlap takes the earlier offset
fun LocalDateTime.toOffset(zone: ZoneId): OffsetDateTime = atZone(zone).toOffsetDateTime()

// A gap time moved forward can overtake an anchor it preceded; each anchor must still sit strictly between its neighbours
fun ChronicleSnapshot.checkOrderSurvives(zone: ZoneId) {
    val accountUids = accounts.associate { it.id to it.uid }
    val entries = buildList {
        accounts.forEach { add(Entry(it.id, it.initialBalanceAt, true, "the opening balance at ${it.initialBalanceAt}")) }
        anchors.forEach { add(Entry(it.accountId, it.occurredAt, true, "the balance anchor at ${it.occurredAt}")) }
        operations.forEach { add(Entry(it.accountId, it.occurredAt, false, "entry ${it.uid} at ${it.occurredAt}")) }
        transfers.forEach { transfer ->
            listOf(transfer.source, transfer.target).forEach {
                add(Entry(it.accountId, transfer.occurredAt, false, "entry ${transfer.uid} at ${transfer.occurredAt}"))
            }
        }
    }

    entries.groupBy { it.accountId }.forEach { (accountId, onAccount) ->
        val sorted = onAccount.sortedWith(compareBy({ it.local }, { !it.isAnchor }))
        val instants = sorted.map { it.local.toOffset(zone).toInstant() }
        sorted.forEachIndexed { i, entry ->
            if (!entry.isAnchor) return@forEachIndexed
            val clash = (0 until i).firstOrNull { instants[it] >= instants[i] }
                ?: (i + 1 until sorted.size).firstOrNull { instants[it] <= instants[i] }
            if (clash != null) {
                throw InvalidChronicleException(
                    "In $zone, ${sorted[clash].label} and ${entry.label} of account ${accountUids[accountId]} " +
                        "land in a different order or at one instant, as a clock change reads the wall clock " +
                        "(${instants[clash]} against ${instants[i]})"
                )
            }
        }
    }
}

private data class Entry(
    val accountId: UUID,
    val local: LocalDateTime,
    val isAnchor: Boolean,
    val label: String
)
