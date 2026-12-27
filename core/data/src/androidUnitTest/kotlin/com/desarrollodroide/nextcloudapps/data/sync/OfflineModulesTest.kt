package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A new module that nobody registers compiles all the same. Its changes would only go up with its screen open, and signing
 * out would leave its data on the device.
 */
class OfflineModulesTest {

    @Test
    fun `whatever has a database is registered as an offline module`() {
        val databases = File("src/commonMain/kotlin").walk()
            .filter { it.name.endsWith("Database.kt") && "@Database(" in it.readText() }
            .map { it.name.removeSuffix("Database.kt").lowercase() }

        assertEquals(databases.toSet(), RealModules().koin.getAll<OfflineModule>().map { it.name }.toSet())
    }
}
