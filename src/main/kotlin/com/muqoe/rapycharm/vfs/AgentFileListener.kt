package com.muqoe.rapycharm.vfs

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileContentChangeEvent
import com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.muqoe.rapycharm.RaBundle
import com.muqoe.rapycharm.subprocess.ClaudeProcessManager

class AgentFileListener(private val project: Project) : BulkFileListener {

    override fun after(events: List<VFileEvent>) {
        val projectBase = project.basePath ?: return
        val relevantChanges = events.filter { event ->
            val path = event.path
            path.startsWith(projectBase) &&
                !path.contains("/.omc/") &&
                !path.contains("/.git/") &&
                !path.contains("/node_modules/") &&
                (event is VFileContentChangeEvent || event is VFileCreateEvent)
        }
        if (relevantChanges.isEmpty()) return
        if (!ClaudeProcessManager.getInstance(project).isRunning()) return

        NotificationGroupManager.getInstance()
            .getNotificationGroup("RA Notifications")
            .createNotification(
                RaBundle["notification.fileChanges.title"],
                RaBundle.message("notification.fileChanges.body", relevantChanges.size),
                NotificationType.INFORMATION,
            )
            .notify(project)
    }
}
