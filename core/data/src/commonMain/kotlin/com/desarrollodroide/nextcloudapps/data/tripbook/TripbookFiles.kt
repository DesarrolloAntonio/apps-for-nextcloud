package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** Where the images of Tripbook live: out of the backups, and where the system does not delete them on its own. */
internal expect fun tripbookFilesRoot(): String

/**
 * The images on this device. They are named by their path inside [root], which is what the database keeps: on iOS the
 * folder of the app changes place with each update.
 */
internal class TripbookFiles(private val root: () -> String = ::tripbookFilesRoot) {

    fun absolute(path: String): String = "${root()}/$path"

    fun write(path: String, bytes: ByteArray) {
        val file = Path(absolute(path))
        file.parent?.let { SystemFileSystem.createDirectories(it) }
        // Whole or not at all: half an image would be taken for good.
        val part = Path("${absolute(path)}.part")
        SystemFileSystem.sink(part).buffered().use { it.write(bytes) }
        SystemFileSystem.atomicMove(part, file)
    }

    fun read(path: String): ByteArray? {
        val file = Path(absolute(path))
        if (!SystemFileSystem.exists(file)) return null
        return SystemFileSystem.source(file).buffered().use { it.readByteArray() }
    }

    fun exists(path: String): Boolean = SystemFileSystem.exists(Path(absolute(path)))

    /** A file, or a folder with everything in it. */
    fun delete(path: String) = delete(Path(absolute(path)))

    fun deleteAll() = delete(Path(root()))

    private fun delete(path: Path) {
        val metadata = SystemFileSystem.metadataOrNull(path) ?: return
        if (metadata.isDirectory) SystemFileSystem.list(path).forEach(::delete)
        SystemFileSystem.delete(path, mustExist = false)
    }
}
