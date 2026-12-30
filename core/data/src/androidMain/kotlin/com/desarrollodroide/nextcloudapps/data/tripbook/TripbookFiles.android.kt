package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.data.applicationContext

internal actual fun tripbookFilesRoot(): String = "${applicationContext().noBackupFilesDir.absolutePath}/tripbook"
