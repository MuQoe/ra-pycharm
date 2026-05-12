package com.muqoe.rapycharm.state

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import java.io.File

object RaStateReader {

    private val LOG = Logger.getInstance(RaStateReader::class.java)
    private val mapper = jacksonObjectMapper()

    data class ActiveMode(val mode: String, val phase: String, val sessionId: String, val stateFile: File)
    data class Mission(val mode: String, val title: String, val status: String, val sessionId: String, val stateFile: File)
    data class Experiment(val id: String, val status: String, val tmuxSession: String?, val stateFile: File)

    fun getActiveMode(project: Project): ActiveMode? {
        val basePath = project.basePath ?: return null
        val sessionsDir = File("$basePath/.omc/state/sessions")
        if (!sessionsDir.isDirectory) return null

        val candidates = sessionsDir.listFiles()
            ?.filter { it.isDirectory }
            ?.flatMap { sessionDir ->
                sessionDir.listFiles { f -> f.isFile && f.name.endsWith("-state.json") }?.toList() ?: emptyList()
            }
            ?: return null

        if (candidates.isEmpty()) return null

        val sorted = candidates.sortedByDescending { it.lastModified() }
        for (file in sorted) {
            val parsed = parseStateFile(file) ?: continue
            if (parsed.active) {
                return ActiveMode(parsed.mode, parsed.phase, parsed.sessionId, file)
            }
        }
        return null
    }

    fun getMissions(project: Project): List<Mission> {
        val basePath = project.basePath ?: return emptyList()
        val missionFile = File("$basePath/.omc/state/mission-state.json")
        if (!missionFile.isFile) return emptyList()

        return runCatching {
            val root = mapper.readTree(missionFile)
            val arr = when {
                root.isArray -> root
                root.has("missions") && root.get("missions").isArray -> root.get("missions")
                else -> return@runCatching emptyList<Mission>()
            }
            arr.mapNotNull { node ->
                val mode = node.textOrNull("mode") ?: node.textOrNull("type") ?: "unknown"
                val title = node.textOrNull("title")
                    ?: node.textOrNull("name")
                    ?: node.textOrNull("description")
                    ?: "(untitled)"
                val status = node.textOrNull("status") ?: "unknown"
                val sessionId = node.textOrNull("session_id") ?: node.textOrNull("sessionId") ?: ""
                Mission(mode, title, status, sessionId, missionFile)
            }
        }.onFailure { LOG.warn("Failed to parse mission-state.json", it) }
            .getOrDefault(emptyList())
    }

    fun getExperiments(project: Project): List<Experiment> {
        val basePath = project.basePath ?: return emptyList()
        val dir = File("$basePath/.omc/ra/experiments")
        if (!dir.isDirectory) return emptyList()

        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?: return emptyList()

        return files.sortedByDescending { it.lastModified() }.mapNotNull { file ->
            runCatching {
                val node = mapper.readTree(file)
                val id = node.textOrNull("id")
                    ?: node.textOrNull("exp_id")
                    ?: file.nameWithoutExtension
                val status = node.textOrNull("status") ?: "unknown"
                val tmux = node.textOrNull("tmux_session") ?: node.textOrNull("tmuxSession")
                Experiment(id, status, tmux, file)
            }.onFailure { LOG.warn("Failed to parse experiment file ${file.name}", it) }
                .getOrNull()
        }
    }

    private data class ParsedState(val mode: String, val phase: String, val sessionId: String, val active: Boolean)

    private fun parseStateFile(file: File): ParsedState? = runCatching {
        val node = mapper.readTree(file)
        val mode = node.textOrNull("mode")
            ?: file.name.removeSuffix("-state.json")
        val phase = node.textOrNull("current_phase")
            ?: node.textOrNull("phase")
            ?: ""
        val sessionId = node.textOrNull("session_id")
            ?: node.textOrNull("sessionId")
            ?: file.parentFile?.name
            ?: ""
        val active = node.get("active")?.takeIf { it.isBoolean }?.asBoolean()
            ?: (node.textOrNull("status")?.let { it == "active" || it == "running" } ?: false)
        ParsedState(mode, phase, sessionId, active)
    }.onFailure { LOG.warn("Failed to parse state file ${file.absolutePath}", it) }
        .getOrNull()

    private fun JsonNode.textOrNull(field: String): String? {
        val n = get(field) ?: return null
        if (n.isNull) return null
        return if (n.isValueNode) n.asText() else null
    }
}
