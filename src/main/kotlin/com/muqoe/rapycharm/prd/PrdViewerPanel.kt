package com.muqoe.rapycharm.prd

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.text.StringUtil
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.jcef.JBCefApp
import com.intellij.ui.jcef.JBCefBrowser
import com.intellij.util.ui.UIUtil
import com.muqoe.rapycharm.RaBundle
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import java.awt.BorderLayout
import java.awt.Color
import java.io.File
import javax.swing.BorderFactory
import javax.swing.ComboBoxModel
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JEditorPane

class PrdViewerPanel(private val project: Project) : Disposable {

    private val log = Logger.getInstance(PrdViewerPanel::class.java)
    private val root = JBPanel<JBPanel<*>>(BorderLayout())
    private val emptyState = JBLabel(RaBundle["prd.placeholder"])
    private val combo = JComboBox<FileEntry>()
    private val refreshButton = JButton(RaBundle["prd.refresh"])
    private val viewerHolder = JBPanel<JBPanel<*>>(BorderLayout())

    private val parser: Parser = Parser.builder().build()
    private val htmlRenderer: HtmlRenderer = HtmlRenderer.builder().build()

    private val browser: JBCefBrowser? = if (JBCefApp.isSupported()) JBCefBrowser() else null
    private val fallbackPane: JEditorPane = JEditorPane().apply {
        contentType = "text/html"
        isEditable = false
    }

    val component: JComponent
        get() = root

    init {
        Disposer.register(project, this)
        browser?.let { Disposer.register(this, it) }

        root.add(buildToolbar(), BorderLayout.NORTH)
        root.add(viewerHolder, BorderLayout.CENTER)

        combo.addActionListener {
            val entry = combo.selectedItem as? FileEntry ?: return@addActionListener
            renderFile(entry.file)
        }
        refreshButton.addActionListener { rescan() }

        rescan()
    }

    private fun buildToolbar(): JComponent {
        val panel = JBPanel<JBPanel<*>>(BorderLayout())
        panel.border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
        panel.add(combo, BorderLayout.CENTER)
        panel.add(refreshButton, BorderLayout.EAST)
        return panel
    }

    private fun rescan() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val files = scanCandidates()
            ApplicationManager.getApplication().invokeLater({ applyScan(files) }) {
                project.isDisposed
            }
        }
    }

    private fun applyScan(files: List<FileEntry>) {
        val model: ComboBoxModel<FileEntry> = DefaultComboBoxModel(files.toTypedArray())
        combo.model = model
        if (files.isEmpty()) {
            viewerHolder.removeAll()
            viewerHolder.add(emptyState, BorderLayout.CENTER)
            viewerHolder.revalidate()
            viewerHolder.repaint()
        } else {
            combo.selectedIndex = 0
            renderFile(files.first().file)
        }
    }

    private fun scanCandidates(): List<FileEntry> {
        val base = project.basePath ?: return emptyList()
        val omc = File(base, ".omc")
        if (!omc.isDirectory) return emptyList()

        val results = mutableListOf<FileEntry>()
        val prdJson = File(omc, "prd.json")
        if (prdJson.isFile) results += FileEntry(prdJson, ".omc/prd.json")

        val milestonesDir = File(omc, "ra/milestones")
        if (milestonesDir.isDirectory) {
            milestonesDir.listFiles()?.filter { it.isDirectory }?.forEach { run ->
                run.listFiles()?.filter { it.isDirectory && it.name.startsWith("m") }?.forEach { m ->
                    val spec = File(m, "spec/spec.md")
                    if (spec.isFile) {
                        results += FileEntry(spec, ".omc/ra/milestones/${run.name}/${m.name}/spec/spec.md")
                    }
                }
            }
        }

        val ideateDir = File(omc, "ra/ideate")
        if (ideateDir.isDirectory) {
            ideateDir.listFiles()?.filter { it.isDirectory }?.forEach { run ->
                val approved = File(run, "verdict/approved.md")
                if (approved.isFile) {
                    results += FileEntry(approved, ".omc/ra/ideate/${run.name}/verdict/approved.md")
                }
            }
        }

        val specsDir = File(omc, "ra/specs")
        if (specsDir.isDirectory) {
            specsDir.listFiles()?.filter { it.isDirectory }?.forEach { spec ->
                listOf("requirements.md", "design.md", "tasks.md").forEach { fname ->
                    val f = File(spec, fname)
                    if (f.isFile) {
                        results += FileEntry(f, ".omc/ra/specs/${spec.name}/$fname")
                    }
                }
            }
        }

        return results
    }

    private fun renderFile(file: File) {
        ApplicationManager.getApplication().executeOnPooledThread {
            val html = runCatching {
                val raw = file.readText(Charsets.UTF_8)
                when {
                    file.name.endsWith(".md", ignoreCase = true) -> renderMarkdown(raw)
                    file.name.endsWith(".json", ignoreCase = true) -> renderJson(raw)
                    else -> renderPlain(raw)
                }
            }.onFailure { log.warn("Failed to render ${file.absolutePath}", it) }
                .getOrElse { "<pre>Failed to read file: ${it.message}</pre>" }

            ApplicationManager.getApplication().invokeLater({ pushHtml(html) }) {
                project.isDisposed
            }
        }
    }

    private fun pushHtml(html: String) {
        viewerHolder.removeAll()
        val b = browser
        if (b != null) {
            b.loadHTML(html)
            viewerHolder.add(b.component, BorderLayout.CENTER)
        } else {
            fallbackPane.text = html
            viewerHolder.add(JBScrollPane(fallbackPane), BorderLayout.CENTER)
        }
        viewerHolder.revalidate()
        viewerHolder.repaint()
    }

    private fun renderMarkdown(markdown: String): String {
        val doc = parser.parse(markdown)
        val body = htmlRenderer.render(doc)
        return wrapHtml(body)
    }

    private fun renderJson(raw: String): String {
        val pretty = prettyJson(raw.trim())
        val escaped = StringUtil.escapeXmlEntities(pretty)
        return wrapHtml("<pre style=\"font-family: monospace; white-space: pre-wrap;\">$escaped</pre>")
    }

    private fun renderPlain(raw: String): String {
        val escaped = StringUtil.escapeXmlEntities(raw)
        return wrapHtml("<pre style=\"font-family: monospace; white-space: pre-wrap;\">$escaped</pre>")
    }

    private fun wrapHtml(body: String): String {
        val fg = colorHex(UIUtil.getLabelForeground())
        val bg = colorHex(UIUtil.getPanelBackground())
        val link = colorHex(JBColor.BLUE)
        return """
            <!doctype html>
            <html><head><meta charset="utf-8"/>
            <style>
              body { background: $bg; color: $fg; font-family: sans-serif; padding: 12px; line-height: 1.5; }
              pre, code { background: rgba(127,127,127,0.12); padding: 2px 4px; border-radius: 3px; font-family: monospace; }
              pre { padding: 10px; overflow-x: auto; }
              a { color: $link; }
              h1, h2, h3, h4 { color: $fg; }
              table { border-collapse: collapse; }
              th, td { border: 1px solid rgba(127,127,127,0.4); padding: 4px 8px; }
              blockquote { border-left: 3px solid rgba(127,127,127,0.5); margin: 0; padding-left: 12px; color: $fg; }
            </style>
            </head><body>$body</body></html>
        """.trimIndent()
    }

    private fun colorHex(c: Color): String =
        String.format("#%02x%02x%02x", c.red, c.green, c.blue)

    private fun prettyJson(raw: String): String {
        if (raw.isEmpty()) return raw
        val sb = StringBuilder(raw.length + 64)
        var indent = 0
        var inString = false
        var escape = false
        for (ch in raw) {
            if (escape) {
                sb.append(ch); escape = false; continue
            }
            when (ch) {
                '\\' -> { sb.append(ch); if (inString) escape = true }
                '"' -> { sb.append(ch); inString = !inString }
                '{', '[' -> {
                    sb.append(ch)
                    if (!inString) {
                        indent += 1
                        sb.append('\n').append("  ".repeat(indent))
                    }
                }
                '}', ']' -> {
                    if (!inString) {
                        indent = (indent - 1).coerceAtLeast(0)
                        sb.append('\n').append("  ".repeat(indent))
                    }
                    sb.append(ch)
                }
                ',' -> {
                    sb.append(ch)
                    if (!inString) sb.append('\n').append("  ".repeat(indent))
                }
                ':' -> {
                    sb.append(ch)
                    if (!inString) sb.append(' ')
                }
                '\n', '\r' -> if (inString) sb.append(ch)
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    override fun dispose() {
        // Browser disposed via Disposer parent
    }

    private data class FileEntry(val file: File, val label: String) {
        override fun toString(): String = label
    }
}
