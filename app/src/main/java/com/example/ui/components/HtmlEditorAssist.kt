package com.example.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

data class HtmlSnippetDefinition(
  val trigger: String,
  val label: String,
  val description: String,
  val template: String,
  val cursorMarker: String = "|",
)

data class HtmlSnippetMatch(
  val definition: HtmlSnippetDefinition,
  val startIndex: Int,
  val endIndex: Int,
)

data class HtmlExpandResult(
  val updatedValue: TextFieldValue,
  val triggerLabel: String,
)

object HtmlEditorAssist {

  val htmlBoilerplate =
    """
    <!DOCTYPE html>
    <html lang="es">
    <head>
      <meta charset="UTF-8">
      <meta name="viewport" content="width=device-width, initial-scale=1.0">
      <title>Documento</title>
    </head>
    <body>
      |
    </body>
    </html>
    """.trimIndent()

  val snippets: List<HtmlSnippetDefinition> = listOf(
    HtmlSnippetDefinition(
      trigger = "!",
      label = "! → HTML5",
      description = "Estructura base HTML5",
      template = htmlBoilerplate,
    ),
    HtmlSnippetDefinition(
      trigger = "html:5",
      label = "html:5",
      description = "Estructura base HTML5",
      template = htmlBoilerplate,
    ),
    HtmlSnippetDefinition(
      trigger = "div",
      label = "<div>",
      description = "Contenedor div",
      template = "<div>|</div>",
    ),
    HtmlSnippetDefinition(
      trigger = "p",
      label = "<p>",
      description = "Párrafo",
      template = "<p>|</p>",
    ),
    HtmlSnippetDefinition(
      trigger = "h1",
      label = "<h1>",
      description = "Título principal",
      template = "<h1>|</h1>",
    ),
    HtmlSnippetDefinition(
      trigger = "h2",
      label = "<h2>",
      description = "Subtítulo h2",
      template = "<h2>|</h2>",
    ),
    HtmlSnippetDefinition(
      trigger = "a",
      label = "<a href>",
      description = "Enlace",
      template = "<a href=\"|\"></a>",
    ),
    HtmlSnippetDefinition(
      trigger = "img",
      label = "<img>",
      description = "Imagen",
      template = "<img src=\"|\" alt=\"\">",
    ),
    HtmlSnippetDefinition(
      trigger = "ul",
      label = "<ul><li>",
      description = "Lista con viñetas",
      template = "<ul>\n  <li>|</li>\n</ul>",
    ),
    HtmlSnippetDefinition(
      trigger = "button",
      label = "<button>",
      description = "Botón",
      template = "<button type=\"button\">|</button>",
    ),
    HtmlSnippetDefinition(
      trigger = "form",
      label = "<form>",
      description = "Formulario",
      template = "<form action=\"\" method=\"post\">\n  |\n</form>",
    ),
    HtmlSnippetDefinition(
      trigger = "input",
      label = "<input>",
      description = "Campo de entrada",
      template = "<input type=\"text\" placeholder=\"|\">",
    ),
    HtmlSnippetDefinition(
      trigger = "table",
      label = "<table>",
      description = "Tabla HTML",
      template = "<table>\n  <tr>\n    <th>|</th>\n  </tr>\n</table>",
    ),
    HtmlSnippetDefinition(
      trigger = "link",
      label = "<link css>",
      description = "Hoja de estilos CSS",
      template = "<link rel=\"stylesheet\" href=\"|\">",
    ),
    HtmlSnippetDefinition(
      trigger = "style",
      label = "<style>",
      description = "Bloque CSS interno",
      template = "<style>\n  |\n</style>",
    ),
    HtmlSnippetDefinition(
      trigger = "script",
      label = "<script>",
      description = "Bloque JavaScript",
      template = "<script>\n  |\n</script>",
    ),
    HtmlSnippetDefinition(
      trigger = "section",
      label = "<section>",
      description = "Sección semántica",
      template = "<section>\n  |\n</section>",
    ),
    HtmlSnippetDefinition(
      trigger = "header",
      label = "<header>",
      description = "Cabecera",
      template = "<header>\n  |\n</header>",
    ),
    HtmlSnippetDefinition(
      trigger = "footer",
      label = "<footer>",
      description = "Pie de página",
      template = "<footer>\n  |\n</footer>",
    ),
  )

  private val snippetsByTrigger = snippets.associateBy { it.trigger }

  val quickBarSnippets: List<HtmlSnippetDefinition> = listOf(
    snippetsByTrigger.getValue("!"),
    snippetsByTrigger.getValue("div"),
    snippetsByTrigger.getValue("p"),
    snippetsByTrigger.getValue("h1"),
    snippetsByTrigger.getValue("a"),
    snippetsByTrigger.getValue("img"),
    snippetsByTrigger.getValue("ul"),
    snippetsByTrigger.getValue("button"),
    snippetsByTrigger.getValue("style"),
    snippetsByTrigger.getValue("script"),
  )

  fun isHtmlExtension(ext: String): Boolean {
    val clean = ext.lowercase()
    return clean == "html" || clean == "htm"
  }

  fun isHtmlFileName(name: String): Boolean {
    val ext = name.trim().substringAfterLast('.', "").lowercase()
    return isHtmlExtension(ext)
  }

  fun findSuggestionAtCursor(text: String, cursor: Int): HtmlSnippetMatch? {
    if (cursor <= 0 || cursor > text.length) return null
    var start = cursor
    while (start > 0) {
      val ch = text[start - 1]
      if (ch.isWhitespace() || ch == '>' || ch == '<') break
      start--
    }
    if (start >= cursor) return null
    val token = text.substring(start, cursor)
    val def = snippetsByTrigger[token.lowercase()] ?: return null
    return HtmlSnippetMatch(definition = def, startIndex = start, endIndex = cursor)
  }

  fun handleAutoExpandOnEnter(
    oldValue: TextFieldValue,
    newValue: TextFieldValue,
  ): HtmlExpandResult? {
    if (!newValue.selection.collapsed) return null
    val cursor = newValue.selection.start
    if (cursor <= 0 || cursor > newValue.text.length) return null
    if (newValue.text.length <= oldValue.text.length) return null

    // Detect if user pressed Enter (text ends at cursor with '\n' or '\n' + auto-indent)
    val insertedLen = newValue.text.length - oldValue.text.length
    val newlineIndex = cursor - 1
    if (newlineIndex < 1 || newValue.text[newlineIndex] != '\n') {
      // Also handle IME inserting '\n' followed by spaces on same edit
      val recent = newValue.text.substring((cursor - insertedLen).coerceAtLeast(0), cursor)
      if (!recent.startsWith("\n")) return null
      val actualNewlineIdx = cursor - insertedLen
      return expandIfTriggerBeforeNewline(newValue.text, actualNewlineIdx, cursor)
    }
    return expandIfTriggerBeforeNewline(newValue.text, newlineIndex, cursor)
  }

  private fun expandIfTriggerBeforeNewline(
    text: String,
    newlineIndex: Int,
    cursorAfterNewline: Int,
  ): HtmlExpandResult? {
    if (newlineIndex <= 0) return null
    val lineStart = text.lastIndexOf('\n', startIndex = newlineIndex - 1).let { if (it < 0) 0 else it + 1 }
    val beforeNewline = text.substring(lineStart, newlineIndex)
    val trimmed = beforeNewline.trimStart()
    val leadingIndent = beforeNewline.substring(0, beforeNewline.length - trimmed.length)

    // Trigger on '!' or 'html:5' when pressing Enter
    val definition =
      when (trimmed.lowercase()) {
        "!" -> snippetsByTrigger.getValue("!")
        "html:5" -> snippetsByTrigger.getValue("html:5")
        else -> return null
      }

    val expanded = applyIndentationAndBuildValue(
      fullText = text,
      replaceStart = lineStart,
      replaceEnd = cursorAfterNewline,
      definition = definition,
      leadingIndent = leadingIndent,
    )
    return HtmlExpandResult(updatedValue = expanded, triggerLabel = definition.description)
  }

  fun applySuggestion(
    current: TextFieldValue,
    match: HtmlSnippetMatch,
  ): TextFieldValue {
    val lineStart = current.text.lastIndexOf('\n', startIndex = (match.startIndex - 1).coerceAtLeast(0))
      .let { if (it < 0) 0 else it + 1 }
    val linePrefix = current.text.substring(lineStart, match.startIndex)
    val leadingIndent = if (linePrefix.all { it == ' ' || it == '\t' }) linePrefix else ""
    return applyIndentationAndBuildValue(
      fullText = current.text,
      replaceStart = match.startIndex,
      replaceEnd = match.endIndex,
      definition = match.definition,
      leadingIndent = leadingIndent,
    )
  }

  fun insertSnippetAtSelection(
    current: TextFieldValue,
    definition: HtmlSnippetDefinition,
  ): TextFieldValue {
    val selStart = current.selection.min.coerceIn(0, current.text.length)
    val selEnd = current.selection.max.coerceIn(selStart, current.text.length)
    val lineStart = current.text.lastIndexOf('\n', startIndex = (selStart - 1).coerceAtLeast(0))
      .let { if (it < 0) 0 else it + 1 }
    val linePrefix = current.text.substring(lineStart, selStart)
    val leadingIndent = if (linePrefix.all { it == ' ' || it == '\t' }) linePrefix else ""
    return applyIndentationAndBuildValue(
      fullText = current.text,
      replaceStart = selStart,
      replaceEnd = selEnd,
      definition = definition,
      leadingIndent = leadingIndent,
    )
  }

  private fun applyIndentationAndBuildValue(
    fullText: String,
    replaceStart: Int,
    replaceEnd: Int,
    definition: HtmlSnippetDefinition,
    leadingIndent: String,
  ): TextFieldValue {
    val indentedTemplate =
      if (leadingIndent.isEmpty()) {
        definition.template
      } else {
        definition.template.lines().mapIndexed { idx, line ->
          if (idx == 0) line else "$leadingIndent$line"
        }.joinToString("\n")
      }
    val markerIdx = indentedTemplate.indexOf(definition.cursorMarker)
    val cleanInsert =
      if (markerIdx >= 0) indentedTemplate.removeRange(markerIdx, markerIdx + definition.cursorMarker.length)
      else indentedTemplate

    val newText = buildString {
      append(fullText, 0, replaceStart)
      append(cleanInsert)
      append(fullText, replaceEnd, fullText.length)
    }
    val targetCursor =
      if (markerIdx >= 0) replaceStart + markerIdx
      else replaceStart + cleanInsert.length

    return TextFieldValue(
      text = newText,
      selection = TextRange(targetCursor),
    )
  }
}
