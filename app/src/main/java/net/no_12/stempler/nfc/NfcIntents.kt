package net.no_12.stempler.nfc

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build

/** UID of the scanned tag like "04:5B:3A", or null if this is no NFC intent. */
fun Intent.scannedTagUid(): String? {
    if (action != NfcAdapter.ACTION_NDEF_DISCOVERED &&
        action != NfcAdapter.ACTION_TAG_DISCOVERED &&
        action != NfcAdapter.ACTION_TECH_DISCOVERED
    ) return null

    val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(NfcAdapter.EXTRA_TAG)
    }
    val id = tag?.id ?: getByteArrayExtra(NfcAdapter.EXTRA_ID)
    return id?.takeIf { it.isNotEmpty() }?.joinToString(":") { "%02X".format(it) }
}
