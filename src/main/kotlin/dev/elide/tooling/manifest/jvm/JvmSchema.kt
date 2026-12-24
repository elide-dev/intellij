@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.jvm

import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.artifacts.ProjectArtifact
import dev.elide.tooling.manifest.base.PackageVersion
import dev.elide.tooling.manifest.dependencies.DependencyRecipe
import dev.elide.tooling.manifest.dependencies.StructuredRequest
import dev.elide.tooling.manifest.java.JavaCompiler
import dev.elide.tooling.manifest.java.JavaNativeBinding
import dev.elide.tooling.manifest.sources.ResourceEntry
import kotlin.Any
import kotlin.Boolean
import kotlin.Double
import kotlin.Int
import kotlin.Long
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
import kotlinx.serialization.serializer

/**
 * JARs, JVM applications, Maven resolution, and the Java and JVM settings of a project.
 *
 * ```
 * import "elide:jvm.pkl" as Jvm
 *
 * dependencies {
 *   (Jvm.springBoot("3.5.0")) { starter { "web" } }
 * }
 * artifacts {
 *   ["app"] = (Jvm.jar()) { main = "com.example.Main" }
 * }
 * ```
 */
@Serializable
@SerialName("elide.jvm.Jvm")
public data object JvmModule {
  /**
   * Maven group which publishes Spring Boot starters.
   */
  public const val springBootGroup: String = "org.springframework.boot"

  /**
   * Artifact-name prefix shared by every Spring Boot starter.
   */
  public const val springBootStarterPrefix: String = "spring-boot-starter-"
}

/**
 * Settings of [Jar.options].
 */
@Serializable
@SerialName("elide.jvm.JarOptions")
public data class JarOptions(
  /**
   * Whether to compress the JAR's entries.
   */
  public val compress: Boolean = true,
  /**
   * Whether to write `Created-By`, and the project's name and version as `Implementation-Title` and
   * `Implementation-Version`.
   */
  public val defaultManifestProperties: Boolean = true,
  /**
   * Main class of the JAR, ahead of [Jar.main]; absent falls back to it, then to `jvm.main`.
   */
  public val entrypoint: String? = null,
)

/**
 * A JAR of the project's compiled classes and resources.
 */
@Serializable
@SerialName("elide.jvm.Jar")
public open class Jar(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * File name of the JAR, with or without `.jar`; absent takes the artifact's name.
   */
  public val name: String? = null,
  /**
   * Main class of the JAR, written to the manifest as `Main-Class`; absent takes `jvm.main`.
   */
  public val main: String? = null,
  /**
   * Which source sets to build this JAR from; empty packages every non-test source set.
   */
  public val sources: List<String> = emptyList(),
  /**
   * JARs of other workspace projects whose contents this JAR also packages, each built first;
   * written `module.project("name")` here, or a module-level `local` bound to `project("name")`.
   * Their manifests are dropped in favor of this JAR's own.
   */
  public val from: List<ProjectArtifact> = emptyList(),
  /**
   * Resources to add to the JAR on top of those its source sets ship; same shape as a source
   * set's own, including the in-place `new { from = …; into = … }` form.
   */
  public val resources: List<ResourceEntry> = emptyList(),
  /**
   * Attributes of the JAR's manifest, over those from [manifestFile] and the defaults.
   */
  public val manifest: Map<String, String> = emptyMap(),
  /**
   * A `MANIFEST.MF` whose attributes the JAR's manifest takes, relative to the project root.
   */
  public val manifestFile: String? = null,
  /**
   * Entries to leave out: a pattern holding `/`, `*`, `?`, `[` or `]` is a path glob, and a dotted name is
   * a package and its subpackages.
   */
  public val excludes: List<String> = emptyList(),
  /**
   * Compression, default attributes and main class.
   */
  public val options: JarOptions = JarOptions(),
) : Artifact {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as Jar
    if (this.dependsOn != other.dependsOn) return false
    if (this.name != other.name) return false
    if (this.main != other.main) return false
    if (this.sources != other.sources) return false
    if (this.from != other.from) return false
    if (this.resources != other.resources) return false
    if (this.manifest != other.manifest) return false
    if (this.manifestFile != other.manifestFile) return false
    if (this.excludes != other.excludes) return false
    if (this.options != other.options) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.dependsOn.hashCode()
    result = 31 * result + (this.name?.hashCode() ?: 0)
    result = 31 * result + (this.main?.hashCode() ?: 0)
    result = 31 * result + this.sources.hashCode()
    result = 31 * result + this.from.hashCode()
    result = 31 * result + this.resources.hashCode()
    result = 31 * result + this.manifest.hashCode()
    result = 31 * result + (this.manifestFile?.hashCode() ?: 0)
    result = 31 * result + this.excludes.hashCode()
    result = 31 * result + this.options.hashCode()
    return result
  }
}

/**
 * A JAR of the project's source files.
 */
@Serializable
@SerialName("elide.jvm.SourceJar")
public open class SourceJar(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Which source sets to package sources from; empty takes every non-test source set.
   */
  public val sources: List<String> = emptyList(),
  /**
   * Suffix of the file name before `.jar`, and the classifier it publishes under; absent is `sources`.
   */
  public val classifier: String? = null,
  /**
   * Path globs to leave out, relative to each source root.
   */
  public val excludes: List<String> = emptyList(),
  /**
   * Has no effect; leave files out with [excludes].
   */
  public val includes: List<String> = emptyList(),
) : Artifact {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as SourceJar
    if (this.dependsOn != other.dependsOn) return false
    if (this.sources != other.sources) return false
    if (this.classifier != other.classifier) return false
    if (this.excludes != other.excludes) return false
    if (this.includes != other.includes) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.dependsOn.hashCode()
    result = 31 * result + this.sources.hashCode()
    result = 31 * result + (this.classifier?.hashCode() ?: 0)
    result = 31 * result + this.excludes.hashCode()
    result = 31 * result + this.includes.hashCode()
    return result
  }
}

/**
 * A JAR of documentation generated from the project's sources.
 */
@Serializable
@SerialName("elide.jvm.JavadocJar")
public open class JavadocJar(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Which source sets to document; empty takes every non-test source set.
   */
  public val sources: List<String> = emptyList(),
  /**
   * Packages grouped on the overview page, by the title of each group.
   */
  public val groups: Map<String, List<String>> = emptyMap(),
  /**
   * URLs of other documentation that types link to.
   */
  public val links: List<String> = emptyList(),
  /**
   * Packages to leave undocumented.
   */
  public val excludes: List<String> = emptyList(),
  /**
   * Title of the browser window. Applies when `javadoc` generates the documentation.
   */
  public val windowTitle: String? = null,
  /**
   * Title of the overview page. Applies when `javadoc` generates the documentation.
   */
  public val docTitle: String? = null,
  /**
   * Tool that generates the documentation; `auto` picks Dokka when the sources include Kotlin.
   */
  public val generator: JavadocGenerator = JavadocGenerator.Auto,
  /**
   * Doclet that renders the documentation when `javadoc` generates it; Dokka does not use one.
   */
  public val doclet: JavadocDoclet = JavadocDoclet.Elide,
) : Artifact {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as JavadocJar
    if (this.dependsOn != other.dependsOn) return false
    if (this.sources != other.sources) return false
    if (this.groups != other.groups) return false
    if (this.links != other.links) return false
    if (this.excludes != other.excludes) return false
    if (this.windowTitle != other.windowTitle) return false
    if (this.docTitle != other.docTitle) return false
    if (this.generator != other.generator) return false
    if (this.doclet != other.doclet) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.dependsOn.hashCode()
    result = 31 * result + this.sources.hashCode()
    result = 31 * result + this.groups.hashCode()
    result = 31 * result + this.links.hashCode()
    result = 31 * result + this.excludes.hashCode()
    result = 31 * result + (this.windowTitle?.hashCode() ?: 0)
    result = 31 * result + (this.docTitle?.hashCode() ?: 0)
    result = 31 * result + this.generator.hashCode()
    result = 31 * result + this.doclet.hashCode()
    return result
  }
}

/**
 * Settings of [JvmApplication.options].
 */
@Serializable
@SerialName("elide.jvm.JvmApplicationOptions")
public data class JvmApplicationOptions(
  /**
   * Whether to generate the POSIX shell start script.
   */
  public val unixStartScript: Boolean = true,
  /**
   * Whether to generate the Windows batch start script.
   */
  public val windowsStartScript: Boolean = true,
  /**
   * Archives to build from the installed distribution, alongside it.
   */
  public val archives: List<ApplicationArchive> = emptyList(),
)

/**
 * Describes a runnable, self-contained JVM application.
 *
 * The artifact installs a distribution tree — start scripts under [executableDir], every runtime
 * JAR under `lib/` — and, when [JvmApplicationOptions.archives] asks for them, `zip`/`tar.gz`
 * archives of that tree. This mirrors Gradle's `application` plugin: `installDist`, `startScripts`
 * and `distZip`/`distTar` in one artifact.
 */
@Serializable
@SerialName("elide.jvm.JvmApplication")
public open class JvmApplication(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * JAR artifacts making up the application's own code; empty packages this project's default JAR
   * artifacts.
   */
  public val from: List<String> = emptyList(),
  /**
   * Name of the application: the distribution directory and the start-script filenames. Defaults
   * to the artifact's name.
   */
  public val name: String? = null,
  /**
   * Main class the start scripts launch. Defaults to the project's `jvm.main`.
   */
  public val entrypoint: String? = null,
  /**
   * JVM options baked into the generated start scripts.
   */
  public val defaultJvmArgs: List<String> = emptyList(),
  /**
   * Directory within the distribution holding the start scripts.
   */
  public val executableDir: String = "bin",
  /**
   * Extra files copied into the distribution root; same shape as a source set's resources,
   * including the in-place `new { from = …; into = … }` form.
   */
  public val contents: List<ResourceEntry> = emptyList(),
  /**
   * Start scripts and archives of the distribution.
   */
  public val options: JvmApplicationOptions = JvmApplicationOptions(),
) : Artifact {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as JvmApplication
    if (this.dependsOn != other.dependsOn) return false
    if (this.from != other.from) return false
    if (this.name != other.name) return false
    if (this.entrypoint != other.entrypoint) return false
    if (this.defaultJvmArgs != other.defaultJvmArgs) return false
    if (this.executableDir != other.executableDir) return false
    if (this.contents != other.contents) return false
    if (this.options != other.options) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.dependsOn.hashCode()
    result = 31 * result + this.from.hashCode()
    result = 31 * result + (this.name?.hashCode() ?: 0)
    result = 31 * result + (this.entrypoint?.hashCode() ?: 0)
    result = 31 * result + this.defaultJvmArgs.hashCode()
    result = 31 * result + this.executableDir.hashCode()
    result = 31 * result + this.contents.hashCode()
    result = 31 * result + this.options.hashCode()
    return result
  }
}

/**
 * Describes a shadow (fat) JAR: one runnable JAR holding the project's own JARs and the contents
 * of every runtime dependency JAR, which `java -jar` launches with nothing else on the classpath.
 *
 * `META-INF/services` files are merged, dependency signatures and module descriptors are dropped,
 * and the manifest is the project JAR's. Of any other path held by more than one JAR, the first on
 * the classpath wins.
 */
@Serializable
@SerialName("elide.jvm.ShadowJar")
public open class ShadowJar(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * JAR artifacts making up the project's own code; empty packages this project's default JAR
   * artifacts.
   */
  public val from: List<String> = emptyList(),
  /**
   * Filename for the resulting JAR. Defaults to the artifact's name.
   */
  public val name: String? = null,
  /**
   * Main class written to the manifest. Defaults to the project JAR's own, then `jvm.main`.
   */
  public val entrypoint: String? = null,
  /**
   * Keys and values to add to the JAR's manifest.
   */
  public val manifest: Map<String, String> = emptyMap(),
  /**
   * Patterns naming entries to leave out, spelled as for [Jar.excludes].
   */
  public val excludes: List<String> = emptyList(),
) : Artifact {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as ShadowJar
    if (this.dependsOn != other.dependsOn) return false
    if (this.from != other.from) return false
    if (this.name != other.name) return false
    if (this.entrypoint != other.entrypoint) return false
    if (this.manifest != other.manifest) return false
    if (this.excludes != other.excludes) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.dependsOn.hashCode()
    result = 31 * result + this.from.hashCode()
    result = 31 * result + (this.name?.hashCode() ?: 0)
    result = 31 * result + (this.entrypoint?.hashCode() ?: 0)
    result = 31 * result + this.manifest.hashCode()
    result = 31 * result + this.excludes.hashCode()
    return result
  }
}

/**
 * Group, name and classifier shared by the ways of writing a Maven coordinate as values.
 */
@Serializable
@SerialName("elide.jvm.MavenCoordinateSpec")
public open class MavenCoordinateSpec(
  /**
   * Group of the coordinate.
   */
  public val group: String? = null,
  /**
   * Artifact name of the coordinate.
   */
  public val name: String? = null,
  /**
   * Classifier of the coordinate.
   */
  public val classifier: String? = null,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as MavenCoordinateSpec
    if (this.group != other.group) return false
    if (this.name != other.name) return false
    if (this.classifier != other.classifier) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + (this.group?.hashCode() ?: 0)
    result = 31 * result + (this.name?.hashCode() ?: 0)
    result = 31 * result + (this.classifier?.hashCode() ?: 0)
    return result
  }
}

/**
 * A Maven package named in an exclusion. A dependency is a [MavenPackage].
 */
@Serializable(with = MavenPackageSpec.Companion::class)
public class MavenPackageSpec(
  group: String? = null,
  name: String? = null,
  classifier: String? = null,
  /**
   * Version of the package; absent matches every version.
   */
  public val version: PackageVersion? = null,
  /**
   * The whole coordinate, in place of [group] and [name].
   */
  public val coordinate: String? = null,
) : MavenCoordinateSpec(group=group, name=name, classifier=classifier),
    MavenPackageDependency {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (!super.equals(other)) return false
    other as MavenPackageSpec
    if (this.version != other.version) return false
    if (this.coordinate != other.coordinate) return false
    return true
  }

  override fun hashCode(): Int {
    var result = super.hashCode()
    result = 31 * result + (this.version?.hashCode() ?: 0)
    result = 31 * result + (this.coordinate?.hashCode() ?: 0)
    return result
  }

  public companion object : KSerializer<MavenPackageSpec> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("elide.jvm.MavenPackageSpec") {
      element<String?>("group",isOptional=true)
      element<String?>("name",isOptional=true)
      element<String?>("classifier",isOptional=true)
      element<PackageVersion?>("version",isOptional=true)
      element<String?>("coordinate",isOptional=true)
    }

    override fun serialize(encoder: Encoder, `value`: MavenPackageSpec) {
      encoder.encodeStructure(descriptor) {
        encodeSerializableElement(descriptor,0,serializer<String?>(),value.group)
        encodeSerializableElement(descriptor,1,serializer<String?>(),value.name)
        encodeSerializableElement(descriptor,2,serializer<String?>(),value.classifier)
        encodeSerializableElement(descriptor,3,serializer<PackageVersion?>(),value.version)
        encodeSerializableElement(descriptor,4,serializer<String?>(),value.coordinate)
      }
    }

    override fun deserialize(decoder: Decoder): MavenPackageSpec = decoder.decodeStructure(descriptor) {
      var group: String? = null
      var name: String? = null
      var classifier: String? = null
      var version: PackageVersion? = null
      var coordinate: String? = null
      while (true) {
        when (val index = decodeElementIndex(descriptor)) {
          0 -> group=decodeSerializableElement(descriptor,0,serializer<String?>())
          1 -> name=decodeSerializableElement(descriptor,1,serializer<String?>())
          2 -> classifier=decodeSerializableElement(descriptor,2,serializer<String?>())
          3 -> version=decodeSerializableElement(descriptor,3,serializer<PackageVersion?>())
          4 -> coordinate=decodeSerializableElement(descriptor,4,serializer<String?>())
          CompositeDecoder.DECODE_DONE -> break
          else -> error("""Unexpected index: $index""")
        }
      }
      MavenPackageSpec(group,name,classifier,version,coordinate)
    }
  }
}

/**
 * Credentials of a repository to resolve from. A secret is named, never written: the variables
 * are read when Elide first sends that repository a request, and one that is unset fails naming it.
 */
@Serializable
@SerialName("elide.jvm.MavenRepositoryCredentials")
public data class MavenRepositoryCredentials(
  /**
   * Username, written out. Name it with [usernameEnv] instead when it is a secret.
   */
  public val username: String? = null,
  /**
   * Environment variable holding the username.
   */
  public val usernameEnv: String? = null,
  /**
   * Environment variable holding the password or token.
   */
  public val passwordEnv: String? = null,
  /**
   * NTLM domain; setting either NTLM field selects connection-bound NTLM authentication.
   */
  public val ntlmDomain: String? = null,
  /**
   * NTLM workstation name, when required by the repository.
   */
  public val ntlmWorkstation: String? = null,
)

/**
 * A Maven repository to resolve dependencies from.
 */
@Serializable
@SerialName("elide.jvm.MavenRepositorySpec")
public data class MavenRepositorySpec(
  /**
   * Descriptive name of the repository.
   */
  public val name: String? = null,
  /**
   * What the repository holds.
   */
  public val description: String? = null,
  /**
   * Credentials for this repository; they are sent to it and to no other origin.
   */
  public val credentials: MavenRepositoryCredentials = MavenRepositoryCredentials(),
  /**
   * URL where this repository can be accessed. It carries no credentials.
   */
  public val url: String,
  /**
   * Groups resolved from this repository. When any are declared the repository is asked for those
   * groups only, and those groups are requested from no repository that does not declare them,
   * default or not.
   */
  public val groups: List<String> = emptyList(),
) : MavenRepository

/**
 * Coordinate of a project as a library.
 */
@Serializable(with = MavenLibraryCoordinate.Companion::class)
public class MavenLibraryCoordinate(
  group: String? = null,
  name: String? = null,
  classifier: String? = null,
) : MavenCoordinateSpec(group=group, name=name, classifier=classifier) {
  public companion object : KSerializer<MavenLibraryCoordinate> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("elide.jvm.MavenLibraryCoordinate") {
      element<String?>("group",isOptional=true)
      element<String?>("name",isOptional=true)
      element<String?>("classifier",isOptional=true)
    }

    override fun serialize(encoder: Encoder, `value`: MavenLibraryCoordinate) {
      encoder.encodeStructure(descriptor) {
        encodeSerializableElement(descriptor,0,serializer<String?>(),value.group)
        encodeSerializableElement(descriptor,1,serializer<String?>(),value.name)
        encodeSerializableElement(descriptor,2,serializer<String?>(),value.classifier)
      }
    }

    override fun deserialize(decoder: Decoder): MavenLibraryCoordinate = decoder.decodeStructure(descriptor) {
      var group: String? = null
      var name: String? = null
      var classifier: String? = null
      while (true) {
        when (val index = decodeElementIndex(descriptor)) {
          0 -> group=decodeSerializableElement(descriptor,0,serializer<String?>())
          1 -> name=decodeSerializableElement(descriptor,1,serializer<String?>())
          2 -> classifier=decodeSerializableElement(descriptor,2,serializer<String?>())
          CompositeDecoder.DECODE_DONE -> break
          else -> error("""Unexpected index: $index""")
        }
      }
      MavenLibraryCoordinate(group,name,classifier)
    }
  }
}

/**
 * Resolution policy for the Maven graphs of a project: versions, repositories, exclusions and
 * substitutions. Nothing here adds a dependency.
 */
@Serializable
@SerialName("elide.jvm.MavenResolutionPolicy")
public data class MavenResolutionPolicy(
  /**
   * The exact version every graph of the project selects for a module, direct or transitive. A
   * declaration without a version takes it; one at another version is an error. A workspace
   * member sees the root's pins under its own and overrides them by key.
   */
  public val pins: Map<String, String> = emptyMap(),
  /**
   * BOMs, in no order. In every graph of the project a BOM versions the declarations of the
   * modules it lists that carry no version, and manages transitive requests for them by the
   * graph's selection rule; a pin and a declared version come first. A workspace member's BOMs
   * are its own and the root's.
   */
  public val boms: List<String> = emptyList(),
  /**
   * Maven coordinates left out of every graph of the project and off every classpath. A workspace
   * member's exclusions are its own: the root's do not reach it.
   */
  public val exclusions: List<MavenPackageDependency> = emptyList(),
  /**
   * Local files which stand in for Maven coordinates on every classpath that would carry them.
   *
   * The coordinate is resolved and downloaded as usual — its version, its place in the graph and
   * its transitive dependencies are unchanged — but the artifact handed to compiles, the runtime,
   * annotation processors and tests is the file named here. This is how a patched or stripped copy
   * of a published artifact is used without dropping the coordinate from the graph.
   *
   * A key of `group:artifact` matches every version; `group:artifact:version` matches one. A
   * value is `file:` and a path, resolved against the directory of the manifest declaring it, and
   * a workspace member sees its workspace root's substitutions under its own. A file produced by
   * the build needs the task that writes it ordered ahead of whatever reads the classpath.
   */
  public val substitutions: Map<String, String> = emptyMap(),
  /**
   * Maven repositories beside the defaults, by ID. A workspace member sees the root's repositories
   * under its own; the member's entry wins by ID.
   */
  public val repositories: Map<String, MavenRepository> = emptyMap(),
  /**
   * Whether to enable default repositories like Maven Central. Defaults to `true`. They are off
   * for a workspace member when either the root or the member turns them off.
   */
  public val enableDefaultRepositories: Boolean = true,
  /**
   * Whether a Kotlin Multiplatform library resolves to the JVM module its Gradle Module Metadata
   * names, read from the repository that served its POM. Defaults to `true`; `false` reads every
   * library from its POM alone, and `false` in a workspace root does so for every member.
   */
  public val gradleMetadata: Boolean = true,
  /**
   * Whether Maven resolution is hardened: artifacts download into the project's own repository and
   * are copied, the user's `~/.m2` is neither read nor written, and installs behave as under
   * `--frozen`. Defaults to `false`; on for a workspace member when either the root or the member
   * turns it on. `--no-hardened` turns it off for one command.
   */
  public val hardened: Boolean = false,
  /**
   * Path to the local Maven repository. A workspace member's wins over the root's.
   */
  public val localRepository: String? = null,
  /**
   * Which version wins an ordinary JVM library conflict: by default the nearest request, or the
   * highest requested version. Set this in a standalone project or workspace root, never a member.
   */
  public val versionSelection: MavenVersionSelection? = null,
)

/**
 * A Maven package built from values: a request of a `dependencies` listing, for a coordinate a
 * manifest computes instead of writing out.
 */
@Serializable
@SerialName("elide.jvm.MavenPackage")
public data class MavenPackage(
  /**
   * Group of the package.
   */
  public val group: String,
  /**
   * Artifact name of the package.
   */
  public val name: String,
  /**
   * Version; absent, a pin, the workspace root, a graph upstream or a BOM decides it.
   */
  public val version: String? = null,
  /**
   * Classifier of the artifact.
   */
  public val classifier: String? = null,
  /**
   * Packaging of the artifact; absent is `jar`.
   */
  public val packaging: String? = null,
) : StructuredRequest

/**
 * Recipe for Spring Boot starters: an entry of a `dependencies` listing.
 *
 * Starters follow the fixed convention `org.springframework.boot:spring-boot-starter-<name>`, so
 * only the simple name is declared here. Artifacts which do not follow it — `spring-boot-devtools`,
 * or anything in the `org.springframework` group — are declared as ordinary `maven:` entries.
 */
@Serializable
@SerialName("elide.jvm.SpringBoot")
public data class SpringBoot(
  /**
   * Spring Boot version. Starters are versioned by Spring Boot, not by Spring Framework.
   */
  public val version: PackageVersion,
  /**
   * Starters every run reaches.
   */
  public val starter: List<String> = emptyList(),
  /**
   * Starters host test runs reach.
   */
  public val testStarter: List<String> = emptyList(),
  /**
   * Expanded library coordinates; consumed by the manifest reader.
   */
  public val libraries: List<String>,
  /**
   * Expanded host-test coordinates; consumed by the manifest reader.
   */
  public val hostTestLibraries: List<String>,
) : DependencyRecipe

/**
 * Recipe for Micronaut core modules, all versioned with Micronaut Core (not the platform BOM),
 * and the matching annotation processor: an entry of a `dependencies` listing.
 */
@Serializable
@SerialName("elide.jvm.Micronaut")
public data class Micronaut(
  /**
   * Micronaut Core version.
   */
  public val version: PackageVersion,
  /**
   * Modules every run reaches, by the name after `micronaut-`.
   */
  public val modules: List<String> = emptyList(),
  /**
   * Modules host test runs reach, by the name after `micronaut-`.
   */
  public val testModules: List<String> = emptyList(),
  /**
   * Expanded library coordinates; consumed by the manifest reader.
   */
  public val libraries: List<String>,
  /**
   * Expanded host-test coordinates; consumed by the manifest reader.
   */
  public val hostTestLibraries: List<String>,
  /**
   * Expanded annotation processor coordinates; consumed by the manifest reader.
   */
  public val processors: List<String>,
) : DependencyRecipe

/**
 * Optional application configuration, rendered by Pkl without a framework-specific key allowlist.
 */
@Serializable
@SerialName("elide.jvm.MicronautConfiguration")
public data class MicronautConfiguration(
  /**
   * Rendered classpath resource. Elide supplies the matching Micronaut Jackson Core loader.
   */
  public val applicationJson: String,
)

/**
 * Settings of `jvm.features`: what Elide adds to JVM projects.
 */
@Serializable
@SerialName("elide.jvm.JvmFeatures")
public data class JvmFeatures(
  /**
   * Whether test source sets get JUnit without declaring it.
   */
  public val testing: Boolean = true,
  /**
   * Has no effect.
   */
  public val automodules: Boolean = true,
  /**
   * Provide GraalVM SDK APIs (`org.graalvm.nativeimage`, `word`, `collections`) at compile time.
   */
  public val graalvm: Boolean = false,
)

/**
 * Settings of `jvm.java`.
 */
@Serializable
@SerialName("elide.jvm.JavaLanguage")
public data class JavaLanguage(
  /**
   * Java release the sources are written for, as `javac --source` takes it.
   */
  public val source: JvmTargetLevel = JvmTargetLevel.Auto,
  /**
   * Java release to compile against and for, as `javac --release` takes it.
   */
  public val release: JvmTargetLevel = JvmTargetLevel.Auto,
  /**
   * Compiler, flags and Error Prone.
   */
  public val compiler: JavaCompiler = JavaCompiler(),
  /**
   * Java compiler settings for individual source sets, keyed by source set name; each layers over
   * the settings above for that source set alone.
   */
  public val sourceSets: Map<String, JavaSourceSetSettings> = emptyMap(),
  /**
   * Named C header groups; each is selected by one source set or explicitly by the CLI.
   */
  public val bindings: Map<String, JavaNativeBinding> = emptyMap(),
)

/**
 * Java compiler settings for one source set, layered over the project's `jvm.java` settings.
 */
@Serializable
@SerialName("elide.jvm.JavaSourceSetSettings")
public data class JavaSourceSetSettings(
  /**
   * The release version for this source set; `"auto"` keeps the project's `jvm.java.release`.
   */
  public val release: JvmTargetLevel = JvmTargetLevel.Auto,
  /**
   * Flags passed to the Java compiler after the project's `jvm.java.compiler.flags`.
   */
  public val flags: List<String> = emptyList(),
  /**
   * Named binding groups owned by this source set; dependents inherit their classes.
   */
  public val bindings: List<String> = emptyList(),
)

/**
 * Settings of the `jvm` block.
 */
@Serializable
@SerialName("elide.jvm.JvmSettings")
public data class JvmSettings(
  /**
   * Optional generated application.json; omit to supply configuration through resources.
   */
  public val micronaut: MicronautConfiguration? = null,
  /**
   * Main class of the project, which `elide run`, JARs, applications and native images start.
   */
  public val main: String? = null,
  /**
   * Java release compiled classes run on.
   */
  public val target: JvmTargetLevel = JvmTargetLevel.Auto,
  /**
   * Java home for external compilers and forked JVMs; absent takes Elide's own.
   */
  public val javaHome: String? = null,
  /**
   * Whether external JVM runs launch `bali` from `PATH` in place of `java`.
   */
  public val preferBali: Boolean = false,
  /**
   * What Elide adds to the project's classpaths.
   */
  public val features: JvmFeatures = JvmFeatures(),
  /**
   * Java releases, compiler and header bindings.
   */
  public val java: JavaLanguage = JavaLanguage(),
  /**
   * JVM flags for `elide run`, tests and start scripts, such as `-Xmx512m`.
   */
  public val flags: List<String> = emptyList(),
  /**
   * System properties (`-D<name>=<value>`), set wherever [flags] apply.
   */
  public val defs: Map<String, String> = emptyMap(),
  /**
   * Whether classes carry debug information (`-g`).
   */
  public val debug: Boolean = true,
)

/**
 * A Java release such as `21` or `25`, `1.8` or `1.9`, or `"auto"` for Elide's default.
 */
@Serializable
@SerialName("elide.jvm.JvmTargetLevel")
public sealed interface JvmTargetLevel {
  @Serializable
  @SerialName("elide.jvm.JvmTargetLevel.Latest")
  public data object Latest : JvmTargetLevel

  @Serializable
  @SerialName("elide.jvm.JvmTargetLevel.Stable")
  public data object Stable : JvmTargetLevel

  @Serializable
  @SerialName("elide.jvm.JvmTargetLevel.Auto")
  public data object Auto : JvmTargetLevel

  @Serializable(with = OfFloat.Companion::class)
  @JvmInline
  public value class OfFloat(
    public val `value`: Double,
  ) : JvmTargetLevel {
    public companion object : KSerializer<OfFloat> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.jvm.JvmTargetLevel.OfFloat") {
        element<Double>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfFloat) {
        encoder.encodeStructure(descriptor) {
          encodeDoubleElement(descriptor,0,value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfFloat = decoder.decodeStructure(descriptor) {
        var value: Double? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeDoubleElement(descriptor,0)
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfFloat(value!!)
      }
    }
  }

  @Serializable(with = OfInt.Companion::class)
  @JvmInline
  public value class OfInt(
    public val `value`: Long,
  ) : JvmTargetLevel {
    public companion object : KSerializer<OfInt> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.jvm.JvmTargetLevel.OfInt") {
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
}

/**
 * Java release code is compiled for; see [JvmTargetLevel].
 */
public typealias JvmTarget = JvmTargetLevel

/**
 * Group of a Maven coordinate, such as `com.google.guava`.
 */
public typealias MavenGroup = String

/**
 * Artifact name of a Maven coordinate, such as `guava`.
 */
public typealias MavenModule = String

/**
 * A Maven coordinate, such as `com.google.guava:guava:33.4.8-jre`.
 *
 * Accepts `group:artifact`, `group:artifact:version`, the Gradle 4-part
 * `group:artifact:version:classifier`, and the Aether 5-part
 * `group:artifact:extension:classifier:version` (2–5 colon-separated segments).
 */
public typealias MavenCoordinate = String

/**
 * A module as `group:artifact`: a pin on it covers every classifier and packaging type.
 */
public typealias MavenResolutionModule = String

/**
 * An exact Maven version, not a range or a dynamic selector.
 */
public typealias MavenResolutionVersion = String

/**
 * A BOM as `group:artifact:version`, at an exact version.
 */
public typealias MavenBomCoordinate = String

/**
 * Simple name of a Spring Boot starter — the segment following `spring-boot-starter-`.
 */
public typealias SpringStarterName = String

/**
 * Attributes commonly set in a JAR's manifest.
 */
@Serializable
@SerialName("elide.jvm.StandardManifestKey")
public enum class StandardManifestKey {
  @SerialName("Implementation-Title")
  Implementation_Title,
  @SerialName("Implementation-Version")
  Implementation_Version,
  @SerialName("Implementation-Vendor")
  Implementation_Vendor,
  @SerialName("Implementation-URL")
  Implementation_URL,
  @SerialName("Implementation-Description")
  Implementation_Description,
  @SerialName("Implementation-Build-Id")
  Implementation_Build_Id,
  @SerialName("Implementation-Build-Time")
  Implementation_Build_Time,
  @SerialName("Implementation-Build-Host")
  Implementation_Build_Host,
  @SerialName("Implementation-Build-User")
  Implementation_Build_User,
  @SerialName("Class-Path")
  Class_Path,
  @SerialName("Main-Class")
  Main_Class,
  @SerialName("Bundle-SymbolicName")
  Bundle_SymbolicName,
  @SerialName("Bundle-Version")
  Bundle_Version,
}

/**
 * Name of an attribute in a JAR's manifest, such as `Implementation-Vendor`.
 */
public typealias JarManifestKey = String

/**
 * Value of an attribute in a JAR's manifest.
 */
public typealias JarManifestValue = String

/**
 * Fully qualified name of a class, such as `com.example.Main`.
 */
public typealias JvmClass = String

/**
 * Which tool generates a [JavadocJar]'s documentation.
 *
 * - `auto`: Dokka when the documented sources include Kotlin, `javadoc` otherwise.
 * - `javadoc`: the JDK's `javadoc`, which documents only the Java sources.
 * - `dokka`: Dokka, which documents Kotlin and Java alike.
 */
@Serializable
@SerialName("elide.jvm.JavadocGenerator")
public enum class JavadocGenerator {
  @SerialName("auto")
  Auto,
  @SerialName("javadoc")
  Javadoc,
  @SerialName("dokka")
  Dokka,
}

/**
 * Doclet that renders the documentation when `javadoc` generates it.
 *
 * - `elide`: Elide's doclet: searchable HTML with a Markdown twin of each page, `llms.txt` and a
 *   JSON model of the API.
 * - `standard`: the JDK's standard doclet.
 */
@Serializable
@SerialName("elide.jvm.JavadocDoclet")
public enum class JavadocDoclet {
  @SerialName("elide")
  Elide,
  @SerialName("standard")
  Standard,
}

/**
 * Archive formats a JVM application distribution can be packaged as.
 */
@Serializable
@SerialName("elide.jvm.ApplicationArchive")
public enum class ApplicationArchive {
  @SerialName("zip")
  Zip,
  @SerialName("tar")
  Tar,
}

/**
 * Name of an application distribution: a file name that also names a directory, so the two
 * relative path names are out — the build wipes and rewrites the directory it resolves to.
 */
public typealias ApplicationName = String

/**
 * A directory within a distribution: `/`-separated segments, none of them `.` or `..`, and never
 * absolute, so what it names stays inside the tree the archives carry.
 */
public typealias DistributionDirectory = String

/**
 * Name of an environment variable.
 */
public typealias EnvironmentVariable = String

/**
 * A Maven group a repository serves: a group name, which matches that group alone, or a name
 * ending in `.*`, which matches the named group and every group beneath it.
 */
public typealias MavenRepositoryGroup = String

/**
 * Maven packages can be specified structurally, as coordinate strings, as local JAR paths, or as
 * artifacts of another project of the same workspace.
 */
@Serializable
@SerialName("elide.jvm.MavenPackageDependency")
public sealed interface MavenPackageDependency {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : MavenPackageDependency {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.jvm.MavenPackageDependency.OfString") {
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
  ) : MavenPackageDependency {
    public companion object : KSerializer<OfProjectArtifact> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.jvm.MavenPackageDependency.OfProjectArtifact") {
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
 * A Maven repository: its URL, or a [MavenRepositorySpec] with groups or credentials.
 */
@Serializable
@SerialName("elide.jvm.MavenRepository")
public sealed interface MavenRepository {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : MavenRepository {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.jvm.MavenRepository.OfString") {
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
 * The local file standing in for a Maven coordinate: `file:` and a path.
 */
public typealias MavenSubstitutionFile = String

/**
 * Conflict rule for ordinary JVM libraries when nothing fixes the version.
 */
@Serializable
@SerialName("elide.jvm.MavenVersionSelection")
public enum class MavenVersionSelection {
  @SerialName("nearest-wins")
  Nearest_wins,
  @SerialName("highest-wins")
  Highest_wins,
}
