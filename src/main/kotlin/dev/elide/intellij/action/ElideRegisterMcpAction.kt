/*
 * Copyright (c) 2024-2025 Elide Technologies, Inc.
 *
 * Licensed under the MIT license (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 *   https://opensource.org/license/mit/
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under the License.
 */
package dev.elide.intellij.action

import com.intellij.execution.configurations.PathEnvironmentVariableUtil
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import dev.elide.intellij.Constants
import dev.elide.intellij.service.ElideDistributionResolver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.awt.datatransfer.StringSelection
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists

/** Registers `elide mcp` as an MCP server of a linked project for Junie, and copies the entry for AI Assistant. */
class ElideRegisterMcpAction : AnAction(), DumbAware {
  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val project = e.project
    e.presentation.isEnabled = project != null && linkedElideRoots(project).isNotEmpty()
  }

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    chooseElideRoot(e, linkedElideRoots(project)) { root -> register(project, root) }
  }

  private fun register(project: Project, root: String) {
    val binary = ElideDistributionResolver.executablePath(ElideDistributionResolver.getElideHome(project, root))
    val onPath = PathEnvironmentVariableUtil.findInPath("elide")?.toPath()
    val command = if (onPath != null && sameFile(onPath, binary)) "elide" else binary.toAbsolutePath().toString()
    val entry = serverEntry(command)
    val file = Path.of(root).resolve(".junie/mcp/mcp.json")
    val group = NotificationGroupManager.getInstance().getNotificationGroup("Elide Notifications")
    val existing = if (file.exists()) runCatching { Files.readString(file) } else Result.success(null)
    val merged = existing.map { merge(it, entry) }.getOrNull()
    if (merged == null) {
      group.createNotification(Constants.Strings["actions.mcp.malformed", file.toString()], NotificationType.ERROR)
        .notify(project)
      return
    }
    try {
      Files.createDirectories(file.parent)
      Files.writeString(file, merged)
    } catch (e: IOException) {
      group.createNotification(e.message ?: file.toString(), NotificationType.ERROR).notify(project)
      return
    }
    LocalFileSystem.getInstance().refreshNioFiles(listOf(file))
    CopyPasteManager.getInstance().setContents(StringSelection(PRETTY.encodeToString(JsonObject.serializer(), entry)))
    group.createNotification(Constants.Strings["actions.mcp.registered"], NotificationType.INFORMATION).notify(project)
  }

  private fun sameFile(a: Path, b: Path): Boolean = runCatching { a.toRealPath() == b.toRealPath() }.getOrDefault(false)

  internal companion object {
    private val PRETTY = Json { prettyPrint = true }

    /** The MCP server entry running `[command] mcp`. */
    fun serverEntry(command: String): JsonObject = JsonObject(
      mapOf("command" to JsonPrimitive(command), "args" to JsonArray(listOf(JsonPrimitive("mcp")))),
    )

    /**
     * [existing] (an `mcp.json` document, or `null` when there is none) with [entry] as `mcpServers.elide`, every other
     * key kept; `null` when [existing] is not a JSON object.
     */
    fun merge(existing: String?, entry: JsonObject): String? {
      val root = if (existing.isNullOrBlank()) JsonObject(emptyMap()) else
        runCatching { Json.parseToJsonElement(existing) }.getOrNull() as? JsonObject ?: return null
      val servers = when (val current = root["mcpServers"]) {
        null -> JsonObject(emptyMap())
        is JsonObject -> current
        else -> return null
      }
      val updated = JsonObject(root + ("mcpServers" to JsonObject(servers + ("elide" to entry))))
      return PRETTY.encodeToString(JsonObject.serializer(), updated) + "\n"
    }
  }
}
