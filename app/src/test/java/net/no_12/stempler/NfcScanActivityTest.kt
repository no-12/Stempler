package net.no_12.stempler

import org.xmlpull.v1.XmlPullParser
import android.nfc.tech.NfcV
import android.nfc.tech.NfcF
import android.nfc.tech.NfcB
import android.nfc.tech.NfcA
import android.content.pm.PackageManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import net.no_12.stempler.data.local.WorkDatabase
import net.no_12.stempler.data.model.UserProfile
import net.no_12.stempler.data.repository.WorkRepository
import net.no_12.stempler.nfc.NfcScanComponent
import net.no_12.stempler.nfc.scannedTagUid

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NfcScanActivityTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository by lazy { WorkRepository(WorkDatabase.getDatabase(context)) }

    @get:Rule
    val freshDatabase = FreshDatabaseRule()

    /** Scans a tag while the app is closed and returns what was opened. */
    private fun scan(vararg uid: Byte): Intent? {
        val intent = Intent(NfcAdapter.ACTION_TAG_DISCOVERED).putExtra(NfcAdapter.EXTRA_ID, uid)
        val activity = Robolectric.buildActivity(NfcScanActivity::class.java, intent).setup().get()
        val end = System.nanoTime() + 20_000_000_000
        while (!activity.isFinishing && System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(activity.isFinishing)
        return shadowOf(activity).nextStartedActivity
    }

    @Test
    fun `only a registered tag opens the app`() {
        val alias = context.packageManager.getActivityInfo(ComponentName(context, NfcScanComponent.ALIAS), 0)
        assertEquals(NfcScanActivity::class.java.name, alias.targetActivity)

        runBlocking { repository.saveProfile(UserProfile(registeredTagUid = "04:5B")) }
        assertNull(scan(0x0A, 0x0B))

        val opened = scan(0x04, 0x5B)!!
        assertEquals(MainActivity::class.java.name, opened.component?.className)
        assertEquals("04:5B", opened.scannedTagUid())

        runBlocking { repository.saveProfile(UserProfile()) }
        assertNull(scan(0x04, 0x5B))
    }

    @Test
    fun `tags of every technology are declared for the filter`() {
        val alias = context.packageManager.getActivityInfo(
            ComponentName(context, NfcScanComponent.ALIAS), PackageManager.GET_META_DATA or PackageManager.MATCH_DISABLED_COMPONENTS
        )
        val technologies = mutableListOf<String>()
        alias.loadXmlMetaData(context.packageManager, NfcAdapter.ACTION_TECH_DISCOVERED).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.TEXT) technologies += xml.text
            }
        }
        assertEquals(listOf(NfcA::class, NfcB::class, NfcF::class, NfcV::class).map { it.java.name }, technologies)
    }
}
