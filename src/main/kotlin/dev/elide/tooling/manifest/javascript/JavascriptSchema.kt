@file:Suppress("RedundantVisibilityModifier", "Unused")

package dev.elide.tooling.manifest.javascript

import kotlin.Long
import kotlin.Suppress
import kotlin.jvm.JvmInline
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
