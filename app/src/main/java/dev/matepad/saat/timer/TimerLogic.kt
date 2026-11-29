package dev.matepad.saat.timer

// İşletim sisteminden gelen eski veya erken tetik yeni sayacı bitirmemeli.
internal fun timerDue(start: Long?, remaining: Long, signal: Long, now: Long): Boolean =
    start != null && remaining > 0 && start + remaining == signal && now >= signal

fun remainingMillis(duration: Long, startedAt: Long, now: Long): Long =
    if (now < startedAt) 0L else (duration - (now - startedAt)).coerceAtLeast(0L)
