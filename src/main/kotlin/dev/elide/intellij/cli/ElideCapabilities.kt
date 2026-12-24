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

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What `elide info --json` reports about the effective Elide: its version, components, flags and commands. */
@Serializable
data class ElideCapabilities(
  val version: String,
  val components: Map<String, Component> = emptyMap(),
  val globalFlags: List<Flag> = emptyList(),
  val commands: Map<String, Command> = emptyMap(),
  /** The document this was decoded from. */
  @Transient val raw: String = "",
) {
  @Serializable
  data class Component(val kind: String? = null, val availability: String? = null, val requires: List<String> = emptyList())

  @Serializable
  data class Flag(val names: List<String> = emptyList(), val takesValue: Boolean = false, val choices: List<String>? = null)

  @Serializable
  data class Command(
    val aliases: List<String> = emptyList(),
    val advanced: Boolean = false,
    val flags: List<Flag> = emptyList(),
    val commands: Map<String, Command> = emptyMap(),
  )

  /** Whether this Elide is 1.7.0 or newer; a pre-release suffix is ignored. */
  fun supported(): Boolean = isSupportedVersion(version)

  companion object {
    private val JSON = Json { ignoreUnknownKeys = true }
    private val VERSION = Regex("""^(\d+)\.(\d+)\.(\d+)""")

    /** Oldest Elide release the plugin supports. */
    val MINIMUM: List<Int> = listOf(1, 7, 0)

    fun isSupportedVersion(version: String): Boolean {
      val parts = VERSION.find(version)?.groupValues?.drop(1)?.map { it.toBigInteger() } ?: return false
      for (i in MINIMUM.indices) {
        val cmp = parts[i].compareTo(MINIMUM[i].toBigInteger())
        if (cmp != 0) return cmp > 0
      }
      return true
    }

    /** Decode `info --json` output, or `null` when it is not an object with a string `version`. */
    fun decode(text: String): ElideCapabilities? {
      val root = runCatching { JSON.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
      if ((root["version"] as? JsonPrimitive)?.isString != true) return null
      return runCatching { JSON.decodeFromJsonElement(serializer(), root).copy(raw = text) }.getOrNull()
    }
  }
}
