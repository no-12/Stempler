package net.no_12.stempler

import android.os.Looper
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf

/** For ViewModels: runs the main thread until the database has answered. */
fun waitUntil(describe: () -> String = { "" }, condition: () -> Boolean) {
    val end = System.nanoTime() + 20_000_000_000
    while (!condition() && System.nanoTime() < end) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
    assertTrue(describe(), condition())
}
