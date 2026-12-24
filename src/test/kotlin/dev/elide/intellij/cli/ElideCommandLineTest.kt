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
package dev.elide.intellij.cli

import dev.elide.intellij.ElideCommandFailedException
import dev.elide.intellij.MissingPinnedElideException
import dev.elide.intellij.UnsupportedElideVersionException
import dev.elide.intellij.InvalidElideHomeException
import dev.elide.intellij.project.model.ElideClasspathUsage
import java.io.File
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import kotlin.io.path.createDirectories
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Exercises the CLI bridge against a stand-in `elide` script: output streaming, failure reporting, and the process
 * lifecycle guarantees (both streams drained, child destroyed on cancellation).
 */
@EnabledOnOs(OS.LINUX, OS.MAC)
class ElideCommandLineTest {
  @TempDir lateinit var tempDir: Path

  private fun fakeElide(script: String): Path {
    val home = tempDir.resolve("elide-home")
    val bin = home.resolve("bin")
    bin.createDirectories()

    val binary = bin.resolve("elide")
    binary.writeText("#!/bin/sh\n$script\n")
    binary.setPosixFilePermissions(
      setOf(
        java.nio.file.attribute.PosixFilePermission.OWNER_READ,
        java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
        java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE,
      ),
    )

    return home
  }

  @Test fun `splits classpath output on the platform separator`() {
    val entries = listOf("/libs/a.jar", "/libs/b.jar", "/libs/c.jar")
    val output = entries.joinToString(File.pathSeparator) + "\n"

    assertEquals(entries, ElideCommandLine.parseClasspath(output))
  }

  @Test fun `ignores blank classpath output`() {
    assertEquals(emptyList(), ElideCommandLine.parseClasspath(""))
    assertEquals(emptyList(), ElideCommandLine.parseClasspath("  \n "))
    assertEquals(
      listOf("/libs/a.jar"),
      ElideCommandLine.parseClasspath("/libs/a.jar${File.pathSeparator}${File.pathSeparator}\n"),
    )
  }

  @Test fun `missing binary reports an invalid distribution`() {
    val home = tempDir.resolve("empty")
    home.createDirectories()

    assertFailsWith<InvalidElideHomeException> {
      runBlocking { ElideCommandLine.at(home)("install") }
    }
  }

  @Test fun `streams both output streams`() {
    val home = fakeElide("echo out-line; echo err-line >&2")
    val stdout = CopyOnWriteArrayList<String>()
    val stderr = CopyOnWriteArrayList<String>()

    runBlocking {
      ElideCommandLine.at(home)("run") { line, isStderr ->
        if (isStderr) stderr.add(line.trim()) else stdout.add(line.trim())
      }
    }

    assertEquals(listOf("out-line"), stdout.toList())
    assertEquals(listOf("err-line"), stderr.toList())
  }

  @Test fun `passes each argument as its own argv element`() {
    // the task manager hands a whole command line over as an argument vector; joining it into one argument would
    // make the CLI look for a file literally named "run src/main.kt"
    val home = fakeElide("""echo "count=${'$'}#"; for arg in "${'$'}@"; do echo "arg=${'$'}arg"; done""")
    val output = mutableListOf<String>()

    runBlocking {
      ElideCommandLine.at(home)(
        args = arrayOf("run", "src/main file.kt"),
        onOutput = { line, isStderr -> if (!isStderr) output.add(line.trim()) },
      )
    }

    assertEquals(listOf("count=2", "arg=run", "arg=src/main file.kt"), output.toList())
  }

  @Test fun `passes environment variables to the child`() {
    val home = fakeElide("""echo "value=${'$'}ELIDE_TEST_VAR"""")
    val output = StringBuilder()

    runBlocking {
      ElideCommandLine.at(home)(
        "run",
        environment = mapOf("ELIDE_TEST_VAR" to "hello"),
        onOutput = { line, isStderr -> if (!isStderr) output.append(line) },
      )
    }

    assertEquals("value=hello", output.toString().trim())
  }

  @Test fun `non-zero exit reports the captured stderr`() {
    val home = fakeElide("echo 'boom: dependency not found' >&2; exit 3")

    val failure = assertFailsWith<ElideCommandFailedException> {
      runBlocking { ElideCommandLine.at(home)("install") }
    }

    assertEquals(3, failure.exitCode)
    assertEquals("boom: dependency not found", failure.stderr)
    assertContains(failure.message.orEmpty(), "boom: dependency not found")
  }

  @Test fun `drains stderr without an output callback`() {
    // a chatty child with nobody reading stderr used to block on a full pipe buffer
    val home = fakeElide("i=0; while [ ${'$'}i -lt 4000 ]; do echo \"noisy stderr line ${'$'}i\" >&2; i=${'$'}((i+1)); done")

    runBlocking {
      withTimeout(30_000) { ElideCommandLine.at(home)("install") }
    }
  }

  @Test fun `init passes the non-interactive flags and the answers after a double dash`() {
    // `elide init` is interactive by default and writes into its working directory; a wizard-driven run must reach
    // neither a prompt nor the wrong directory
    val home = fakeElide("""for arg in "${'$'}@"; do echo "arg=${'$'}arg"; done; echo "cwd=${'$'}PWD"""")
    val workDir = tempDir.resolve("new-project").also { it.createDirectories() }
    val output = mutableListOf<String>()

    runBlocking {
      ElideCommandLine.at(home, workDir = workDir).init(
        templateId = "ktjvm",
        answers = linkedMapOf("project_name" to "Demo App", "tests" to "false"),
        onOutput = { line, isStderr -> if (!isStderr) output.add(line.trim()) },
      )
    }

    assertEquals(
      listOf(
        "arg=init",
        "arg=--plain",
        "arg=--skip-defaults",
        "arg=--skip-run",
        "arg=--template",
        "arg=ktjvm",
        "arg=--",
        "arg=project_name=Demo App",
        "arg=tests=false",
      ),
      output.dropLast(1),
    )
    assertEquals("cwd=${workDir.toRealPath()}", output.last())
  }

  @Test fun `templates decodes the json listing`() {
    val listing = """[{"id":"ktjvm","title":"Kotlin","blocks":[{"id":"tests","title":"Tests","default":true}]}]"""
    val home = fakeElide("""echo '$listing'""")

    val templates = runBlocking { ElideCommandLine.at(home).templates() }

    assertEquals(listOf("ktjvm"), templates.map { it.id })
    assertEquals(listOf("tests"), templates.single().blocks.map { it.id })
  }

  @Test fun `capabilities accept 1_7 releases and pre-releases`() {
    val home = fakeElide("""echo '{"version":"1.7.0-rc.3","commands":{"check":{"flags":[{"names":["--fix"]}]}}}'""")
    val capabilities = runBlocking { ElideCommandLine.at(home).capabilities() }
    assertEquals("1.7.0-rc.3", capabilities.version)
    assertEquals(listOf("--fix"), capabilities.commands.getValue("check").flags.single().names)
  }

  @Test fun `capabilities reject an older release`() {
    val older = fakeElide("""echo '{"version":"1.6.4"}'""")
    assertEquals("1.6.4", assertFailsWith<UnsupportedElideVersionException> {
      runBlocking { ElideCommandLine.at(older).capabilities() }
    }.found)
    val noJson = fakeElide("echo \"error: unexpected argument '--json' found\" >&2; exit 2")
    val failure = assertFailsWith<UnsupportedElideVersionException> {
      runBlocking { ElideCommandLine.at(noJson).capabilities() }
    }
    assertEquals(null, failure.found)
    assertEquals("Elide 1.7.0 or newer is required (found an older release).", failure.message)
  }

  @Test fun `capabilities report a missing pinned version`() {
    val home = fakeElide("echo 'Elide 1.6.4 is pinned but not installed; run: elide use 1.6.4' >&2; exit 1")
    assertEquals("1.6.4", assertFailsWith<MissingPinnedElideException> {
      runBlocking { ElideCommandLine.at(home).capabilities() }
    }.version)
  }

  @Test fun `manifest reads project export`() {
    val home = fakeElide(
      """
      case "${'$'}1 ${'$'}2" in
        "project export") echo '$MANIFEST_JSON'; echo "argv: ${'$'}*" >&2 ;;
        manifest*) echo 'elide manifest: removed; use `elide project export` instead' >&2; exit 2 ;;
      esac
      """.trimIndent(),
    )
    val stderr = CopyOnWriteArrayList<String>()

    val manifest = runBlocking {
      ElideCommandLine.at(home).manifest { line, isStderr -> if (isStderr) stderr.add(line.trim()) }
    }

    assertEquals("demo", manifest.name)
    assertEquals(listOf("argv: project export"), stderr.toList())
  }

  @Test fun `manifest reports an export failure`() {
    val home = fakeElide("echo \"Pkl Error: Cannot find module 'elide:nope.pkl'\" >&2; exit 1")
    val stderr = CopyOnWriteArrayList<String>()

    val failure = assertFailsWith<ElideCommandFailedException> {
      runBlocking { ElideCommandLine.at(home).manifest { line, isStderr -> if (isStderr) stderr.add(line.trim()) } }
    }

    assertEquals(listOf("project", "export"), failure.command.drop(1))
    assertEquals(listOf("Pkl Error: Cannot find module 'elide:nope.pkl'"), stderr.toList())
  }

  @Test fun `batched classpaths retain usage and resolve project relative entries`() {
    val home = fakeElide("""echo '{"main:compile":["libs/a.jar"],"main:provided":["platform/android.jar"]}'""")
    val compile = "main" to ElideClasspathUsage.COMPILE
    val provided = "main" to ElideClasspathUsage.PROVIDED
    val answers = runBlocking {
      ElideCommandLine.at(home, tempDir).classpaths(listOf(compile, provided))
    }
    assertEquals(listOf(tempDir.resolve("libs/a.jar").toString()), answers.getValue(compile).entries)
    assertEquals(listOf(tempDir.resolve("platform/android.jar").toString()), answers.getValue(provided).entries)
    assertEquals(ElideClasspathUsage.PROVIDED, answers.getValue(provided).usage)
  }

  @Test fun `missing batch answer fails sync rather than silently importing an empty classpath`() {
    val home = fakeElide("""echo '{"main:compile":[]}'""")
    assertFailsWith<IllegalStateException> {
      runBlocking {
        ElideCommandLine.at(home, tempDir).classpaths(listOf("test" to ElideClasspathUsage.COMPILE))
      }
    }
  }

  @Test fun `dependency failure fails the classpath query`() {
    val home = fakeElide("""echo "Dependency resolution failed" >&2; exit 1""")
    val failure = assertFailsWith<ElideCommandFailedException> {
      runBlocking {
        ElideCommandLine.at(home, tempDir).classpaths(listOf("main" to ElideClasspathUsage.COMPILE))
      }
    }
    assertEquals(1, failure.exitCode)
    assertContains(failure.command, "--json")
  }

  @Test fun `dependency installation cache follows build flags and classifier selection`() = runBlocking {
    val home = fakeElide("exit 0")
    val debug = ElideCommandLine.at(home, tempDir, listOf("debug"))
    assertEquals(false, debug.isInstallationCurrent(listOf("sources")))
    debug.install(listOf("sources"))
    assertEquals(true, debug.isInstallationCurrent(listOf("sources")))
    assertEquals(false, debug.isInstallationCurrent(listOf("docs")))
    assertEquals(false, ElideCommandLine.at(home, tempDir, listOf("release")).isInstallationCurrent(listOf("sources")))
  }

  @Test fun `cancellation destroys the child process`() {
    val marker = tempDir.resolve("still-running")
    val home = fakeElide("""while true; do echo tick > "$marker"; sleep 0.1; done""")

    runBlocking {
      val call = async { ElideCommandLine.at(home)("serve") }

      // Synchronize with actual startup rather than a fixed scheduling delay on busy test hosts.
      withTimeout(30_000) {
        while (!marker.toFile().isFile) delay(10)
      }
      call.cancel()
      withTimeout(30_000) { call.join() }
    }

    // the process must be gone: nothing may touch the marker after the call unwound
    val lastModified = marker.toFile().lastModified()
    Thread.sleep(500)
    assertEquals(lastModified, marker.toFile().lastModified(), "the CLI process outlived its cancelled call")
  }

  private companion object {
    const val MANIFEST_JSON = """{"name":"demo"}"""
  }
}
