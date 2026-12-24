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

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import dev.elide.intellij.execution.report.ElideReports
import java.nio.file.Path
import kotlin.io.path.isRegularFile

/** Opens the report page of the newest run of a linked project in the browser. */
class ElideOpenReportAction : AnAction(), DumbAware {
  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val project = e.project
    e.presentation.isEnabled = project != null && elideProjectRoots(project).any { page(it) != null }
  }

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    chooseElideRoot(e, elideProjectRoots(project).filter { page(it) != null }) { root ->
      page(root)?.let { BrowserUtil.browse(it.toUri()) }
    }
  }

  private fun page(root: String): Path? =
    ElideReports.newestRun(Path.of(root))?.resolve("index.html")?.takeIf { it.isRegularFile() }
}
