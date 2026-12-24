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
package dev.elide.intellij.execution.dap

import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.redhat.devtools.lsp4ij.dap.DebugMode
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.redhat.devtools.lsp4ij.dap.configurations.DAPRunConfiguration
import java.nio.file.Path

/** Debugs a guest file through a temporary LSP4IJ DAP run configuration bound to the `elide` debug adapter. */
class ElideDapGuestDebugger : ElideGuestDebugger {
  override fun debug(project: Project, file: VirtualFile, root: Path) {
    val manager = RunManager.getInstance(project)
    val factory = ConfigurationTypeUtil.findConfigurationType(DAP_CONFIGURATION_TYPE)?.configurationFactories?.firstOrNull()
      ?: return
    val settings = manager.createConfiguration("Debug ${file.name}", factory)
    (settings.configuration as DAPRunConfiguration).apply {
      setServerId(SERVER_ID)
      setFile(file.path)
      setWorkingDirectory(root.toString())
      setDebugMode(DebugMode.LAUNCH)
    }
    manager.setTemporaryConfiguration(settings)
    ProgramRunnerUtil.executeConfiguration(settings, DefaultDebugExecutor.getDebugExecutorInstance())
  }

  private companion object {
    const val SERVER_ID = "elide"

    /** Id of LSP4IJ's DAP run configuration type, whose class is not public. */
    const val DAP_CONFIGURATION_TYPE = "DAPConfiguration"
  }
}
