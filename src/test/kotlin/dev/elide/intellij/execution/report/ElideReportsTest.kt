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

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ElideReportsTest {
  @TempDir lateinit var root: Path

  @Test fun `report hints name the page and the index`() {
    val hint = ElideReports.hint(
      "Report: .dev/reports/check/index.html (open it in a browser; .dev/reports/reports.json lists every file)",
    )!!
    assertEquals(".dev/reports/check/index.html", hint.page)
    assertEquals(root.resolve(".dev/reports"), hint.runDir(root))
    val single = ElideReports.hint("Report: out/index.html (it lists every file this run wrote)")!!
    assertEquals("out/index.html", single.index)
    assertNull(ElideReports.hint("Report: nothing"))
  }

  @Test fun `sarif findings resolve against the project root`() {
    val reports = root.resolve(".dev/reports").createDirectories()
    reports.resolve("check").createDirectories().resolve("check.sarif").writeText(
      """{"version":"2.1.0","runs":[{"tool":{"driver":{"name":"google-java-format"}},"results":[
        {"ruleId":"format","level":"error","message":{"text":"File is not formatted"},
         "locations":[{"physicalLocation":{"artifactLocation":{"uri":"src/A.java","uriBaseId":"%SRCROOT%"},
         "region":{"startLine":2,"startColumn":1,"endLine":2,"endColumn":23}}}]},
        {"level":"note","message":{"text":"n"}}]}]}""",
    )
    reports.resolve("reports.json").writeText(
      """{"schemaVersion":1,"complete":true,"reports":[{"kind":"check","format":"sarif","path":"check/check.sarif"}]}""",
    )
    val sarif = ElideReports.report(reports, "check", "sarif")!!
    val findings = ElideReports.sarif(sarif, root)
    assertEquals(2, findings.size)
    assertEquals(root.resolve("src/A.java"), findings[0].file)
    assertEquals(2, findings[0].startLine)
    assertEquals("google-java-format", findings[0].tool)
    assertEquals("note", findings[1].level)
    assertNull(findings[1].file)
  }

  @Test fun `relative sarif uris are percent-decoded`() {
    val sarif = root.resolve("a.sarif")
    sarif.writeText(
      """{"version":"2.1.0","runs":[{"tool":{"driver":{"name":"x"}},"results":[{"message":{"text":"m"},
         "locations":[{"physicalLocation":{"artifactLocation":{"uri":"src/My%20Test.java"}}}]}]}]}""",
    )
    assertEquals(root.resolve("src/My Test.java"), ElideReports.sarif(sarif, root).single().file)
  }

  @Test fun `the newest run is the greatest run directory, else the reports directory`() {
    assertNull(ElideReports.newestRun(root))
    val reports = root.resolve(".dev/reports").createDirectories()
    reports.resolve("reports.json").writeText("{}")
    assertEquals(reports, ElideReports.newestRun(root))
    reports.resolve("runs/20261201").createDirectories()
    val newest = reports.resolve("runs/20261224").createDirectories()
    assertEquals(newest, ElideReports.newestRun(root))
  }

  @Test fun `reproductions read the newest run holding a test report`() {
    val reports = root.resolve(".dev/reports").createDirectories()
    reports.resolve("reports.json").writeText("{}")
    assertNull(ElideReports.newestRun(root, "tests/report.json"))
    val tests = reports.resolve("runs/0aaaaaaaaaa").createDirectories()
    tests.resolve("tests").createDirectories().resolve("report.json")
      .writeText("""{"tests":{"tests":[{"id":"a","name":"a","replayId":"r"}]}}""")
    val check = reports.resolve("runs/0bbbbbbbbbb").createDirectories()
    check.resolve("reports.json").writeText("{}")
    assertEquals(tests, ElideReports.newestRun(root, "tests/report.json"))
    assertEquals(check, ElideReports.newestRun(root))
  }

  @Test fun `only cases with a reproduction id are listed and null ids count as absent`() {
    val run = root.resolve("run").createDirectories()
    run.resolve("tests").createDirectories().resolve("report.json").writeText(
      """{"tests":{"tests":[
        {"id":"a","name":"adds","file":"math.test.ts","suite":{"items":["math"]},"replayId":"r1","resumeId":null,"rerunId":"x1"},
        {"id":"b","name":"passes","file":"math.test.ts","suite":{"items":[]},"replayId":null,"resumeId":null,"rerunId":null}
      ]}}""",
    )
    val cases = ElideReports.reproductions(run)
    assertEquals(listOf("a"), cases.map { it.id })
    assertEquals("math › adds", cases.single().label)
    assertNull(cases.single().resumeId)
    assertEquals("x1", cases.single().rerunId)
  }

  @Test fun `reproduction modes map to the test flags`() {
    val case = ElideReports.Reproduction("a", "adds", null, emptyList(), "r", null, "x")
    val modes = dev.elide.intellij.action.ElideReplayTestAction.modes(case)
    assertEquals(
      listOf(listOf("--replay=r", "--no-report"), listOf("--rerun=x", "--allow-test-effects", "--no-report")),
      modes.map { it.args },
    )
    assertEquals(listOf(false, true), modes.map { it.effects })
  }


  @Test fun `setting a flag writes the local override only when asked`() {
    assertEquals(listOf("flags", "set", "demo", "true"), dev.elide.intellij.action.ElideSetFlagAction.setFlagArgs(" demo ", "true", false))
    assertEquals(listOf("flags", "set", "demo", "1", "--local"), dev.elide.intellij.action.ElideSetFlagAction.setFlagArgs("demo", "1", true))
  }


  @Test fun `the mcp entry merges into mcp json keeping other keys`() {
    val action = dev.elide.intellij.action.ElideRegisterMcpAction
    val entry = action.serverEntry("elide")
    val created = kotlinx.serialization.json.Json.parseToJsonElement(action.merge(null, entry)!!).toString()
    assertEquals("""{"mcpServers":{"elide":{"command":"elide","args":["mcp"]}}}""", created)
    val merged = action.merge("""{"x":1,"mcpServers":{"other":{"command":"o"}}}""", entry)!!
    assertEquals(
      """{"x":1,"mcpServers":{"other":{"command":"o"},"elide":{"command":"elide","args":["mcp"]}}}""",
      kotlinx.serialization.json.Json.parseToJsonElement(merged).toString(),
    )
    assertNull(action.merge("{not json", entry))
    assertNull(action.merge("[]", entry))
  }

}
