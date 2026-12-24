@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.web

import dev.elide.tooling.manifest.artifacts.Artifact
import kotlin.Any
import kotlin.Boolean
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.Map
import kotlin.collections.emptyList
import kotlin.collections.emptyMap
import kotlin.collections.listOf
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
 * A static site: HTML, Markdown, stylesheets, scripts and assets.
 */
@Serializable
@SerialName("elide.web.StaticSite")
public data class StaticSite(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Directory holding the site, relative to the project root.
   */
  public val srcs: String? = null,
  /**
   * Domain the site is served from.
   */
  public val domain: String? = null,
  /**
   * Domain previews of the site are served from; informational.
   */
  public val preview: String? = null,
  /**
   * Path the site is mounted at, which links and assets start with. Must end with a slash.
   */
  public val prefix: String = "/",
  /**
   * Public path of the site's assets.
   */
  public val assets: String,
  /**
   * URLs of stylesheets added to every Markdown page.
   */
  public val stylesheets: List<String> = emptyList(),
  /**
   * Scripts added to every Markdown page, relative to [srcs] or the project root.
   */
  public val scripts: List<String> = emptyList(),
  /**
   * Rewrite relative links in Markdown pages against [prefix].
   */
  public val rewriteLinks: Boolean = true,
  /**
   * Where the site is hosted; informational, the build does not publish it.
   */
  public val hosting: StaticSiteHost? = null,
  /**
   * Script bundling for this site; when omitted, `scripts` reaching an npm import are bundled with defaults.
   */
  public val bundle: SiteBundleSettings? = null,
) : Artifact

/**
 * Settings shared by every JavaScript bundle: `Bundle` artifacts and the scripts of a `StaticSite`.
 */
@Serializable
@SerialName("elide.web.BundleSettings")
public open class BundleSettings(
  /**
   * Entry points, as output name (no extension) to source path.
   */
  public val entries: Map<String, String> = emptyMap(),
  /**
   * Output directory; defaults to the artifact's build output directory.
   */
  public val outDir: String? = null,
  /**
   * Output module format.
   */
  public val format: BundleFormat = BundleFormat.Esm,
  /**
   * Target platform; selects resolve conditions, main fields and builtin handling.
   */
  public val platform: BundlePlatform = BundlePlatform.Browser,
  /**
   * Browserslist queries for syntax lowering; defaults to the project's `web.browsers`.
   */
  public val browsers: List<String>? = null,
  /**
   * Minify output; by default on, and off for libraries.
   */
  public val minify: Boolean? = null,
  /**
   * Sourcemap emission.
   */
  public val sourcemap: BundleSourcemap = BundleSourcemap.None,
  /**
   * Split dynamic imports and shared modules into chunks; by default on for `esm` and `cjs` applications.
   */
  public val splitting: Boolean? = null,
  /**
   * Content-hash output file names; by default on where references are rewritten (sites), off elsewhere.
   */
  public val hash: Boolean? = null,
  /**
   * Global replacements, as expression to replacement source text.
   */
  public val define: Map<String, String> = emptyMap(),
  /**
   * Build mode, exposed as `import.meta.env.MODE`; defaults to `production` (`development` under `elide dev`).
   */
  public val mode: String? = null,
  /**
   * Environment variables with one of these prefixes are exposed on `import.meta.env`.
   */
  public val envPrefix: List<String> = listOf("VITE_", "PUBLIC_"),
  /**
   * Module specifiers left unbundled; one ending in a slash then `*` matches every subpath of that prefix.
   */
  public val externals: List<String> = emptyList(),
  /**
   * Extra resolve conditions, ahead of the platform's own.
   */
  public val conditions: List<String> = emptyList(),
  /**
   * Public base path of emitted files; must end with a slash. Defaults to `/`, or to a site's `prefix`.
   */
  public val base: String? = null,
  /**
   * Imported assets up to this many bytes are inlined as data URLs.
   */
  public val inlineLimit: Long = 4_096L,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || javaClass != other.javaClass) return false
    other as BundleSettings
    if (this.entries != other.entries) return false
    if (this.outDir != other.outDir) return false
    if (this.format != other.format) return false
    if (this.platform != other.platform) return false
    if (this.browsers != other.browsers) return false
    if (this.minify != other.minify) return false
    if (this.sourcemap != other.sourcemap) return false
    if (this.splitting != other.splitting) return false
    if (this.hash != other.hash) return false
    if (this.define != other.define) return false
    if (this.mode != other.mode) return false
    if (this.envPrefix != other.envPrefix) return false
    if (this.externals != other.externals) return false
    if (this.conditions != other.conditions) return false
    if (this.base != other.base) return false
    if (this.inlineLimit != other.inlineLimit) return false
    return true
  }

  override fun hashCode(): Int {
    var result = javaClass.name.hashCode()
    result = 31 * result + this.entries.hashCode()
    result = 31 * result + (this.outDir?.hashCode() ?: 0)
    result = 31 * result + this.format.hashCode()
    result = 31 * result + this.platform.hashCode()
    result = 31 * result + (this.browsers?.hashCode() ?: 0)
    result = 31 * result + (this.minify?.hashCode() ?: 0)
    result = 31 * result + this.sourcemap.hashCode()
    result = 31 * result + (this.splitting?.hashCode() ?: 0)
    result = 31 * result + (this.hash?.hashCode() ?: 0)
    result = 31 * result + this.define.hashCode()
    result = 31 * result + (this.mode?.hashCode() ?: 0)
    result = 31 * result + this.envPrefix.hashCode()
    result = 31 * result + this.externals.hashCode()
    result = 31 * result + this.conditions.hashCode()
    result = 31 * result + (this.base?.hashCode() ?: 0)
    result = 31 * result + this.inlineLimit.hashCode()
    return result
  }
}

/**
 * Bundle settings of a static site; entries add to the site's `scripts` and HTML module scripts.
 */
@Serializable(with = SiteBundleSettings.Companion::class)
public class SiteBundleSettings(
  entries: Map<String, String> = emptyMap(),
  outDir: String? = null,
  format: BundleFormat = BundleFormat.Esm,
  platform: BundlePlatform = BundlePlatform.Browser,
  browsers: List<String>? = null,
  minify: Boolean? = null,
  sourcemap: BundleSourcemap = BundleSourcemap.None,
  splitting: Boolean? = null,
  hash: Boolean? = null,
  define: Map<String, String> = emptyMap(),
  mode: String? = null,
  envPrefix: List<String> = listOf("VITE_", "PUBLIC_"),
  externals: List<String> = emptyList(),
  conditions: List<String> = emptyList(),
  base: String? = null,
  inlineLimit: Long = 4_096L,
  /**
   * Which listed `scripts` are bundled.
   */
  public val scripts: SiteScriptBundling = SiteScriptBundling.Auto,
  /**
   * Rewrite `<script>` and `<link>` references to bundle outputs and add `modulepreload` hints.
   */
  public val rewriteHtml: Boolean? = null,
) : BundleSettings(entries=entries, outDir=outDir, format=format, platform=platform, browsers=browsers, minify=minify, sourcemap=sourcemap, splitting=splitting, hash=hash, define=define, mode=mode, envPrefix=envPrefix, externals=externals, conditions=conditions, base=base, inlineLimit=inlineLimit) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (!super.equals(other)) return false
    other as SiteBundleSettings
    if (this.scripts != other.scripts) return false
    if (this.rewriteHtml != other.rewriteHtml) return false
    return true
  }

  override fun hashCode(): Int {
    var result = super.hashCode()
    result = 31 * result + this.scripts.hashCode()
    result = 31 * result + (this.rewriteHtml?.hashCode() ?: 0)
    return result
  }

  public companion object : KSerializer<SiteBundleSettings> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("elide.web.SiteBundleSettings") {
      element<Map<String, String>>("entries",isOptional=true)
      element<String?>("outDir",isOptional=true)
      element<BundleFormat>("format",isOptional=true)
      element<BundlePlatform>("platform",isOptional=true)
      element<List<String>?>("browsers",isOptional=true)
      element<Boolean?>("minify",isOptional=true)
      element<BundleSourcemap>("sourcemap",isOptional=true)
      element<Boolean?>("splitting",isOptional=true)
      element<Boolean?>("hash",isOptional=true)
      element<Map<String, String>>("define",isOptional=true)
      element<String?>("mode",isOptional=true)
      element<List<String>>("envPrefix",isOptional=true)
      element<List<String>>("externals",isOptional=true)
      element<List<String>>("conditions",isOptional=true)
      element<String?>("base",isOptional=true)
      element<Long>("inlineLimit",isOptional=true)
      element<SiteScriptBundling>("scripts",isOptional=true)
      element<Boolean?>("rewriteHtml",isOptional=true)
    }

    override fun serialize(encoder: Encoder, `value`: SiteBundleSettings) {
      encoder.encodeStructure(descriptor) {
        encodeSerializableElement(descriptor,0,serializer<Map<String, String>>(),value.entries)
        encodeSerializableElement(descriptor,1,serializer<String?>(),value.outDir)
        encodeSerializableElement(descriptor,2,serializer<BundleFormat>(),value.format)
        encodeSerializableElement(descriptor,3,serializer<BundlePlatform>(),value.platform)
        encodeSerializableElement(descriptor,4,serializer<List<String>?>(),value.browsers)
        encodeSerializableElement(descriptor,5,serializer<Boolean?>(),value.minify)
        encodeSerializableElement(descriptor,6,serializer<BundleSourcemap>(),value.sourcemap)
        encodeSerializableElement(descriptor,7,serializer<Boolean?>(),value.splitting)
        encodeSerializableElement(descriptor,8,serializer<Boolean?>(),value.hash)
        encodeSerializableElement(descriptor,9,serializer<Map<String, String>>(),value.define)
        encodeSerializableElement(descriptor,10,serializer<String?>(),value.mode)
        encodeSerializableElement(descriptor,11,serializer<List<String>>(),value.envPrefix)
        encodeSerializableElement(descriptor,12,serializer<List<String>>(),value.externals)
        encodeSerializableElement(descriptor,13,serializer<List<String>>(),value.conditions)
        encodeSerializableElement(descriptor,14,serializer<String?>(),value.base)
        encodeLongElement(descriptor,15,value.inlineLimit)
        encodeSerializableElement(descriptor,16,serializer<SiteScriptBundling>(),value.scripts)
        encodeSerializableElement(descriptor,17,serializer<Boolean?>(),value.rewriteHtml)
      }
    }

    override fun deserialize(decoder: Decoder): SiteBundleSettings = decoder.decodeStructure(descriptor) {
      var entries: Map<String, String> = emptyMap()
      var outDir: String? = null
      var format: BundleFormat = BundleFormat.Esm
      var platform: BundlePlatform = BundlePlatform.Browser
      var browsers: List<String>? = null
      var minify: Boolean? = null
      var sourcemap: BundleSourcemap = BundleSourcemap.None
      var splitting: Boolean? = null
      var hash: Boolean? = null
      var define: Map<String, String> = emptyMap()
      var mode: String? = null
      var envPrefix: List<String> = listOf("VITE_", "PUBLIC_")
      var externals: List<String> = emptyList()
      var conditions: List<String> = emptyList()
      var base: String? = null
      var inlineLimit: Long = 4_096L
      var scripts: SiteScriptBundling = SiteScriptBundling.Auto
      var rewriteHtml: Boolean? = null
      while (true) {
        when (val index = decodeElementIndex(descriptor)) {
          0 -> entries=decodeSerializableElement(descriptor,0,serializer<Map<String, String>>())
          1 -> outDir=decodeSerializableElement(descriptor,1,serializer<String?>())
          2 -> format=decodeSerializableElement(descriptor,2,serializer<BundleFormat>())
          3 -> platform=decodeSerializableElement(descriptor,3,serializer<BundlePlatform>())
          4 -> browsers=decodeSerializableElement(descriptor,4,serializer<List<String>?>())
          5 -> minify=decodeSerializableElement(descriptor,5,serializer<Boolean?>())
          6 -> sourcemap=decodeSerializableElement(descriptor,6,serializer<BundleSourcemap>())
          7 -> splitting=decodeSerializableElement(descriptor,7,serializer<Boolean?>())
          8 -> hash=decodeSerializableElement(descriptor,8,serializer<Boolean?>())
          9 -> define=decodeSerializableElement(descriptor,9,serializer<Map<String, String>>())
          10 -> mode=decodeSerializableElement(descriptor,10,serializer<String?>())
          11 -> envPrefix=decodeSerializableElement(descriptor,11,serializer<List<String>>())
          12 -> externals=decodeSerializableElement(descriptor,12,serializer<List<String>>())
          13 -> conditions=decodeSerializableElement(descriptor,13,serializer<List<String>>())
          14 -> base=decodeSerializableElement(descriptor,14,serializer<String?>())
          15 -> inlineLimit=decodeLongElement(descriptor,15)
          16 -> scripts=decodeSerializableElement(descriptor,16,serializer<SiteScriptBundling>())
          17 -> rewriteHtml=decodeSerializableElement(descriptor,17,serializer<Boolean?>())
          CompositeDecoder.DECODE_DONE -> break
          else -> error("""Unexpected index: $index""")
        }
      }
      SiteBundleSettings(entries,outDir,format,platform,browsers,minify,sourcemap,splitting,hash,define,mode,envPrefix,externals,conditions,base,inlineLimit,scripts,rewriteHtml)
    }
  }
}

/**
 * Library output of a `Bundle`: dependencies stay external and one output set is written per format.
 */
@Serializable
@SerialName("elide.web.BundleLibrary")
public data class BundleLibrary(
  /**
   * Formats to emit; replaces `BundleSettings.format`.
   */
  public val formats: List<BundleFormat> = listOf(BundleFormat.Esm),
  /**
   * Global name of an `iife` build.
   */
  public val name: String? = null,
  /**
   * Emit `.d.ts` declarations for TypeScript entries (requires `isolatedDeclarations`-clean sources).
   */
  public val types: Boolean = false,
)

/**
 * A JavaScript or TypeScript bundle.
 */
@Serializable
@SerialName("elide.web.Bundle")
public data class Bundle(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Bundle settings; at least one entry is required.
   */
  public val options: BundleSettings,
  /**
   * Build as a library instead of an application.
   */
  public val lib: BundleLibrary? = null,
) : Artifact

/**
 * A browser CSS is built for.
 */
@Serializable
@SerialName("elide.web.CssTarget")
public data class CssTarget(
  /**
   * Browser to support.
   */
  public val browser: Browser,
  /**
   * Oldest version to support, such as `120`.
   */
  public val version: String? = null,
)

/**
 * Settings of `web.css`.
 */
@Serializable
@SerialName("elide.web.CssSettings")
public data class CssSettings(
  /**
   * Minify built CSS.
   */
  public val minify: Boolean = true,
  /**
   * Browsers CSS is built for, in place of [WebSettings.browsers].
   */
  public val targets: List<CssTarget> = emptyList(),
)

/**
 * Settings of the `web` block, which sites and bundles share.
 */
@Serializable
@SerialName("elide.web.WebSettings")
public data class WebSettings(
  /**
   * CSS minification and targets.
   */
  public val css: CssSettings = CssSettings(),
  /**
   * Minify rendered HTML.
   */
  public val minifyHtml: Boolean = true,
  /**
   * Browserslist queries, such as `chrome >= 100`, for every output of the project.
   */
  public val browsers: List<String> = emptyList(),
)

/**
 * A browser, by name.
 */
@Serializable
@SerialName("elide.web.Browser")
public sealed interface Browser {
  @Serializable
  @SerialName("elide.web.Browser.Chrome")
  public data object Chrome : Browser

  @Serializable
  @SerialName("elide.web.Browser.Firefox")
  public data object Firefox : Browser

  @Serializable
  @SerialName("elide.web.Browser.Safari")
  public data object Safari : Browser

  @Serializable
  @SerialName("elide.web.Browser.Edge")
  public data object Edge : Browser

  @Serializable
  @SerialName("elide.web.Browser.Opera")
  public data object Opera : Browser

  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : Browser {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.web.Browser.OfString") {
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
 * Where a static site is hosted.
 */
@Serializable
@SerialName("elide.web.StaticSiteHost")
public enum class StaticSiteHost {
  @SerialName("workers")
  Workers,
  @SerialName("github-pages")
  Github_pages,
}

/**
 * Output module format of a bundle.
 */
@Serializable
@SerialName("elide.web.BundleFormat")
public enum class BundleFormat {
  @SerialName("esm")
  Esm,
  @SerialName("cjs")
  Cjs,
  @SerialName("iife")
  Iife,
}

/**
 * Platform a bundle resolves and targets for.
 */
@Serializable
@SerialName("elide.web.BundlePlatform")
public enum class BundlePlatform {
  @SerialName("browser")
  Browser,
  @SerialName("node")
  Node,
  @SerialName("neutral")
  Neutral,
}

/**
 * Sourcemap emission: `external` writes `.map` files and a comment, `hidden` omits the comment.
 */
@Serializable
@SerialName("elide.web.BundleSourcemap")
public enum class BundleSourcemap {
  @SerialName("none")
  None,
  @SerialName("external")
  External,
  @SerialName("inline")
  Inline,
  @SerialName("hidden")
  Hidden,
}

/**
 * Which `scripts` of a site are bundled: `auto` bundles those reaching a bare import, `all` every script, `none`
 * keeps the per-file transpile.
 */
@Serializable
@SerialName("elide.web.SiteScriptBundling")
public enum class SiteScriptBundling {
  @SerialName("auto")
  Auto,
  @SerialName("all")
  All,
  @SerialName("none")
  None,
}
