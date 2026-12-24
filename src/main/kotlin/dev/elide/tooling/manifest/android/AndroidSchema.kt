@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.android

import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.dependencies.DependencyRecipe
import kotlin.Boolean
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.emptyList
import kotlin.collections.emptyMap
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Virtual device the emulator tasks create and boot.
 */
@Serializable
@SerialName("elide.android.AndroidDevice")
public data class AndroidDevice(
  /**
   * Name of the AVD to create and boot; absent takes the project's name (`elide-android` when the
   * project has none), or `<project>-<name>` for a device in [AndroidSettings.devices], with any
   * character `avdmanager` refuses replaced by `_`.
   */
  public val name: String? = null,
  /**
   * API level of the system image the AVD is cut from; absent takes [AndroidSettings.compileSdk].
   * Ignored when [systemImage] is declared.
   */
  public val api: Long? = null,
  /**
   * System image the AVD is cut from, in `sdkmanager` package form; absent takes an image already
   * installed for [api], else derives `system-images;android-<api>;default;<abi>` from the host
   * architecture.
   */
  public val systemImage: String? = null,
  /**
   * ABI of the derived system image; absent takes the host's (`arm64-v8a` on Apple silicon and
   * ARM Linux, `x86_64` elsewhere). Ignored when [systemImage] is declared.
   */
  public val abi: AndroidAbi? = null,
  /**
   * Device profile the AVD is cut from, as `avdmanager list device` names it.
   */
  public val deviceProfile: String = "pixel_6",
)

/**
 * Fields shared by the components an application declares.
 */
public interface AndroidComponent {
  /**
   * `android:exported`: whether other applications may start or bind the component. Absent writes
   * no attribute, which Android 12 and later refuse for a component with an intent filter.
   */
  public val exported: Boolean?

  /**
   * `android:permission` a caller must hold to start or bind the component.
   */
  public val permission: String?
}

/**
 * An `<activity>`.
 */
@Serializable
@SerialName("elide.android.AndroidActivity")
public data class AndroidActivity(
  /**
   * `android:exported`: whether other applications may start or bind the component. Absent writes
   * no attribute, which Android 12 and later refuse for a component with an intent filter.
   */
  override val exported: Boolean? = null,
  /**
   * `android:permission` a caller must hold to start or bind the component.
   */
  override val permission: String? = null,
  /**
   * Whether the activity is the application's entry in the launcher: it gains the `MAIN`/`LAUNCHER`
   * intent filter, and is exported unless [exported] says otherwise.
   */
  public val launcher: Boolean = false,
  /**
   * `android:label`, a literal or a `@string/…` reference.
   */
  public val label: String? = null,
  /**
   * `android:theme`, a `@style/…` reference.
   */
  public val theme: String? = null,
) : AndroidComponent

/**
 * A `<service>`.
 */
@Serializable
@SerialName("elide.android.AndroidService")
public data class AndroidService(
  /**
   * `android:exported`: whether other applications may start or bind the component. Absent writes
   * no attribute, which Android 12 and later refuse for a component with an intent filter.
   */
  override val exported: Boolean? = null,
  /**
   * `android:permission` a caller must hold to start or bind the component.
   */
  override val permission: String? = null,
  /**
   * `android:foregroundServiceType`, `|`-separated as the attribute is written (`dataSync|location`).
   */
  public val foregroundServiceType: String? = null,
) : AndroidComponent

/**
 * A `<receiver>`.
 */
@Serializable
@SerialName("elide.android.AndroidReceiver")
public data class AndroidReceiver(
  /**
   * `android:exported`: whether other applications may start or bind the component. Absent writes
   * no attribute, which Android 12 and later refuse for a component with an intent filter.
   */
  override val exported: Boolean? = null,
  /**
   * `android:permission` a caller must hold to start or bind the component.
   */
  override val permission: String? = null,
  /**
   * Broadcast actions its intent filter accepts; empty declares no intent filter.
   */
  public val actions: List<String> = emptyList(),
) : AndroidComponent

/**
 * A `<provider>`.
 */
@Serializable
@SerialName("elide.android.AndroidProvider")
public data class AndroidProvider(
  /**
   * `android:exported`: whether other applications may start or bind the component. Absent writes
   * no attribute, which Android 12 and later refuse for a component with an intent filter.
   */
  override val exported: Boolean? = null,
  /**
   * `android:permission` a caller must hold to start or bind the component.
   */
  override val permission: String? = null,
  /**
   * `android:authorities`; `${applicationId}` is substituted as in any manifest.
   */
  public val authorities: List<String>,
  /**
   * `android:grantUriPermissions`.
   */
  public val grantUriPermissions: Boolean? = null,
) : AndroidComponent

/**
 * A `<uses-feature>`.
 */
@Serializable
@SerialName("elide.android.AndroidUsesFeature")
public data class AndroidUsesFeature(
  /**
   * `android:required`: whether a device without the feature may not install the application.
   */
  public val required: Boolean = true,
)

/**
 * Value resources the build generates into a resource root of its own, linked beneath the
 * resources of the artifact that declares them: a resource its XML also declares resolves to the
 * XML.
 */
@Serializable
@SerialName("elide.android.AndroidResourceValues")
public data class AndroidResourceValues(
  /**
   * `<string>` resources of the default configuration, by name. Values are written as given:
   * quotes, apostrophes, backslashes and a leading `@` or `?` are escaped for `aapt2`.
   */
  public val strings: Map<String, String> = emptyMap(),
)

/**
 * Android SDK settings: where the SDK lives, and which of its components the build uses.
 *
 * The SDK is not vendored — it carries its own licenses. The build locates an installation,
 * resolves which of its components answer for [compileSdk], and reports the `sdkmanager --install`
 * line for anything missing; passing `--install-sdk` installs it instead, which is how its license
 * is accepted.
 */
@Serializable
@SerialName("elide.android.AndroidSettings")
public data class AndroidSettings(
  /**
   * Android SDK root: `"managed"` for the SDK Elide provisions under `~/.elide/toolchains/android`,
   * `"system"` for an installed SDK only (never downloading anything), or a path. Absent reads
   * `ANDROID_HOME`, then `ANDROID_SDK_ROOT`, then the location the SDK installs itself in on this
   * platform, then the managed SDK.
   */
  public val sdk: String? = null,
  /**
   * Package the project's `R` class lives in and relative class names resolve against, and the
   * default [AndroidApplication.applicationId]. A manifest's `package`, when it declares one, must
   * agree. A dynamic feature module ([AndroidFeature]) keeps the `package` its own manifest
   * declares.
   */
  public val namespace: String,
  /**
   * API level the app compiles, links and dexes against: this platform's `android.jar` lands on
   * the compile classpath, and is passed to `aapt2 link -I` and `d8 --lib`.
   */
  public val compileSdk: Long,
  /**
   * Oldest API level the dex output runs on, which `d8` dexes for. Absent dexes for [compileSdk].
   * The merged manifest's `minSdkVersion` is this level: a manifest omitting it receives it, and one
   * declaring another value fails the build, since the dex would not run where it installs.
   */
  public val minSdk: Long? = null,
  /**
   * API level an application or bundle declares it was built and tested against
   * (`targetSdkVersion`), which decides the platform's compatibility behaviours. Declared, the
   * merged manifest carries it and a manifest declaring another value fails the build; absent, a
   * manifest's own value stands and one declaring none receives [compileSdk]. A library's manifest
   * never carries it.
   */
  public val targetSdk: Long? = null,
  /**
   * Build-tools release providing `aapt2`, `d8`, `zipalign` and `apksigner`. Absent takes the
   * newest installed release for [compileSdk], else the newest installed release newer than it,
   * else `<compileSdk>.0.0`.
   */
  public val buildTools: String? = null,
  /**
   * Virtual device the `android-emulator` and `android-run-*` tasks boot, and `android-test-*`
   * boots when no device is attached.
   */
  public val device: AndroidDevice = AndroidDevice(),
  /**
   * Virtual devices instrumented tests run on by name, as Gradle's managed devices do. Every APK
   * gets `android-test-<artifact>-on-<name>` per device, and `android-test-<artifact>-on-all` for
   * all of them. Each run creates the AVD if it is missing, boots it (headless with `--no-window`)
   * or adopts it if it is already running, and stops it afterwards if it booted it.
   */
  public val devices: Map<String, AndroidDevice> = emptyMap(),
  /**
   * Artifact whose resources, assets and merged manifest the project's JVM tests run against under
   * Robolectric; absent takes the first application, library or bundle the project declares.
   */
  public val hostTests: String? = null,
  /**
   * Configure the Hilt annotation processor (`hilt-compiler`, which must be declared under
   * `deps.annotationProcessor(…)`) to aggregate in this project, and transform the
   * superclasses of Android entry points (`@AndroidEntryPoint`) to the ones it generates.
   */
  public val hilt: Boolean = false,
)

/**
 * How an artifact is signed, and how `elide build android-keystore-<artifact>` creates the keystore
 * it signs with.
 *
 * No password is ever declared here: both are read from the environment, so a manifest committed
 * to a repository carries no secret. The defaults are the Android debug conventions, which
 * `elide build android-keystore-<artifact> --release` refuses: a release keystore declares its own
 * [alias], [dname] and [validity], and its password is set in [passwordEnv].
 */
@Serializable
@SerialName("elide.android.AndroidSigning")
public data class AndroidSigning(
  /**
   * Keystore holding the signing key, relative to the project root.
   */
  public val keystore: String,
  /**
   * Key alias within the keystore.
   */
  public val alias: String = "androiddebugkey",
  /**
   * Environment variable holding the keystore password; unset falls back to `android`, the
   * password an Android debug keystore carries, except when `--release` creates the keystore.
   */
  public val passwordEnv: String = "ANDROID_KEYSTORE_PASS",
  /**
   * Environment variable holding the key password, when it differs from the store password.
   * Absent, or unset in the environment, reuses the store password.
   */
  public val keyPasswordEnv: String? = null,
  /**
   * Distinguished name `elide build android-keystore-<artifact>` records in a keystore it creates;
   * `--release` refuses the debug one, however it is spaced.
   */
  public val dname: String = "CN=Android Debug, O=Android, C=US",
  /**
   * Days a keystore `elide build android-keystore-<artifact>` creates stays valid; `--release`
   * refuses this debug default.
   */
  public val validity: Long = 10_000L,
)

/**
 * Fields shared by every Android artifact built from this project's sources.
 *
 * An application package and a library archive reach `aapt2` the same way: resources compile,
 * the manifest merges with the manifests of the Android libraries the artifact consumes, and
 * linking produces the `R` the code is compiled against.
 */
public interface AndroidTarget : Artifact {
  /**
   * File name of the published artifact; absent takes the artifact's name plus the extension of
   * its kind (`.apk`, `.aar`).
   */
  public val name: String?

  /**
   * Source sets whose compiled classes the artifact carries; empty takes every non-test set.
   */
  public val sources: List<String>

  /**
   * Android manifest of this artifact, merged over the document the build generates from the
   * declarations of the artifact and with those of the libraries it consumes. It may be absent,
   * except for an [AndroidFeature], whose manifest names its package.
   */
  public val manifestFile: String

  /**
   * Resource directories compiled by `aapt2`; empty takes `src/main/res` when it exists.
   */
  public val resources: List<String>

  /**
   * Directories packaged verbatim under `assets/`; empty takes `src/main/assets` when it exists.
   */
  public val assets: List<String>

  /**
   * Values substituted for `${name}` placeholders while merging manifests. An application always
   * supplies `applicationId` too: its declared [AndroidApplication.applicationId], else
   * [AndroidSettings.namespace]. A library substitutes only these and leaves every other
   * placeholder, `${applicationId}` included, for the application that consumes it.
   */
  public val placeholders: Map<String, String>

  /**
   * Extra arguments appended to `aapt2 link`.
   */
  public val linkArgs: List<String>

  /**
   * Directories of native libraries, laid out as `<abi>/lib<name>.so`; empty takes
   * `src/main/jniLibs` when it exists.
   */
  public val jniLibs: List<String>
}

/**
 * How the Java resources an application's dexed classpath carries are packaged.
 *
 * Beyond these, the defaults Android's own tooling applies always hold: class files, jar
 * signatures and manifests, `META-INF/maven`, `META-INF/proguard`, root licence and notice files and
 * version-control files never ship.
 */
@Serializable
@SerialName("elide.android.AndroidPackaging")
public data class AndroidPackaging(
  /**
   * Java resources left out of the archive, as glob patterns matched against the entry's path with a
   * leading `/` (`/META-INF/{AL2.0,LGPL2.1}`, `META-INF/LICENSE*`); a pattern starting with neither
   * `/` nor a wildcard is rooted at `/`, as the Android Gradle Plugin reads it. `*`, `?` and `[…]`
   * match within one path segment, `**` across segments.
   */
  public val excludes: List<String> = emptyList(),
)

/**
 * Fields shared by the artifacts that are an installable application: an APK, and the bundle a store
 * splits into APKs.
 */
public interface AndroidApplication : AndroidTarget {
  /**
   * Package the application is installed and published as. Absent takes [AndroidSettings.namespace],
   * which stays the package its `R` class and relative class names live in; declaring one is how a
   * debug build installs beside a release build of the same sources.
   */
  public val applicationId: String?

  /**
   * `android:name` of the generated manifest's `<application>`: the `Application` subclass, when
   * the application declares one.
   *
   * This and the declarations below are the application's own: nothing is copied between
   * artifacts. What is not named here is written in [manifestFile], which is merged over the
   * generated document: an attribute or element both declare takes the XML's value.
   */
  public val applicationClass: String?

  /**
   * `android:label` of the generated manifest, a literal or a `@string/…` reference.
   */
  public val label: String?

  /**
   * `android:icon` of the generated manifest, a `@mipmap/…` or `@drawable/…` reference.
   */
  public val icon: String?

  /**
   * `android:roundIcon` of the generated manifest.
   */
  public val roundIcon: String?

  /**
   * `android:theme` of the generated manifest, a `@style/…` reference.
   */
  public val theme: String?

  /**
   * `android:allowBackup` of the generated manifest.
   */
  public val allowBackup: Boolean?

  /**
   * `android:supportsRtl` of the generated manifest.
   */
  public val supportsRtl: Boolean?

  /**
   * Activities of the generated manifest, by class name.
   */
  public val activities: Map<String, AndroidActivity>

  /**
   * Services of the generated manifest, by class name.
   */
  public val services: Map<String, AndroidService>

  /**
   * Broadcast receivers of the generated manifest, by class name.
   */
  public val receivers: Map<String, AndroidReceiver>

  /**
   * Content providers of the generated manifest, by class name.
   */
  public val providers: Map<String, AndroidProvider>

  /**
   * Permissions the application requests (`<uses-permission>` of the generated manifest).
   */
  public val permissions: List<String>

  /**
   * Hardware and software features the application uses (`<uses-feature>` of the generated
   * manifest), by name.
   */
  public val usesFeatures: Map<String, AndroidUsesFeature>

  /**
   * Value resources the build generates for this application.
   */
  public val resourceValues: AndroidResourceValues

  /**
   * `android:versionCode` of the merged manifest, replacing any the manifest declares.
   */
  public val versionCode: Long?

  /**
   * `android:versionName` of the merged manifest, replacing any the manifest declares.
   */
  public val versionName: String?

  /**
   * Whether this is a release build. `false` is a debug build: `d8` keeps debug information and
   * skips optimization, and the merged manifest marks the app `android:debuggable` unless a
   * manifest declares that attribute itself.
   *
   * Absent is a debug build, except under `elide build --release`, which builds a release of
   * every application that does not declare this.
   */
  public val release: Boolean?

  /**
   * Signing configuration. Absent, a debug build ([release] not `true`) is signed with the Android
   * debug keystore, `debug.keystore` in `~/.android` (or `ANDROID_USER_HOME`), created on first use
   * as Android tools create it; a release build is published unsigned. An APK is signed with
   * `apksigner`; a bundle with `jarsigner`, which is how a store's upload key is applied.
   */
  public val signing: AndroidSigning?

  /**
   * Extra arguments appended to the dexer: `d8`, or R8 when [minify] is set — so an argument only
   * one of them accepts fails the other.
   */
  public val dexArgs: List<String>

  /**
   * ABIs whose native libraries are packaged; empty packages every ABI found under
   * [AndroidTarget.jniLibs].
   */
  public val abiFilters: List<AndroidAbi>

  /**
   * Whether R8 shrinks, optimizes and obfuscates the classes before they are dexed, in place of
   * `d8`. Distinct from [release], which only decides whether debug information survives dexing.
   *
   * Absent is `false`, except under `elide build --release`, which shrinks an application that
   * declares [proguardFiles] or consumes rules a library contributes (a published archive's
   * `proguard.txt`, a workspace library's `consumerProguardFiles`). A bundle declaring feature
   * modules is never shrunk unless it says so, which is refused.
   */
  public val minify: Boolean?

  /**
   * ProGuard rule files, appended after the rules the consumed libraries contribute. Ignored
   * unless the application is shrunk ([minify]).
   */
  public val proguardFiles: List<String>

  /**
   * How Java resources are packaged.
   */
  public val packaging: AndroidPackaging
}

/**
 * The test runner an APK of instrumented tests declares, which `android-test-<artifact>` starts.
 */
@Serializable
@SerialName("elide.android.AndroidInstrumentation")
public data class AndroidInstrumentation(
  /**
   * Runner class: `<instrumentation android:name>`.
   */
  public val runner: String = "androidx.test.runner.AndroidJUnitRunner",
  /**
   * Package whose process the tests run in. Absent instruments the APK itself — a
   * self-instrumenting test APK, which carries the code under test beside its tests.
   */
  public val targetPackage: String? = null,
)

/**
 * Describes an Android application package (APK) built from this project's sources.
 *
 * The pipeline is `aapt2 compile` → `d8` → `aapt2 link` → `zipalign` → `apksigner`: resources
 * compile to a flat archive, compiled classes and the runtime classpath dex, and the linked APK
 * is aligned and signed (unless it is a release build declaring no [signing]) before it is
 * published.
 */
@Serializable
@SerialName("elide.android.AndroidApk")
public data class AndroidApk(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * File name of the published artifact; absent takes the artifact's name plus the extension of
   * its kind (`.apk`, `.aar`).
   */
  override val name: String? = null,
  /**
   * Source sets whose compiled classes the artifact carries; empty takes every non-test set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * Android manifest of this artifact, merged over the document the build generates from the
   * declarations of the artifact and with those of the libraries it consumes. It may be absent,
   * except for an [AndroidFeature], whose manifest names its package.
   */
  override val manifestFile: String = "src/main/AndroidManifest.xml",
  /**
   * Resource directories compiled by `aapt2`; empty takes `src/main/res` when it exists.
   */
  override val resources: List<String> = emptyList(),
  /**
   * Directories packaged verbatim under `assets/`; empty takes `src/main/assets` when it exists.
   */
  override val assets: List<String> = emptyList(),
  /**
   * Values substituted for `${name}` placeholders while merging manifests. An application always
   * supplies `applicationId` too: its declared [AndroidApplication.applicationId], else
   * [AndroidSettings.namespace]. A library substitutes only these and leaves every other
   * placeholder, `${applicationId}` included, for the application that consumes it.
   */
  override val placeholders: Map<String, String> = emptyMap(),
  /**
   * Extra arguments appended to `aapt2 link`.
   */
  override val linkArgs: List<String> = emptyList(),
  /**
   * Directories of native libraries, laid out as `<abi>/lib<name>.so`; empty takes
   * `src/main/jniLibs` when it exists.
   */
  override val jniLibs: List<String> = emptyList(),
  /**
   * Package the application is installed and published as. Absent takes [AndroidSettings.namespace],
   * which stays the package its `R` class and relative class names live in; declaring one is how a
   * debug build installs beside a release build of the same sources.
   */
  override val applicationId: String? = null,
  /**
   * `android:name` of the generated manifest's `<application>`: the `Application` subclass, when
   * the application declares one.
   *
   * This and the declarations below are the application's own: nothing is copied between
   * artifacts. What is not named here is written in [manifestFile], which is merged over the
   * generated document: an attribute or element both declare takes the XML's value.
   */
  override val applicationClass: String? = null,
  /**
   * `android:label` of the generated manifest, a literal or a `@string/…` reference.
   */
  override val label: String? = null,
  /**
   * `android:icon` of the generated manifest, a `@mipmap/…` or `@drawable/…` reference.
   */
  override val icon: String? = null,
  /**
   * `android:roundIcon` of the generated manifest.
   */
  override val roundIcon: String? = null,
  /**
   * `android:theme` of the generated manifest, a `@style/…` reference.
   */
  override val theme: String? = null,
  /**
   * `android:allowBackup` of the generated manifest.
   */
  override val allowBackup: Boolean? = null,
  /**
   * `android:supportsRtl` of the generated manifest.
   */
  override val supportsRtl: Boolean? = null,
  /**
   * Activities of the generated manifest, by class name.
   */
  override val activities: Map<String, AndroidActivity> = emptyMap(),
  /**
   * Services of the generated manifest, by class name.
   */
  override val services: Map<String, AndroidService> = emptyMap(),
  /**
   * Broadcast receivers of the generated manifest, by class name.
   */
  override val receivers: Map<String, AndroidReceiver> = emptyMap(),
  /**
   * Content providers of the generated manifest, by class name.
   */
  override val providers: Map<String, AndroidProvider> = emptyMap(),
  /**
   * Permissions the application requests (`<uses-permission>` of the generated manifest).
   */
  override val permissions: List<String> = emptyList(),
  /**
   * Hardware and software features the application uses (`<uses-feature>` of the generated
   * manifest), by name.
   */
  override val usesFeatures: Map<String, AndroidUsesFeature> = emptyMap(),
  /**
   * Value resources the build generates for this application.
   */
  override val resourceValues: AndroidResourceValues = AndroidResourceValues(),
  /**
   * `android:versionCode` of the merged manifest, replacing any the manifest declares.
   */
  override val versionCode: Long? = null,
  /**
   * `android:versionName` of the merged manifest, replacing any the manifest declares.
   */
  override val versionName: String? = null,
  /**
   * Whether this is a release build. `false` is a debug build: `d8` keeps debug information and
   * skips optimization, and the merged manifest marks the app `android:debuggable` unless a
   * manifest declares that attribute itself.
   *
   * Absent is a debug build, except under `elide build --release`, which builds a release of
   * every application that does not declare this.
   */
  override val release: Boolean? = null,
  /**
   * Signing configuration. Absent, a debug build ([release] not `true`) is signed with the Android
   * debug keystore, `debug.keystore` in `~/.android` (or `ANDROID_USER_HOME`), created on first use
   * as Android tools create it; a release build is published unsigned. An APK is signed with
   * `apksigner`; a bundle with `jarsigner`, which is how a store's upload key is applied.
   */
  override val signing: AndroidSigning? = null,
  /**
   * Extra arguments appended to the dexer: `d8`, or R8 when [minify] is set — so an argument only
   * one of them accepts fails the other.
   */
  override val dexArgs: List<String> = emptyList(),
  /**
   * ABIs whose native libraries are packaged; empty packages every ABI found under
   * [AndroidTarget.jniLibs].
   */
  override val abiFilters: List<AndroidAbi> = emptyList(),
  /**
   * Whether R8 shrinks, optimizes and obfuscates the classes before they are dexed, in place of
   * `d8`. Distinct from [release], which only decides whether debug information survives dexing.
   *
   * Absent is `false`, except under `elide build --release`, which shrinks an application that
   * declares [proguardFiles] or consumes rules a library contributes (a published archive's
   * `proguard.txt`, a workspace library's `consumerProguardFiles`). A bundle declaring feature
   * modules is never shrunk unless it says so, which is refused.
   */
  override val minify: Boolean? = null,
  /**
   * ProGuard rule files, appended after the rules the consumed libraries contribute. Ignored
   * unless the application is shrunk ([minify]).
   */
  override val proguardFiles: List<String> = emptyList(),
  /**
   * How Java resources are packaged.
   */
  override val packaging: AndroidPackaging = AndroidPackaging(),
  /**
   * Declares the APK an instrumented test APK: the merged manifest gains the `<instrumentation>`
   * element naming [AndroidInstrumentation.runner], unless the manifest declares that runner
   * itself.
   */
  public val instrumentation: AndroidInstrumentation? = null,
) : AndroidApplication

/**
 * Describes an Android library archive (AAR) built from this project's sources.
 *
 * The archive carries the library's classes, its resources as written, the manifest it merged
 * and the `R.txt` naming what it declares. Resources are *not* linked into it: an application
 * links its own and its libraries' resources in one pass, which is what gives every identifier
 * in the application one numbering.
 */
@Serializable
@SerialName("elide.android.AndroidAar")
public data class AndroidAar(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * File name of the published artifact; absent takes the artifact's name plus the extension of
   * its kind (`.apk`, `.aar`).
   */
  override val name: String? = null,
  /**
   * Source sets whose compiled classes the artifact carries; empty takes every non-test set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * Android manifest of this artifact, merged over the document the build generates from the
   * declarations of the artifact and with those of the libraries it consumes. It may be absent,
   * except for an [AndroidFeature], whose manifest names its package.
   */
  override val manifestFile: String = "src/main/AndroidManifest.xml",
  /**
   * Resource directories compiled by `aapt2`; empty takes `src/main/res` when it exists.
   */
  override val resources: List<String> = emptyList(),
  /**
   * Directories packaged verbatim under `assets/`; empty takes `src/main/assets` when it exists.
   */
  override val assets: List<String> = emptyList(),
  /**
   * Values substituted for `${name}` placeholders while merging manifests. An application always
   * supplies `applicationId` too: its declared [AndroidApplication.applicationId], else
   * [AndroidSettings.namespace]. A library substitutes only these and leaves every other
   * placeholder, `${applicationId}` included, for the application that consumes it.
   */
  override val placeholders: Map<String, String> = emptyMap(),
  /**
   * Extra arguments appended to `aapt2 link`.
   */
  override val linkArgs: List<String> = emptyList(),
  /**
   * Directories of native libraries, laid out as `<abi>/lib<name>.so`; empty takes
   * `src/main/jniLibs` when it exists.
   */
  override val jniLibs: List<String> = emptyList(),
  /**
   * ProGuard rule files shipped in the archive as `proguard.txt`, which an application that
   * minifies applies ahead of its own rules — whether it consumes the archive or this project.
   */
  public val consumerProguardFiles: List<String> = emptyList(),
  /**
   * Value resources the build generates for this library; its `R.txt` names them, and an
   * application that consumes the archive links them.
   */
  public val resourceValues: AndroidResourceValues = AndroidResourceValues(),
) : AndroidTarget

/**
 * Describes an Android app bundle (AAB): the publishing format Play splits into per-device APKs.
 *
 * The pipeline is the application's own up to dexing, and then diverges: `aapt2 link` emits the
 * manifest and resource table in protobuf form, the pieces are assembled into a bundletool
 * *module* zip, and `bundletool build-bundle` writes the bundle. A bundle is never aligned —
 * alignment is decided when the APKs are split out of it — and is signed with the upload key when
 * [signing] is declared (a debug bundle declaring none with the debug key); the store re-signs the
 * APKs it generates with the app signing key.
 */
@Serializable
@SerialName("elide.android.AndroidAab")
public data class AndroidAab(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * File name of the published artifact; absent takes the artifact's name plus the extension of
   * its kind (`.apk`, `.aar`).
   */
  override val name: String? = null,
  /**
   * Source sets whose compiled classes the artifact carries; empty takes every non-test set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * Android manifest of this artifact, merged over the document the build generates from the
   * declarations of the artifact and with those of the libraries it consumes. It may be absent,
   * except for an [AndroidFeature], whose manifest names its package.
   */
  override val manifestFile: String = "src/main/AndroidManifest.xml",
  /**
   * Resource directories compiled by `aapt2`; empty takes `src/main/res` when it exists.
   */
  override val resources: List<String> = emptyList(),
  /**
   * Directories packaged verbatim under `assets/`; empty takes `src/main/assets` when it exists.
   */
  override val assets: List<String> = emptyList(),
  /**
   * Values substituted for `${name}` placeholders while merging manifests. An application always
   * supplies `applicationId` too: its declared [AndroidApplication.applicationId], else
   * [AndroidSettings.namespace]. A library substitutes only these and leaves every other
   * placeholder, `${applicationId}` included, for the application that consumes it.
   */
  override val placeholders: Map<String, String> = emptyMap(),
  /**
   * Extra arguments appended to `aapt2 link`.
   */
  override val linkArgs: List<String> = emptyList(),
  /**
   * Directories of native libraries, laid out as `<abi>/lib<name>.so`; empty takes
   * `src/main/jniLibs` when it exists.
   */
  override val jniLibs: List<String> = emptyList(),
  /**
   * Package the application is installed and published as. Absent takes [AndroidSettings.namespace],
   * which stays the package its `R` class and relative class names live in; declaring one is how a
   * debug build installs beside a release build of the same sources.
   */
  override val applicationId: String? = null,
  /**
   * `android:name` of the generated manifest's `<application>`: the `Application` subclass, when
   * the application declares one.
   *
   * This and the declarations below are the application's own: nothing is copied between
   * artifacts. What is not named here is written in [manifestFile], which is merged over the
   * generated document: an attribute or element both declare takes the XML's value.
   */
  override val applicationClass: String? = null,
  /**
   * `android:label` of the generated manifest, a literal or a `@string/…` reference.
   */
  override val label: String? = null,
  /**
   * `android:icon` of the generated manifest, a `@mipmap/…` or `@drawable/…` reference.
   */
  override val icon: String? = null,
  /**
   * `android:roundIcon` of the generated manifest.
   */
  override val roundIcon: String? = null,
  /**
   * `android:theme` of the generated manifest, a `@style/…` reference.
   */
  override val theme: String? = null,
  /**
   * `android:allowBackup` of the generated manifest.
   */
  override val allowBackup: Boolean? = null,
  /**
   * `android:supportsRtl` of the generated manifest.
   */
  override val supportsRtl: Boolean? = null,
  /**
   * Activities of the generated manifest, by class name.
   */
  override val activities: Map<String, AndroidActivity> = emptyMap(),
  /**
   * Services of the generated manifest, by class name.
   */
  override val services: Map<String, AndroidService> = emptyMap(),
  /**
   * Broadcast receivers of the generated manifest, by class name.
   */
  override val receivers: Map<String, AndroidReceiver> = emptyMap(),
  /**
   * Content providers of the generated manifest, by class name.
   */
  override val providers: Map<String, AndroidProvider> = emptyMap(),
  /**
   * Permissions the application requests (`<uses-permission>` of the generated manifest).
   */
  override val permissions: List<String> = emptyList(),
  /**
   * Hardware and software features the application uses (`<uses-feature>` of the generated
   * manifest), by name.
   */
  override val usesFeatures: Map<String, AndroidUsesFeature> = emptyMap(),
  /**
   * Value resources the build generates for this application.
   */
  override val resourceValues: AndroidResourceValues = AndroidResourceValues(),
  /**
   * `android:versionCode` of the merged manifest, replacing any the manifest declares.
   */
  override val versionCode: Long? = null,
  /**
   * `android:versionName` of the merged manifest, replacing any the manifest declares.
   */
  override val versionName: String? = null,
  /**
   * Whether this is a release build. `false` is a debug build: `d8` keeps debug information and
   * skips optimization, and the merged manifest marks the app `android:debuggable` unless a
   * manifest declares that attribute itself.
   *
   * Absent is a debug build, except under `elide build --release`, which builds a release of
   * every application that does not declare this.
   */
  override val release: Boolean? = null,
  /**
   * Signing configuration. Absent, a debug build ([release] not `true`) is signed with the Android
   * debug keystore, `debug.keystore` in `~/.android` (or `ANDROID_USER_HOME`), created on first use
   * as Android tools create it; a release build is published unsigned. An APK is signed with
   * `apksigner`; a bundle with `jarsigner`, which is how a store's upload key is applied.
   */
  override val signing: AndroidSigning? = null,
  /**
   * Extra arguments appended to the dexer: `d8`, or R8 when [minify] is set — so an argument only
   * one of them accepts fails the other.
   */
  override val dexArgs: List<String> = emptyList(),
  /**
   * ABIs whose native libraries are packaged; empty packages every ABI found under
   * [AndroidTarget.jniLibs].
   */
  override val abiFilters: List<AndroidAbi> = emptyList(),
  /**
   * Whether R8 shrinks, optimizes and obfuscates the classes before they are dexed, in place of
   * `d8`. Distinct from [release], which only decides whether debug information survives dexing.
   *
   * Absent is `false`, except under `elide build --release`, which shrinks an application that
   * declares [proguardFiles] or consumes rules a library contributes (a published archive's
   * `proguard.txt`, a workspace library's `consumerProguardFiles`). A bundle declaring feature
   * modules is never shrunk unless it says so, which is refused.
   */
  override val minify: Boolean? = null,
  /**
   * ProGuard rule files, appended after the rules the consumed libraries contribute. Ignored
   * unless the application is shrunk ([minify]).
   */
  override val proguardFiles: List<String> = emptyList(),
  /**
   * How Java resources are packaged.
   */
  override val packaging: AndroidPackaging = AndroidPackaging(),
  /**
   * Extra arguments appended to `bundletool build-bundle`.
   */
  public val bundleArgs: List<String> = emptyList(),
  /**
   * Dynamic feature artifacts in this project, packaged as separate bundle modules.
   */
  public val features: List<String> = emptyList(),
) : AndroidApplication

/**
 * A separately delivered bundle module. Shared workspace/Maven libraries belong to the base;
 * feature sources must be explicit and disjoint from the base and other features.
 *
 * Unlike the other targets, a feature takes no defaults from the project layout: empty
 * [sources] is an error, and empty [resources], [assets] and [jniLibs] package none. It is
 * never published on its own, so it declares no [name].
 */
@Serializable
@SerialName("elide.android.AndroidFeature")
public data class AndroidFeature(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * File name of the published artifact; absent takes the artifact's name plus the extension of
   * its kind (`.apk`, `.aar`).
   */
  override val name: String? = null,
  /**
   * Source sets whose compiled classes the artifact carries; empty takes every non-test set.
   */
  override val sources: List<String> = emptyList(),
  /**
   * Android manifest of this artifact, merged over the document the build generates from the
   * declarations of the artifact and with those of the libraries it consumes. It may be absent,
   * except for an [AndroidFeature], whose manifest names its package.
   */
  override val manifestFile: String = "src/main/AndroidManifest.xml",
  /**
   * Resource directories compiled by `aapt2`; empty takes `src/main/res` when it exists.
   */
  override val resources: List<String> = emptyList(),
  /**
   * Directories packaged verbatim under `assets/`; empty takes `src/main/assets` when it exists.
   */
  override val assets: List<String> = emptyList(),
  /**
   * Values substituted for `${name}` placeholders while merging manifests. An application always
   * supplies `applicationId` too: its declared [AndroidApplication.applicationId], else
   * [AndroidSettings.namespace]. A library substitutes only these and leaves every other
   * placeholder, `${applicationId}` included, for the application that consumes it.
   */
  override val placeholders: Map<String, String> = emptyMap(),
  /**
   * Extra arguments appended to `aapt2 link`.
   */
  override val linkArgs: List<String> = emptyList(),
  /**
   * Directories of native libraries, laid out as `<abi>/lib<name>.so`; empty takes
   * `src/main/jniLibs` when it exists.
   */
  override val jniLibs: List<String> = emptyList(),
  /**
   * AndroidAab artifact containing this module.
   */
  public val base: String,
  /**
   * Delivery policy encoded in the module's distribution manifest.
   */
  public val delivery: AndroidFeatureDelivery = AndroidFeatureDelivery.On_demand,
  /**
   * Localized title resource defined by the base (for example `@string/feature_title`).
   */
  public val title: String,
  /**
   * Include this module when producing fused APKs for pre-Lollipop devices.
   */
  public val fusing: Boolean = true,
  /**
   * Other feature modules this module requires, in the same bundle.
   */
  public val featureDependencies: List<String> = emptyList(),
) : AndroidTarget

/**
 * Jetpack Compose libraries, versioned by the Compose BOM or by one Compose release.
 */
@Serializable
@SerialName("elide.android.ComposeLibraries")
public data class ComposeLibraries(
  /**
   * Version of the Compose BOM (`androidx.compose:compose-bom`): each module takes the version the
   * BOM lists for it.
   */
  public val bom: String? = null,
  /**
   * One Compose release every module is declared at, in place of [bom]. Material 3 is released on
   * its own schedule, so it takes the BOM, or a `maven:` entry of its own.
   */
  public val version: String? = null,
  /**
   * Modules by short name, the group's last segment and then the rest of the artifact's name:
   * `ui`, `ui-tooling`, `foundation`, `material3`, `material-icons-extended`, `runtime-livedata`.
   */
  public val modules: List<String> = emptyList(),
  /**
   * Expanded coordinates; a module carries no version of its own under a BOM.
   */
  public val libraries: List<String>,
)

/**
 * AndroidX Test libraries for instrumented tests, at the release of [runner].
 */
@Serializable
@SerialName("elide.android.TestLibraries")
public data class TestLibraries(
  /**
   * Version of `androidx.test:runner`, which runs instrumented tests (`AndroidJUnitRunner`). Its
   * `major.minor` selects the AndroidX Test release the other libraries are taken from.
   */
  public val runner: String,
  /**
   * AndroidX Test libraries by short name: `core`, `core-ktx`, `rules`, `ext-junit`,
   * `ext-junit-ktx`, `ext-truth`.
   */
  public val modules: List<String> = emptyList(),
  /**
   * Espresso libraries by short name: `core`, `contrib`, `intents`, `accessibility`, `web`,
   * `idling-resource`, `remote`.
   */
  public val espresso: List<String> = emptyList(),
  /**
   * Expanded instrumented-test coordinates; consumed by the manifest reader.
   */
  public val libraries: List<String>,
)

/**
 * Recipe for Android libraries by family and short name: an entry of a `dependencies` listing,
 * written one family at a time as `Android.androidx(…)`, `Android.compose(…)`,
 * `Android.composeBom(…)`, `Android.material(…)`, `Android.playServices(…)`, `Android.test(…)` and
 * `Android.robolectric(…)`.
 *
 * A name a family does not know fails evaluation. A library no family names is declared as an
 * ordinary `maven:` entry.
 */
@Serializable
@SerialName("elide.android.Libraries")
public data class Libraries(
  /**
   * AndroidX libraries by short name, to their versions: `core-ktx` is `androidx.core:core-ktx`,
   * `activity-compose` is `androidx.activity:activity-compose`, and a library in a nested group
   * leads with its segments: `wear-compose-material3` is `androidx.wear.compose:compose-material3`.
   */
  public val androidx: Map<String, String> = emptyMap(),
  /**
   * Jetpack Compose libraries.
   */
  public val compose: ComposeLibraries? = null,
  /**
   * Version of Material Components for Android (`com.google.android.material:material`).
   */
  public val material: String? = null,
  /**
   * Play services libraries by short name, to their versions: `location` is
   * `com.google.android.gms:play-services-location`.
   */
  public val playServices: Map<String, String> = emptyMap(),
  /**
   * AndroidX Test libraries, reaching instrumented test runs only.
   */
  public val test: TestLibraries? = null,
  /**
   * Version of Robolectric, reaching host test runs only, with the JUnit vintage engine that runs
   * its JUnit 4 runners.
   */
  public val robolectric: String? = null,
  /**
   * The Compose BOM, when [compose] names one: policy of the graphs the owner of this entry
   * reaches, not a dependency; consumed by the manifest reader.
   */
  public val boms: List<String>,
  /**
   * Expanded library coordinates; consumed by the manifest reader.
   */
  public val libraries: List<String>,
  /**
   * Expanded host-test coordinates; consumed by the manifest reader, which adds the vintage engine
   * at the JUnit Platform release Elide runs tests with.
   */
  public val hostTestLibraries: List<String>,
  /**
   * Expanded instrumented-test coordinates; consumed by the manifest reader.
   */
  public val instrumentedTestLibraries: List<String>,
) : DependencyRecipe

/**
 * Android API level: the platform revision an app is compiled, linked or dexed against.
 */
public typealias AndroidApiLevel = Long

/**
 * Android build-tools release, as the SDK names it (`36.0.0`); supplies `aapt2`, `d8`, `zipalign`
 * and `apksigner`.
 */
public typealias AndroidBuildToolsVersion = String

/**
 * An Android ABI: the instruction set a native library is built for, and the one an emulator
 * system image runs.
 */
@Serializable
@SerialName("elide.android.AndroidAbi")
public enum class AndroidAbi {
  @SerialName("arm64-v8a")
  Arm64_v8a,
  @SerialName("x86_64")
  X86_64,
  @SerialName("armeabi-v7a")
  Armeabi_v7a,
  @SerialName("x86")
  X86,
}

/**
 * Name of a virtual device in [AndroidSettings.devices]: a letter, then letters, digits, `_` or
 * `-`. `all` is taken by the task that runs every device.
 */
public typealias AndroidDeviceName = String

/**
 * A Java package naming an Android namespace or application: two or more dot-separated identifiers.
 */
public typealias AndroidPackageName = String

/**
 * A component's class, as `android:name` takes it: fully qualified, or relative to
 * [AndroidSettings.namespace] when it starts with `.` or names no package at all.
 */
public typealias AndroidClassName = String

/**
 * Name of a value resource, as `R.string.<name>` and `@string/<name>` refer to it.
 */
public typealias AndroidResourceName = String

/**
 * Delivery policy for a dynamic feature module.
 */
@Serializable
@SerialName("elide.android.AndroidFeatureDelivery")
public enum class AndroidFeatureDelivery {
  @SerialName("install-time")
  Install_time,
  @SerialName("on-demand")
  On_demand,
}

/**
 * Short name of a library within an `Android.Libraries` family: lower-case words joined by `-`.
 */
public typealias AndroidLibraryName = String
