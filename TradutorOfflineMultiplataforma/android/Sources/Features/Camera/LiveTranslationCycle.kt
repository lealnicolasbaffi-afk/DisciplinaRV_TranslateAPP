package br.edu.tradutoroffline.features.camera

/** Wall-clock capture schedule, independent of OCR detections or tracker identities. */
internal class LiveTranslationCycle {
    private var nextCapture = 0L
    fun reset() { nextCapture = 0 }
    fun claim(now: Long): Boolean {
        if (now < nextCapture) return false
        nextCapture = now + INTERVAL_MS
        return true
    }
    fun remaining(now: Long) = (nextCapture - now).coerceAtLeast(0)
    companion object { const val INTERVAL_MS = 12_000L }
}
