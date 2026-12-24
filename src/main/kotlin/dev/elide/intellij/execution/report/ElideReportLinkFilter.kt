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

import com.intellij.execution.filters.Filter
import com.intellij.execution.filters.HyperlinkInfo
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.project.DumbAware
import java.nio.file.Path

/** Links the page a `Report: …` line names, relative to the directory the CLI ran in, to the browser. */
internal class ElideReportLinkFilter(private val workDir: Path) : Filter, DumbAware {
  override fun applyFilter(line: String, entireLength: Int): Filter.Result? {
    val trimmed = line.trimEnd('\n', '\r')
    val match = ElideReports.HINT.matchEntire(trimmed) ?: return null
    val page = match.groups[1] ?: return null
    val lineStart = entireLength - line.length
    val target = workDir.resolve(page.value).normalize()
    return Filter.Result(
      lineStart + page.range.first,
      lineStart + page.range.last + 1,
      HyperlinkInfo { BrowserUtil.browse(target.toUri()) },
    )
  }
}
