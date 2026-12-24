@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.flags

import kotlin.Boolean
import kotlin.Suppress
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Settings of the `flags` block.
 */
@Serializable
@SerialName("elide.flags.FlagsSettings")
public data class FlagsSettings(
  /**
   * Whether Elide registers its provider as OpenFeature's default. `false` leaves registration to the application,
   * which can still use the `provider` export of `elide:flags`.
   */
  public val register: Boolean? = null,
  /**
   * Whether each evaluation emits a `feature_flag.evaluation` telemetry event; off by default.
   */
  public val telemetry: Boolean? = null,
  /**
   * How telemetry reports the targeting key as `feature_flag.context.id`; `hash` by default.
   */
  public val telemetryContextId: ContextId? = null,
  /**
   * Whether `elide flags set`, `elide dev` and builds keep the editor types in `.dev/types/` (`flags.d.ts`, and a
   * Python stub) current, typing flags by key for editors; on by default. `elide flags types` writes them regardless.
   */
  public val types: Boolean? = null,
)

/**
 * How telemetry reports a targeting key: `hash` exports the first 32 hex digits of its SHA-256, `raw` the key itself.
 */
@Serializable
@SerialName("elide.flags.ContextId")
public enum class ContextId {
  @SerialName("hash")
  Hash,
  @SerialName("raw")
  Raw,
}
