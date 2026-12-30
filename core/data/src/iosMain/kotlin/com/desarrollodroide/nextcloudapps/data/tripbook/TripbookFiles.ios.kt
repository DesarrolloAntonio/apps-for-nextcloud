package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.data.database.notBackedUpPath

internal actual fun tripbookFilesRoot(): String = "${notBackedUpPath()}/tripbook"
