package com.desarrollodroide.nextcloudapps.model.text

import com.desarrollodroide.nextcloudapps.model.HttpException

/**
 * A text for the user that is decided in shared code. It says **which** text, not the words: each platform writes it
 * in the language of the device.
 */
sealed class UiText {

    /** One of the app's own texts. [args] fill its gaps in order; [count] chooses between singular and plural. */
    data class Of(
        val message: UiMessage,
        val args: List<UiText> = emptyList(),
        val count: Int? = null
    ) : UiText()

    /** A text that is not the app's: what the server or the system answered, or something the user wrote. */
    data class Raw(val value: String) : UiText()

    /** Several texts at once, one under another. */
    data class Lines(val lines: List<UiText>) : UiText()
}

/** The text with its gaps filled: a [UiText] stays as it is, and anything else is written as it comes. */
fun UiMessage.text(vararg args: Any): UiText.Of =
    UiText.Of(this, args.map { it as? UiText ?: UiText.Raw(it.toString()) })

/** The text for [count] things. The number is its first gap; [args] fill the next ones. */
fun UiMessage.count(count: Int, vararg args: Any): UiText.Of = text(*args).copy(count = count)

/** A failure that already knows what to tell the user. */
interface UserFacing {
    val text: UiText
}

/** What the user asked for cannot be done as it is: a missing title, an address that is not valid… */
class InvalidInputException(override val text: UiText) : IllegalArgumentException(text.toString()), UserFacing {
    constructor(message: UiMessage) : this(message.text())
}

/** What the user asked for is not possible now, or the server does not allow it. */
class NotPossibleException(override val text: UiText) : IllegalStateException(text.toString()), UserFacing {
    constructor(message: UiMessage) : this(message.text())
}

/** What to tell the user about this failure, or `null` if it does not say anything. */
fun Throwable.uiText(): UiText? {
    if (this is UserFacing) return text
    val message = message.orEmpty()
    // Not in what the server answers: it can be telling that it is the one that cannot reach another.
    if (this !is HttpException && NOT_REACHED.containsMatchIn(message)) return UiMessage.SERVER_NOT_REACHED.text()
    val status = HTTP_STATUS.find(message)?.groupValues?.get(1) ?: (this as? HttpException)?.bareStatus()
    return when {
        status != null -> UiMessage.SERVER_ANSWERED.text(status)
        message.isNotBlank() -> UiText.Raw(message)
        else -> null
    }
}

/**
 * The code alone, for a message that is empty or technical, which is the one that talks about its code. What the server
 * says in its own words does not, and it is worth showing.
 */
private fun HttpException.bareStatus(): String? {
    val code = statusCode.toString()
    return code.takeIf { message.isBlank() || Regex("\\b$code\\b").containsMatchIn(message) }
}

/** The same, with [fallback] for a failure that does not say what could not be done. */
fun Throwable.uiText(fallback: UiMessage): UiText {
    val text = uiText() ?: return fallback.text()
    val onlyReason = text is UiText.Of && text.message in REASONS
    return if (onlyReason) UiMessage.WITH_REASON.text(fallback.text(), text) else text
}

/** Whether it says [message], also when it is the reason of another one. */
fun UiText?.says(message: UiMessage): Boolean =
    this is UiText.Of && (this.message == message || args.any { it.says(message) })

/** The ones that say why, and not what could not be done. */
private val REASONS = setOf(UiMessage.SERVER_ANSWERED, UiMessage.SERVER_NOT_REACHED, UiMessage.APP_NOT_ON_SERVER)

/** How the network layer tells an HTTP error the server gave no text for: "Failed to fetch boards: 404 Not Found". */
private val HTTP_STATUS = Regex("^Failed to [^:]+: (\\d{3}\\b[^.]*)")

/**
 * How the HTTP engines tell that there was no answer: Ktor its timeouts, Java its exceptions, and iOS an `NSError`, of
 * which only the code is always the same. The ones of the certificate (-12xx) are another matter.
 */
private val NOT_REACHED = Regex(
    "timeout has expired|timed out|Unable to resolve host|No address associated with hostname|Failed to connect|" +
        "Connection refused|Connection reset|Software caused connection abort|unexpected end of stream|" +
        "Network is unreachable|Domain=NSURLErrorDomain Code=-1(?!2)\\d{3}\\b",
    RegexOption.IGNORE_CASE
)

/** What failed and why: "Failed to rename tag: 404 Not Found". */
fun UiMessage.because(error: Throwable): UiText =
    error.uiText()?.let { reason -> UiMessage.WITH_REASON.text(text(), reason) } ?: text()
