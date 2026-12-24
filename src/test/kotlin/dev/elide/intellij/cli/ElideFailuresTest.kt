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

import dev.elide.intellij.ElideVersionRejectedException
import dev.elide.intellij.InvalidElidePinException
import dev.elide.intellij.MissingElideComponentException
import dev.elide.intellij.MissingPinnedElideException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ElideFailuresTest {
  @Test fun `a missing pin names the version to install`() {
    val failure = assertIs<MissingPinnedElideException>(
      ElideFailures.classify(1, "warning: x\nElide 1.6.4 ist nicht installiert: elide use 1.6.4\n"),
    )
    assertEquals("1.6.4", failure.version)
    assertEquals("Elide 1.6.4 ist nicht installiert: elide use 1.6.4", failure.detail)
  }

  @Test fun `an invalid pin reports its first line`() {
    val failure = assertIs<InvalidElidePinException>(ElideFailures.classify(2, "'banana' is not an Elide version\nmore"))
    assertEquals("'banana' is not an Elide version", failure.detail)
  }

  @Test fun `a missing component names every component and the force flag`() {
    val failure = assertIs<MissingElideComponentException>(
      ElideFailures.classify(2, "Python is not installed. Install it with: elide setup python wasm --force"),
    )
    assertEquals(listOf("python", "wasm"), failure.components)
    assertEquals(true, failure.force)
    val plain = assertIs<MissingElideComponentException>(ElideFailures.classify(2, "run elide setup jvm"))
    assertEquals(listOf("jvm"), plain.components)
    assertEquals(false, plain.force)
  }

  @Test fun `a forced setup hint wins over the plain one before it`() {
    val failure = assertIs<MissingElideComponentException>(ElideFailures.classify(
      2,
      "Python support is not installed. Run 'elide setup python' to add it.\n" +
        "  Setup already ran for this command; try `elide setup python --force`.",
    ))
    assertEquals(listOf("python"), failure.components)
    assertEquals(true, failure.force)
  }

  @Test fun `a rejected version reports its line`() {
    val failure = assertIs<ElideVersionRejectedException>(
      ElideFailures.classify(1, "Elide 1.7.0 does not satisfy project requirements (>=2.0)\n"),
    )
    assertEquals("Elide 1.7.0 does not satisfy project requirements (>=2.0)", failure.detail)
  }

  @Test fun `exit codes gate the command literals`() {
    assertNull(ElideFailures.classify(2, "elide use 1.6.4"))
    assertNull(ElideFailures.classify(1, "elide setup python"))
    assertNull(ElideFailures.classify(1, "compilation failed"))
  }
}
