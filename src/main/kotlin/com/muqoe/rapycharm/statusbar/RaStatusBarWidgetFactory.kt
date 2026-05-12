package com.muqoe.rapycharm.statusbar

import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.StatusBarWidgetFactory

class RaStatusBarWidgetFactory : StatusBarWidgetFactory {

    override fun getId(): String = "com.muqoe.rapycharm.statusbar"

    override fun getDisplayName(): String = "RA Status"

    override fun createWidget(project: Project): StatusBarWidget = RaStatusBarWidget(project)

    override fun disposeWidget(widget: StatusBarWidget) {
        Disposer.dispose(widget)
    }

    override fun canBeEnabledOn(statusBar: StatusBar): Boolean = true
}
