package com.muqoe.rapycharm.statusbar

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.util.Alarm
import com.intellij.util.Consumer
import com.muqoe.rapycharm.RaBundle
import com.muqoe.rapycharm.state.RaStateReader
import java.awt.Component
import java.awt.event.MouseEvent

class RaStatusBarWidget(private val project: Project) :
    StatusBarWidget, StatusBarWidget.TextPresentation {

    private var statusBar: StatusBar? = null
    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)

    override fun ID(): String = "com.muqoe.rapycharm.statusbar"

    override fun install(statusBar: StatusBar) {
        this.statusBar = statusBar
        scheduleRefresh()
    }

    override fun getPresentation(): StatusBarWidget.WidgetPresentation = this

    override fun dispose() {
        alarm.cancelAllRequests()
        statusBar = null
    }

    override fun getText(): String {
        val active = RaStateReader.getActiveMode(project)
        return if (active != null) "RA · ${active.mode} · ${active.phase}" else "RA · idle"
    }

    override fun getTooltipText(): String = RaBundle["statusbar.tooltip"]

    override fun getAlignment(): Float = Component.LEFT_ALIGNMENT

    override fun getClickConsumer(): Consumer<MouseEvent> = Consumer {
        ToolWindowManager.getInstance(project).getToolWindow("RA")?.show()
    }

    private fun scheduleRefresh() {
        if (alarm.isDisposed) return
        alarm.addRequest({
            statusBar?.updateWidget(ID())
            scheduleRefresh()
        }, REFRESH_INTERVAL_MS)
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 5000
    }
}
