package app.tube.siphon.ui.video

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml

/**
 * A description or comment as styled text. YouTube sends them as HTML (bold, line breaks,
 * links); links are shown in the theme's colour and handed to [onLink] when tapped, so the page
 * can seek for timestamps and open YouTube links in the app.
 */
@Composable
fun rememberRichText(text: String, isHtml: Boolean, onLink: (String) -> Unit): AnnotatedString {
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(text, isHtml, linkColor) {
        if (!isHtml) {
            AnnotatedString(text)
        } else {
            AnnotatedString.fromHtml(
                text,
                linkStyles = TextLinkStyles(style = SpanStyle(color = linkColor)),
                linkInteractionListener = { link -> (link as? LinkAnnotation.Url)?.url?.let(onLink) },
            )
        }
    }
}
