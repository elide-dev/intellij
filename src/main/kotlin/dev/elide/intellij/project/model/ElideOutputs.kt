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
package dev.elide.intellij.project.model

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/**
 * Elide 1.7 writes each task's intermediates into a tree of its own, `.dev/out/<task>/trees/<id>/`, and names the
 * current one in `.dev/out/<task>/latest.tree`. The relative layout inside a tree is the 1.6 layout under `.dev/`.
 * Mirrors `StorePaths.kt` in Elide.
 */
object ElideOutputs {
  private val SAFE_NAME = Regex("^[A-Za-z0-9._-]{1,96}$")
  private val UNSAFE_CHAR = Regex("[^A-Za-z0-9._-]")
  private val TREE_ID = Regex("^t[0-9a-f]{24}$")
  private val TREE_SEGMENT = Regex("/\\.dev/out/[^/]+/trees/t[0-9a-f]{24}/")
  private val GENERATED_TASK = Regex("^compile-(?:java|kotlin)-.+")
  private val ANDROID_TASK = Regex("^android-(?:libraries|r-.+)")

  /** The directory name of [task] under `.dev/out`. */
  fun taskDirName(task: String): String {
    if (SAFE_NAME.matches(task) && task != "." && task != "..") return task
    val digest = MessageDigest.getInstance("SHA-256").digest(task.toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }.take(12)
    return UNSAFE_CHAR.replace(task, "_").take(64) + "-" + hex
  }

  fun isTreeId(value: String): Boolean = TREE_ID.matches(value)

  /** The current tree of [task] under [root], or `null` when it has none. */
  fun latestTree(root: Path, task: String): Path? = latestTree(root.resolve(".dev/out").resolve(taskDirName(task)))

  private fun latestTree(taskDir: Path): Path? {
    val id = runCatching { Files.readString(taskDir.resolve("latest.tree")).trim() }.getOrNull() ?: return null
    if (!isTreeId(id)) return null
    return taskDir.resolve("trees").resolve(id).takeIf { it.isDirectory() }
  }

  /** The directory [task]'s outputs live under, laid out as `.dev/` was: its current tree, else `<root>/.dev`. */
  fun outputRoot(root: Path, task: String): Path = latestTree(root, task) ?: root.resolve(".dev")

  /** [path] (`/`-separated) with every task-tree segment folded back to `/.dev/`. */
  fun logical(path: String): String = TREE_SEGMENT.replace(path, "/.dev/")

  /** The range of the last `.dev/[tree/]marker` match in the physical [path], or `null` when there is none. */
  fun physicalMarker(path: String, marker: String): IntRange? =
    Regex("/\\.dev/(?:out/[^/]+/trees/t[0-9a-f]{24}/)?" + Regex.escape(marker)).findAll(path).lastOrNull()?.range

  /** Task directories under [root]/.dev/out whose name matches [pattern]. */
  fun taskDirs(root: Path, pattern: Regex): List<Path> =
    runCatching { root.resolve(".dev/out").listDirectoryEntries() }.getOrDefault(emptyList())
      .filter { it.isDirectory() && pattern.containsMatchIn(it.name) }

  /** Every directory under [root] holding JVM classes of some compile task. */
  fun classRoots(root: Path): List<Path> =
    taskDirs(root, GENERATED_TASK).mapNotNull { latestTree(it)?.resolve("jvm/classes") }

  /** The `latest.tree` files under [root] whose change makes a synced model stale. */
  fun treeWatchSet(root: Path): List<Path> = taskDirs(root, ANDROID_TASK).map { it.resolve("latest.tree") } +
    taskDirs(root, GENERATED_TASK).filter { latestTree(it)?.resolve("jvm/generated-sources")?.isDirectory() == true }
      .map { it.resolve("latest.tree") }
}
