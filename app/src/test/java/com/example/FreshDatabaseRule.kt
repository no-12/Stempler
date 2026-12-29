package com.example

import com.example.data.local.WorkDatabase
import org.junit.rules.ExternalResource

/**
 * The app's database instance lives as long as the process, which several tests share.
 * This lets every test start with a new, empty one.
 */
class FreshDatabaseRule : ExternalResource() {
    override fun before() {
        WorkDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }
}
