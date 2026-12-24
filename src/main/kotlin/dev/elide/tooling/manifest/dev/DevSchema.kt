@file:Suppress("RedundantVisibilityModifier", "Unused")

package dev.elide.tooling.manifest.dev

import kotlin.Boolean
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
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

/**
 * Where a project's source is hosted.
 */
@Serializable
@SerialName("elide.dev.ProjectSourceSpec")
public data class ProjectSourceSpec(
  /**
   * Platform the repository is hosted on.
   */
  public val platform: SourcePlatform? = null,
  /**
   * Repository on that platform, such as `example/app`.
   */
  public val project: String? = null,
  /**
   * Directory of the project within the repository, when it is not the root.
   */
  public val subpath: String? = null,
)

/**
 * A file `elide mcp` serves as a resource.
 */
@Serializable
@SerialName("elide.dev.McpResource")
public data class McpResource(
  /**
   * Path of the file, relative to the project root.
   */
  public val path: String,
  /**
   * Name clients list the resource under.
   */
  public val name: String = "",
  /**
   * What the resource holds, for the clients that list it.
   */
  public val description: String = "",
  /**
   * MIME type of the file; absent detects one.
   */
  public val mimeType: String? = null,
)

/**
 * Settings for Model Context Protocol (MCP) servers.
 */
@Serializable
@SerialName("elide.dev.McpSettings")
public data class McpSettings(
  /**
   * Files served as resources, beside those Elide serves.
   */
  public val resources: List<McpResource> = emptyList(),
  /**
   * Whether to register tools that run Elide as a subprocess. `false` removes `elide`, `telemetry/run`,
   * `docs/install`, `bundle/run`, `check/run`, `format/run`, `deps/install`, `test/inspect-rerun`, `profile/run` and
   * `profile/read`, with the `elide://captures` and `elide://profiles/{captureId}` resource templates. `test/run` then
   * requires build `targets`, and `run/file` rejects `sandbox`.
   */
  public val registerElide: Boolean = true,
  /**
   * MCP tools to leave out of `elide mcp`: exact names (`format/run`) or a namespace prefix (android/\*). A disabled
   * tool is absent from `tools/list` and cannot be called.
   */
  public val disabledTools: List<String> = emptyList(),
  /**
   * Whether to serve the output of `elide project advice` as a resource.
   */
  public val advice: Boolean = true,
)

/**
 * Settings of the `dev` block.
 */
@Serializable
@SerialName("elide.dev.DevSettings")
public data class DevSettings(
  /**
   * Where the project's source is hosted.
   */
  public val source: ProjectSourceSpec? = null,
  /**
   * Settings of the MCP server `elide mcp` runs for this project.
   */
  public val mcp: McpSettings? = null,
  /**
   * Whether builds, tests and `elide install` keep the editor types in `.dev/types/` (Elide's TypeScript
   * declarations and Python stubs, and the project's flag types) current; on by default. `elide types sync` and
   * `elide flags types` write them regardless.
   */
  public val types: Boolean? = null,
)

/**
 * Platform a project's source is hosted on, by name.
 */
@Serializable
@SerialName("elide.dev.SourcePlatform")
public sealed interface SourcePlatform {
  @Serializable
  @SerialName("elide.dev.SourcePlatform.Github")
  public data object Github : SourcePlatform

  @Serializable
  @SerialName("elide.dev.SourcePlatform.Gitlab")
  public data object Gitlab : SourcePlatform

  @Serializable
  @SerialName("elide.dev.SourcePlatform.Bitbucket")
  public data object Bitbucket : SourcePlatform

  @Serializable
  @SerialName("elide.dev.SourcePlatform.Git")
  public data object Git : SourcePlatform

  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : SourcePlatform {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.dev.SourcePlatform.OfString") {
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
