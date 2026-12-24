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
package dev.elide.intellij.ui

import com.intellij.ide.BrowserUtil
import com.intellij.ide.impl.ProjectUtil
import com.intellij.notification.Notification
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.project.Project
import com.intellij.openapi.updateSettings.impl.pluginsAdvertisement.installAndEnable
import com.intellij.openapi.util.io.toCanonicalPath
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.externalSystem.importing.ImportSpecBuilder
import com.intellij.openapi.externalSystem.util.ExternalSystemUtil
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.progress.runBlockingCancellable
import dev.elide.intellij.Constants
import dev.elide.intellij.ElideVersionRejectedException
import dev.elide.intellij.InvalidElidePinException
import dev.elide.intellij.MissingElideComponentException
import dev.elide.intellij.MissingPinnedElideException
import dev.elide.intellij.UnsupportedElideVersionException
import dev.elide.intellij.cli.ElideCommandLine
import dev.elide.intellij.project.ElideWorkspaces
import dev.elide.intellij.execution.nativeimage.ElideNativeDebugger
import dev.elide.intellij.execution.nativeimage.ElideNativeImageLaunch
import dev.elide.intellij.settings.ElideConfigurable
import java.nio.file.Files
import java.nio.file.Path

object ElideNotifications {
  /**
   * Report an environment failure the user can fix with one Elide command, for the project rooted at [root]; returns
   * `false` when [failure] is not one.
   */
  fun notifyEnvironment(project: Project?, root: String, failure: Throwable): Boolean {
    when (failure) {
      is MissingElideComponentException -> notifyMissingComponents(project, root, failure)
      is MissingPinnedElideException -> notifyMissingPinnedVersion(project, root, failure)
      is InvalidElidePinException -> notifyInvalidPin(project, root, failure)
      is ElideVersionRejectedException -> notifyVersionRejected(project, root, failure)
      is UnsupportedElideVersionException -> notifyUnsupportedVersion(project, failure)
      else -> return false
    }
    return true
  }

  fun notifyMissingComponents(project: Project?, root: String, failure: MissingElideComponentException) {
    val args = listOf("setup") + failure.components + if (failure.force) listOf("--force") else emptyList()
    environment(failure.detail)
      .addAction(command(Constants.Strings["elide.notifications.missingComponents.install", failure.components.joinToString(" ")], root, args))
      .notify(project)
  }

  fun notifyMissingPinnedVersion(project: Project?, root: String, failure: MissingPinnedElideException) {
    environment(failure.detail)
      .addAction(command(Constants.Strings["elide.notifications.missingPin.install", failure.version], root, listOf("use", failure.version)))
      .notify(project)
  }

  fun notifyInvalidPin(project: Project?, root: String, failure: InvalidElidePinException) {
    val notification = environment(failure.detail)
    val pin = Path.of(root).resolve(".elideversion")
    if (Files.exists(pin)) notification.addAction(open(Constants.Strings["elide.notifications.invalidPin.open"], pin))
    notification.notify(project)
  }

  fun notifyVersionRejected(project: Project?, root: String, failure: ElideVersionRejectedException) {
    environment(failure.detail)
      .addAction(open(Constants.Strings["elide.notifications.versionRejected.open"], Path.of(root).resolve(Constants.MANIFEST_NAME)))
      .notify(project)
  }

  fun notifyUnsupportedVersion(project: Project?, failure: UnsupportedElideVersionException) {
    environment(failure.message.orEmpty())
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.unsupportedVersion.docs"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) = BrowserUtil.browse(Constants.INSTALL_URL)
        },
      )
      .notify(project)
  }

  private fun environment(detail: String): Notification = NotificationGroupManager.getInstance()
    .getNotificationGroup("Elide Notifications")
    .createNotification(detail, NotificationType.ERROR)
    .setTitle(Constants.Strings["elide.notifications.environment.title"])

  private fun open(text: String, file: Path) = object : NotificationAction(text) {
    override fun actionPerformed(e: AnActionEvent, n: Notification) {
      val project = e.project ?: return
      val target = VfsUtil.findFile(file, true) ?: return
      OpenFileDescriptor(project, target).navigate(true)
    }
  }

  /** Runs `elide [args]` in [root] in the background, then re-syncs the linked project owning [root]. */
  private fun command(text: String, root: String, args: List<String>) = object : NotificationAction(text) {
    override fun actionPerformed(e: AnActionEvent, n: Notification) {
      val project = e.project ?: return
      n.expire()
      object : Task.Backgroundable(project, text, true) {
        override fun run(indicator: ProgressIndicator) {
          runBlockingCancellable { ElideCommandLine.resolve(project, root, Path.of(root))(*args.toTypedArray()) }
          val linked = ElideWorkspaces.linkedRoot(project, root) ?: root
          ExternalSystemUtil.refreshProject(linked, ImportSpecBuilder(project, Constants.SYSTEM_ID))
        }

        override fun onThrowable(error: Throwable) {
          NotificationGroupManager.getInstance()
            .getNotificationGroup("Elide Notifications")
            .createNotification(
              Constants.Strings["elide.notifications.environment.failed", "elide ${args.joinToString(" ")}", error.message.orEmpty()],
              NotificationType.ERROR,
            )
            .setTitle(Constants.Strings["elide.notifications.environment.title"])
            .notify(project)
        }
      }.queue()
    }
  }

  fun notifyInvalidElideHome(project: Project? = null) {
    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(Constants.Strings["elide.notifications.invalidHome.content"], NotificationType.ERROR)
      .setTitle(Constants.Strings["elide.notifications.invalidHome.title"])
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.invalidHome.configure"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) {
            ShowSettingsUtil.getInstance().showSettingsDialog(e.project, ElideConfigurable::class.java)
          }
        },
      )
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.invalidHome.install"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) {
            BrowserUtil.browse(Constants.INSTALL_URL)
          }
        },
      )
      .notify(project)
  }

  /** Report that `elide init` could not generate a new project's files, quoting the CLI's own [details]. */
  fun notifyProjectGenerationFailed(project: Project, details: String) {
    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(
        Constants.Strings["elide.notifications.generationFailed.content", details],
        NotificationType.ERROR,
      )
      .setTitle(Constants.Strings["elide.notifications.generationFailed.title"])
      .notify(project)
  }

  /** Report that coverage reports produced outside the IDE were attached as the suite named [suiteName]. */
  fun notifyCoverageAttached(project: Project, suiteName: String) {
    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(
        Constants.Strings["elide.notifications.coverageAttached.content", suiteName],
        NotificationType.INFORMATION,
      )
      .setTitle(Constants.Strings["elide.notifications.coverageAttached.title"])
      .notify(project)
  }

  /**
   * Report that a Native Image debug session cannot start because Native Debugging Support is not installed, and
   * offer to install it.
   *
   * The install action is the platform's own advertiser, which resolves the plugin from the marketplace and handles
   * an IDE that cannot run it — the backend is licensed for IntelliJ IDEA Ultimate — with a dialog of its own.
   */
  fun notifyNativeDebuggerMissing(project: Project) {
    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(
        Constants.Strings["elide.notifications.nativeDebuggerMissing.content"],
        NotificationType.WARNING,
      )
      .setTitle(Constants.Strings["elide.notifications.nativeDebuggerMissing.title"])
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.nativeDebuggerMissing.install"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) {
            installAndEnable(e.project, setOf(ElideNativeDebugger.PLUGIN_ID)) { n.expire() }
          }
        },
      )
      .notify(project)
  }

  /** Report that guest debugging needs the LSP4IJ plugin, and offer to install it. */
  fun notifyDapClientMissing(project: Project) {
    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(Constants.Strings["elide.notifications.dapClientMissing.content"], NotificationType.WARNING)
      .setTitle(Constants.Strings["elide.notifications.dapClientMissing.title"])
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.dapClientMissing.install"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) {
            installAndEnable(e.project, setOf(PluginId.getId("com.redhat.devtools.lsp4ij"))) { n.expire() }
          }
        },
      )
      .notify(project)
  }

  /**
   * Report that the image of [artifact] carries no debug info, so a session that just started will not reach source
   * level, and point at the manifest where the flags producing it are declared.
   *
   * Two different things cause it and the wording says which: a build that never asked for debug info, and a build
   * that did on a platform where GraalVM emits none — it only does so on Linux, and the pretty-printer script it
   * writes alongside a `-g` build is what tells the two apart.
   */
  fun notifyNativeImageWithoutDebugInfo(project: Project, artifact: String, launch: ElideNativeImageLaunch) {
    val content = when {
      Files.isRegularFile(launch.gdbHelpers) -> "elide.notifications.nativeImageNoDebugInfo.platform"
      else -> "elide.notifications.nativeImageNoDebugInfo.flag"
    }

    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(Constants.Strings[content, artifact], NotificationType.WARNING)
      .setTitle(Constants.Strings["elide.notifications.nativeImageNoDebugInfo.title"])
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.nativeImageNoDebugInfo.open"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) {
            val manifest = VfsUtil.findFile(launch.root.resolve(Constants.MANIFEST_NAME), true) ?: return
            OpenFileDescriptor(project, manifest).navigate(true)
          }
        },
      )
      .notify(project)
  }

  /**
   * Report that the project just linked at [member] is a member of the workspace rooted at [workspaceRoot], and
   * offer to open the workspace instead.
   *
   * A member imported on its own is a working project, but a diminished one: the siblings it depends on are JARs of
   * an output directory rather than sources, so nothing navigates into them and nothing rebuilds them. Elide itself
   * makes no such distinction — a command run inside a member resolves the whole workspace — which is why this is
   * worth saying rather than leaving the user to notice.
   *
   * Opening the root is the offer, rather than linking it into this project: the two describe the same sources, and
   * importing both would claim every member directory for two modules at once.
   */
  fun notifyWorkspaceMember(project: Project, member: Path, workspaceRoot: Path) {
    NotificationGroupManager.getInstance()
      .getNotificationGroup("Elide Notifications")
      .createNotification(
        Constants.Strings[
          "elide.notifications.workspaceMember.content",
          member.fileName?.toString() ?: member.toString(),
          workspaceRoot.toCanonicalPath(),
        ],
        NotificationType.INFORMATION,
      )
      .setTitle(Constants.Strings["elide.notifications.workspaceMember.title"])
      .addAction(
        object : NotificationAction(Constants.Strings["elide.notifications.workspaceMember.open"]) {
          override fun actionPerformed(e: AnActionEvent, n: Notification) {
            n.expire()
            ProjectUtil.openOrImport(workspaceRoot, project, false)
          }
        },
      )
      .notify(project)
  }
}
