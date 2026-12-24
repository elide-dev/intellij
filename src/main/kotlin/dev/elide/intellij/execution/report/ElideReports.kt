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
package dev.elide.intellij.execution.report

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/** Readers for the reports `elide build`, `test` and `check` write, and the `Report:` line they end with. */
object ElideReports {
  /** `Report: {page} ({how})`, as the CLI ends a run that wrote reports. */
  val HINT = Regex("""^Report: (.+?) \((?:open it in a browser; (.+?) lists every file|it lists every file this run wrote)\)$""")

  /** What a `Report:` line names: the [page] to open and the [index] listing every file. */
  data class Hint(val page: String, val index: String) {
    /** The run directory the index sits in, resolved against [cwd] when relative. */
    fun runDir(cwd: Path): Path = cwd.resolve(index).normalize().parent
  }

  data class Entry(val kind: String, val format: String, val path: String)

  data class Index(val outcome: String?, val complete: Boolean, val reports: List<Entry>)

  /** One SARIF result. [file] is absolute; lines and columns are 1-based. */
  data class Finding(
    val tool: String,
    val ruleId: String?,
    val level: String,
    val message: String,
    val file: Path?,
    val startLine: Int?,
    val startColumn: Int?,
    val endLine: Int?,
    val endColumn: Int?,
  )

  /** A test case of `tests/report.json` a later run can reproduce. */
  data class Reproduction(
    val id: String,
    val name: String,
    val file: String?,
    val suite: List<String>,
    val replayId: String?,
    val resumeId: String?,
    val rerunId: String?,
  ) {
    val label: String get() = (suite + name).joinToString(" › ")
  }

  private val JSON = Json { ignoreUnknownKeys = true }

  fun hint(line: String): Hint? {
    val match = HINT.matchEntire(line.trim()) ?: return null
    val page = match.groupValues[1]
    return Hint(page, match.groupValues[2].ifEmpty { page })
  }

  fun index(path: Path): Index? {
    val root = read(path) ?: return null
    val reports = (root["reports"] as? JsonArray).orEmpty().mapNotNull {
      val entry = it as? JsonObject ?: return@mapNotNull null
      Entry(entry.string("kind") ?: return@mapNotNull null, entry.string("format") ?: return@mapNotNull null,
        entry.string("path") ?: return@mapNotNull null)
    }
    return Index(root.string("outcome"), (root["complete"] as? JsonPrimitive)?.content == "true", reports)
  }

  /** The file the index of [runDir] lists for [kind] in [format], or `null` when it lists none. */
  fun report(runDir: Path, kind: String, format: String): Path? =
    index(runDir.resolve("reports.json"))?.reports?.firstOrNull { it.kind == kind && it.format == format }
      ?.let { runDir.resolve(it.path).normalize() }?.takeIf { it.isRegularFile() }

  /** Elide percent-encodes relative SARIF URIs; `+` is a literal plus there, not a space. */
  private fun decoded(uri: String): String = java.net.URLDecoder.decode(uri.replace("+", "%2B"), Charsets.UTF_8)

  fun sarif(path: Path, projectRoot: Path): List<Finding> {
    val root = read(path) ?: return emptyList()
    return (root["runs"] as? JsonArray).orEmpty().flatMap { element ->
      val run = element as? JsonObject ?: return@flatMap emptyList()
      val tool = run.obj("tool")?.obj("driver")?.string("name") ?: "elide"
      val base = run.obj("originalUriBaseIds")?.obj("%SRCROOT%")?.string("uri")
        ?.let {
          runCatching { if (it.startsWith("file:")) Path.of(URI(it)) else projectRoot.resolve(decoded(it)) }.getOrNull()
        }
        ?: projectRoot
      (run["results"] as? JsonArray).orEmpty().mapNotNull { item ->
        val result = item as? JsonObject ?: return@mapNotNull null
        val location = (result["locations"] as? JsonArray)?.firstOrNull() as? JsonObject
        val physical = location?.obj("physicalLocation")
        val uri = physical?.obj("artifactLocation")?.string("uri")
        val region = physical?.obj("region")
        Finding(
          tool = tool,
          ruleId = result.string("ruleId"),
          level = result.string("level") ?: "warning",
          message = result.obj("message")?.string("text").orEmpty(),
          file = uri?.let {
            runCatching { if (it.startsWith("file:")) Path.of(URI(it)) else base.resolve(decoded(it)).normalize() }.getOrNull()
          },
          startLine = region?.int("startLine"),
          startColumn = region?.int("startColumn"),
          endLine = region?.int("endLine"),
          endColumn = region?.int("endColumn"),
        )
      }
    }
  }

  /** The test cases of [runDir] with at least one reproduction id; a `null` id counts as absent. */
  fun reproductions(runDir: Path): List<Reproduction> {
    val report = report(runDir, "tests", "json") ?: runDir.resolve("tests/report.json")
    val root = read(report) ?: return emptyList()
    val tests = (root.obj("tests")?.get("tests") as? JsonArray).orEmpty()
    return tests.mapNotNull { element ->
      val test = element as? JsonObject ?: return@mapNotNull null
      val reproduction = Reproduction(
        id = test.string("id") ?: return@mapNotNull null,
        name = test.string("name") ?: test.string("id")!!,
        file = test.string("file"),
        suite = (test.obj("suite")?.get("items") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
        replayId = test.string("replayId"),
        resumeId = test.string("resumeId"),
        rerunId = test.string("rerunId"),
      )
      reproduction.takeIf { it.replayId != null || it.resumeId != null || it.rerunId != null }
    }
  }

  /**
   * The newest run directory of [projectRoot] holding the file [holding] (any run when `null`): the greatest one
   * under `.dev/reports/runs/`, else `.dev/reports` itself when it holds an index (Elide 1.7.0 writes the latest
   * run there).
   */
  fun newestRun(projectRoot: Path, holding: String? = null): Path? {
    val reports = projectRoot.resolve(".dev/reports")
    fun holds(dir: Path) = holding == null || dir.resolve(holding).isRegularFile()
    val runs = runCatching { reports.resolve("runs").listDirectoryEntries() }.getOrDefault(emptyList())
      .filter { it.isDirectory() && holds(it) }.maxByOrNull { it.name }
    if (runs != null) return runs
    return reports.takeIf { it.resolve("reports.json").isRegularFile() && holds(it) }
  }

  private fun read(path: Path): JsonObject? =
    runCatching { JSON.parseToJsonElement(Files.readString(path)) as? JsonObject }.getOrNull()

  private fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

  private fun JsonObject.string(name: String): String? =
    (this[name] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content

  private fun JsonObject.int(name: String): Int? = (this[name] as? JsonPrimitive)?.content?.toIntOrNull()

}
