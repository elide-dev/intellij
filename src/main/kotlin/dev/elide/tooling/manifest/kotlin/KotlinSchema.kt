@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.kotlin

import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.artifacts.ArtifactInput
import dev.elide.tooling.manifest.dependencies.NativeLibraryRequest
import dev.elide.tooling.manifest.jvm.JvmTargetLevel
import kotlin.Boolean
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
 * Kotlin compiler options that do not depend on the platform.
 */
public interface KotlinCompilerOptions {
  /**
   * Annotations to opt in to, such as `kotlin.time.ExperimentalTime`.
   */
  public val optIn: List<String>

  /**
   * Whether to enable the compiler's progressive mode.
   */
  public val progressiveMode: Boolean

  /**
   * Whether to enable extra K2 warnings and checks.
   */
  public val extraWarnings: Boolean

  /**
   * Report an error if there are any warnings.
   */
  public val allWarningsAsErrors: Boolean

  /**
   * Report no warnings.
   */
  public val suppressWarnings: Boolean

  /**
   * Enable verbose logging output.
   */
  public val verbose: Boolean

  /**
   * Extra arguments passed to the Kotlin compiler.
   */
  public val freeCompilerArgs: List<String>

  /**
   * Explicitly set an API version for Kotlin Compiler invocations; this should typically be left at the default, which
   * allows Elide to align API version options.
   */
  public val apiVersion: KotlinLanguageTargets

  /**
   * Explicitly set a language version for Kotlin Compiler invocations; this should typically be left at the default,
   * which allows Elide to align language version options.
   */
  public val languageVersion: KotlinLanguageTargets

  /**
   * Include Kotlin runtime classes within the output artifact. Leave it off in a project: a
   * `Jvm.JvmApplication` or `Jvm.ShadowJar` packages the runtime.
   */
  public val includeRuntime: Boolean

  /**
   * Don't automatically include the Kotlin Standard Library on the classpath.
   */
  public val noStdlib: Boolean
}

/**
 * Settings of `kotlin.compilerOptions`.
 */
@Serializable
@SerialName("elide.kotlin.KotlinCompilerJvmOptions")
public data class KotlinCompilerJvmOptions(
  /**
   * Annotations to opt in to, such as `kotlin.time.ExperimentalTime`.
   */
  override val optIn: List<String> = emptyList(),
  /**
   * Whether to enable the compiler's progressive mode.
   */
  override val progressiveMode: Boolean = false,
  /**
   * Whether to enable extra K2 warnings and checks.
   */
  override val extraWarnings: Boolean = false,
  /**
   * Report an error if there are any warnings.
   */
  override val allWarningsAsErrors: Boolean = false,
  /**
   * Report no warnings.
   */
  override val suppressWarnings: Boolean = false,
  /**
   * Enable verbose logging output.
   */
  override val verbose: Boolean = false,
  /**
   * Extra arguments passed to the Kotlin compiler.
   */
  override val freeCompilerArgs: List<String> = emptyList(),
  /**
   * Explicitly set an API version for Kotlin Compiler invocations; this should typically be left at the default, which
   * allows Elide to align API version options.
   */
  override val apiVersion: KotlinLanguageTargets = KotlinLanguageTargets.VAuto,
  /**
   * Explicitly set a language version for Kotlin Compiler invocations; this should typically be left at the default,
   * which allows Elide to align language version options.
   */
  override val languageVersion: KotlinLanguageTargets = KotlinLanguageTargets.VAuto,
  /**
   * Include Kotlin runtime classes within the output artifact. Leave it off in a project: a
   * `Jvm.JvmApplication` or `Jvm.ShadowJar` packages the runtime.
   */
  override val includeRuntime: Boolean = false,
  /**
   * Don't automatically include the Kotlin Standard Library on the classpath.
   */
  override val noStdlib: Boolean = false,
  /**
   * Generate metadata for reflection on method parameters. Project builds do not apply it.
   */
  public val javaParameters: Boolean = false,
  /**
   * Explicitly set a JVM target; typically this should be left at the default, which allows Elide to align JVM target
   * options with Java, as applicable.
   */
  public val jvmTarget: JvmTargetLevel = JvmTargetLevel.Auto,
  /**
   * Don't automatically include the Java runtime on the classpath. Project builds do not apply it.
   */
  public val noJdk: Boolean = false,
  /**
   * Validation of JVM target compatibility between Kotlin and Java. Project builds do not apply it.
   */
  public val jvmTargetValidationMode: JvmTargetValidationMode = JvmTargetValidationMode.ERROR,
  /**
   * Recompile only the Kotlin sources a change affects.
   */
  public val incremental: Boolean = true,
) : KotlinCompilerOptions

/**
 * Settings of `kotlin.features`: compiler plugins and libraries Elide adds to Kotlin projects.
 */
@Serializable
@SerialName("elide.kotlin.KotlinFeatureOptions")
public data class KotlinFeatureOptions(
  /**
   * Whether to enable Kotlin's test support features.
   */
  public val testing: Boolean = true,
  /**
   * Whether to enable KotlinX dependencies automatically on the classpath.
   */
  public val kotlinx: Boolean = true,
  /**
   * Whether to enable the default suite of built-in plugins for the Kotlin compiler.
   */
  public val defaultPlugins: Boolean = true,
  /**
   * Enable or disable KotlinX serialization support.
   */
  public val serialization: Boolean,
  /**
   * Enable or disable KotlinX Coroutines support.
   */
  public val coroutines: Boolean,
  /**
   * Enable or disable the KotlinX AtomicFU compiler plugin.
   */
  public val atomicfu: Boolean,
  /**
   * Enable or disable the Power Assert compiler plugin.
   */
  public val powerAssert: Boolean,
  /**
   * Enable or disable the Metro dependency-injection compiler plugin.
   */
  public val metro: Boolean,
  /**
   * Enable or disable the Jetpack Compose compiler plugin. Off even under `defaultPlugins`: the
   * Compose compiler aborts any module that lacks the Compose runtime on its classpath, whether or
   * not the sources use `@Composable`, and Elide does not ship that runtime.
   */
  public val compose: Boolean = false,
  /**
   * Enable or disable the Parcelize compiler plugin, which generates `Parcelable` implementations for
   * Android classes annotated with `@Parcelize`. On by default in Android projects only; off
   * elsewhere, even under `defaultPlugins`.
   */
  public val parcelize: Boolean = false,
  /**
   * Whether to enable Kotlin's reflection features.
   */
  public val reflection: Boolean = true,
)

/**
 * A Kotlin release Elide downloads when a build needs it; build one with [managedToolchain].
 */
@Serializable
@SerialName("elide.kotlin.ManagedKotlinToolchain")
public data class ManagedKotlinToolchain(
  /**
   * Kotlin release, such as `2.3.0`.
   */
  public val version: String,
) : KotlinToolchain

/**
 * A Kotlin distribution already on this machine; build one with [customToolchain].
 */
@Serializable
@SerialName("elide.kotlin.CustomKotlinToolchain")
public data class CustomKotlinToolchain(
  /**
   * Directory of the distribution, the one holding `bin` and `lib`.
   */
  public val path: String,
) : KotlinToolchain

/**
 * Fields shared by the artifacts Kotlin/Native compiles for iOS.
 */
public interface NativeTarget : Artifact {
  /**
   * Source sets whose Kotlin is compiled into the artifact; empty takes every non-test iOS source set.
   */
  public val sources: List<String>
}

/**
 * A Kotlin/Native library (`.klib`) Kotlin/Native compilations of sibling projects link, and
 * frameworks export.
 */
@Serializable
@SerialName("elide.kotlin.Klib")
public data class Klib(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Source sets whose Kotlin is compiled into the artifact; empty takes every non-test iOS source set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * File name of the published library without `.klib`; absent takes the artifact's name.
   */
  public val name: String? = null,
) : NativeTarget

/**
 * A dynamic framework Swift imports as [moduleName]. It carries the Kotlin runtime: an app links
 * one.
 */
@Serializable
@SerialName("elide.kotlin.Framework")
public data class Framework(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Source sets whose Kotlin is compiled into the artifact; empty takes every non-test iOS source set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * Module Swift imports and name of the `.framework`; absent takes the artifact's name, which
   * must then be a valid module name.
   */
  public val moduleName: String? = null,
  /**
   * `CFBundleIdentifier` of the framework; absent takes [moduleName]. Never derived from an app.
   */
  public val bundleId: String? = null,
  /**
   * Libraries whose public declarations the framework exposes to Swift, beside its own [sources].
   * What those libraries depend on is linked, not exposed. When this is non-empty and [sources]
   * is empty, the framework compiles no sources of its own.
   */
  public val exports: List<ArtifactInput> = emptyList(),
) : NativeTarget

/**
 * A Kotlin/Native program an `Ios.IosApp` bundles through `executable`.
 */
@Serializable
@SerialName("elide.kotlin.NativeExecutable")
public data class NativeExecutable(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Source sets whose Kotlin is compiled into the artifact; empty takes every non-test iOS source set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * Function the program starts in; `main` is the top-level `main`.
   */
  public val entryPoint: String = "main",
  /**
   * Extra arguments passed to the linker.
   */
  public val linkArgs: List<String> = emptyList(),
) : NativeTarget

/**
 * Local Kotlin/Native libraries indexed by `ios_arm64` and/or `ios_simulator_arm64`.
 * Intrinsically native-only; may be project- or source-set-owned, with no use.
 */
@Serializable
@SerialName("elide.kotlin.NativeLibrary")
public data class NativeLibrary(
  /**
   * Tagged `.klib` paths relative to the declaring manifest. Only reached targets need a file.
   */
  override val files: Map<String, String>,
) : NativeLibraryRequest

/**
 * Compose Multiplatform settings.
 */
@Serializable
@SerialName("elide.kotlin.KotlinComposeSettings")
public data class KotlinComposeSettings(
  /**
   * Package of the generated `Res` class; absent derives it from `ios.bundleId`, else
   * the Android namespace, else the project's name, followed by `.generated.resources`.
   */
  public val resourcesPackage: String? = null,
)

/**
 * Settings of the `kotlin` block.
 */
@Serializable
@SerialName("elide.kotlin.KotlinSettings")
public data class KotlinSettings(
  /**
   * Kotlin API version of every compilation; [KotlinCompilerOptions.apiVersion] comes first when set.
   */
  public val apiLevel: KotlinLanguageTargets = KotlinLanguageTargets.VAuto,
  /**
   * Kotlin language version of every compilation; [KotlinCompilerOptions.languageVersion] comes first when
   * set.
   */
  public val languageLevel: KotlinLanguageTargets = KotlinLanguageTargets.VAuto,
  /**
   * Options passed to the Kotlin compiler.
   */
  public val compilerOptions: KotlinCompilerJvmOptions = KotlinCompilerJvmOptions(),
  /**
   * Compiler plugins and libraries Elide adds.
   */
  public val features: KotlinFeatureOptions,
  /**
   * Kotlin compiler the build runs.
   */
  public val toolchain: KotlinToolchain = KotlinToolchain.Embedded,
  /**
   * Options of compiler plugins, by plugin id.
   */
  public val plugins: Map<String, Map<String, String>> = emptyMap(),
  /**
   * Run Maven annotation processors on Kotlin stubs with kapt. Disable when the declared processors
   * apply only to Java sources; javac still runs them. Requires a toolchain with kapt when enabled.
   */
  public val annotationProcessing: Boolean = true,
  /**
   * Compose Multiplatform settings.
   */
  public val compose: KotlinComposeSettings = KotlinComposeSettings(),
)

/**
 * A Kotlin version as `major.minor`, or `auto` for the selected compiler's default.
 */
@Serializable
@SerialName("elide.kotlin.KotlinLanguageTargets")
public sealed interface KotlinLanguageTargets {
  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.VLatest")
  public data object VLatest : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.VStable")
  public data object VStable : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.VAuto")
  public data object VAuto : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V1_9")
  public data object V1_9 : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V2_0")
  public data object V2_0 : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V2_1")
  public data object V2_1 : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V2_2")
  public data object V2_2 : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V2_3")
  public data object V2_3 : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V2_4")
  public data object V2_4 : KotlinLanguageTargets

  @Serializable
  @SerialName("elide.kotlin.KotlinLanguageTargets.V2_5")
  public data object V2_5 : KotlinLanguageTargets

  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : KotlinLanguageTargets {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.kotlin.KotlinLanguageTargets.OfString") {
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
 * Kotlin version whose language features sources may use.
 */
public typealias KotlinLanguageLevel = KotlinLanguageTargets

/**
 * Kotlin version whose standard library declarations sources may use.
 */
public typealias KotlinApiLevel = KotlinLanguageTargets

/**
 * What happens when Kotlin and Java code target different Java releases.
 */
@Serializable
@SerialName("elide.kotlin.JvmTargetValidationMode")
public enum class JvmTargetValidationMode {
  @SerialName("WARNING")
  WARNING,
  @SerialName("ERROR")
  ERROR,
  @SerialName("IGNORE")
  IGNORE,
}

/**
 * The Kotlin compiler a build runs: Elide's own (`embedded`), a version Elide downloads or a local one.
 */
@Serializable
@SerialName("elide.kotlin.KotlinToolchain")
public sealed interface KotlinToolchain {
  @Serializable
  @SerialName("elide.kotlin.KotlinToolchain.Embedded")
  public data object Embedded : KotlinToolchain
}

/**
 * Options of one compiler plugin, by key.
 */
public typealias KotlinPluginOptions = Map<String, String>

/**
 * Id of a compiler plugin, as `-P plugin:<id>:<key>=<value>` names it.
 */
public typealias KotlinPluginId = String

/**
 * A module name Swift imports: a letter or `_`, then letters, digits and `_`.
 */
public typealias NativeModuleName = String
