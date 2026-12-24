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
import dev.elide.intellij.ElidePluginException
import dev.elide.intellij.ElideVersionRejectedException
import dev.elide.intellij.InvalidElidePinException
import dev.elide.intellij.MissingElideComponentException
import dev.elide.intellij.MissingPinnedElideException

/**
 * Classifies a failed `elide` command as an environment problem the user can fix with one command.
 *
 * Messages are localised, so only the command literals Elide prints and its exit codes are matched.
 */
object ElideFailures {
  private val PIN_MISSING = Regex("""\belide use (\d[0-9A-Za-z.+-]*)""")
  private val COMPONENT = Regex("""\belide setup ((?:[a-z][a-z0-9-]*)(?: [a-z][a-z0-9-]*)*)( --force)?""")

  fun classify(e: ElideCommandFailedException): ElidePluginException? = classify(e.exitCode, e.stderr)

  fun classify(exitCode: Int, stderr: String): ElidePluginException? {
    fun lineOf(index: Int): String {
      val start = stderr.lastIndexOf('\n', index - 1) + 1
      val end = stderr.indexOf('\n', index).let { if (it < 0) stderr.length else it }
      return stderr.substring(start, end).trim()
    }
    if (exitCode == 1) PIN_MISSING.find(stderr)?.let { return MissingPinnedElideException(it.groupValues[1], lineOf(it.range.first)) }
    if (exitCode == 2 && "is not an Elide version" in stderr) {
      return InvalidElidePinException(stderr.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty())
    }
    if (exitCode == 2) COMPONENT.findAll(stderr).let { all -> all.firstOrNull { it.groupValues[2].isNotEmpty() } ?: all.firstOrNull() }?.let {
      return MissingElideComponentException(it.groupValues[1].split(' '), it.groupValues[2].isNotEmpty(), lineOf(it.range.first))
    }
    stderr.lineSequence().firstOrNull { "does not satisfy project requirements" in it }?.let {
      return ElideVersionRejectedException(it.trim())
    }
    return null
  }
}
