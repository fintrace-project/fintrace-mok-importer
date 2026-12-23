package com.github.melancholic.fintrace.importer.util

import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

interface TimestampProvider {
    fun now(zone: ZoneId): LocalDateTime
}

@Component
class TimestampProviderImpl : TimestampProvider {
    override fun now(zone: ZoneId): LocalDateTime = LocalDateTime.now(zone).truncatedTo(ChronoUnit.MICROS)
}
