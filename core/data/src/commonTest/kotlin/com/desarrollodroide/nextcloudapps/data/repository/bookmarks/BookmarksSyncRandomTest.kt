package com.desarrollodroide.nextcloudapps.data.repository.bookmarks

import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkFolderEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BookmarkTagEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.folderIds
import com.desarrollodroide.nextcloudapps.data.database.mappers.serverNames
import com.desarrollodroide.nextcloudapps.data.database.mappers.tagList
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.sync.BookmarksSyncManager
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateFolderRequest
import com.russhwolf.settings.MapSettings
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest

/**
 * The user on the device and someone on the web do anything in any order, with a connection that fails at any point. In
 * the end both sides have to say the same, and nothing that anybody wrote can be missing without a reason. A failure
 * says its seed, which repeats it.
 */
class BookmarksSyncRandomTest {

    // Every failure of the connection is logged, and here there are thousands.
    @BeforeTest
    fun silence() = Logger.setMinSeverity(Severity.Assert)

    @AfterTest
    fun speak() = Logger.setMinSeverity(Severity.Verbose)

    /** What a field can say in the end. Two people writing it at once leave two; anything else, only the last one. */
    private class Field(vararg values: Any?) {
        var valid: Set<Any?> = values.toSet()
        fun wrote(value: Any?, isAtOnce: Boolean) {
            valid = if (!isAtOnce) setOf(value) else if (valid.isEmpty()) valid else valid + value
        }

        /** It can say anything. */
        fun forget() {
            valid = emptySet()
            isForgotten = true
        }

        var isForgotten = false
            private set
    }

    /** A bookmark or a folder, for whoever has made it. */
    private class Thing(val id: Int, val name: String, val fields: Map<String, Field>, val born: Int) {
        var hasToBe = true
        var canBe = true

        /** The tags it has to have. It can have more. */
        var tags = emptySet<String>()
    }

    private inner class World(seed: Int) {
        val random = Random(seed)
        var clock = 1_800_000_000L
        val server = FakeBookmarksServer().apply {
            // The two clocks are never the same.
            val difference = listOf(0, 40, -40).random(random)
            now = { clock + difference }
            isIos = random.nextBoolean()
        }
        val dao = FakeBookmarkDao()
        val folderDao = FakeBookmarkFolderDao()
        val tagDao = FakeBookmarkTagDao()
        val settings = MapSettings()
        val guard = SignOutGuard()
        val repository = BookmarksRepositoryImpl(server, dao, folderDao, tagDao, settings, guard) { clock }
        val queue = BookmarksSyncManager(server, dao, folderDao, tagDao, guard) { clock }
        val log = mutableListOf<String>()
        val bookmarks = mutableListOf<Thing>()
        val folders = mutableListOf<Thing>()
        /** The folders that someone has deleted while something was going up. */
        private val deletedMeanwhile = mutableSetOf<Int>()
        fun isDeletedMeanwhile(folderId: Int) = deletedMeanwhile.any { server.isInside(folderId, it) }
        var made = 0
        var isInside = false
        private var isWebActing = false

        /**
         * What is done, with the id it is done to. While something is being created it has two, the one here and the
         * one the server has already given it, and nobody knows yet that they are the same.
         */
        private inner class Deed(val id: Int, val isOfWeb: Boolean, val what: (Thing) -> Unit) {
            private val told = mutableSetOf<Thing>()
            fun tell(thing: Thing) {
                if (told.add(thing)) what(thing)
            }
        }

        private val done = mutableListOf<Deed>()
        private val doneToFolders = mutableListOf<Deed>()

        /** How many things were done when the web renamed or deleted each tag. */
        private val webTagChanges = mutableListOf<Int>()

        /** The folders whose answer was lost, as they were asked for. */
        val lostFolders = mutableSetOf<Int>()
        val lostMarks = mutableSetOf<Int>()

        /** What somebody else shares, with the names and addresses that the user is going to use. */
        private val shared = server.addFolder("folder2", owner = "bob")
        val ofBob = listOf(
            server.add("https://u1.com", "One of bob", folder = shared, owner = "bob"),
            server.add("https://u4.com", "Another one", folder = shared, owner = "bob")
        ).associateWith { server.marks.getValue(it) }

        init {
            server.deleting = ::trashing
        }

        fun new(what: String) = "$what${made++}"
        fun idOf(thing: Thing) = UploadedIds.bookmark(thing.id)
        fun folderIdOf(thing: Thing) = UploadedIds.folder(thing.id)
        fun visible() = dao.stored.filter { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE }
        private fun mine() = visible().filter { it.id !in ofBob }
        private fun myFolders() = folderDao.stored
            .filter { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE && it.id != shared }
        private fun marksOfWeb() = server.liveMarks().filter { it.id !in ofBob }
        private fun foldersOfWeb() = server.liveFolders().filter { it.id != shared }
        fun things(id: Int) = bookmarks.filter { idOf(it) == id }
        fun folderThings(id: Int) = folders.filter { folderIdOf(it) == id }
        private fun toThings(id: Int, what: (Thing) -> Unit) {
            val deed = Deed(id, isWebActing, what).also { done += it }
            things(id).forEach(deed::tell)
        }

        private fun toFolderThings(id: Int, what: (Thing) -> Unit) {
            val deed = Deed(id, isWebActing, what).also { doneToFolders += it }
            folderThings(id).forEach(deed::tell)
        }

        /** A new one, with what has been done to it since [born], while it was being created. */
        private fun meet(id: Int, name: String, fields: Map<String, Field>, born: Int) {
            bookmarks += Thing(id, name, fields, born)
            things(UploadedIds.bookmark(id)).forEach { thing ->
                done.drop(maxOf(born, thing.born)).filter { UploadedIds.bookmark(it.id) == idOf(thing) }
                    .forEach { it.tell(thing) }
                if (webTagChanges.any { it >= born }) thing.tags = emptySet()
                // Its folder has been deleted at that very moment.
                if (done.size > born && server.marks[idOf(thing)]?.let(server::isLive) == false) thing.hasToBe = false
            }
        }

        private fun meetFolder(id: Int, name: String, fields: Map<String, Field>, born: Int) {
            val thing = Thing(id, name, fields, born).also { folders += it }
            doneToFolders.drop(born)
                .filter { UploadedIds.folder(it.id) == folderIdOf(thing) }
                .forEach { it.tell(thing) }
            if (doneToFolders.size > born && folderIdOf(thing).let { it in server.folders && !server.isLive(it) }) {
                thing.hasToBe = false
            }
        }

        /**
         * What the web did to one of the ids before it was known to be the same as the other. The user has two
         * different ones on screen, and what is done to one is not done to the other.
         */
        fun tellTheRest() {
            fun Deed.tellLate(thing: Thing) {
                val before = thing.fields.mapValues { it.value.valid }
                val tags = thing.tags
                tell(thing)
                thing.tags = tags
                thing.fields.forEach { (name, field) ->
                    val old = before.getValue(name)
                    field.valid = if (old.isEmpty()) emptySet() else field.valid + old
                }
            }
            done.forEachIndexed { index, deed ->
                if (deed.isOfWeb) things(UploadedIds.bookmark(deed.id))
                    .filter { index >= it.born }
                    .forEach { deed.tellLate(it) }
            }
            doneToFolders.forEachIndexed { index, deed ->
                if (deed.isOfWeb) folderThings(UploadedIds.folder(deed.id))
                    .filter { index >= it.born }
                    .forEach { deed.tellLate(it) }
            }
        }

        fun nameOf(id: Int) = things(id).joinToString("=") { it.name }.ifEmpty { "$id" }
        fun folderName(id: Int) =
            if (id == -1) "root" else folderThings(id).joinToString("=") { it.name }.ifEmpty { "$id" }

        private fun say(value: Any?) = if (value is Set<*>) value.map { folderName(it as Int) } else value
        fun anyFolder() = (myFolders().map { it.id } + -1).random(random)

        // ==================== The user ====================

        suspend fun userDoes() {
            val row = mine().randomOrNull(random)
            when (random.nextInt(16)) {
                0, 1 -> userAdds(url = "https://${new("u")}.com", title = new("mine"))
                2 -> userAdds(url = "https://${new("u")}.com", title = null)
                // The address of one that someone has already saved, or that has just been deleted or changed here.
                3 -> server.marks.values.randomOrNull(random)?.let { known ->
                    userAdds(known.url, title = new("again").takeIf { random.nextBoolean() })
                }
                4, 5 -> row?.let { userEdits(it, "title", new("t")) }
                6 -> row?.let { userEdits(it, "description", new("d")) }
                7 -> row?.let { userEdits(it, "url", "https://${new("changed")}.com") }
                8 -> row?.let { userEdits(it, "folders", setOf(anyFolder())) }
                9 -> row?.let { userDeletes(it) }
                10 -> userAddsFolder()
                11, 12 -> row?.let { userTags(it) }
                13 -> tagDao.stored.filter { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE }.randomOrNull(random)
                    ?.let { userRenamesTag(it.name) }
                14 -> tagDao.stored.filter { it.syncStatus != BookmarksSyncStatus.PENDING_DELETE }.randomOrNull(random)
                    ?.let { userDeletesTag(it.name) }
                else -> myFolders().randomOrNull(random)?.let { userChangesFolder(it) }
            }
        }

        private suspend fun userAdds(url: String, title: String?) {
            val folder = anyFolder()
            log += "user adds $url as $title in ${folderName(folder)}"
            val description = if (random.nextBoolean()) new("d") else ""
            val before = dao.stored.map { it.id }.toSet()
            // One that comes back from the trash says what it said then.
            server.marks.values.firstOrNull { it.url == server.normal(url) && !server.isLive(it) }
                ?.let { mark -> things(mark.id).forEach { thing -> thing.fields.values.forEach { it.forget() } } }
            val since = done.size
            val result = repository.createBookmark(account, url, title, description, folders = listOf(folder))
            val id = result.getOrElse { log += "  -> refused"; return }.id
            val said = mapOf(
                "url" to Field(url),
                "title" to if (title == null) Field() else Field(title),
                "description" to if (description.isEmpty()) Field() else Field(description)
            )
            log += "  -> $id"
            // Also if it is one that was already here: it is the same one from now on.
            meet(id, title ?: url, said, since)
            // Something can have been done to it meanwhile, before or after it was saved.
            val isThere = server.marks[id]?.let(server::isLive) != false
            if (id in before) things(id).forEach { thing ->
                thing.hasToBe = isThere
                thing.canBe = isThere
                if (title != null) thing.fields.getValue("title").wrote(title, isAtOnce = true)
                if (description.isNotEmpty()) thing.fields.getValue("description").wrote(description, isAtOnce = true)
            }
        }

        private suspend fun userEdits(row: BookmarkEntity, field: String, value: Any) {
            val there = server.marks[row.id]
            val isSeen = there == null || when (field) {
                "title" -> there.title == row.title
                "description" -> there.description == row.description
                "url" -> there.url == row.url
                else -> server.placesOf(there) == row.folderIds.toSet()
            }
            log += "user edits ${nameOf(row.id)}: $field = ${say(value)}"
            toThings(row.id) { it.fields[field]?.wrote(value, isAtOnce = !isSeen) }
            val request = when (field) {
                "title" -> UpdateBookmarkRequest(title = value as String)
                "description" -> UpdateBookmarkRequest(description = value as String)
                "url" -> UpdateBookmarkRequest(url = value as String)
                else -> UpdateBookmarkRequest(folders = (value as Set<*>).map { it as Int })
            }
            val result = repository.updateBookmark(account, row.id, request)
            if (result.isFailure) {
                log += "  -> refused: ${result.exceptionOrNull()?.message}"
                val left = server.marks[row.id]
                toThings(row.id) { thing ->
                    left?.let { thing.fields[field]?.wrote(valueOf(it, field), isAtOnce = true) }
                }
            }
        }

        // ==================== Tags ====================

        /** The ones that someone has taken away and nobody has written since. */
        val goneTags = mutableSetOf<String>()

        private fun anyTags(): Set<String> = buildSet {
            add(new("tag"))
            (server.tags() + dao.stored.flatMap { it.tagList } + goneTags)
                .shuffled(random).take(random.nextInt(3)).forEach(::add)
        }

        private suspend fun userTags(row: BookmarkEntity) {
            val tags = if (random.nextInt(4) == 0) emptySet() else anyTags()
            log += "user tags ${nameOf(row.id)} with $tags"
            goneTags -= tags
            val isSeen = server.marks[row.id]?.let { it.tags == row.tagList.toSet() } != false
            toThings(row.id) { it.tags = if (isSeen) tags else emptySet() }
            repository.updateBookmark(account, row.id, UpdateBookmarkRequest(tags = tags.toList()))
                .onFailure { log += "  -> refused"; toThings(row.id) { it.tags = emptySet() } }
        }

        private suspend fun userRenamesTag(old: String) {
            val name = server.tags().randomOrNull(random).takeIf { random.nextInt(3) == 0 && it != old } ?: new("tag")
            log += "user renames tag $old to $name"
            goneTags += old
            goneTags -= name
            bookmarks.forEach { if (old in it.tags) it.tags = it.tags - old + name }
            if (repository.renameTag(account, old, name).isFailure) {
                log += "  -> refused"
                goneTags -= old
                bookmarks.forEach { it.tags -= setOf(old, name) }
            }
        }

        private suspend fun userDeletesTag(tag: String) {
            log += "user deletes tag $tag"
            goneTags += tag
            bookmarks.forEach { it.tags -= tag }
            repository.deleteTag(account, tag).getOrThrow()
        }

        private fun webTags(mark: FakeBookmarksServer.Mark) {
            val tags = anyTags()
            log += "web tags ${nameOf(mark.id)} with $tags"
            goneTags -= tags
            val isAtOnce = tagDao.stored.any { it.isPending() } || dao.stored.any {
                it.syncStatus != BookmarksSyncStatus.SYNCED && (it.id == mark.id || server.normal(it.url) == mark.url)
            }
            toThings(mark.id) { it.tags = if (isAtOnce) emptySet() else tags }
            // One that waits here with the same address may already be there.
            if (isAtOnce) dao.stored.filter { server.normal(it.url) == mark.url }
                .flatMap { things(it.id) }
                .forEach { it.tags = emptySet() }
            server.change(mark.id) { it.copy(tags = tags) }
        }

        private fun webChangesTag(old: String, name: String?) {
            log += if (name == null) "web deletes tag $old" else "web renames tag $old to $name"
            webTagChanges += done.size
            val isHere = isPending(old) || (name != null && isPending(name))
            if (!isHere) goneTags += old
            if (name != null) goneTags -= name
            bookmarks.forEach { if (old in it.tags) it.tags = it.tags - old + setOfNotNull(name.takeUnless { isHere }) }
            // The user was giving it another name.
            val names = tagDao.stored
                .filter { it.isPending() && (old in it.serverNames || old == it.name) }
                .map { it.name }
            bookmarks.forEach { it.tags -= names }
            server.changeTag(old, name)
        }

        private fun BookmarkTagEntity.isPending() = syncStatus != BookmarksSyncStatus.SYNCED

        /** Whether the user has written it here and it has not gone up. */
        private fun isPending(tag: String) =
            tagDao.stored.any { it.isPending() && (it.name == tag || tag in it.serverNames) } ||
            dao.stored.any { it.syncStatus != BookmarksSyncStatus.SYNCED && tag in it.tagList }

        private suspend fun userDeletes(row: BookmarkEntity) {
            log += "user deletes ${nameOf(row.id)}"
            // While it goes up, or when nobody knows whether it did, one that was already there with its address stays.
            val sentAt = row.sentAt
            val mayBeAnother = row.id < 0 && sentAt != null &&
                server.marks.values.any { it.url == server.normal(row.url) && it.added < sentAt - 60 }
            toThings(row.id) {
                it.hasToBe = false
                it.canBe = mayBeAnother
                // If it is saved again, it is as the server had it.
                it.fields.values.forEach { field -> field.forget() }
                it.tags = emptySet()
            }
            // If it went out, it can be the one the server made then.
            if (row.id < 0 && sentAt != null) server.marks.values
                .filter { it.url == server.normal(row.url) && it.added in sentAt - 200..sentAt + 200 }
                .forEach { mark -> toThings(mark.id) { it.hasToBe = false } }
            repository.deleteBookmark(account, row.id).onFailure { log += "  -> refused" }
        }

        private suspend fun userAddsFolder() {
            val title = new("folder")
            val parent = anyFolder()
            log += "user adds $title in ${folderName(parent)}"
            val since = doneToFolders.size
            val id = repository.createFolder(account, title, parent).getOrElse { log += "  -> refused"; return }.id
            log += "  -> $id"
            meetFolder(id, title, mapOf("title" to Field(title), "parent" to Field(parent)), since)
        }

        private suspend fun userChangesFolder(row: BookmarkFolderEntity) {
            val there = server.folders[row.id]
            when (random.nextInt(4)) {
                0, 1 -> {
                    val title = new("renamed")
                    log += "user renames ${folderName(row.id)} to $title"
                    toFolderThings(row.id) {
                        it.fields.getValue("title").wrote(title, isAtOnce = there != null && there.title != row.title)
                    }
                    repository.updateFolder(account, row.id, UpdateFolderRequest(title = title))
                        .onFailure { log += "  -> refused" }
                }
                2 -> {
                    val inside = subtree(row.id)
                    val parent = (myFolders().map { it.id } + -1).filterNot { it in inside }.random(random)
                    log += "user moves ${folderName(row.id)} to ${folderName(parent)}"
                    toFolderThings(row.id) {
                        val isAtOnce = there != null && there.parent != row.parentFolder
                        it.fields.getValue("parent").wrote(parent, isAtOnce)
                    }
                    repository.updateFolder(account, row.id, UpdateFolderRequest(parentFolder = parent)).onFailure {
                        log += "  -> refused"
                        folderThings(row.id).forEach { thing ->
                            thing.fields.getValue("parent").wrote(there?.parent, isAtOnce = true)
                        }
                    }
                }
                else -> {
                    log += "user deletes folder ${folderName(row.id)}"
                    val gone = subtree(row.id)
                    gone.forEach { id -> toFolderThings(id) { it.hasToBe = false; it.canBe = true } }
                    toFolderThings(row.id) { it.canBe = false }
                    dao.stored.filter { stored -> stored.folderIds.all { it in gone } }
                        // One that never got to the server does not go to its trash with the folder.
                        .filter { row ->
                            server.marks.values.any { it.id == row.id || it.url == server.normal(row.url) }
                        }
                        .forEach { stored -> toThings(stored.id) { it.hasToBe = false } }
                    repository.deleteFolder(account, row.id).onFailure { log += "  -> refused" }
                }
            }
        }

        private fun subtree(id: Int): Set<Int> {
            val all = mutableSetOf(id)
            while (all.addAll(folderDao.stored.filter { it.parentFolder in all }.map { it.id })) Unit
            return all
        }

        // ==================== Someone on the web ====================

        fun othersDo() {
            isWebActing = true
            somethingOnTheWeb()
            isWebActing = false
        }

        private fun somethingOnTheWeb() {
            val mark = marksOfWeb().randomOrNull(random)
            val target = (foldersOfWeb().map { it.id } + -1).random(random)
            when (random.nextInt(12)) {
                0, 1 -> {
                    val title = new("theirs")
                    val url = "https://${new("w")}.com"
                    val text = new("d")
                    log += "web adds $title ($url)"
                    val id = server.add(url, title, text, folder = target)
                    bookmarks += Thing(
                        id, title,
                        mapOf(
                            "url" to Field(url), "title" to Field(title), "description" to Field(text),
                            "folders" to Field(setOf(target))
                        ),
                        done.size
                    )
                }
                2 -> mark?.let { webEdits(it, "title", new("wt")) }
                3 -> mark?.let { webEdits(it, "description", new("wd")) }
                4 -> mark?.let { webEdits(it, "folders", setOf(target)) }
                5 -> mark?.let {
                    log += "web deletes ${nameOf(it.id)}"
                    toThings(it.id) { thing -> thing.hasToBe = false }
                    server.moveToTrash(it.id)
                }
                6 -> {
                    val title = new("webfolder")
                    log += "web adds $title in ${folderName(target)}"
                    folders += Thing(
                        server.addFolder(title, target), title,
                        mapOf("title" to Field(title), "parent" to Field(target)), doneToFolders.size
                    )
                }
                7 -> mark?.let { webTags(it) }
                8 -> server.tags().randomOrNull(random)?.let { webChangesTag(it, name = new("tag")) }
                9 -> server.tags().randomOrNull(random)?.let { webChangesTag(it, name = null) }
                else -> foldersOfWeb().randomOrNull(random)?.let { webChangesFolder(it) }
            }
        }

        private fun valueOf(mark: FakeBookmarksServer.Mark, field: String): Any = when (field) {
            "title" -> mark.title
            "description" -> mark.description
            "url" -> mark.url
            else -> server.placesOf(mark)
        }

        private fun webEdits(mark: FakeBookmarksServer.Mark, field: String, value: Any) {
            log += "web edits ${nameOf(mark.id)}: $field = ${say(value)}"
            // Written here and not uploaded yet, or still being uploaded.
            val isAtOnce = dao.stored.any { row ->
                (row.id == mark.id && row.syncStatus != BookmarksSyncStatus.SYNCED &&
                    field in (row.touchedFields() ?: setOf(field))) ||
                    (server.normal(row.url) == mark.url && row.syncStatus == BookmarksSyncStatus.PENDING_CREATE)
            }
            toThings(mark.id) {
                it.fields[field]?.wrote(value, isAtOnce)
                // Out of the trash, if it was there.
                if (field == "folders") it.canBe = true
            }
            server.change(mark.id) {
                when (field) {
                    "title" -> it.copy(title = value as String)
                    "description" -> it.copy(description = value as String)
                    else -> it.copy(places = (value as Set<*>).associate { id -> id as Int to true })
                }
            }
        }

        private fun webChangesFolder(folder: FakeBookmarksServer.Folder) {
            val isAtOnce = folderDao.stored.any {
                it.syncStatus != BookmarksSyncStatus.SYNCED && (it.id == folder.id || it.title == folder.title)
            }
            when (random.nextInt(4)) {
                0, 1 -> {
                    val title = new("webrenamed")
                    log += "web renames ${folderName(folder.id)} to $title"
                    toFolderThings(folder.id) { it.fields.getValue("title").wrote(title, isAtOnce) }
                    server.folders[folder.id] = folder.copy(title = title)
                }
                2 -> {
                    val parent = (foldersOfWeb().map { it.id } + -1)
                        .filterNot { server.isInside(it, folder.id) }.random(random)
                    log += "web moves ${folderName(folder.id)} to ${folderName(parent)}"
                    toFolderThings(folder.id) { it.fields.getValue("parent").wrote(parent, isAtOnce) }
                    server.folders[folder.id] = folder.copy(parent = parent)
                }
                else -> {
                    log += "web deletes folder ${folderName(folder.id)}"
                    trashing { server.trashFolder(folder.id) }
                }
            }
        }

        /** What goes away with a folder can be got back from the trash with it. */
        private fun trashing(block: () -> Unit) {
            val marks = server.liveMarks().map { it.id }
            val live = server.liveFolders().map { it.id }
            block()
            marks.filterNot { server.isLive(server.marks.getValue(it)) }
                .forEach { id -> toThings(id) { it.hasToBe = false } }
            val gone = live.filterNot(server::isLive)
            gone.forEach { id -> toFolderThings(id) { it.hasToBe = false } }
            // One that is being created inside at this very moment goes to the trash with it.
            if (isInside) deletedMeanwhile += gone
            if (isInside) gone.flatMap(::subtree).filter { it < 0 }
                .forEach { id -> toFolderThings(id) { it.hasToBe = false } }
        }

        // ==================== The connection ====================

        fun connectionFails() {
            val call = listOf(
                "list", "bookmark", "create", "update", "take out", "folders", "create folder", "update folder",
                "delete folder", "hash", "rename tag", "delete tag", "tags"
            ).random(random)
            val failure = if (random.nextInt(4) == 0) HttpException(500, call) else NoAnswer()
            if (random.nextInt(5) == 0) {
                log += "refused: $call"
                server.beforeNext(call) {
                    log += "  (refused: $call)"
                    refused()
                    throw HttpException(listOf(400, 403).random(random), call)
                }
            } else if (random.nextBoolean()) {
                log += "cut before $call"
                server.beforeNext(call) { throw failure }
            } else {
                log += "answer lost after $call"
                server.afterNext(call) {
                    log += "  (lost: $call)"
                    if (call == "create folder") lostFolders += server.folders.keys.max()
                    if (call == "create") answerIsLost(server.marks.getValue(server.lastPosted))
                    throw failure
                }
            }
        }

        /** What the server does not take is left as it was there, and it is told. */
        private fun refused() {
            bookmarks.forEach { thing ->
                val mark = server.marks[idOf(thing)] ?: return@forEach
                thing.fields.forEach { (field, said) -> said.wrote(valueOf(mark, field), isAtOnce = true) }
                thing.canBe = true
                thing.tags = emptySet()
            }
            folders.forEach { thing ->
                val folder = server.folders[folderIdOf(thing)] ?: return@forEach
                thing.fields.getValue("title").wrote(folder.title, isAtOnce = true)
                thing.fields.getValue("parent").wrote(folder.parent, isAtOnce = true)
                thing.canBe = true
            }
            goneTags.clear()
        }

        /** What the user wrote is there, on top of what somebody else may have written. */
        private fun answerIsLost(mark: FakeBookmarksServer.Mark) = toThings(mark.id.also { lostMarks += it }) {
            it.fields.forEach { (field, said) ->
                if (said.valid.isNotEmpty()) said.wrote(valueOf(mark, field), isAtOnce = true)
            }
        }

        /** Someone does something while the device waits for an answer. */
        fun somethingMeanwhile() {
            val call = listOf(
                "list", "create", "update", "take out", "folders", "create folder", "update folder", "hash",
                "rename tag", "delete tag", "tags"
            ).random(random)
            val isUser = random.nextBoolean()
            log += "meanwhile, in $call, ${if (isUser) "user" else "web"}"
            val what: suspend () -> Unit = {
                if (!isInside) {
                    isInside = true
                    log += "  (meanwhile, in $call)"
                    if (isUser) userDoes() else othersDo()
                    isInside = false
                }
            }
            if (random.nextBoolean()) server.beforeNext(call, what) else server.afterNext(call, what)
        }

        // ==================== Sync ====================

        private var lastHash: String? = null
        private var lastDownloaded = emptySet<List<Any>>()
        private fun Bookmark.content() = listOf(id, url, title, description, tags, folders)

        /** As the screen does it: page by page, and in the end what the server does not have goes away. */
        suspend fun pull() {
            val stored = visible().map { it.toDomain() }
            val before = stored.map { it.id }.toSet()
            suspend fun hashOfAll() =
                repository.getFolderHash(account, -1, listOf("title", "url", "description", "tags")).getOrNull()
            val hash = hashOfAll()
            val isAsDownloaded = stored.map { it.content() }.toSet() == lastDownloaded
            if (before.isNotEmpty() && hash != null && hash == lastHash && isAsDownloaded) return
            val all = mutableListOf<Bookmark>()
            var page = 0
            while (true) {
                val some = repository.getBookmarks(account, page = page++, limit = PAGE, sortBy = "added")
                    .getOrElse { return }
                all += some
                if (some.size < PAGE) break
            }
            repository.pruneBookmarksNotIn(account, all.map { it.id } + (visible().map { it.id } - before))
            // The list can have what the first one did not.
            lastHash = hash?.takeIf { it == hashOfAll() }
            lastDownloaded = all.map { it.content() }.toSet()
        }

        suspend fun sync() {
            queue.pushPending(account)
            pull()
            repository.getFolderHierarchy(account, root = -1, layers = null)
            repository.getTags(account)
        }
    }

    private suspend fun World.play(steps: Int) {
        sync()
        repeat(steps) {
            server.asked = 0
            clock += random.nextInt(5, 200)
            when (random.nextInt(14)) {
                0, 1, 2, 3 -> userDoes()
                4, 5, 6 -> othersDo()
                7 -> connectionFails()
                8 -> somethingMeanwhile()
                9, 10 -> {
                    server.isOffline = !server.isOffline
                    log += if (server.isOffline) "offline" else "online"
                }
                11 -> { log += "push"; queue.pushPending(account) }
                12 -> { log += "pull"; pull(); repository.getFolderHierarchy(account, root = -1, layers = null) }
                else -> { log += "sync"; sync() }
            }
            tell()
        }
        server.calm()
        log += "in the end, online"
        repeat(3) {
            server.asked = 0
            sync()
            tell()
        }
    }

    private fun World.tell() {
        queue.notices.value.forEach { log += "  told: $it" }
        queue.noticesShown(queue.notices.value)
    }

    private fun World.check() {
        tellTheRest()
        assertEquals(
            server.liveFolders().associate { it.id to (it.title to it.parent) },
            folderDao.stored.associate { it.id to (it.title to it.parentFolder) }, "the same folders"
        )
        assertEquals(
            server.liveMarks()
                .associate { it.id to listOf(it.url, it.title, it.description, server.placesOf(it), it.tags) },
            dao.stored.associate {
                it.id to listOf(it.url, it.title, it.description, it.folderIds.toSet(), it.tagList.toSet())
            },
            "the same bookmarks"
        )
        assertEquals(server.tags(), tagDao.stored.map { it.name }.toSet(), "the same tags")
        assertTrue(tagDao.stored.all { it.syncStatus == BookmarksSyncStatus.SYNCED }, "no tag is left waiting")
        assertEquals(emptySet(), goneTags intersect server.tags(), "tags that were taken away and are back")
        assertTrue(dao.stored.all { it.syncStatus == BookmarksSyncStatus.SYNCED }, "nothing is left waiting")
        assertTrue(folderDao.stored.all { it.syncStatus == BookmarksSyncStatus.SYNCED }, "no folder is left waiting")
        assertEquals(emptyList(), server.erased, "deleted for good")

        bookmarks.groupBy { idOf(it) }.forEach { (id, same) ->
            val mark = server.marks[id]?.takeIf { server.isLive(it) }
            val name = same.joinToString("=") { it.name }
            if (mark == null) {
                // One that was going to a folder when somebody deleted it goes to the trash with it.
                val isInDeleted = server.marks[id]?.places.orEmpty().keys.any(::isDeletedMeanwhile)
                assertTrue(isInDeleted || same.none { it.hasToBe }, "$name ($id) is lost")
            } else {
                // Saved again, and before it is known that it has gone up, given another address: that is another one.
                assertTrue(same.any { it.canBe } || id in lostMarks, "$name ($id) was deleted and is back")
                val tags = same.flatMap { it.tags }.toSet()
                assertTrue(mark.tags.containsAll(tags), "$name ($id): its tags are ${mark.tags}, without all of $tags")
                listOf("title", "description", "url").forEach { field ->
                    val said = same.mapNotNull { it.fields[field] }
                    val valid = said.flatMap { it.valid }
                        .map { if (field == "url") server.normal(it as String) else it }
                    if (valid.isEmpty() || said.any { it.isForgotten }) return@forEach
                    val value = when (field) {
                        "title" -> mark.title
                        "description" -> mark.description
                        else -> mark.url
                    }
                    assertTrue(value in valid, "$name ($id): its $field is $value and not $valid")
                }
            }
        }
        folders.forEach { thing ->
            val id = folderIdOf(thing)
            val folder = server.folders[id]?.takeIf { server.isLive(id) }
            if (folder == null) {
                assertTrue(!thing.hasToBe || isDeletedMeanwhile(id), "folder ${thing.name} ($id) is lost")
            } else {
                assertTrue(thing.canBe, "folder ${thing.name} ($id) was deleted and is back")
                val valid = thing.fields.getValue("title").valid
                assertTrue(folder.title in valid, "folder ${thing.name} ($id) is ${folder.title} and not $valid")
            }
        }
        val known = folders.map { folderIdOf(it) }
        // One whose answer was lost, and that is not certain to be the one the server has, is left there: better one
        // too many than taking away the one of somebody else.
        val strays = server.liveFolders().filter { it.owner == "alice" && it.id !in known && it.id !in lostFolders }
        assertEquals(emptyList(), strays, "folders that nobody made")
        val made = bookmarks.map { idOf(it) }
        assertEquals(
            emptyList(), server.liveMarks().filter { it.id !in made && it.id !in ofBob && it.id !in lostMarks },
            "bookmarks that nobody made"
        )
        ofBob.forEach { (id, mark) -> assertEquals(mark, server.marks[id], "the one of bob") }
    }

    @Test
    fun `whatever happens both sides end up the same and nothing is lost`() = runTest(timeout = 10.minutes) {
        repeat(SEEDS) { seed ->
            val world = World(seed)
            try {
                world.play(steps = 60)
                world.check()
            } catch (e: Throwable) {
                throw AssertionError("seed $seed: ${e.message}\n${world.log.joinToString("\n")}", e)
            }
        }
    }

    private val account = NextcloudAccount(
        id = "test-id", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pass",
        displayName = "Alice"
    )

    private companion object {
        const val SEEDS = 400
        const val PAGE = 4
    }
}
