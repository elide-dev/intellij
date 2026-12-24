@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.nativeimage

import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.jvm.MavenPackageDependency
import kotlin.Any
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.emptyList
import kotlin.collections.emptyMap
import kotlin.collections.listOf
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
 * Which classes must link completely while the image builds.
 */
@Serializable
@SerialName("elide.nativeImage.NativeImageLinkAtBuildTime")
public data class NativeImageLinkAtBuildTime(
  /**
   * Whether every class links at build time. Applies when [packages] is empty.
   */
  public val enabled: Boolean = true,
  /**
   * Packages to link at build time, and no others.
   */
  public val packages: List<String> = emptyList(),
)

/**
 * Which classes are initialized while the image builds.
 */
@Serializable
@SerialName("elide.nativeImage.NativeImageClassInit")
public data class NativeImageClassInit(
  /**
   * When a class named by neither [buildtime] nor [runtime] is initialized.
   */
  public val default: ClassInitialization = ClassInitialization.Buildtime,
  /**
   * Classes or packages to initialize at build time.
   */
  public val buildtime: List<String> = emptyList(),
  /**
   * Classes or packages to initialize at run time.
   */
  public val runtime: List<String> = emptyList(),
)

/**
 * Profile-guided optimization (PGO) of an image.
 */
@Serializable
@SerialName("elide.nativeImage.ProfileGuidedOptimization")
public data class ProfileGuidedOptimization(
  /**
   * Whether to record and apply profiles; [instrument] and [profiles] say which.
   */
  public val enabled: Boolean = true,
  /**
   * Not supported; setting it prints a warning.
   */
  public val autoprofile: Boolean = false,
  /**
   * Whether to build an instrumented image that records a profile when it runs.
   */
  public val instrument: Boolean = false,
  /**
   * Whether an instrumented image records by sampling.
   */
  public val sampling: Boolean = false,
  /**
   * Profiles to apply. Ignored when [instrument] is set.
   */
  public val profiles: List<String> = emptyList(),
)

/**
 * Dependencies left off the paths an image is built from.
 */
@Serializable
@SerialName("elide.nativeImage.NativeImageExclusions")
public data class NativeImageExclusions(
  /**
   * Packages left off the class path and the module path.
   */
  public val all:
      List<MavenPackageDependency> = listOf(MavenPackageDependency.OfString("org.graalvm.compiler:compiler"), MavenPackageDependency.OfString("org.graalvm.espresso:espresso-svm"), MavenPackageDependency.OfString("org.graalvm.nativeimage:native-image-base"), MavenPackageDependency.OfString("org.graalvm.nativeimage:objectfile"), MavenPackageDependency.OfString("org.graalvm.nativeimage:pointsto"), MavenPackageDependency.OfString("org.graalvm.nativeimage:svm")),
  /**
   * Packages left off the class path only.
   */
  public val classpath: List<MavenPackageDependency> = emptyList(),
  /**
   * Packages left off the module path only.
   */
  public val modulepath: List<MavenPackageDependency> = emptyList(),
)

/**
 * GraalVM reachability metadata for the image's Maven dependencies, linked by pkg.st when
 * dependencies resolve through it.
 */
@Serializable
@SerialName("elide.nativeImage.ReachabilityMetadata")
public data class ReachabilityMetadata(
  /**
   * Whether to ask pkg.st for metadata and pass it to Native Image; off unless turned on.
   */
  public val enabled: Boolean = false,
  /**
   * Modules that get no metadata.
   */
  public val exclude: List<String> = emptyList(),
)

/**
 * Compiler options of an image.
 */
@Serializable
@SerialName("elide.nativeImage.NativeImageOptions")
public open class NativeImageOptions(
  /**
   * Print verbose compiler output.
   */
  public val verbose: Boolean = false,
  /**
   * Compiler that builds the image.
   */
  public val driverMode: NativeImageDriverMode = NativeImageDriverMode.Embedded,
  /**
   * Classes linked at build time.
   */
  public val linkAtBuildTime: NativeImageLinkAtBuildTime = NativeImageLinkAtBuildTime(),
  /**
   * Classes initialized at build time.
   */
  public val classInit: NativeImageClassInit = NativeImageClassInit(),
  /**
   * Dependencies left off the class path and module path.
   */
  public val exclusions: NativeImageExclusions = NativeImageExclusions(),
  /**
   * Optimization level of the image.
   */
  public val optimization: OptimizationLevel = OptimizationLevel.OAuto,
  /**
   * Profile-guided optimization.
   */
  public val pgo: ProfileGuidedOptimization = ProfileGuidedOptimization(),
  /**
   * Compiler feature classes to enable (`--features`).
   */
  public val features: List<String> = emptyList(),
  /**
   * Extra flags passed to `native-image`.
   */
  public val flags: List<String> = emptyList(),
  /**
   * Extra flags passed to the C compiler.
   */
  public val cflags: List<String> = emptyList(),
  /**
   * Extra flags passed to the linker.
   */
  public val ldflags: List<String> = emptyList(),
  /**
   * System properties set while the image builds.
   */
  public val defs: Map<String, String> = emptyMap(),
  /**
   * Reachability metadata for Maven dependencies; null on an artifact uses the project's.
   */
  public val reachabilityMetadata: ReachabilityMetadata? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as NativeImageOptions
    if (this.verbose != other.verbose) return false
    if (this.driverMode != other.driverMode) return false
    if (this.linkAtBuildTime != other.linkAtBuildTime) return false
    if (this.classInit != other.classInit) return false
    if (this.exclusions != other.exclusions) return false
    if (this.optimization != other.optimization) return false
    if (this.pgo != other.pgo) return false
    if (this.features != other.features) return false
    if (this.flags != other.flags) return false
    if (this.cflags != other.cflags) return false
    if (this.ldflags != other.ldflags) return false
    if (this.defs != other.defs) return false
    if (this.reachabilityMetadata != other.reachabilityMetadata) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.verbose.hashCode()
    result = 31 * result + this.driverMode.hashCode()
    result = 31 * result + this.linkAtBuildTime.hashCode()
    result = 31 * result + this.classInit.hashCode()
    result = 31 * result + this.exclusions.hashCode()
    result = 31 * result + this.optimization.hashCode()
    result = 31 * result + this.pgo.hashCode()
    result = 31 * result + this.features.hashCode()
    result = 31 * result + this.flags.hashCode()
    result = 31 * result + this.cflags.hashCode()
    result = 31 * result + this.ldflags.hashCode()
    result = 31 * result + this.defs.hashCode()
    result = 31 * result + (this.reachabilityMetadata?.hashCode() ?: 0)
    return result
  }
}

/**
 * Settings of the `nativeImage` block. Images take [reachabilityMetadata] from it; the other options are set
 * on each artifact.
 */
@Serializable(with = NativeImageSettings.Companion::class)
public class NativeImageSettings(
  verbose: Boolean = false,
  driverMode: NativeImageDriverMode = NativeImageDriverMode.Embedded,
  linkAtBuildTime: NativeImageLinkAtBuildTime = NativeImageLinkAtBuildTime(),
  classInit: NativeImageClassInit = NativeImageClassInit(),
  exclusions: NativeImageExclusions = NativeImageExclusions(),
  optimization: OptimizationLevel = OptimizationLevel.OAuto,
  pgo: ProfileGuidedOptimization = ProfileGuidedOptimization(),
  features: List<String> = emptyList(),
  flags: List<String> = emptyList(),
  cflags: List<String> = emptyList(),
  ldflags: List<String> = emptyList(),
  defs: Map<String, String> = emptyMap(),
  reachabilityMetadata: ReachabilityMetadata? = null,
) : NativeImageOptions(verbose=verbose, driverMode=driverMode, linkAtBuildTime=linkAtBuildTime, classInit=classInit, exclusions=exclusions, optimization=optimization, pgo=pgo, features=features, flags=flags, cflags=cflags, ldflags=ldflags, defs=defs, reachabilityMetadata=reachabilityMetadata) {
  public companion object : KSerializer<NativeImageSettings> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("elide.nativeImage.NativeImageSettings") {
      element<Boolean>("verbose",isOptional=true)
      element<NativeImageDriverMode>("driverMode",isOptional=true)
      element<NativeImageLinkAtBuildTime>("linkAtBuildTime",isOptional=true)
      element<NativeImageClassInit>("classInit",isOptional=true)
      element<NativeImageExclusions>("exclusions",isOptional=true)
      element<OptimizationLevel>("optimization",isOptional=true)
      element<ProfileGuidedOptimization>("pgo",isOptional=true)
      element<List<String>>("features",isOptional=true)
      element<List<String>>("flags",isOptional=true)
      element<List<String>>("cflags",isOptional=true)
      element<List<String>>("ldflags",isOptional=true)
      element<Map<String, String>>("defs",isOptional=true)
      element<ReachabilityMetadata?>("reachabilityMetadata",isOptional=true)
    }

    override fun serialize(encoder: Encoder, `value`: NativeImageSettings) {
      encoder.encodeStructure(descriptor) {
        encodeBooleanElement(descriptor,0,value.verbose)
        encodeSerializableElement(descriptor,1,serializer<NativeImageDriverMode>(),value.driverMode)
        encodeSerializableElement(descriptor,2,serializer<NativeImageLinkAtBuildTime>(),value.linkAtBuildTime)
        encodeSerializableElement(descriptor,3,serializer<NativeImageClassInit>(),value.classInit)
        encodeSerializableElement(descriptor,4,serializer<NativeImageExclusions>(),value.exclusions)
        encodeSerializableElement(descriptor,5,serializer<OptimizationLevel>(),value.optimization)
        encodeSerializableElement(descriptor,6,serializer<ProfileGuidedOptimization>(),value.pgo)
        encodeSerializableElement(descriptor,7,serializer<List<String>>(),value.features)
        encodeSerializableElement(descriptor,8,serializer<List<String>>(),value.flags)
        encodeSerializableElement(descriptor,9,serializer<List<String>>(),value.cflags)
        encodeSerializableElement(descriptor,10,serializer<List<String>>(),value.ldflags)
        encodeSerializableElement(descriptor,11,serializer<Map<String, String>>(),value.defs)
        encodeSerializableElement(descriptor,12,serializer<ReachabilityMetadata?>(),value.reachabilityMetadata)
      }
    }

    override fun deserialize(decoder: Decoder): NativeImageSettings = decoder.decodeStructure(descriptor) {
      var verbose: Boolean = false
      var driverMode: NativeImageDriverMode = NativeImageDriverMode.Embedded
      var linkAtBuildTime: NativeImageLinkAtBuildTime = NativeImageLinkAtBuildTime()
      var classInit: NativeImageClassInit = NativeImageClassInit()
      var exclusions: NativeImageExclusions = NativeImageExclusions()
      var optimization: OptimizationLevel = OptimizationLevel.OAuto
      var pgo: ProfileGuidedOptimization = ProfileGuidedOptimization()
      var features: List<String> = emptyList()
      var flags: List<String> = emptyList()
      var cflags: List<String> = emptyList()
      var ldflags: List<String> = emptyList()
      var defs: Map<String, String> = emptyMap()
      var reachabilityMetadata: ReachabilityMetadata? = null
      while (true) {
        when (val index = decodeElementIndex(descriptor)) {
          0 -> verbose=decodeBooleanElement(descriptor,0)
          1 -> driverMode=decodeSerializableElement(descriptor,1,serializer<NativeImageDriverMode>())
          2 -> linkAtBuildTime=decodeSerializableElement(descriptor,2,serializer<NativeImageLinkAtBuildTime>())
          3 -> classInit=decodeSerializableElement(descriptor,3,serializer<NativeImageClassInit>())
          4 -> exclusions=decodeSerializableElement(descriptor,4,serializer<NativeImageExclusions>())
          5 -> optimization=decodeSerializableElement(descriptor,5,serializer<OptimizationLevel>())
          6 -> pgo=decodeSerializableElement(descriptor,6,serializer<ProfileGuidedOptimization>())
          7 -> features=decodeSerializableElement(descriptor,7,serializer<List<String>>())
          8 -> flags=decodeSerializableElement(descriptor,8,serializer<List<String>>())
          9 -> cflags=decodeSerializableElement(descriptor,9,serializer<List<String>>())
          10 -> ldflags=decodeSerializableElement(descriptor,10,serializer<List<String>>())
          11 -> defs=decodeSerializableElement(descriptor,11,serializer<Map<String, String>>())
          12 -> reachabilityMetadata=decodeSerializableElement(descriptor,12,serializer<ReachabilityMetadata?>())
          CompositeDecoder.DECODE_DONE -> break
          else -> error("""Unexpected index: $index""")
        }
      }
      NativeImageSettings(verbose,driverMode,linkAtBuildTime,classInit,exclusions,optimization,pgo,features,flags,cflags,ldflags,defs,reachabilityMetadata)
    }
  }
}

/**
 * Common inputs and compiler options for Native Image and Web Image artifacts.
 */
public interface NativeImageArtifact : Artifact {
  /**
   * JAR artifacts to build from; empty takes every JAR the project declares, else its classes.
   */
  public val from: List<String>

  /**
   * File name of the output; absent takes the project's name.
   */
  public val name: String?

  /**
   * Main class; absent takes `jvm.main`.
   */
  public val entrypoint: String?

  /**
   * Module holding [entrypoint]; absent takes the modular JAR the class is in.
   */
  public val moduleName: String?

  /**
   * Compiler options of this artifact.
   */
  public val options: NativeImageOptions
}

/**
 * A native executable or shared library.
 */
@Serializable
@SerialName("elide.nativeImage.NativeImage")
public data class NativeImage(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * JAR artifacts to build from; empty takes every JAR the project declares, else its classes.
   */
  override val from: List<String> = emptyList(),
  /**
   * File name of the output; absent takes the project's name.
   */
  override val name: String? = null,
  /**
   * Main class; absent takes `jvm.main`.
   */
  override val entrypoint: String? = null,
  /**
   * Module holding [entrypoint]; absent takes the modular JAR the class is in.
   */
  override val moduleName: String? = null,
  /**
   * Compiler options of this artifact.
   */
  override val options: NativeImageOptions = NativeImageOptions(),
  /**
   * Whether to build an executable or a shared library.
   */
  public val type: ImageType = ImageType.Binary,
) : NativeImageArtifact

/**
 * Compiles JVM code to a JavaScript loader and its companion WebAssembly module.
 */
@Serializable
@SerialName("elide.nativeImage.WebImage")
public data class WebImage(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * JAR artifacts to build from; empty takes every JAR the project declares, else its classes.
   */
  override val from: List<String> = emptyList(),
  /**
   * File name of the output; absent takes the project's name.
   */
  override val name: String? = null,
  /**
   * Main class; absent takes `jvm.main`.
   */
  override val entrypoint: String? = null,
  /**
   * Module holding [entrypoint]; absent takes the modular JAR the class is in.
   */
  override val moduleName: String? = null,
  /**
   * Compiler options of this artifact.
   */
  override val options: NativeImageOptions = NativeImageOptions(),
  /**
   * WASM-GC uses the host garbage collector; WASM-LM uses linear memory.
   */
  public val backend: WebImageBackend = WebImageBackend.Wasm_gc,
  /**
   * JavaScript runtime to target. This does not select a WASI or provider-specific ABI.
   */
  public val runtime: WebImageRuntime = WebImageRuntime.Generic,
  /**
   * Automatically start the VM when the generated JavaScript is loaded.
   */
  public val autoRun: Boolean = true,
  /**
   * Generate a source map alongside the JavaScript loader.
   */
  public val sourceMap: Boolean = false,
) : NativeImageArtifact

/**
 * A `native-image` flag, such as `-H:+ReportExceptionStackTraces`.
 */
public typealias NativeImageFlag = String

/**
 * Optimization level: `b` builds fastest, `s` favors size, `0` to `4` optimize progressively more and `auto`
 * is `2`.
 */
@Serializable
@SerialName("elide.nativeImage.OptimizationLevel")
public enum class OptimizationLevel {
  @SerialName("auto")
  OAuto,
  @SerialName("b")
  OB,
  @SerialName("s")
  OS,
  @SerialName("0")
  O0,
  @SerialName("1")
  O1,
  @SerialName("2")
  O2,
  @SerialName("3")
  O3,
  @SerialName("4")
  O4,
}

/**
 * What a native image is: an executable (`binary`) or a shared library (`library`).
 */
@Serializable
@SerialName("elide.nativeImage.ImageType")
public enum class ImageType {
  @SerialName("binary")
  Binary,
  @SerialName("library")
  Library,
}

/**
 * Which compiler builds an image: Elide's own (`embedded`), or the `native-image` of `GRAALVM_HOME` or
 * `JAVA_HOME` (`external`).
 */
@Serializable
@SerialName("elide.nativeImage.NativeImageDriverMode")
public enum class NativeImageDriverMode {
  @SerialName("embedded")
  Embedded,
  @SerialName("external")
  External,
}

/**
 * When a class is initialized: while the image builds, or when the program runs.
 */
@Serializable
@SerialName("elide.nativeImage.ClassInitialization")
public enum class ClassInitialization {
  @SerialName("buildtime")
  Buildtime,
  @SerialName("runtime")
  Runtime,
}

/**
 * A Maven module as `group:artifact`.
 */
public typealias ReachabilityModule = String

/**
 * WebAssembly memory model used by Web Image.
 */
@Serializable
@SerialName("elide.nativeImage.WebImageBackend")
public enum class WebImageBackend {
  @SerialName("wasm-gc")
  Wasm_gc,
  @SerialName("wasm-lm")
  Wasm_lm,
}

/**
 * JavaScript host supported by the generated bundle; generic supports both browser and Node APIs.
 */
@Serializable
@SerialName("elide.nativeImage.WebImageRuntime")
public enum class WebImageRuntime {
  @SerialName("generic")
  Generic,
  @SerialName("browser")
  Browser,
  @SerialName("node")
  Node,
}
