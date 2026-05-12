package com.muqoe.rapycharm

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import com.muqoe.rapycharm.dashboard.DashboardPanel
import com.muqoe.rapycharm.files.OmcNavigatorPanel
import com.muqoe.rapycharm.log.AgentLogPanel
import com.muqoe.rapycharm.prd.PrdViewerPanel

class RaToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val contentManager = toolWindow.contentManager
        val factory = ContentFactory.getInstance()

        val dashboard = DashboardPanel(project)
        val prd = PrdViewerPanel(project)
        val log = AgentLogPanel(project)
        val files = OmcNavigatorPanel(project)

        contentManager.addContent(
            factory.createContent(dashboard.component, RaBundle["toolwindow.tab.dashboard"], false)
        )
        contentManager.addContent(
            factory.createContent(prd.component, RaBundle["toolwindow.tab.prd"], false)
        )
        contentManager.addContent(
            factory.createContent(log.component, RaBundle["toolwindow.tab.log"], false)
        )
        contentManager.addContent(
            factory.createContent(files.component, RaBundle["toolwindow.tab.files"], false)
        )
    }

    override fun shouldBeAvailable(project: Project) = true
}
