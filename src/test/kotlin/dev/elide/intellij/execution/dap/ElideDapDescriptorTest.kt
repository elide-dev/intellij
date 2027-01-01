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
package dev.elide.intellij.execution.dap

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ElideDapDescriptorTest {
  @Test fun `the debugger is found from what Elide prints, never by connecting to it`() {
    val config = ElideDapDescriptor.SERVER_READY

    // with a port to check, LSP4IJ opens a connection of its own, which Elide takes for the debugger and its end for
    // the end of the session
    assertNull(config.port)
    assertNull(config.connectTimeout)
    assertTrue(config.isAddressFromReadyPattern)

    // verbatim output of Elide 1.7.0-rc.4
    val pattern = checkNotNull(config.debugServerReadyPattern)
    val listening = pattern.extract(
      "\u001eELIDE_DEBUGGER {\"version\":1,\"event\":\"listening\",\"mode\":\"dap\",\"host\":\"127.0.0.1\",\"port\":54854}\n",
    )
    assertEquals("127.0.0.1" to "54854", listening.address() to listening.port())
    assertFalse(pattern.extract("Debugger listening on 127.0.0.1:54854\n").matches())
  }
}
