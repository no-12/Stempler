package net.no_12.stempler

import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import net.no_12.stempler.ui.TagReader
import net.no_12.stempler.ui.TagReading
import net.no_12.stempler.ui.TagTarget

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagReaderTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val reader = TagReader(context)

    private fun setNfcEnabled(enabled: Boolean) {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_NFC, true)
        shadowOf(NfcAdapter.getDefaultAdapter(context)).setEnabled(enabled)
    }

    @Test
    fun `a tag is read once and stamps afterwards`() {
        setNfcEnabled(true)
        assertNull(reader.take("AA"))

        assertNull(reader.start(TagTarget.EditedLocation))
        assertEquals(TagTarget.EditedLocation, reader.take("AA"))
        assertEquals(TagReading(uidForLocation = "AA"), reader.reading.value)
        assertNull(reader.take("AA"))
        reader.stop()
        assertEquals(TagReading(), reader.reading.value)

        // Belongs to the profile, not to a location
        reader.start(TagTarget.AnyPlace)
        assertEquals(TagTarget.AnyPlace, reader.take("BB"))
        assertEquals(TagReading(), reader.reading.value)
    }

    @Test
    fun `nothing is read without NFC`() {
        setNfcEnabled(false)
        assertNotNull(reader.start(TagTarget.AnyPlace))
        assertNull(reader.take("AA"))
    }
}
