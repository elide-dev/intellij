@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.ios

import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.artifacts.ArtifactInput
import dev.elide.tooling.manifest.dependencies.PlatformPackage
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.emptyList
import kotlin.collections.listOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Simulator `elide run` and `elide test` create and boot for this project.
 */
@Serializable
@SerialName("elide.ios.IosSimulator")
public data class IosSimulator(
  /**
   * Name of the simulator; absent takes `elide-<project name>`.
   */
  public val name: String? = null,
  /**
   * Device type the simulator is created as (`iphone-17-pro`); absent takes the runtime's first iPhone.
   */
  public val deviceType: String? = null,
  /**
   * Runtime the simulator is created with, by version (`26.5`), name (`iOS 26.5`) or identifier;
   * absent takes the newest installed iOS runtime.
   */
  public val runtime: String? = null,
)

/**
 * Settings of a project whose iOS sources are Swift.
 */
@Serializable
@SerialName("elide.ios.SwiftSettings")
public data class SwiftSettings(
  /**
   * Extra arguments passed to `swiftc` in every compilation, before the sources (`-swift-version`,
   * `6`, `-strict-concurrency=complete`, `-DFLAG`).
   */
  public val compilerArgs: List<String> = emptyList(),
)

/**
 * Settings shared by every iOS artifact of this project.
 */
@Serializable
@SerialName("elide.ios.IosSettings")
public data class IosSettings(
  /**
   * Bundle identifier of the project's application when it declares none of its own.
   */
  public val bundleId: String? = null,
  /**
   * Oldest iOS release the application runs on (`MinimumOSVersion`); Elide builds for 15.0 and
   * later, from Kotlin and from Swift.
   */
  public val deploymentTarget: String = "15.0",
  /**
   * Name shown under the application's icon (`CFBundleDisplayName`); absent takes the project's
   * name.
   */
  public val displayName: String? = null,
  /**
   * Device families the application runs on (`UIDeviceFamily`).
   */
  public val families: List<IosFamily> = listOf(IosFamily.Iphone, IosFamily.Ipad),
  /**
   * Interface orientations the application supports on iPhone (`UISupportedInterfaceOrientations`);
   * on iPad every orientation is supported.
   */
  public val orientations:
      List<IosOrientation> = listOf(IosOrientation.Portrait, IosOrientation.LandscapeLeft, IosOrientation.LandscapeRight),
  /**
   * Simulator the run and test commands create and boot.
   */
  public val simulator: IosSimulator = IosSimulator(),
  /**
   * Swift compiler settings, applied when this project's iOS sources are Swift.
   */
  public val swift: SwiftSettings = SwiftSettings(),
)

/**
 * A Swift package (SwiftPM) Swift imports (`Ios.swiftPackage(url, products)`), written as an entry of
 * the project's `dependencies` listing or of an iOS source set holding Swift: resolved and built
 * for the build's target by Xcode, pinned by the `Package.resolved` the first build writes beside
 * `elide.pkl`, and linked into each app. Xcode builds one package graph per project, so every Swift
 * link of the project links its packages; a source set's packages also reach the other projects
 * whose Swift links an `Ios.SwiftLibrary` compiling that set. Exactly one of [from], [exact],
 * [branch] and [revision] says which version. It is never a member of a group.
 */
@Serializable
@SerialName("elide.ios.SwiftPackage")
public data class SwiftPackage(
  /**
   * Git URL of the package.
   */
  public val url: String,
  /**
   * Lowest version accepted, up to the next major one.
   */
  public val from: String? = null,
  /**
   * The one version accepted.
   */
  public val exact: String? = null,
  /**
   * Branch followed.
   */
  public val branch: String? = null,
  /**
   * Commit used.
   */
  public val revision: String? = null,
  /**
   * Products of the package the Swift imports (`import <product>`).
   */
  public val products: List<String>,
) : PlatformPackage

/**
 * Fields shared by every iOS artifact built from this project's sources.
 */
public interface IosTarget : Artifact {
  /**
   * Source sets compiled into the artifact; empty takes every non-test iOS source set. Only the
   * artifact's own language is compiled from them: Kotlin beside an app's Swift is a
   * `Kotlin.Framework`'s to compile.
   */
  public val sources: List<String>

  /**
   * `Kotlin.Framework` and [SwiftLibrary] products the artifact's Swift imports and links: an
   * artifact key of this project, or `project("member").artifact("key")`.
   */
  public val links: List<ArtifactInput>
}

/**
 * How a release build of an application (`elide build --release`) is signed.
 *
 * No secret is declared here: the identity's private key stays in the keychain `codesign` reads.
 */
@Serializable
@SerialName("elide.ios.IosSigning")
public data class IosSigning(
  /**
   * Signing identity in the keychain search list: a certificate's common name
   * (`Apple Distribution: Example Inc (ABCDE12345)`) or its SHA-1 fingerprint.
   */
  public val identity: String,
  /**
   * Provisioning profile (`.mobileprovision`) embedded in the application, relative to the project root.
   */
  public val profile: String,
  /**
   * Entitlements property list the application declares, relative to the project root. The
   * application identifier, team identifier and `get-task-allow` always come from [profile].
   */
  public val entitlements: String? = null,
)

/**
 * An iOS application: a simulator `.app` bundle signed ad hoc, or under `elide build --release` a
 * device `.ipa`.
 */
@Serializable
@SerialName("elide.ios.IosApp")
public data class IosApp(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Source sets compiled into the artifact; empty takes every non-test iOS source set. Only the
   * artifact's own language is compiled from them: Kotlin beside an app's Swift is a
   * `Kotlin.Framework`'s to compile.
   */
  override val sources: List<String> = emptyList(),
  /**
   * `Kotlin.Framework` and [SwiftLibrary] products the artifact's Swift imports and links: an
   * artifact key of this project, or `project("member").artifact("key")`.
   */
  override val links: List<ArtifactInput> = emptyList(),
  /**
   * File name of the published artifact without its extension; absent takes the artifact's name.
   */
  public val name: String? = null,
  /**
   * Identifier the application is installed under (`CFBundleIdentifier`); absent takes
   * `ios.bundleId`.
   */
  public val bundleId: String? = null,
  /**
   * A `Kotlin.NativeExecutable` bundled as the app's executable, in place of compiling one.
   */
  public val executable: ArtifactInput? = null,
  /**
   * User-visible version (`CFBundleShortVersionString`).
   */
  public val version: String = "1.0",
  /**
   * Build number (`CFBundleVersion`).
   */
  public val build: String = "1",
  /**
   * Property list merged key by key over the generated `Info.plist`; absent takes
   * `src/iosMain/Info.plist` or `src/main/Info.plist` when one exists.
   */
  public val infoPlist: String? = null,
  /**
   * Asset catalogs (`.xcassets` directories) compiled with `actool`; empty takes every
   * `*.xcassets` directory directly inside `src/iosMain` and `src/main`.
   */
  public val assets: List<String> = emptyList(),
  /**
   * Name of the app icon set in [assets].
   */
  public val appIcon: String = "AppIcon",
  /**
   * Extra arguments passed to the linker.
   */
  public val linkArgs: List<String> = emptyList(),
  /**
   * Signing of a release build. Absent, a release build is published without a distribution
   * signature; a simulator build is always signed ad hoc.
   */
  public val signing: IosSigning? = null,
) : IosTarget

/**
 * A Swift static library and its `.swiftmodule`, which Swift artifacts name in [IosTarget.links]:
 * linked into its consumers, never embedded or signed.
 */
@Serializable
@SerialName("elide.ios.SwiftLibrary")
public data class SwiftLibrary(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Source sets compiled into the artifact; empty takes every non-test iOS source set. Only the
   * artifact's own language is compiled from them: Kotlin beside an app's Swift is a
   * `Kotlin.Framework`'s to compile.
   */
  override val sources: List<String> = emptyList(),
  /**
   * `Kotlin.Framework` and [SwiftLibrary] products the artifact's Swift imports and links: an
   * artifact key of this project, or `project("member").artifact("key")`.
   */
  override val links: List<ArtifactInput> = emptyList(),
  /**
   * Module Swift imports; absent takes the artifact's name, which must then be a valid module name.
   */
  public val moduleName: String? = null,
) : IosTarget

/**
 * Identifier an application is installed under (`CFBundleIdentifier`): two or more dot-separated
 * segments of letters, digits and `-`.
 */
public typealias IosBundleId = String

/**
 * An iOS version, as `MinimumOSVersion` takes it: `15`, `15.0` or `15.0.1`.
 */
public typealias IosVersion = String

/**
 * A device family an application runs on (`UIDeviceFamily`).
 */
@Serializable
@SerialName("elide.ios.IosFamily")
public enum class IosFamily {
  @SerialName("iphone")
  Iphone,
  @SerialName("ipad")
  Ipad,
}

/**
 * An interface orientation an application supports (`UISupportedInterfaceOrientations`).
 */
@Serializable
@SerialName("elide.ios.IosOrientation")
public enum class IosOrientation {
  @SerialName("portrait")
  Portrait,
  @SerialName("portraitUpsideDown")
  PortraitUpsideDown,
  @SerialName("landscapeLeft")
  LandscapeLeft,
  @SerialName("landscapeRight")
  LandscapeRight,
}

/**
 * A simulator device type in standard form: Apple's name for it lowercased, every run of other
 * characters one `-` (`iphone-17-pro`, `iphone-17e`, `iphone-air`, `ipad-pro-13-inch-m5`).
 */
public typealias IosSimulatorDeviceType = String
