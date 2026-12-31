package net.no_12.stempler.nfc

/**
 * Holding a tag to the phone can report it several times in a row. Every report extends the time
 * to wait, so the same tag only counts again after it was taken away.
 */
class TagScanFilter {
    private var lastUid: String? = null
    private var lastMillis = 0L

    /** @param now time that never goes back, e.g. since the device was started */
    fun isRepeated(uid: String, now: Long): Boolean {
        val isRepeated = uid == lastUid && now - lastMillis < WAIT_MILLIS
        lastUid = uid
        lastMillis = now
        return isRepeated
    }

    private companion object {
        const val WAIT_MILLIS = 3_000L
    }
}
