package com.desarrollodroide.nextcloudapps

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform