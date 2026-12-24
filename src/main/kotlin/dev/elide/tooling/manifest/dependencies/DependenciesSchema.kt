@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.dependencies

import dev.elide.tooling.manifest.artifacts.ProjectArtifact
import kotlin.Any
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.emptyList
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
import kotlinx.serialization.serializer

/**
 * What the requests of a group are for, which decides what they reach: one of `deps.modulePath`,
 * `deps.compileOnly`, `deps.runtimeOnly`, `deps.annotationProcessor`, `deps.kotlinCompilerPlugin` and
 * `deps.rewriteRecipe` for Maven requests, `deps.npmDev` for `npm:` requests, and
 * `deps.pythonExtra("name", …)` for `pypi:` requests.
 */
@Serializable
@SerialName("elide.dependencies.DependencyUse")
public data class DependencyUse(
  /**
   * The use this value stands for.
   */
  public val kind: DependencyUseKind,
  /**
   * Name of the optional dependency group; set by `deps.pythonExtra` alone.
   */
  public val extra: String? = null,
  /**
   * Name of the project-local Maven input group; set by `deps.taskInputs` alone.
   */
  public val group: String? = null,
)

/**
 * Which runs or compilations the requests of a group reach: `deps.hostTests` (tests run on the host
 * JVM), `deps.instrumentedTests` (tests run from an Android test APK),
 * `deps.nativeCompilations` (the Kotlin/Native compilations of a project declaring `ios`) or
 * `deps.tests` (every test run of the project: the host JVM's, an Android test APK's and
 * Kotlin/Native tests). A selection narrows what its owner reaches and never widens it.
 */
@Serializable
@SerialName("elide.dependencies.DependencySelection")
public data class DependencySelection(
  /**
   * The selection this value stands for.
   */
  public val kind: DependencySelectionKind,
)

/**
 * A request written as values instead of a tagged string.
 */
public interface StructuredRequest : DependencyRequest, DependencyEntry

/**
 * Local Kotlin/Native libraries, indexed by the exact compilation target.
 */
public interface NativeLibraryRequest : StructuredRequest {
  /**
   * Tagged `.klib` paths relative to the declaring manifest. Only reached targets need a file.
   */
  public val files: Map<String, String>
}

/**
 * A typed entry that expands to Maven requests: `Jvm.SpringBoot`, `Jvm.Micronaut` and
 * `Android.Libraries`, which the `Android.androidx(…)` family of functions builds. A recipe is an
 * entry of a listing, never a member of a group.
 */
public interface DependencyRecipe : DependencyEntry

/**
 * A package the build tool of one platform resolves. `Ios.SwiftPackage` is the one defined. It is
 * an entry of the project's listing or of the listing of an iOS source set holding Swift: never
 * inside a `deps.…(…)` call, so it takes no use and no selection.
 */
public interface PlatformPackage : DependencyEntry

/**
 * Requests that share a use and a selection: what a `deps.…(…)` call builds.
 */
@Serializable
@SerialName("elide.dependencies.DependencyGroup")
public data class DependencyGroup(
  /**
   * What the requests are for; absent, they are ordinary libraries on the compile and runtime
   * paths, or ordinary npm and PyPI packages.
   */
  public val use: DependencyUse? = null,
  /**
   * Which runs the requests reach: `deps.hostTests`, `deps.instrumentedTests`,
   * `deps.nativeCompilations` (the Kotlin/Native compilations of a project declaring `ios`) or
   * `deps.tests` (every test run of the project: the host JVM's, an Android test APK's and
   * Kotlin/Native tests); absent, every run the owner reaches. Applies to Maven, `file:`, `url:`
   * and project requests, and not to a tool's use.
   */
  public val consumers: DependencySelection? = null,
  /**
   * The requests of this group. A group holds no group and no recipe.
   */
  public val requests: List<DependencyRequest> = emptyList(),
) : DependencyEntry

/**
 * The uses a selection's libraries take, written after the selection: `deps.hostTests.compileOnly(…)`.
 */
@Serializable
@SerialName("elide.dependencies.Audience")
public class Audience() {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    return true
  }

  override fun hashCode(): Int = javaClass.name.hashCode()
}

/**
 * A Maven coordinate, such as `com.google.guava:guava:33.4.8-jre`.
 *
 * Accepts `group:artifact`, `group:artifact:version`, the Gradle 4-part
 * `group:artifact:version:classifier`, and the Aether 5-part
 * `group:artifact:extension:classifier:version` (2–5 colon-separated segments).
 */
public typealias MavenCoordinate = String

/**
 * A use by name. A manifest writes one as a helper of this module: `deps.compileOnly(…)`.
 */
@Serializable
@SerialName("elide.dependencies.DependencyUseKind")
public enum class DependencyUseKind {
  @SerialName("modulePath")
  ModulePath,
  @SerialName("compileOnly")
  CompileOnly,
  @SerialName("runtimeOnly")
  RuntimeOnly,
  @SerialName("annotationProcessor")
  AnnotationProcessor,
  @SerialName("kotlinCompilerPlugin")
  KotlinCompilerPlugin,
  @SerialName("rewriteRecipe")
  RewriteRecipe,
  @SerialName("javascriptDev")
  JavascriptDev,
  @SerialName("pythonExtra")
  PythonExtra,
  @SerialName("taskInputs")
  TaskInputs,
}

/**
 * A selection by name. A manifest writes one as a helper of this module: `deps.hostTests(…)`.
 */
@Serializable
@SerialName("elide.dependencies.DependencySelectionKind")
public enum class DependencySelectionKind {
  @SerialName("jvmHostTests")
  JvmHostTests,
  @SerialName("androidInstrumentedTests")
  AndroidInstrumentedTests,
  @SerialName("kotlinNative")
  KotlinNative,
  @SerialName("tests")
  Tests,
}

/**
 * One dependency asked for:
 *
 * - `"maven:group:artifact:version"`: a Maven coordinate, spelled as Maven spells it after the
 *   tag, packaging and classifier included. The version may be left out when a pin, the
 *   workspace root, a graph upstream or a BOM decides it.
 * - `"file:libs/x.jar"`: one local artifact, relative to the manifest that declares it, with no
 *   dependencies of its own.
 * - `"url:https://host/libs/x.jar"`: one file fetched over `https`, or `http` from this machine,
 *   with no dependencies of its own; its SHA-256 is recorded in the lockfile when first fetched
 *   and checked on every build.
 * - `"github:owner/repo#v1.2.3"`: one JAR attached to the GitHub release tagged `v1.2.3`, with no
 *   dependencies of its own: the release's only JAR, or the asset named after the tag
 *   (`#v1.2.3:name.jar`, `*` matching any run of characters). Its SHA-256 is locked as a `url:`
 *   file's is; a branch or `latest` is refused.
 * - `"npm:name@range"` and `"pypi:requirement"`: a package for the project's JavaScript or Python,
 *   declared on the project only.
 * - `"pkg:npm/name@version"`, `"pkg:maven/group/artifact@version"` and `"pkg:pypi/name@version"`:
 *   a package URL, pinned to its version, standing for the `npm:`, `maven:` or `pypi:` request
 *   it names. A Maven package URL takes the `classifier` and `type` qualifiers.
 * - a `Jvm.MavenPackage`: a Maven coordinate built from values.
 * - a `Kotlin.NativeLibrary`: local `.klib` files indexed by Kotlin/Native target.
 * - `project("core")`: what another project of the same workspace builds.
 *
 * The tag is the text before the first colon, in lowercase exactly. Nothing after it is trimmed
 * or guessed at.
 */
@Serializable
@SerialName("elide.dependencies.DependencyRequest")
public sealed interface DependencyRequest {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : DependencyRequest {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dependencies.DependencyRequest.OfString") {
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

  @Serializable(with = OfProjectArtifact.Companion::class)
  @JvmInline
  public value class OfProjectArtifact(
    public val `value`: ProjectArtifact,
  ) : DependencyRequest {
    public companion object : KSerializer<OfProjectArtifact> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dependencies.DependencyRequest.OfProjectArtifact") {
        element<ProjectArtifact>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfProjectArtifact) {
        encoder.encodeStructure(descriptor) {
          encodeSerializableElement(descriptor,0,serializer<ProjectArtifact>(),value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfProjectArtifact = decoder.decodeStructure(descriptor) {
        var value: ProjectArtifact? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeSerializableElement(descriptor,0,serializer<ProjectArtifact>())
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfProjectArtifact(value!!)
      }
    }
  }
}

/**
 * One entry of a `dependencies` listing: a request, a group of requests sharing a use and a
 * selection, a recipe, or a platform package (`Ios.SwiftPackage`). A group is written as a `deps.…(…)` call.
 */
@Serializable
@SerialName("elide.dependencies.DependencyEntry")
public sealed interface DependencyEntry {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : DependencyEntry {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dependencies.DependencyEntry.OfString") {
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

  @Serializable(with = OfProjectArtifact.Companion::class)
  @JvmInline
  public value class OfProjectArtifact(
    public val `value`: ProjectArtifact,
  ) : DependencyEntry {
    public companion object : KSerializer<OfProjectArtifact> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dependencies.DependencyEntry.OfProjectArtifact") {
        element<ProjectArtifact>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfProjectArtifact) {
        encoder.encodeStructure(descriptor) {
          encodeSerializableElement(descriptor,0,serializer<ProjectArtifact>(),value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfProjectArtifact = decoder.decodeStructure(descriptor) {
        var value: ProjectArtifact? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeSerializableElement(descriptor,0,serializer<ProjectArtifact>())
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfProjectArtifact(value!!)
      }
    }
  }
}

/**
 * What a helper takes: one request, a `new { … }` block of requests, which may hold `when` and
 * `for`, or a `List` of requests.
 */
@Serializable
@SerialName("elide.dependencies.Requests")
public sealed interface Requests {
  @Serializable(with = OfListDependencyRequest.Companion::class)
  @JvmInline
  public value class OfListDependencyRequest(
    public val `value`: List<DependencyRequest>,
  ) : Requests {
    public companion object : KSerializer<OfListDependencyRequest> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dependencies.Requests.OfListDependencyRequest") {
        element<List<DependencyRequest>>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfListDependencyRequest) {
        encoder.encodeStructure(descriptor) {
          encodeSerializableElement(descriptor,0,serializer<List<DependencyRequest>>(),value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfListDependencyRequest = decoder.decodeStructure(descriptor) {
        var value: List<DependencyRequest>? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeSerializableElement(descriptor,0,serializer<List<DependencyRequest>>())
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfListDependencyRequest(value!!)
      }
    }
  }

  @Serializable(with = OfDependencyRequest.Companion::class)
  @JvmInline
  public value class OfDependencyRequest(
    public val `value`: DependencyRequest,
  ) : Requests {
    public companion object : KSerializer<OfDependencyRequest> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dependencies.Requests.OfDependencyRequest") {
        element<DependencyRequest>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfDependencyRequest) {
        encoder.encodeStructure(descriptor) {
          encodeSerializableElement(descriptor,0,serializer<DependencyRequest>(),value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfDependencyRequest = decoder.decodeStructure(descriptor) {
        var value: DependencyRequest? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeSerializableElement(descriptor,0,serializer<DependencyRequest>())
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfDependencyRequest(value!!)
      }
    }
  }
}
