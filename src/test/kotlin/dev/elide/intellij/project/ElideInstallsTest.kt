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
package dev.elide.intellij.project

import dev.elide.intellij.ElideCommandFailedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createParentDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.readLines
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ElideInstallsTest {
  @TempDir lateinit var directory: Path

  private val root get() = directory.toRealPath().resolve("ws")
  private val log get() = directory.toRealPath().resolve("home/bin/log")

  private fun write(name: String, text: String) {
    root.resolve(name).createParentDirectories().writeText(text)
  }

  @BeforeEach fun workspace() {
    // logs its directory and arguments, and "installs" one npm, one scoped npm and one PyPI package
    val elide = log.resolveSibling("elide").createParentDirectories()
    elide.writeText(
      """
      #!/bin/sh
      echo "${'$'}(basename "${'$'}PWD"): ${'$'}*" >> "$log"
      [ ! -f fail ] || exit 1
      mkdir -p node_modules/is-odd node_modules/@scope/pkg node_modules/.vite .dev/dependencies/pypi/site-packages/six
      echo locked > aube-lock.yaml
      """.trimIndent() + "\n",
    )
    Files.setPosixFilePermissions(elide, PosixFilePermissions.fromString("rwx------"))
    write("elide.pkl", "import \"versions.pkl\"\n")
    write("versions.pkl", "x = 1\n")
    write("app/elide.pkl", "")
    write("app/package.json", "{}")
  }

  /** Sync once; what it ran, as `directory: arguments`. */
  private fun sync(
    version: String = "1.7.0",
    flags: List<String> = emptyList(),
    classifiers: List<String> = listOf("sources"),
  ): List<String> = runBlocking {
    log.deleteIfExists()
    val installs = ElideInstalls(directory.toRealPath().resolve("home"), version, flags, classifiers)
    installs.install(listOf(root, root.resolve("app")))
    installs.record()
    if (log.exists()) log.readLines().map { line -> line.substringBefore(":") } else emptyList()
  }

  private fun delete(name: String) = root.resolve(name).toFile().deleteRecursively()

  @Test fun `installs everything once, npm and PyPI packages of a member in the member`() {
    assertEquals(listOf("ws", "app"), sync())
    assertEquals(
      listOf("ws: install --slim --with sources", "app: install --slim --ecosystems=npm,pypi"),
      log.readLines(),
    )
    assertEquals(emptyList(), sync())
  }

  @Test fun `only the project whose requirements changed installs again`() {
    write("requirements.txt", "six\n-r deps/base.txt\n")
    write("deps/base.txt", "idna\n")
    sync()
    write("app/package.json", """{"dependencies":{"is-odd":"3.0.1"}}""")
    assertEquals(listOf("app"), sync())
    write("app/pyproject.toml", "[project]\n")
    assertEquals(listOf("app"), sync())
    write("deps/base.txt", "idna==3.10\n")
    assertEquals(listOf("ws"), sync())
    write("versions.pkl", "x = 2\n")
    assertEquals(listOf("ws"), sync())
    // the root resolves the Maven dependencies of its members
    write("app/elide.pkl", "name = \"app\"\n")
    assertEquals(listOf("ws", "app"), sync())
    assertEquals(emptyList(), sync())
  }

  @Test fun `packages of an npm workspace count, those npm installed do not`() {
    write("package.json", """{"workspaces":["web/*"]}""")
    write("web/ui/package.json", "{}")
    sync()
    write("web/ui/package.json", """{"dependencies":{}}""")
    assertEquals(listOf("ws"), sync())
    write("node_modules/is-odd/package.json", "{}")
    assertEquals(emptyList(), sync())
  }

  @Test fun `a lockfile changed by a pull installs`() {
    sync()
    write("app/aube-lock.yaml", "other\n")
    assertEquals(listOf("app"), sync())
  }

  @Test fun `a package that is gone installs, a tool cache that is gone does not`() {
    sync()
    delete("app/node_modules/.vite")
    assertEquals(emptyList(), sync())
    for (gone in listOf("node_modules", "node_modules/@scope/pkg", ".dev/dependencies/pypi/site-packages/six")) {
      delete("app/$gone")
      assertEquals(listOf("app"), sync())
    }
  }

  @Test fun `other classifiers, build flags or another Elide install`() {
    sync()
    assertEquals(listOf("ws"), sync(classifiers = listOf("docs")))
    assertEquals(listOf("ws", "app"), sync("1.7.1", classifiers = listOf("docs")))
    assertEquals(listOf("ws", "app"), sync("1.7.1", listOf("release"), listOf("docs")))
  }

  @Test fun `a failed install is tried again`() {
    write("fail", "")
    assertFailsWith<ElideCommandFailedException> { sync() }
    root.resolve("fail").deleteExisting()
    assertEquals(listOf("ws", "app"), sync())
  }
}
