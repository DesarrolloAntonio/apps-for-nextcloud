package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter

class BookmarksTypeConverters {

    @TypeConverter
    fun fromStringList(list: List<String>): String {
        return list.joinToString("|")
    }

    @TypeConverter
    fun toStringList(data: String): List<String> {
        if (data.isBlank()) return emptyList()
        return data.split("|")
    }

    @TypeConverter
    fun fromIntList(list: List<Int>): String {
        return list.joinToString("|")
    }

    @TypeConverter
    fun toIntList(data: String): List<Int> {
        if (data.isBlank()) return emptyList()
        return data.split("|").mapNotNull { it.toIntOrNull() }
    }
}
