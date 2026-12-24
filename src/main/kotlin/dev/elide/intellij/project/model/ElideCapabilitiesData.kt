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

import com.intellij.util.xmlb.annotations.Attribute
import com.intellij.util.xmlb.annotations.Tag
import dev.elide.intellij.cli.ElideCapabilities
import java.io.Serializable

/**
 * The capabilities the effective Elide reported during sync: its [version] and the `info --json` document they were
 * read from, kept verbatim so the nested command tree survives both node serialization and the persisted index.
 */
data class ElideCapabilitiesData(
  @Attribute val version: String = "",
  @Tag("json") val json: String = "",
) : Serializable {
  @Transient @Volatile private var decoded: ElideCapabilities? = null

  /** The decoded document, or `null` when this holds none. */
  val capabilities: ElideCapabilities?
    get() = decoded ?: ElideCapabilities.decode(json)?.also { decoded = it }

  companion object {
    private const val serialVersionUID: Long = 1L

    fun of(capabilities: ElideCapabilities): ElideCapabilitiesData =
      ElideCapabilitiesData(capabilities.version, capabilities.raw)
  }
}
