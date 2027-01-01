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

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.configurations.RunConfigurationOptions
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.redhat.devtools.lsp4ij.dap.DebugMode
import com.redhat.devtools.lsp4ij.dap.configurations.DAPRunConfigurationOptions
import com.redhat.devtools.lsp4ij.dap.configurations.extractors.NetworkAddressExtractor
import com.redhat.devtools.lsp4ij.dap.definitions.DebugAdapterServerDefinition
import com.redhat.devtools.lsp4ij.dap.descriptors.DebugAdapterDescriptor
import com.redhat.devtools.lsp4ij.dap.descriptors.DebugAdapterDescriptorFactory
import com.redhat.devtools.lsp4ij.dap.descriptors.ServerReadyConfig
import dev.elide.intellij.service.ElideDistributionResolver
import dev.elide.intellij.service.elideProjectIndex
import java.nio.file.Path

/** LSP4IJ debug adapter for the JavaScript, TypeScript and Python files of linked Elide projects. */
class ElideDapDescriptorFactory : DebugAdapterDescriptorFactory() {
  override fun createDebugAdapterDescriptor(
    options: RunConfigurationOptions,
    environment: ExecutionEnvironment,
  ): DebugAdapterDescriptor = ElideDapDescriptor(options, environment, serverDefinition)

  override fun isDebuggableFile(file: VirtualFile, project: Project): Boolean = debuggable(file, project)

  internal companion object {
    fun debuggable(file: VirtualFile, project: Project): Boolean =
      file.extension in ElideGuestDebugger.EXTENSIONS && rootOf(project, file.path) != null

    /** The indexed Elide project owning [path], the innermost one when several do. */
    fun rootOf(project: Project, path: String): String? {
      val file = Path.of(path).toAbsolutePath().normalize()
      return project.elideProjectIndex.entries.map { it.key }
        .filter { file.startsWith(Path.of(it).toAbsolutePath().normalize()) }
        .maxByOrNull { it.length }
    }
  }
}

/** Starts `elide run --debugger=dap` on the configured file and connects to the port it reports listening on. */
class ElideDapDescriptor(
  options: RunConfigurationOptions,
  environment: ExecutionEnvironment,
  definition: DebugAdapterServerDefinition?,
) : DebugAdapterDescriptor(options, environment, definition) {
  override fun startServer(): ProcessHandler {
    val project = environment.project
    val dap = options as DAPRunConfigurationOptions
    val file = dap.getResolvedFile(project) ?: dap.file ?: throw ExecutionException("No file to debug")
    val root = ElideDapDescriptorFactory.rootOf(project, file) ?: dap.getResolvedWorkingDirectory(project)
      ?: throw ExecutionException("$file belongs to no linked Elide project")
    val elide = ElideDistributionResolver.executablePath(ElideDistributionResolver.getElideHome(project, root))
    val commandLine = GeneralCommandLine(elide.toString(), "run", "--debugger=dap", "--debugger-port=0", file)
      .withWorkDirectory(root)
      .withEnvironment("ELIDE_DEBUGGER_METADATA", "1")
    return startServer(commandLine)
  }

  override fun getServerReadyConfig(debugMode: DebugMode): ServerReadyConfig = SERVER_READY

  override fun getDapParameters(): Map<String, Any> = mapOf("request" to "launch", "stopOnEntry" to false)

  override fun getFileType(): FileType? = null

  override fun isDebuggableFile(file: VirtualFile, project: Project): Boolean =
    ElideDapDescriptorFactory.debuggable(file, project)

  internal companion object {
    /**
     * Waits for the record `ELIDE_DEBUGGER_METADATA` makes Elide print once it listens. Given a port, LSP4IJ would
     * connect to it to see whether it is open, and Elide serves one client: the program would run to its end undebugged.
     */
    val SERVER_READY: ServerReadyConfig = ServerReadyConfig(
      // matched from the start of the line, which the record opens with a record separator
      NetworkAddressExtractor("\u001e" + $$"""ELIDE_DEBUGGER {"version":1,"event":"listening","mode":"dap","host":"${address}","port":${port}}"""),
    )
  }
}
