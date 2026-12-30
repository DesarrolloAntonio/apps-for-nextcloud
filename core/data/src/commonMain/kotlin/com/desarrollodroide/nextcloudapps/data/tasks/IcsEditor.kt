package com.desarrollodroide.nextcloudapps.data.tasks

/** Changes the lines of a task. The ones of what goes inside it, as its reminders, are left alone. */
internal class IcsEditor(lines: List<IcsLine>, private val endOfLine: String) {
    private val all = lines.toMutableList()

    val lines: List<IcsLine> get() = all

    /** Where the lines of the task itself are. */
    private fun own(): List<Int> {
        var depth = 0
        return all.indices.filter { index ->
            val name = all[index].name
            if (name == "BEGIN") depth++
            val isOwn = depth == 0
            if (name == "END") depth--
            isOwn
        }
    }

    fun linesNamed(name: String): List<IcsLine> = own().map { all[it] }.filter { it.name == name }

    fun remove(name: String, matches: (IcsLine) -> Boolean = { true }) {
        own().filter { all[it].name == name && matches(all[it]) }.asReversed().forEach { all.removeAt(it) }
    }

    /** Leaves a single line of [name], with the parameters it had. Without one there was, it goes at the end. */
    fun set(name: String, value: String) = put(name, linesNamed(name).firstOrNull()?.head ?: name, value)

    fun setText(name: String, text: String) {
        // The one that says where the same text is with another format would go on pointing to the old one.
        val kept = linesNamed(name).firstOrNull()?.parameters.orEmpty().filter { it.first != "ALTREP" }
        put(name, headOf(name, kept), text.escapedForIcs())
    }

    fun setDate(name: String, date: IcsDate) {
        val kept = linesNamed(name).firstOrNull()?.parameters.orEmpty()
            .filter { it.first != "VALUE" && it.first != "TZID" }
        val own = when {
            date.time == null -> listOf("VALUE" to "DATE")
            date.zone != null && date.zone != IcsDate.UTC -> listOf("TZID" to date.zone)
            else -> emptyList()
        }
        put(name, headOf(name, own + kept), date.toIcs())
    }

    fun replace(old: IcsLine, value: String) {
        all[all.indexOf(old)] = line(old.head, value)
    }

    fun add(head: String, value: String) {
        // What a task has inside goes after everything of its own.
        val at = all.indexOfFirst { it.name == "BEGIN" }.takeIf { it >= 0 } ?: all.size
        all.add(at, line(head, value))
    }

    /** Removes the blocks of [name] whose lines, without its `BEGIN` and `END`, are such. */
    fun removeBlocks(name: String, matches: (List<IcsLine>) -> Boolean) {
        var from = 0
        while (from < all.size) {
            val end = if (all[from].name == "BEGIN") endOf(from) else from
            val isIt = end > from && all[from].value.trim().uppercase() == name && matches(all.subList(from + 1, end))
            if (isIt) all.subList(from, end + 1).clear() else from = end + 1
        }
    }

    private fun endOf(begin: Int): Int {
        var depth = 0
        for (index in begin..all.lastIndex) {
            if (all[index].name == "BEGIN") depth++
            if (all[index].name == "END" && --depth == 0) return index
        }
        return all.lastIndex
    }

    /** @param inside each line, as its head and its value. */
    fun addBlock(name: String, inside: List<Pair<String, String>>) {
        all += line("BEGIN", name)
        inside.forEach { (head, value) -> all += line(head, value) }
        all += line("END", name)
    }

    private fun put(name: String, head: String, value: String) {
        val old = linesNamed(name).firstOrNull() ?: return add(head, value)
        all[all.indexOf(old)] = line(head, value)
        own().filter { all[it].name == name }.drop(1).asReversed().forEach { all.removeAt(it) }
    }

    private fun line(head: String, value: String) = IcsLine("$head:$value".folded(endOfLine) + endOfLine)

    private fun headOf(name: String, parameters: List<Pair<String, String>>) =
        name + parameters.joinToString("") { (key, value) ->
            if (value.any { it in ":;," }) ";$key=\"$value\"" else ";$key=$value"
        }
}

internal fun String.escapedForIcs(): String {
    val out = StringBuilder(length)
    for (c in fitForIcs()) {
        when (c) {
            '\n' -> out.append("\\n")
            '\\', ';', ',' -> out.append('\\').append(c)
            else -> out.append(c)
        }
    }
    return out.toString()
}

/** As it will come back from the file: the server refuses the whole of it for a control character. */
internal fun String.fitForIcs(): String =
    replace("\r\n", "\n").replace('\r', '\n').filter { it >= ' ' || it == '\n' || it == '\t' }

/** No line may have more than 75 bytes: the rest goes in the next one, after a space. */
private fun String.folded(endOfLine: String): String {
    val out = StringBuilder(length)
    var bytes = 0
    var i = 0
    while (i < length) {
        // The two halves of a character outside the basic ones cannot be parted.
        val size = if (this[i].isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) 2 else 1
        val weight = when {
            size == 2 -> 4
            this[i].code < 0x80 -> 1
            this[i].code < 0x800 -> 2
            else -> 3
        }
        if (bytes + weight > MAX_BYTES) {
            out.append(endOfLine).append(' ')
            bytes = 1
        }
        out.append(this, i, i + size)
        bytes += weight
        i += size
    }
    return out.toString()
}

private const val MAX_BYTES = 75
