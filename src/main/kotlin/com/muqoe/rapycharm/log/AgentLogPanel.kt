package com.muqoe.rapycharm.log

import com.intellij.execution.filters.TextConsoleBuilderFactory
import com.intellij.execution.ui.ConsoleView
import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.muqoe.rapycharm.RaBundle
import com.muqoe.rapycharm.subprocess.ClaudeProcessManager
import java.awt.BorderLayout
import java.io.File
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComponent

class AgentLogPanel(private val project: Project) : Disposable {

    private val root = JBPanel<JBPanel<*>>(BorderLayout())
    private val consoleView: ConsoleView = TextConsoleBuilderFactory.getInstance()
        .createBuilder(project)
        .console
    private val placeholder = JBLabel(RaBundle["log.placeholder"])

    val component: JComponent
        get() = root

    init {
        Disposer.register(project, this)
        Disposer.register(this, consoleView)

        root.add(buildToolbar(), BorderLayout.NORTH)
        root.add(consoleView.component, BorderLayout.CENTER)
        root.add(placeholder, BorderLayout.SOUTH)

        ClaudeProcessManager.getInstance(project).registerLogConsole(consoleView)
    }

    private fun buildToolbar(): JComponent {
        val bar = JBPanel<JBPanel<*>>()
        bar.layout = BoxLayout(bar, BoxLayout.LINE_AXIS)
        bar.border = BorderFactory.createEmptyBorder(4, 4, 4, 4)

        val clear = JButton("Clear").apply { addActionListener { consoleView.clear() } }
        val stop = JButton("Stop Process").apply {
            addActionListener { ClaudeProcessManager.getInstance(project).cancelActive() }
        }
        val resume = JButton("Resume Last Session").apply { addActionListener { onResume() } }

        bar.add(clear)
        bar.add(Box.createHorizontalStrut(4))
        bar.add(stop)
        bar.add(Box.createHorizontalStrut(4))
        bar.add(resume)
        bar.add(Box.createHorizontalGlue())
        return bar
    }

    private fun onResume() {
        val manager = ClaudeProcessManager.getInstance(project)
        val recent = listRecentSessions().joinToString("\n").ifBlank { "(none found)" }
        val sid = Messages.showInputDialog(
            project,
            "Enter Claude session id to resume.\n\nRecent sessions:\n$recent",
            "Resume Claude Session",
            null,
            manager.getLastSessionId().orEmpty(),
            null,
        ) ?: return
        if (sid.isBlank()) return
        manager.setLastSessionId(sid)
        manager.launch(listOf("claude", "--resume", sid))
    }

    private fun listRecentSessions(): List<String> {
        val home = System.getProperty("user.home") ?: return emptyList()
        val projectName = project.name
        val dir = File("$home/.claude/projects/$projectName")
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".jsonl") }
            ?.sortedByDescending { it.lastModified() }
            ?.take(5)
            ?.map { it.nameWithoutExtension }
            ?: emptyList()
    }

    override fun dispose() {
        // Children disposed via Disposer parent
    }
}
