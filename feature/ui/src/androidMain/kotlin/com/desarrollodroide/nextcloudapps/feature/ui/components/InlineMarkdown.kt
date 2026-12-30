package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.model.DefaultMarkdownAnnotator
import com.mikepenz.markdown.utils.getUnescapedTextInNode
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes
import org.intellij.markdown.parser.MarkdownParser

/**
 * One line of Markdown as styled text: bold, italic, strikethrough, code and links.
 *
 * It is for a text that is already inside something, like a task. There `1. Buy milk` or `# Kitchen` are not a list nor
 * a title, so the blocks are not looked for: the renderer would find one and leave the line empty.
 */
internal fun inlineMarkdown(text: String, code: SpanStyle, link: SpanStyle): AnnotatedString {
    val line = MarkdownParser(GFMFlavourDescriptor()).parseInline(MarkdownElementTypes.PARAGRAPH, text, 0, text.length)
    val settings = DefaultAnnotatorSettings(
        linkTextSpanStyle = TextLinkStyles(style = link),
        codeSpanStyle = code,
        annotator = DefaultMarkdownAnnotator { content, node -> appendWhatTheRendererLoses(content, node) }
    )
    return text.buildMarkdownAnnotatedString(line, TextStyle.Default, settings)
}

/** The renderer skips in silence what it does not know, like the dollar of a price. Returns if it is written here. */
private fun AnnotatedString.Builder.appendWhatTheRendererLoses(content: String, node: ASTNode): Boolean {
    when {
        // There are no pictures inside a line: what is shown is what they are of.
        node.type == MarkdownElementTypes.IMAGE -> append(node.pictureText(content))
        node.type in DRAWN -> return false
        // The marks of the style, which is what is drawn.
        node.type == GFMTokenTypes.TILDE && node.parent?.type == GFMElementTypes.STRIKETHROUGH -> Unit
        else -> append(node.getTextInNode(content).toString())
    }
    return true
}

private fun ASTNode.pictureText(content: String): String {
    val link = findChildOfType(MarkdownElementTypes.INLINE_LINK) ?: this
    val text = link.findChildOfType(MarkdownElementTypes.LINK_TEXT) ?: return getTextInNode(content).toString()
    return text.getUnescapedTextInNode(content).removeSurrounding("[", "]")
}

/** Not a link to a definition: in a single line there are no definitions, and it stays as it was written. */
private val DRAWN: Set<IElementType> = setOf(
    MarkdownElementTypes.EMPH, MarkdownElementTypes.STRONG,
    GFMElementTypes.STRIKETHROUGH, MarkdownElementTypes.CODE_SPAN,
    MarkdownElementTypes.AUTOLINK, MarkdownElementTypes.INLINE_LINK, GFMTokenTypes.GFM_AUTOLINK,
    MarkdownTokenTypes.TEXT, MarkdownTokenTypes.EMPH, MarkdownTokenTypes.WHITE_SPACE,
    MarkdownTokenTypes.SINGLE_QUOTE, MarkdownTokenTypes.DOUBLE_QUOTE,
    MarkdownTokenTypes.LPAREN, MarkdownTokenTypes.RPAREN,
    MarkdownTokenTypes.LBRACKET, MarkdownTokenTypes.RBRACKET, MarkdownTokenTypes.LT, MarkdownTokenTypes.GT,
    MarkdownTokenTypes.COLON, MarkdownTokenTypes.EXCLAMATION_MARK,
)
