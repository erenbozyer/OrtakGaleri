package com.example.ortakgaleri.domain.log

import java.time.Instant

data class PatternLogEntry(
    val id: Long,
    val timestamp: Instant,
    val patternName: String,
    val component: String,
    val detail: String
)

class PatternTraceRecorder {
    private val entries = mutableListOf<PatternLogEntry>()
    private var nextId = 1L

    @Synchronized
    fun record(timestamp: Instant, patternName: String, component: String, detail: String) {
        entries.add(
            0,
            PatternLogEntry(
                id = nextId++,
                timestamp = timestamp,
                patternName = patternName,
                component = component,
                detail = detail
            )
        )
        if (entries.size > 100) {
            entries.removeAt(entries.lastIndex)
        }
    }

    @Synchronized
    fun snapshot(): List<PatternLogEntry> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
