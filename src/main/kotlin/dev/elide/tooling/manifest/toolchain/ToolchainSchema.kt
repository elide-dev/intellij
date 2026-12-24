@file:Suppress("RedundantVisibilityModifier", "Unused")

package dev.elide.tooling.manifest.toolchain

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
 * One downloadable archive or file of a tool, for one platform.
 */
@Serializable
@SerialName("elide.toolchain.ToolArchive")
public data class ToolArchive(
  /**
   * `https` URL of the archive or file; `http` only to a loopback host (checked on the host side).
   */
  public val url: String,
  /**
   * SRI digest (`sha256-<base64>` or `sha512-<base64>`) the bytes must match. Without one, the SHA-256 of
   * the first download is recorded in the lockfile and enforced afterwards.
   */
  public val integrity: String? = null,
  /**
   * How to unpack: `tar.gz`, `tar.xz`, `zip`, or `file` for a bare file. Inferred from the URL's file name
   * when omitted (`.tar.gz`/`.tgz`, `.tar.xz`/`.txz`, `.zip`, else `file`).
   */
  public val format: String? = null,
)

/**
 * A managed tool declared with more than its version.
 */
@Serializable
@SerialName("elide.toolchain.ToolSettings")
public data class ToolSettings(
  /**
   * Exact version of the tool.
   */
  public val version: String,
  /**
   * Explicit archives by host tag (`linux-amd64`, `linux-arm64`, `macos-amd64`, `macos-arm64`,
   * `windows-amd64`, `windows-arm64`), with `any` as the fallback. When non-empty nothing is resolved over
   * the network besides these URLs, whatever the tool's name.
   */
  public val platforms: Map<String, ToolArchive> = emptyMap(),
  /**
   * `github:` tools only: release asset name for a platform, `*` matching any run of characters; overrides
   * automatic matching.
   */
  public val assets: Map<String, String> = emptyMap(),
  /**
   * `github:` tools only: release tag. By default `v<version>` is tried, then `<version>`.
   */
  public val tag: String? = null,
  /**
   * Directories relative to the tool's home put on `PATH`. By default `bin` when it exists, else the home
   * itself.
   */
  public val bin: List<String> = emptyList(),
  /**
   * Variables exported to processes that see the tool; `{home}` in a value expands to the tool's home.
   */
  public val env: Map<String, String> = emptyMap(),
  /**
   * `rust` only: components passed to `rustup toolchain install`.
   */
  public val components: List<String> = emptyList(),
  /**
   * `rust` only: targets passed to `rustup toolchain install`.
   */
  public val targets: List<String> = emptyList(),
  /**
   * `rust` only: `rustup` profile, `minimal`, `default` or `complete`; `default` when omitted.
   */
  public val profile: String? = null,
) : ToolSpec

/**
 * Name a toolchain entry is declared under.
 *
 * `elide` is the running Elide, whose entry is a version or range it must satisfy. `node`, `bun`, `java` and
 * `rust` are provisioned by Elide's own resolvers. `github:<owner>/<repo>` installs a release asset of that
 * repository. Any other name lists its archives in [ToolSettings.platforms].
 */
public typealias ToolName = String

/**
 * A tool declaration: an exact version (for `java` optionally after a distribution, as in `"zulu-21.0.5"`, or
 * `"bundled"` or `"system"`), or settings.
 */
@Serializable
@SerialName("elide.toolchain.ToolSpec")
public sealed interface ToolSpec {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : ToolSpec {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.toolchain.ToolSpec.OfString") {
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
 * A project's toolchain: the Elide versions it accepts and the tools Elide manages for it, keyed by [ToolName].
 */
public typealias Toolchain = Map<String, ToolSpec>
