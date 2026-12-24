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
package dev.elide.intellij.service

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import dev.elide.intellij.cli.ElideCommandLine
import dev.elide.intellij.project.ElideWorkspaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Regenerates editor types when a linked project's feature flags change: an edit to `.config/flags.pcf` or
 * `.config/flags.local.pcf` runs `elide types sync` for that project, a second after the last edit, unless its
 * manifest turned types off.
 */
@Service(Service.Level.PROJECT)
class ElideFlagsWatcher(private val project: Project, private val scope: CoroutineScope) {
  private val started = AtomicBoolean(false)
  private val pending = ConcurrentHashMap<String, Job>()

  fun start() {
    if (!started.compareAndSet(false, true)) return
    project.messageBus.connect(scope).subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
      override fun after(events: List<VFileEvent>) {
        events.mapNotNullTo(HashSet()) { projectOf(it.path) }.forEach(::schedule)
      }
    })
  }

  /** The project directory whose flags [path] holds, or `null` when it is no flags file of an indexed project. */
  private fun projectOf(path: String): String? {
    val name = FLAG_FILES.firstOrNull { path.endsWith("/.config/$it") } ?: return null
    val root = path.removeSuffix("/.config/$name")
    val info = project.elideProjectIndex[root] ?: return null
    return root.takeUnless { info.typesDisabled }
  }

  private fun schedule(root: String) {
    pending.put(root, scope.launch {
      delay(DEBOUNCE_MILLIS)
      try {
        val linked = ElideWorkspaces.linkedRoot(project, root) ?: root
        ElideCommandLine.resolve(project, linked, Path.of(root)).invoke("types", "sync")
      } catch (cause: CancellationException) {
        throw cause
      } catch (cause: Exception) {
        LOG.warn("elide types sync failed in $root", cause)
      }
    })?.cancel()
  }

  internal companion object {
    private val LOG = Logger.getInstance(ElideFlagsWatcher::class.java)
    private val FLAG_FILES = setOf("flags.pcf", "flags.local.pcf")
    private const val DEBOUNCE_MILLIS = 1_000L

    fun getInstance(project: Project): ElideFlagsWatcher = project.service()
  }
}
