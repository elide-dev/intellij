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

import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopupFactory
import dev.elide.intellij.execution.ElideExternalTaskConfigurationType
import dev.elide.intellij.execution.ElideRunConfiguration
import dev.elide.intellij.project.ElideWorkspaces
import dev.elide.intellij.settings.ElideSettings

/** Directories of the Elide projects linked into [project]. */
internal fun linkedElideRoots(project: Project): List<String> =
  ElideSettings.getSettings(project).linkedProjectsSettings.mapNotNull { it.externalProjectPath }.sorted()

/** Every project of the linked workspaces, members included: tests and reports of a member live in its directory. */
internal fun elideProjectRoots(project: Project): List<String> =
  linkedElideRoots(project).flatMap { ElideWorkspaces.projectPaths(project, it) }.distinct()

/** Calls [then] with the linked project the user means: the only one, or the one picked from a popup. */
internal fun chooseElideRoot(e: AnActionEvent, roots: List<String>, then: (String) -> Unit) {
  when (roots.size) {
    0 -> return
    1 -> then(roots.single())
    else -> JBPopupFactory.getInstance().createPopupChooserBuilder(roots)
      .setItemChosenCallback(then)
      .createPopup()
      .showInBestPositionFor(e.dataContext)
  }
}

/** Runs `elide [args]` in [root] as a temporary run configuration named [name]. */
internal fun runElideCommand(project: Project, root: String, name: String, args: List<String>) {
  val manager = RunManager.getInstance(project)
  val settings = manager.createConfiguration(name, ElideExternalTaskConfigurationType.configurationFactory)
  (settings.configuration as ElideRunConfiguration).apply {
    this.settings.externalProjectPath = root
    this.settings.taskNames = args
  }
  manager.setTemporaryConfiguration(settings)
  ProgramRunnerUtil.executeConfiguration(settings, DefaultRunExecutor.getRunExecutorInstance())
}
