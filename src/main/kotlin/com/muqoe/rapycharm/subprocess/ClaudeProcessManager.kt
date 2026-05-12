package com.muqoe.rapycharm.subprocess

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessAdapter
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.ui.ConsoleView
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project

@Service(Service.Level.PROJECT)
class ClaudeProcessManager(private val project: Project) : Disposable {

    private val log = Logger.getInstance(ClaudeProcessManager::class.java)
    private var currentHandler: OSProcessHandler? = null
    private var consoleView: ConsoleView? = null
    @Volatile
    private var lastSessionId: String? = null

    fun registerLogConsole(console: ConsoleView) {
        consoleView = console
    }

    fun launchSkill(skillCommand: String, optionalArgs: String?) {
        val prompt = listOf(skillCommand, optionalArgs?.trim().orEmpty())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        val cmd = listOf(
            "claude",
            "-p", prompt,
            "--output-format", "stream-json",
            "--verbose",
        )
        launch(cmd)
    }

    fun launch(command: List<String>) {
        if (command.isEmpty()) {
            log.warn("Refusing to launch empty command")
            return
        }
        currentHandler?.let { existing ->
            if (!existing.isProcessTerminated) {
                existing.destroyProcess()
            }
        }

        val cmd = GeneralCommandLine(command)
            .withWorkDirectory(project.basePath ?: System.getProperty("user.home"))
            .withCharset(Charsets.UTF_8)

        val handler = runCatching { OSProcessHandler(cmd) }
            .onFailure { log.warn("Failed to launch ${command.joinToString(" ")}", it) }
            .getOrElse { return }

        consoleView?.attachToProcess(handler)
        handler.addProcessListener(object : ProcessAdapter() {
            override fun processTerminated(event: ProcessEvent) {
                if (currentHandler === handler) {
                    currentHandler = null
                }
            }
        })
        handler.startNotify()
        currentHandler = handler
    }

    fun cancelActive() {
        currentHandler?.destroyProcess()
        currentHandler = null
    }

    fun isRunning(): Boolean = currentHandler?.isProcessTerminated == false

    fun getLastSessionId(): String? = lastSessionId

    fun setLastSessionId(id: String?) {
        lastSessionId = id
    }

    override fun dispose() {
        cancelActive()
        consoleView = null
    }

    companion object {
        fun getInstance(project: Project): ClaudeProcessManager = project.service()
    }
}
