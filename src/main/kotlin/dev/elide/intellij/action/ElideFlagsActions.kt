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

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel
import dev.elide.intellij.Constants
import javax.swing.JComponent

/** An action running one fixed `elide` command in a linked project. */
abstract class ElideCommandAction(private val args: List<String>) : AnAction(), DumbAware {
  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val project = e.project
    e.presentation.isEnabled = project != null && elideProjectRoots(project).isNotEmpty()
  }

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    chooseElideRoot(e, elideProjectRoots(project)) { root ->
      runElideCommand(project, root, "elide ${args.joinToString(" ")}", args)
    }
  }
}

/** `elide flags list`. */
class ElideListFlagsAction : ElideCommandAction(listOf("flags", "list"))

/** `elide types sync`. */
class ElideSyncTypesAction : ElideCommandAction(listOf("types", "sync"))

/** `elide flags set KEY VALUE [--local]`, asking for the key, the value and whether to write the local override. */
class ElideSetFlagAction : AnAction(), DumbAware {
  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val project = e.project
    e.presentation.isEnabled = project != null && elideProjectRoots(project).isNotEmpty()
  }

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    chooseElideRoot(e, elideProjectRoots(project)) { root ->
      val dialog = SetFlagDialog(project)
      if (!dialog.showAndGet() || dialog.key.isBlank()) return@chooseElideRoot
      runElideCommand(project, root, "elide flags set ${dialog.key}", setFlagArgs(dialog.key, dialog.value, dialog.local))
    }
  }

  internal companion object {
    fun setFlagArgs(key: String, value: String, local: Boolean): List<String> =
      listOf("flags", "set", key.trim(), value) + if (local) listOf("--local") else emptyList()
  }

  private class SetFlagDialog(project: Project) : DialogWrapper(project) {
    var key = ""
    var value = ""
    var local = false

    init {
      title = Constants.Strings["actions.flags.set.title"]
      init()
    }

    override fun createCenterPanel(): JComponent = panel {
      row(Constants.Strings["actions.flags.set.key"]) { textField().bindText(::key).focused() }
      row(Constants.Strings["actions.flags.set.value"]) { textField().bindText(::value) }
      row { checkBox(Constants.Strings["actions.flags.set.local"]).bindSelected(::local) }
    }
  }
}
