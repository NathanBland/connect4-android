package web

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.HtmlElementView
import io.github.nathanbland.passandplay.R
import kotlinx.browser.document
import org.w3c.dom.HTMLInputElement
import kotlin.math.roundToInt

/** The browser's own text field. Compose's mixed up quick typing on an iPhone once, and leaves autocorrect on there. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CodeInput(text: String, onType: (String) -> Unit, onEnter: () -> Unit, modifier: Modifier) {
    val type by rememberUpdatedState(onType)
    val enter by rememberUpdatedState(onEnter)
    val label = stringResource(R.string.phones_code)
    val colors = MaterialTheme.colorScheme
    HtmlElementView(
        factory = {
            (document.createElement("input") as HTMLInputElement).apply {
                id = "code"
                maxLength = 12
                placeholder = label
                setAttribute("aria-label", label)
                setAttribute("autocapitalize", "characters")
                setAttribute("autocomplete", "off")
                setAttribute("autocorrect", "off")
                setAttribute("spellcheck", "false")
                setAttribute("enterkeyhint", "go")
                oninput = { type(value) }
                onkeydown = { if (it.key == "Enter") enter() }
            }
        },
        modifier = modifier,
        update = {
            if (it.value != text) it.value = text
            it.style.setProperty("--text", colors.onSurface.css())
            it.style.setProperty("--line", colors.outline.css())
            it.style.setProperty("--focus", colors.primary.css())
        },
    )
}

private fun Color.css() = listOf(red, green, blue).joinToString(",", "rgb(", ")") { (it * 255).roundToInt().toString() }
