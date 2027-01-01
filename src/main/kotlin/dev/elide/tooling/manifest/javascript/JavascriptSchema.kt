@file:Suppress("RedundantVisibilityModifier", "Unused")

package dev.elide.tooling.manifest.javascript

import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.emptyList
import kotlin.jvm.JvmInline
import kotlin.time.Duration
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure

/**
 * Settings of the `javascript` block.
 */
@Serializable
@SerialName("elide.javascript.JavaScriptSettings")
public data class JavaScriptSettings(
  /**
   * Edition the project declares. `elide project info` shows it; it does not change how code builds or runs.
   */
  public val ecma: EcmaStandard = EcmaStandard.Stable,
)

/**
 * Resolution policy for the npm packages of a project. Nothing here adds a dependency.
 *
 * ```
 * dependencyResolution {
 *   npm {
 *     minimumReleaseAge = 14.d
 *     minimumReleaseAgeExcludes { "@types/node"; "typescript@5.6.2" }
 *   }
 * }
 * ```
 */
@Serializable
@SerialName("elide.javascript.NpmResolutionPolicy")
public data class NpmResolutionPolicy(
  /**
   * How long a version must have been published before an install selects it, directly or
   * transitively; a part of a minute counts as a whole one. Versions already in the lockfile stay. When
   * npm's own configuration sets a limit too, the longer one applies. A workspace member that sets
   * none takes the root's limit and exclusions.
   */
  public val minimumReleaseAge: Duration? = null,
  /**
   * Packages [minimumReleaseAge] does not apply to, each a name or a name and one exact version. When
   * npm's own configuration sets a limit too, only what both exclude is exempt.
   */
  public val minimumReleaseAgeExcludes: List<String> = emptyList(),
)

/**
 * An ECMAScript edition: a year from 2015 to 2025, `stable` or `latest`.
 */
@Serializable
@SerialName("elide.javascript.EcmaStandard")
public sealed interface EcmaStandard {
  @Serializable(with = OfInt.Companion::class)
  @JvmInline
  public value class OfInt(
    public val `value`: Long,
  ) : EcmaStandard {
    public companion object : KSerializer<OfInt> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.javascript.EcmaStandard.OfInt") {
        element<Long>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfInt) {
        encoder.encodeStructure(descriptor) {
          encodeLongElement(descriptor,0,value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfInt = decoder.decodeStructure(descriptor) {
        var value: Long? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeLongElement(descriptor,0)
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfInt(value!!)
      }
    }
  }

  @Serializable
  @SerialName("elide.javascript.EcmaStandard.Stable")
  public data object Stable : EcmaStandard

  @Serializable
  @SerialName("elide.javascript.EcmaStandard.Latest")
  public data object Latest : EcmaStandard
}

/**
 * A package an npm release-age limit does not apply to: its name, or its name and one exact version.
 */
public typealias NpmReleaseAgeExclusion = String
