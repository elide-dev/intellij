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

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.ui.popup.PopupStep
import com.intellij.openapi.ui.popup.util.BaseListPopupStep
import dev.elide.intellij.Constants
import dev.elide.intellij.execution.report.ElideReports
import java.nio.file.Path

/** Replays, resumes or reruns a failed test case of the newest `elide test` run of a linked project. */
class ElideReplayTestAction : AnAction(), DumbAware {
  /** A way to reproduce a case, and the arguments `elide test` takes for it. */
  internal data class Mode(val label: String, val args: List<String>, val effects: Boolean = false)

  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val project = e.project
    e.presentation.isEnabledAndVisible = project != null && elideProjectRoots(project).isNotEmpty()
  }

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    chooseElideRoot(e, elideProjectRoots(project)) { root -> chooseCase(e, project, root) }
  }

  private fun chooseCase(e: AnActionEvent, project: Project, root: String) {
    val cases = ElideReports.newestRun(Path.of(root), "tests/report.json")?.let(ElideReports::reproductions).orEmpty()
    if (cases.isEmpty()) {
      NotificationGroupManager.getInstance().getNotificationGroup("Elide Notifications")
        .createNotification(Constants.Strings["actions.replay.none"], NotificationType.INFORMATION)
        .notify(project)
      return
    }
    val step = object : BaseListPopupStep<ElideReports.Reproduction>(Constants.Strings["actions.replay.case"], cases) {
      override fun getTextFor(value: ElideReports.Reproduction): String =
        value.label + (value.file?.let { "  ($it)" } ?: "")

      override fun onChosen(selectedValue: ElideReports.Reproduction, finalChoice: Boolean): PopupStep<*>? =
        doFinalStep { chooseMode(e, project, root, selectedValue) }
    }
    JBPopupFactory.getInstance().createListPopup(step).showInBestPositionFor(e.dataContext)
  }

  private fun chooseMode(e: AnActionEvent, project: Project, root: String, case: ElideReports.Reproduction) {
    val step = object : BaseListPopupStep<Mode>(Constants.Strings["actions.replay.mode"], modes(case)) {
      override fun getTextFor(value: Mode): String = value.label

      override fun onChosen(selectedValue: Mode, finalChoice: Boolean): PopupStep<*>? = doFinalStep {
        val confirmed = !selectedValue.effects || Messages.showYesNoDialog(
          project, Constants.Strings["actions.replay.rerun.warning"], selectedValue.label, Messages.getWarningIcon(),
        ) == Messages.YES
        if (confirmed) {
          runElideCommand(project, root, "${selectedValue.label}: ${case.name}", listOf("test") + selectedValue.args)
        }
      }
    }
    JBPopupFactory.getInstance().createListPopup(step).showInBestPositionFor(e.dataContext)
  }

  internal companion object {
    /** The ways [case] can be reproduced, in the order they are offered. */
    fun modes(case: ElideReports.Reproduction): List<Mode> = listOfNotNull(
      case.replayId?.let { Mode(Constants.Strings["actions.replay.replay"], listOf("--replay=$it", "--no-report")) },
      case.resumeId?.let { Mode(Constants.Strings["actions.replay.resume"], listOf("--resume=$it", "--no-report")) },
      case.rerunId?.let {
        Mode(
          Constants.Strings["actions.replay.rerun"], listOf("--rerun=$it", "--allow-test-effects", "--no-report"),
          effects = true,
        )
      },
    )
  }
}
