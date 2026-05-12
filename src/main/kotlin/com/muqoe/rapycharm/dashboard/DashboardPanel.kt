package com.muqoe.rapycharm.dashboard

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.Alarm
import com.muqoe.rapycharm.RaBundle
import com.muqoe.rapycharm.state.RaStateReader
import com.muqoe.rapycharm.subprocess.ClaudeProcessManager
import java.awt.BorderLayout
import java.awt.Component
import java.awt.GridLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JList
import javax.swing.ListCellRenderer
import javax.swing.SwingConstants

class DashboardPanel(private val project: Project) : Disposable {

    private val root: JBPanel<JBPanel<*>> = JBPanel<JBPanel<*>>(BorderLayout())
    private val activeModeLabel = JBLabel(RaBundle["dashboard.activeMode.none"])
    private val resumeButton = JButton("Resume")
    private val cancelButton = JButton("Cancel")
    private val refreshButton = JButton("Refresh")

    private val missionListModel = DefaultListModel<RaStateReader.Mission>()
    private val experimentListModel = DefaultListModel<RaStateReader.Experiment>()
    private val missionList = JBList(missionListModel)
    private val experimentList = JBList(experimentListModel)

    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)
    private var activeMode: RaStateReader.ActiveMode? = null

    val component: JComponent
        get() = root

    init {
        Disposer.register(project, this)

        root.add(buildModeCard(), BorderLayout.NORTH)
        root.add(buildQuickStartGrid(), BorderLayout.CENTER)
        root.add(buildMissionsAndExperiments(), BorderLayout.SOUTH)

        missionList.cellRenderer = MissionRenderer()
        experimentList.cellRenderer = ExperimentRenderer()
        missionList.addMouseListener(doubleClickOpener { row -> missionListModel.elementAt(row).stateFile })
        experimentList.addMouseListener(doubleClickOpener { row -> experimentListModel.elementAt(row).stateFile })

        refreshButton.addActionListener { refreshAll() }
        resumeButton.addActionListener { onResume() }
        cancelButton.addActionListener {
            ClaudeProcessManager.getInstance(project).cancelActive()
            refreshAll()
        }

        refreshAll()
        scheduleRefresh()
    }

    private fun buildModeCard(): JComponent {
        val panel = JBPanel<JBPanel<*>>(BorderLayout())
        panel.border = BorderFactory.createCompoundBorder(
            BorderFactory.createEmptyBorder(8, 8, 8, 8),
            BorderFactory.createTitledBorder("Active Mode"),
        )

        val labelHolder = JBPanel<JBPanel<*>>(BorderLayout()).apply {
            add(activeModeLabel, BorderLayout.CENTER)
        }
        val buttons = JBPanel<JBPanel<*>>().apply {
            layout = BoxLayout(this, BoxLayout.LINE_AXIS)
            add(resumeButton)
            add(Box.createHorizontalStrut(4))
            add(cancelButton)
            add(Box.createHorizontalStrut(4))
            add(refreshButton)
        }
        panel.add(labelHolder, BorderLayout.CENTER)
        panel.add(buttons, BorderLayout.EAST)
        return panel
    }

    private fun buildQuickStartGrid(): JComponent {
        val container = JBPanel<JBPanel<*>>()
        container.layout = BoxLayout(container, BoxLayout.PAGE_AXIS)
        container.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)

        val header = JBLabel(RaBundle["dashboard.quickStart"])
        header.alignmentX = Component.LEFT_ALIGNMENT
        container.add(header)
        container.add(Box.createVerticalStrut(8))

        val grid = JBPanel<JBPanel<*>>(GridLayout(3, 3, 6, 6))
        SKILLS.forEach { skill ->
            val btn = JButton(skill)
            btn.horizontalAlignment = SwingConstants.CENTER
            btn.addActionListener { launchSkill(skill) }
            grid.add(btn)
        }
        grid.alignmentX = Component.LEFT_ALIGNMENT
        container.add(grid)
        return container
    }

    private fun buildMissionsAndExperiments(): JComponent {
        val splitter = JBSplitter(true, 0.5f)
        splitter.firstComponent = wrapListSection(RaBundle["dashboard.missions"], missionList)
        splitter.secondComponent = wrapListSection(RaBundle["dashboard.experiments"], experimentList)
        splitter.border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
        return splitter
    }

    private fun wrapListSection(title: String, list: JList<*>): JComponent {
        val panel = JBPanel<JBPanel<*>>(BorderLayout())
        panel.add(JBLabel(title), BorderLayout.NORTH)
        panel.add(JBScrollPane(list), BorderLayout.CENTER)
        return panel
    }

    private fun launchSkill(skill: String) {
        val skillCommand = "/$skill"
        val args = Messages.showInputDialog(
            project,
            "Optional args for $skillCommand",
            "RA — Launch Skill",
            null,
        ) ?: return
        ClaudeProcessManager.getInstance(project).launchSkill(skillCommand, args)
        refreshAll()
    }

    private fun onResume() {
        val active = activeMode ?: return
        val sessionId = active.sessionId.ifBlank { null } ?: return
        ClaudeProcessManager.getInstance(project)
            .launch(listOf("claude", "--resume", sessionId))
    }

    private fun scheduleRefresh() {
        if (alarm.isDisposed) return
        alarm.addRequest({
            refreshAll()
            scheduleRefresh()
        }, REFRESH_INTERVAL_MS)
    }

    private fun refreshAll() {
        ApplicationManager.getApplication().executeOnPooledThread {
            val active = RaStateReader.getActiveMode(project)
            val missions = RaStateReader.getMissions(project)
            val experiments = RaStateReader.getExperiments(project)
            ApplicationManager.getApplication().invokeLater({ applyState(active, missions, experiments) }) {
                project.isDisposed
            }
        }
    }

    private fun applyState(
        active: RaStateReader.ActiveMode?,
        missions: List<RaStateReader.Mission>,
        experiments: List<RaStateReader.Experiment>,
    ) {
        activeMode = active
        activeModeLabel.text = if (active != null) {
            RaBundle.message("dashboard.activeMode.label", active.mode, active.phase)
        } else {
            RaBundle["dashboard.activeMode.none"]
        }
        resumeButton.isEnabled = active != null
        cancelButton.isEnabled = active != null || ClaudeProcessManager.getInstance(project).isRunning()

        missionListModel.clear()
        missions.forEach { missionListModel.addElement(it) }

        experimentListModel.clear()
        experiments.forEach { experimentListModel.addElement(it) }
    }

    private fun doubleClickOpener(toFile: (Int) -> java.io.File): MouseAdapter = object : MouseAdapter() {
        override fun mouseClicked(e: MouseEvent) {
            if (e.clickCount < 2) return
            val source = e.source as? JList<*> ?: return
            val row = source.locationToIndex(e.point)
            if (row < 0) return
            val file = runCatching { toFile(row) }.getOrNull() ?: return
            val vf = LocalFileSystem.getInstance().findFileByIoFile(file) ?: return
            FileEditorManager.getInstance(project).openFile(vf, true)
        }
    }

    override fun dispose() {
        alarm.cancelAllRequests()
    }

    private class MissionRenderer : ListCellRenderer<RaStateReader.Mission> {
        private val delegate = JBLabel()
        override fun getListCellRendererComponent(
            list: JList<out RaStateReader.Mission>?,
            value: RaStateReader.Mission?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean,
        ): Component {
            val v = value ?: return delegate
            delegate.text = "${v.mode} · ${v.title} · ${v.status}"
            return delegate
        }
    }

    private class ExperimentRenderer : ListCellRenderer<RaStateReader.Experiment> {
        private val delegate = JBLabel()
        override fun getListCellRendererComponent(
            list: JList<out RaStateReader.Experiment>?,
            value: RaStateReader.Experiment?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean,
        ): Component {
            val v = value ?: return delegate
            val tmux = v.tmuxSession ?: "-"
            delegate.text = "${v.id} · ${v.status} · $tmux"
            return delegate
        }
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 5000
        private val SKILLS = listOf(
            "ra:research-loop",
            "ra:auto",
            "ra:ideate",
            "ra:milestone",
            "ra:run",
            "ra:debug",
            "ra:verify",
            "ra:report",
            "ra:cancel",
        )
    }
}
