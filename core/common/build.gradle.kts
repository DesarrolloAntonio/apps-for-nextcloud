plugins {
    alias(libs.plugins.nextcloudapps.kotlinMultiplatform)
    alias(libs.plugins.nextcloudapps.composeMultiplatform)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.nextcloud.apps.resources"
    generateResClass = always
}
