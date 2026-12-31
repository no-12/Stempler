package net.no_12.stempler

import org.junit.rules.ExternalResource
import net.no_12.stempler.data.local.WorkDatabase

/**
 * The app's database instance lives as long as the process, which several tests share.
 * This lets every test start with a new, empty one.
 */
class FreshDatabaseRule : ExternalResource() {
    override fun before() {
        WorkDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }
}
