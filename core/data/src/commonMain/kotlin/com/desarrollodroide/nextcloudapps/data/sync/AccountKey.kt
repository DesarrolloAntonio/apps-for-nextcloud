package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount

/** Tells the data of an account from the ones of others in the same database. The same user can be in two servers. */
internal val NextcloudAccount.key: String get() = "$username@$serverUrl"
