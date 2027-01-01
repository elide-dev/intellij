@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.project

import dev.elide.tooling.manifest.android.AndroidSettings
import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.coverage.CoverageSettings
import dev.elide.tooling.manifest.dependencies.DependencyEntry
import dev.elide.tooling.manifest.dev.DevSettings
import dev.elide.tooling.manifest.engine.EngineSettings
import dev.elide.tooling.manifest.flags.FlagsSettings
import dev.elide.tooling.manifest.ios.IosSettings
import dev.elide.tooling.manifest.javascript.JavaScriptSettings
import dev.elide.tooling.manifest.javascript.NpmResolutionPolicy
import dev.elide.tooling.manifest.jvm.JvmSettings
import dev.elide.tooling.manifest.jvm.MavenResolutionPolicy
import dev.elide.tooling.manifest.kotlin.KotlinSettings
import dev.elide.tooling.manifest.nativeimage.NativeImageSettings
import dev.elide.tooling.manifest.opentelemetry.OpenTelemetrySettings
import dev.elide.tooling.manifest.publishing.PublishingSettings
import dev.elide.tooling.manifest.python.PythonSettings
import dev.elide.tooling.manifest.sources.SourceSet
import dev.elide.tooling.manifest.testing.Testing
import dev.elide.tooling.manifest.toolchain.ToolSpec
import dev.elide.tooling.manifest.web.WebSettings
import kotlin.Any
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.emptyList
import kotlin.collections.emptyMap
import kotlin.jvm.JvmInline
import kotlinx.serialization.Contextual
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
 * The project manifest. An `elide.pkl` amends this module; the others are imported beside it.
 *
 * ```
 * amends "elide:project.pkl"
 *
 * import "elide:jvm.pkl" as Jvm
 *
 * name = "shop"
 * dependencies { "maven:com.google.code.gson:gson:2.13.1" }
 * artifacts { ["jar"] = Jvm.jar() }
 * ```
 */
@Serializable
@SerialName("elide.project.Project")
public data class ProjectModule(
  /**
   * Name of the project; artifacts, packages and sibling projects refer to it.
   */
  public val name: String? = null,
  /**
   * Version of the project, which packages and archives carry.
   */
  public val version: String? = null,
  /**
   * What the project is, written into the packages it publishes.
   */
  public val description: String? = null,
  /**
   * Files `elide run` runs when it is given none, relative to the project root.
   */
  public val entrypoint: List<String>? = null,
  /**
   * Shell commands by name, which `elide run <name>` runs.
   */
  public val scripts: Map<String, String> = emptyMap(),
  /**
   * Build extensions loaded when this project's build is configured.
   *
   * Each entry names a JavaScript or TypeScript module whose default export is called with the
   * build's extension API, or a `.elx` package carrying one. The tasks it declares join the
   * project's task graph alongside Elide's own.
   *
   * An entry is a [BuildExtensionSource]: a `file:` path relative to the project root — which it
   * may not resolve outside of, nor outside the workspace root when this project is a member — or
   * a source Elide fetches and caches: a `url:`, an `npm:` package or a `maven:` artifact.
   *
   * An entry that takes settings is amended in place; the settings reach that extension alone. A
   * fetched entry may also pin the digest of the bytes it expects ([ExtensionSpec.integrity]).
   *
   * Settings an extension types as a Pkl class are written against a copy of its module kept in the
   * project: a manifest imports local files, the Pkl standard library and Elide's own schema, never
   * a `package://` or other network URI.
   *
   * ```
   * import "tools/Codegen.pkl"
   *
   * extensions {
   *   "file:tools/lint.ts"
   *   "file:tools/codegen.js"
   *   "file:tools/checks.elx"
   *   "npm:@acme/build-tasks@1.4.0"
   *   "maven:com.acme:build-tasks:1.4.0"
   *   "url:https://downloads.example.com/protoc-tasks-1.4.0.elx"
   *   new {
   *     from = "file:tools/protoc.ts"
   *     config {
   *       version = "25.1"
   *       plugins = new Listing { "grpc" }
   *     }
   *   }
   *   new {
   *     from = "npm:@acme/codegen@2.0.1"
   *     config = new Codegen.Settings { target = "es2022" }
   *   }
   *   new {
   *     from = "url:https://downloads.example.com/codegen-2.0.1.elx"
   *     integrity = "sha256-47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU="
   *   }
   * }
   * ```
   */
  public val extensions: List<BuildExtension> = emptyList(),
  /**
   * What the project depends on: one listing, the same a source set writes in its own
   * `dependencies`. An entry is one of:
   *
   * - a tagged string: `"maven:group:artifact:version"`, `"file:libs/x.jar"`,
   *   `"url:https://host/libs/x.jar"`, `"github:owner/repo#v1.2.3"`, `"npm:name@range"` or
   *   `"pypi:requirement"`;
   * - a `Jvm.MavenPackage`, a Maven coordinate built from values;
   * - a `project("…")` reference to what another project of the same workspace builds;
   * - a helper call of `elide:dependencies.pkl`, `deps.compileOnly(…)`, whose requests share a use
   *   (`deps.modulePath`, `deps.compileOnly`, `deps.runtimeOnly`, `deps.annotationProcessor`,
   *   `deps.kotlinCompilerPlugin`, `deps.rewriteRecipe`, `deps.npmDev`, `deps.pythonExtra("name", …)`) and a
   *   selection of the runs they reach (`deps.hostTests`, `deps.instrumentedTests`,
   *   `deps.nativeCompilations`, `deps.tests`);
   * - a recipe: `Jvm.SpringBoot`, `Jvm.Micronaut`, or an Android one (`Android.androidx(…)`);
   * - an `Ios.SwiftPackage`: a Swift package Xcode resolves, in a project declaring `ios`. On the
   *   project's listing or an iOS source set's holding Swift, never in a group.
   *
   * A project-owned entry reaches every source set of the project, narrowed by its selection.
   *
   * ```
   * import "elide:dependencies.pkl" as deps
   *
   * dependencies {
   *   "maven:org.slf4j:slf4j-api:2.0.17"
   *   "npm:marked@^15"
   *   deps.hostTests("maven:org.assertj:assertj-core:3.27.3")
   *   deps.hostTests.runtimeOnly("maven:org.junit.platform:junit-platform-launcher:1.13.4")
   * }
   * ```
   */
  public val dependencies: List<DependencyEntry> = emptyList(),
  /**
   * How dependencies resolve: policy, never a dependency.
   */
  public val dependencyResolution: DependencyResolution = DependencyResolution(),
  /**
   * JVM settings: main class, Java release, flags and compiler.
   */
  public val jvm: JvmSettings? = null,
  /**
   * Kotlin settings: language version, compiler options, features and toolchain.
   *
   * An Android project (one declaring [android]) defaults `kotlinx`, `defaultPlugins` and `reflection`
   * off: whatever they put on the runtime classpath is dexed into the app, and none of it is something
   * an Android app is assumed to use. Declaring a feature turns it back on. It turns `parcelize` on,
   * and defaults `compilerOptions.jvmTarget` to 17, the bytecode level `d8` and the Android Gradle
   * Plugin expect.
   *
   * An iOS project (one declaring [ios] and not [android]) defaults `kotlinx`, `defaultPlugins` and
   * `reflection` off the same way: Kotlin/Native compiles none of them.
   */
  public val kotlin: KotlinSettings?,
  /**
   * JavaScript language settings.
   */
  public val javascript: JavaScriptSettings? = null,
  /**
   * Python language settings: editor and type-checker stubs.
   */
  public val python: PythonSettings = PythonSettings(),
  /**
   * Android settings: SDK, namespace, API levels and devices.
   */
  public val android: AndroidSettings? = null,
  /**
   * iOS settings: bundle identifier, deployment target and simulator.
   */
  public val ios: IosSettings? = null,
  /**
   * Reachability metadata every native image of the project takes unless its own `options` set it.
   */
  public val nativeImage: NativeImageSettings? = null,
  /**
   * How many application contexts a server starts.
   */
  public val engine: EngineSettings? = null,
  /**
   * OpenTelemetry traces, metrics, logs, and profiles; off unless destinations are configured here or in the
   * environment.
   */
  public val opentelemetry: OpenTelemetrySettings? = null,
  /**
   * Feature-flag settings. Flags themselves live in `flags.pcf`.
   */
  public val flags: FlagsSettings? = null,
  /**
   * Top-level project sources definition.
   *
   * Left empty, a project's source sets are the ones its layout implies: `src/main` (or `src`) as
   * `main`, `src/test` (or `test`) as `test`, with `src/<name>/<language>` roots and
   * `src/<name>/resources` honored when present. Declaring a name here replaces the convention for
   * that name; see `elide:sources.pkl`.
   */
  public val sources: Map<String, SourceSet> = emptyMap(),
  /**
   * Where the source is hosted, the project's MCP server and editor types.
   */
  public val dev: DevSettings = DevSettings(),
  /**
   * This project's toolchain: the Elide versions it accepts and the tools Elide downloads, verifies and links
   * for it, in the order their directories are put on `PATH`.
   *
   * `["elide"]` is a version or range the running Elide must satisfy; a build under any other fails. Every
   * other entry is a managed tool at one exact version. Builds, `elide install` and `elide toolchain install`
   * install them, and the digests of what was downloaded are pinned in the lockfile. Build extensions, JVM
   * tasks, project scripts and `elide toolchain exec` see them on `PATH`, with their `env` and the project's
   * `JAVA_HOME`.
   *
   * `java` is a JDK release, Temurin by default (`21.0.5+11`) or another distribution named before the version
   * (`oracle-`, `graalvm-`, `graalvm-community-`, `openjdk-`, `zulu-`, as in `zulu-21.0.5`), or `"bundled"` (the
   * default: the JDK Elide ships) or `"system"` (the environment's `JAVA_HOME`); it is the JDK Elide's JVM tasks
   * use. `rust` is installed by `rustup`. Workspace members inherit the root's tools; a member's entry wins by name.
   *
   * ```
   * toolchain {
   *   ["elide"] = ">=1.6.0"
   *   ["node"] = "24.11.0"
   *   ["bun"] = "1.3.0"
   *   ["java"] = "21.0.5+11"            // Temurin; "zulu-21.0.5"; or "system" / "bundled"
   *   ["rust"] { version = "nightly-2026-10-09"; components { "rust-src" }; targets { "x86_64-unknown-linux-musl" } }
   *   ["github:rhysd/actionlint"] = "1.7.12"
   *   ["github:elide-dev/elide"] { version = "1.6.4+20261116"; tag = "1.6.4+20261116" }
   *   ["protoc"] {
   *     version = "25.1"
   *     platforms {
   *       ["macos-arm64"] { url = "https://example.com/protoc-25.1-osx-aarch_64.zip" }
   *       ["linux-amd64"] { url = "https://example.com/protoc-25.1-linux-x86_64.zip"; integrity = "sha256-…" }
   *     }
   *   }
   * }
   * ```
   */
  public val toolchain: Map<String, ToolSpec> = emptyMap(),
  /**
   * What the project builds, by name: JARs, applications, images, sites and archives.
   */
  public val artifacts: Map<String, Artifact> = emptyMap(),
  /**
   * How `elide publish` publishes this project's artifacts.
   */
  public val publishing: PublishingSettings = PublishingSettings(),
  /**
   * CSS, HTML and browser settings of the sites and bundles this project builds.
   */
  public val web: WebSettings? = WebSettings(),
  /**
   * Test reports, and containers the tests share.
   */
  public val testing: Testing = Testing(),
  /**
   * Coverage settings for this project, applied to whichever tasks `coverage.scope` names.
   */
  public val coverage: CoverageSettings = CoverageSettings(),
  /**
   * Workspace settings for this project, when it is the root of a multi-project workspace.
   */
  public val workspace: WorkspaceSettings = WorkspaceSettings(),
)

/**
 * A build extension declared together with the settings it reads.
 */
@Serializable
@SerialName("elide.project.ExtensionSpec")
public data class ExtensionSpec(
  /**
   * Where the extension module or archive comes from: a `file:` path relative to the project
   * root, or a `url:`, `npm:` or `maven:` source Elide fetches. A `file:` path may not resolve
   * outside the project root, or outside the workspace root when this project is a workspace
   * member.
   */
  public val from: String,
  /**
   * Digest the fetched bytes must match, spelled as Subresource Integrity: `sha256-<base64>` or
   * `sha512-<base64>`.
   *
   * An extension is code the build runs, and a URL is trusted on TLS and its host alone; a pin
   * is what makes the bytes reproducible. It is checked before a download is cached and again on
   * every cache hit, so neither the server nor the workspace's shared cache can change what runs.
   * A digest an npm or Maven registry publishes is checked as well, never instead of this one.
   *
   * Only a fetched source can be pinned.
   */
  public val integrity: String? = null,
  /**
   * Registry an `npm:` extension is fetched from; absent takes Elide's `npm.pkg.st` proxy, or
   * `ELIDE_PKGST_NPM_ENDPOINT` when set.
   */
  public val registry: String? = null,
  /**
   * Settings for this extension, carried through the manifest unchanged; the extension reads
   * this block as `ctx.config`.
   */
  public val config: Map<String, @Contextual Any?> = emptyMap(),
) : BuildExtension

/**
 * Resolution policy by provider.
 */
@Serializable
@SerialName("elide.project.DependencyResolution")
public data class DependencyResolution(
  /**
   * Versions, repositories, exclusions and substitutions for Maven graphs.
   */
  public val maven: MavenResolutionPolicy = MavenResolutionPolicy(),
  /**
   * Minimum release age of the npm packages an install selects.
   */
  public val npm: NpmResolutionPolicy = NpmResolutionPolicy(),
)

/**
 * Workspace settings: the member projects this project is the root of.
 */
@Serializable
@SerialName("elide.project.WorkspaceSettings")
public data class WorkspaceSettings(
  /**
   * Directories of member projects, relative to this manifest's directory; each holds its own `elide.pkl`.
   */
  public val members: List<String> = emptyList(),
)

/**
 * Name `elide run <name>` runs a script by.
 */
public typealias ScriptName = String

/**
 * Files `elide run` runs when it is given none.
 */
public typealias Entrypoint = List<String>

/**
 * A language, by the name of its feature set.
 */
@Serializable
@SerialName("elide.project.FeatureSet")
public enum class FeatureSet {
  @SerialName("kotlin")
  Kotlin,
  @SerialName("java")
  Java,
  @SerialName("js")
  Js,
}

/**
 * Shell command a script runs.
 */
public typealias ScriptValue = String

/**
 * Where a build extension comes from: a tagged string, as a dependency request is written.
 *
 * - `file:tools/tasks.ts` names a JavaScript or TypeScript module whose default export declares
 *   build tasks, or a `.elx` package carrying one, by a path relative to the project root.
 * - `url:https://…/tasks.elx` downloads the file the URL names.
 * - `npm:@scope/tasks@1.2.3` resolves a package tarball through the npm registry.
 * - `maven:group:artifact:1.2.3` resolves one artifact against the repositories of
 *   `dependencyResolution.maven`, with the usual `[:packaging[:classifier]]` in between.
 *
 * The tag is the text before the first colon, in lowercase exactly. A fetched source names one
 * exact release; ranges, dist-tags and `-SNAPSHOT` are rejected.
 */
public typealias BuildExtensionSource = String

/**
 * An extension declaration: a bare source, or a source carrying that extension's configuration.
 */
@Serializable
@SerialName("elide.project.BuildExtension")
public sealed interface BuildExtension {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : BuildExtension {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.project.BuildExtension.OfString") {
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
 * Represents a major version of the Elide project manifest format, used to indicate breaking changes.
 */
public typealias ManifestVersion = Long
