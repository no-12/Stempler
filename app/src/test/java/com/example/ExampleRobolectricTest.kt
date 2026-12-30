package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.RoundingMode
import com.example.data.local.Converters
import com.example.data.model.Transport
import com.example.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Stempler", appName)
    }

    @Test
    fun `test 15 minute rounding`() {
        assertEquals(0, TimeUtils.roundMinutes(7, RoundingMode.FIFTEEN_MIN))
        assertEquals(15, TimeUtils.roundMinutes(8, RoundingMode.FIFTEEN_MIN))
        assertEquals(60, TimeUtils.roundMinutes(58, RoundingMode.FIFTEEN_MIN))
        assertEquals(53, TimeUtils.roundMinutes(53, RoundingMode.EXACT))
    }

    @Test
    fun `test transport options alphabetical order`() {
        val expected = listOf("Auto", "Fahrrad", "Mitfahrt", "Motorrad", "Öffentliche Verkehrsmittel", "Zu Fuß")
        assertEquals(expected, Transport.entries.map { it.displayName })
    }

    @Test
    fun `transport is stored with the names of older versions`() {
        val converters = Converters()
        Transport.entries.forEach { assertEquals(it, converters.toTransport(converters.fromTransport(it))) }
        assertEquals("Öffentliche Verkehrsmittel", converters.fromTransport(Transport.PUBLIC))
        assertEquals(null, converters.toTransport(null))
    }

    @Test
    fun `test isHomeWorkplace detection`() {
        assertTrue(TimeUtils.isHomeWorkplace("Home"))
        assertTrue(TimeUtils.isHomeWorkplace("Home Office"))
        assertTrue(TimeUtils.isHomeWorkplace("Zuhause"))
        assertTrue(TimeUtils.isHomeWorkplace("Home-Office"))
        assertFalse(TimeUtils.isHomeWorkplace("Office"))
        assertFalse(TimeUtils.isHomeWorkplace("Büro"))
        assertFalse(TimeUtils.isHomeWorkplace("Kunde"))
    }
}
