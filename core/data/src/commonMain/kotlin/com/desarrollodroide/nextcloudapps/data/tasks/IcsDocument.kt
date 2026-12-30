package com.desarrollodroide.nextcloudapps.data.tasks

/** A file that is not a calendar, or is cut or broken. */
internal class IcsFormatException(message: String) : IllegalArgumentException(message)

/**
 * The file of a task, line by line as it came.
 *
 * Other apps keep things in it that this one does not know. The lines are never written again from what was understood
 * of them: whatever is not changed goes back to the server as it was.
 */
internal class IcsDocument private constructor(private val lines: List<IcsLine>, private val calendar: IcsBlock) {

    /**
     * The task, or null if the file is about something else, as an event.
     *
     * One that repeats may come with the days that were changed apart, each one as another task with the same `UID` and
     * its `RECURRENCE-ID`. Those are not the task.
     */
    val todo: IcsBlock? = calendar.inside("VTODO").let { all ->
        all.firstOrNull { it.line("RECURRENCE-ID") == null } ?: all.firstOrNull()
    }

    /** Whether some day of the ones it repeats was changed apart. */
    val hasExceptions: Boolean get() = calendar.inside("VTODO").size > 1

    /** The same document with [change] made in the task. The rest stays as it came, to the last character. */
    fun edit(change: IcsEditor.() -> Unit): IcsDocument {
        val todo = todo ?: throw IcsFormatException("There is no task to change")
        val inside = IcsEditor(lines.subList(todo.first + 1, todo.last), endOfLine()).apply(change).lines
        return parse((lines.take(todo.first + 1) + inside + lines.drop(todo.last)).joinToString("") { it.raw })
    }

    /** Whether both say the same, wherever the lines are cut and however they end. */
    fun saysTheSameAs(other: IcsDocument): Boolean = lines.map { it.whole } == other.lines.map { it.whole }

    private fun endOfLine() = if (lines.first().raw.endsWith("\r\n")) "\r\n" else "\n"

    override fun toString(): String = lines.joinToString("") { it.raw }

    companion object {
        fun parse(text: String): IcsDocument {
            val lines = unfold(text)
            val open = ArrayDeque<IcsBlock>()
            for ((index, line) in lines.withIndex()) {
                when (line.name) {
                    "BEGIN" -> {
                        val block = IcsBlock(line.value.trim().uppercase(), first = index)
                        if (open.isEmpty() && block.name != "VCALENDAR") throw IcsFormatException("${block.name} alone")
                        open.lastOrNull()?.add(block)
                        open.addLast(block)
                    }
                    "END" -> {
                        val block = open.removeLastOrNull()
                        if (block == null || block.name != line.value.trim().uppercase()) {
                            throw IcsFormatException("END:${line.value} closes nothing")
                        }
                        block.last = index
                        if (open.isEmpty()) return IcsDocument(lines, block)
                    }
                    else -> open.lastOrNull()?.add(line)
                }
            }
            throw IcsFormatException(if (open.isEmpty()) "Not a calendar" else "${open.last().name} is not closed")
        }

        /** Long lines are cut, and the rest goes in the next one after a space. */
        private fun unfold(text: String): List<IcsLine> {
            val lines = mutableListOf<IcsLine>()
            var start = 0
            var at = 0
            while (at < text.length) {
                val end = text.indexOf('\n', at)
                at = if (end < 0) text.length else end + 1
                if (at < text.length && (text[at] == ' ' || text[at] == '\t')) continue
                lines += IcsLine(text.substring(start, at))
                start = at
            }
            return lines
        }
    }
}

/**
 * What goes between a `BEGIN` and its `END`.
 *
 * @property first where its `BEGIN` is among the lines of the document, and [last] its `END`.
 */
internal class IcsBlock(val name: String, val first: Int) {
    var last = first
    private val lines = mutableListOf<IcsLine>()
    private val blocks = mutableListOf<IcsBlock>()

    fun add(line: IcsLine) { lines += line }

    fun add(block: IcsBlock) { blocks += block }

    fun inside(name: String): List<IcsBlock> = blocks.filter { it.name == name }

    fun line(name: String): IcsLine? = lines.firstOrNull { it.name == name }

    fun linesNamed(name: String): List<IcsLine> = lines.filter { it.name == name }

    fun text(name: String): String? = line(name)?.text
}

/** @property raw the line as it came, with its cuts and the end of line. */
internal class IcsLine(val raw: String) {
    /** Without cuts nor end of line. */
    val whole: String = raw.replace(FOLD, "").trimEnd('\r', '\n')
    val name: String
    val value: String
    /** What goes before the colon: the name and its parameters, as they came. */
    val head: String
    val parameters: List<Pair<String, String>>

    init {
        val colon = whole.indexOfOutsideQuotes(':')
        head = if (colon < 0) whole else whole.substring(0, colon)
        val parts = head.splitOutsideQuotes(';')
        name = parts.first().trim().uppercase()
        value = if (colon < 0) "" else whole.substring(colon + 1)
        parameters = parts.drop(1).map {
            it.substringBefore('=').trim().uppercase() to it.substringAfter('=', missingDelimiterValue = "").trim('"')
        }
    }

    fun parameter(name: String): String? = parameters.firstOrNull { it.first == name }?.second

    val text: String get() = value.unescaped()

    /** The ones of a line that holds several, separated by commas. */
    val texts: List<String>
        get() {
            val found = mutableListOf(StringBuilder())
            var i = 0
            while (i < value.length) {
                when {
                    value[i] == '\\' && i + 1 < value.length -> { found.last().append(value, i, i + 2); i++ }
                    value[i] == ',' -> found += StringBuilder()
                    else -> found.last().append(value[i])
                }
                i++
            }
            return found.map { it.toString().unescaped().trim() }.filter { it.isNotEmpty() }
        }

    private fun String.unescaped(): String {
        if ('\\' !in this) return this
        val out = StringBuilder(length)
        var i = 0
        while (i < length) {
            val next = if (this[i] == '\\') getOrNull(i + 1) else null
            when (next) {
                null -> out.append(this[i])
                'n', 'N' -> { out.append('\n'); i++ }
                else -> { out.append(next); i++ }
            }
            i++
        }
        return out.toString()
    }

    private fun String.indexOfOutsideQuotes(sign: Char): Int {
        var quoted = false
        forEachIndexed { i, c ->
            if (c == '"') quoted = !quoted else if (c == sign && !quoted) return i
        }
        return -1
    }

    private fun String.splitOutsideQuotes(sign: Char): List<String> {
        val parts = mutableListOf<String>()
        var rest = this
        while (true) {
            val at = rest.indexOfOutsideQuotes(sign)
            if (at < 0) return parts + rest
            parts += rest.substring(0, at)
            rest = rest.substring(at + 1)
        }
    }

    private companion object {
        val FOLD = Regex("\r?\n[ \t]")
    }
}
