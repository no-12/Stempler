package net.no_12.stempler.nfc

/** A tag held to the phone is reported repeatedly. It counts again only after it was taken away. */
class TagScanFilter {
    private var lastUid: String? = null
    private var lastMillis = 0L

    /** @param now monotonic time */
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
