@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.java

import kotlin.Any
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.emptyList
import kotlin.collections.emptyMap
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
 * Settings of `jvm.java.compiler`.
 */
@Serializable
@SerialName("elide.java.JavaCompiler")
public data class JavaCompiler(
  /**
   * Compiler the build runs.
   */
  public val mode: JavaCompilerMode = JavaCompilerMode.Embedded,
  /**
   * Extra flags to pass to the Java compiler.
   */
  public val flags: List<String> = emptyList(),
  /**
   * Error Prone analysis of every Java compilation, `elide build` and `elide check` alike.
   */
  public val errorProne: ErrorProne = ErrorProne(),
  /**
   * Recompile only the Java sources a change affects; configurations that rule it out compile fully.
   */
  public val incremental: Boolean = true,
)

/**
 * Error Prone, run as a javac plugin; resolved from Maven like an annotation processor.
 */
@Serializable
@SerialName("elide.java.ErrorProne")
public data class ErrorProne(
  /**
   * Run Error Prone (and NullAway, when enabled) with javac.
   */
  public val enabled: Boolean = false,
  /**
   * Error Prone version; Elide's tested default when unset.
   */
  public val version: String? = null,
  /**
   * Severity overrides, keyed by check name (`DeadException`, `NullAway`).
   */
  public val checks: Map<String, ErrorProneSeverity> = emptyMap(),
  /**
   * Maven coordinates (`group:artifact:version`) of Error Prone plugins holding extra checks.
   */
  public val plugins: List<String> = emptyList(),
  /**
   * Extra Error Prone flags, such as `-XepDisableWarningsInGeneratedCode`.
   */
  public val flags: List<String> = emptyList(),
  /**
   * NullAway, Error Prone's nullness checker.
   */
  public val nullaway: NullAway = NullAway(),
)

/**
 * NullAway settings; NullAway runs only when Error Prone does.
 */
@Serializable
@SerialName("elide.java.NullAway")
public data class NullAway(
  /**
   * Add NullAway to Error Prone's checks.
   */
  public val enabled: Boolean = false,
  /**
   * NullAway version; Elide's tested default when unset.
   */
  public val version: String? = null,
  /**
   * Packages NullAway treats as annotated; when empty, only `@NullMarked` code is checked.
   */
  public val annotatedPackages: List<String> = emptyList(),
  /**
   * Other NullAway options, passed as `-XepOpt:NullAway:<name>=<value>`.
   */
  public val options: Map<String, String> = emptyMap(),
)

/**
 * Java settings. It has no properties; [JavaCompiler] configures compilation.
 */
@Serializable
@SerialName("elide.java.JavaSettings")
public class JavaSettings() {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    return true
  }

  override fun hashCode(): Int = javaClass.name.hashCode()
}

/**
 * A named group of C headers compiled as Java FFM bindings.
 */
@Serializable
@SerialName("elide.java.JavaNativeBinding")
public data class JavaNativeBinding(
  /**
   * Header paths or globs, relative to the declaring project.
   */
  public val headers: List<String>,
  /**
   * Package for generated Java types.
   */
  public val packageName: String,
  /**
   * Class exposing the header's functions and constants.
   */
  public val headerClassName: String,
  /**
   * Header search directories, relative to the declaring project.
   */
  public val includeDirs: List<String> = emptyList(),
  /**
   * Preprocessor definitions passed to clang.
   */
  public val defines: List<String> = emptyList(),
  /**
   * Libraries looked up by the generated bindings at runtime.
   */
  public val libraries: List<String> = emptyList(),
  /**
   * Load libraries through System.loadLibrary at runtime.
   */
  public val useSystemLoadLibrary: Boolean = false,
)

/**
 * Which Java compiler a build runs: Elide's own (`embedded`), or the `javac` of a JDK (`external`).
 */
@Serializable
@SerialName("elide.java.JavaCompilerMode")
public sealed interface JavaCompilerMode {
  @Serializable
  @SerialName("elide.java.JavaCompilerMode.Embedded")
  public data object Embedded : JavaCompilerMode

  @Serializable
  @SerialName("elide.java.JavaCompilerMode.External")
  public data object External : JavaCompilerMode

  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : JavaCompilerMode {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.java.JavaCompilerMode.OfString") {
        element<String>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfString) {
        encoder.encodeStructure(descriptor) {
          encodeStringElement(descriptor,0,value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfString = decoder.decodeStructure(descriptor) {
        var value: String? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeStringElement(descriptor,0)
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfString(value!!)
      }
    }
  }
}

/**
 * Severity of one Error Prone check: `OFF` disables it, `WARN` reports it, `ERROR` fails the build.
 */
@Serializable
@SerialName("elide.java.ErrorProneSeverity")
public enum class ErrorProneSeverity {
  @SerialName("OFF")
  OFF,
  @SerialName("WARN")
  WARN,
  @SerialName("ERROR")
  ERROR,
}
