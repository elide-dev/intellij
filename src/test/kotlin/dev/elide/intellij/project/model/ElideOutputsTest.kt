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

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ElideOutputsTest {
  @TempDir lateinit var root: Path

  private val tree = "t0123456789abcdef01234567"

  @Test fun `unsafe task names are sanitised and hashed`() {
    assertEquals("compile-java-main", ElideOutputs.taskDirName("compile-java-main"))
    assertEquals("app_compile-kotlin-main-95cbc3062fb8", ElideOutputs.taskDirName("app:compile-kotlin-main"))
    assertEquals(true, ElideOutputs.taskDirName("..").startsWith("..-"))
  }

  @Test fun `logical paths fold task trees back into the output directory`() {
    assertEquals("/p/.dev/android/a", ElideOutputs.logical("/p/.dev/out/x/trees/$tree/android/a"))
    assertEquals("/p/.dev/out/x/trees/tnothex/a", ElideOutputs.logical("/p/.dev/out/x/trees/tnothex/a"))
    assertEquals("/p/.dev/android/x", ElideOutputs.logical("/p/.dev/android/x"))
  }

  @Test fun `physical markers locate the last match in either layout`() {
    val path = "/p/.dev/out/android-libraries/trees/$tree/android/libraries/a/b/1/classes.jar"
    val range = ElideOutputs.physicalMarker(path, "android/libraries/")!!
    assertEquals("/p", path.substring(0, range.first))
    assertEquals("a/b/1/classes.jar", path.substring(range.last + 1))
    assertEquals(2, ElideOutputs.physicalMarker("/p/.dev/android/libraries/x", "android/libraries/")!!.first)
    assertNull(ElideOutputs.physicalMarker("/p/android/libraries/x", "android/libraries/"))
  }

  @Test fun `the output root is the latest tree when it exists`() {
    assertEquals(root.resolve(".dev"), ElideOutputs.outputRoot(root, "compile-java-main"))
    val task = root.resolve(".dev/out/compile-java-main")
    task.createDirectories().resolve("latest.tree").writeText("$tree\n")
    assertEquals(root.resolve(".dev"), ElideOutputs.outputRoot(root, "compile-java-main"))
    val current = task.resolve("trees/$tree").createDirectories()
    assertEquals(current, ElideOutputs.outputRoot(root, "compile-java-main"))
    task.resolve("latest.tree").writeText("../../elsewhere")
    assertNull(ElideOutputs.latestTree(root, "compile-java-main"))
  }

  @Test fun `the watch set holds Android trees and compile trees with generated sources`() {
    fun task(name: String, generated: Boolean = false): Path {
      val dir = root.resolve(".dev/out/$name").createDirectories()
      dir.resolve("latest.tree").writeText(tree)
      val current = dir.resolve("trees/$tree").createDirectories()
      if (generated) current.resolve("jvm/generated-sources").createDirectories()
      return dir.resolve("latest.tree")
    }
    val libraries = task("android-libraries")
    val r = task("android-r-app")
    val java = task("compile-java-main", generated = true)
    task("compile-kotlin-main")
    task("android-run-app")
    task("jar")
    assertEquals(setOf(libraries, r, java), ElideOutputs.treeWatchSet(root).toSet())
    assertEquals(listOf(root.resolve(".dev/out/compile-java-main/trees/$tree/jvm/classes"), root.resolve(".dev/out/compile-kotlin-main/trees/$tree/jvm/classes")).sorted(),
      ElideOutputs.classRoots(root).sorted())
  }
}
