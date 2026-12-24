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

import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import java.nio.file.Path

/** Starts a DAP debug session of a JavaScript, TypeScript or Python [file] Elide runs in the project at [root]. */
interface ElideGuestDebugger {
  fun debug(project: Project, file: VirtualFile, root: Path)

  companion object {
    val EP_NAME: ExtensionPointName<ElideGuestDebugger> = ExtensionPointName.create("dev.elide.guestDebugger")

    /** Extensions of the guest files Elide debugs over DAP. */
    val EXTENSIONS: Set<String> = setOf("js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx", "py")
  }
}
