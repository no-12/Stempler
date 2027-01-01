package net.no_12.stempler

import org.junit.rules.ExternalResource
import net.no_12.stempler.data.local.WorkDatabase

/** Tests share the process and with it the database instance of the app. */
class FreshDatabaseRule : ExternalResource() {
    override fun before() {
        WorkDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }
}
