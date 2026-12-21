package com.example.ortakgaleri.domain.time

import java.time.Duration
import java.time.Instant

interface Clock {
    fun now(): Instant
}

class SystemClock : Clock {
    override fun now(): Instant = Instant.now()
}

class MutableClock(private var current: Instant) : Clock {
    private val initial: Instant = current

    override fun now(): Instant = current

    fun advanceBy(duration: Duration) {
        current = current.plus(duration)
    }

    fun setNow(instant: Instant) {
        current = instant
    }

    fun reset() {
        current = initial
    }
}
