@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.artifacts

import kotlin.Boolean
import kotlin.Long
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

/**
 * What every artifact has in common. Declare one of its subclasses, such as [Archive].
 */
public interface Artifact {
  /**
   * Artifacts of this project to build before this one.
   */
  public val dependsOn: List<String>
}

/**
 * An artifact built by another project of the same workspace, consumed by this one.
 *
 * The reference names no artifact kind: whether the artifact a given dependency block resolves to
 * is one that block can consume is checked when the build is configured.
 */
@Serializable
@SerialName("elide.artifacts.ProjectArtifact")
public data class ProjectArtifact(
  /**
   * Workspace member name, or the root project's name, declaring the artifact.
   */
  public val project: String,
  /**
   * Artifact declared by that project; omit when it declares exactly one usable artifact.
   */
  public val artifact: String? = null,
  /**
   * Whether this project compiles as a *friend* of the referenced artifact: the sibling's Kotlin
   * `internal` declarations are visible to it. Only meaningful where this project compiles Kotlin
   * and only for a reference on a compile path (with no use, or under `deps.modulePath` or
   * `deps.compileOnly`); friendship is not transitive.
   */
  public val friend: Boolean = false,
) : ArtifactInput

/**
 * One thing an [Archive] carries: an artifact's published output, or files of this project.
 * Exactly one of [artifact] and [from] is set.
 */
@Serializable
@SerialName("elide.artifacts.ArchiveEntry")
public data class ArchiveEntry(
  /**
   * An artifact, built first, whose outputs the archive carries: every file and directory its task
   * declares under `.dev/artifacts`, each under its own name. A key of this project, or
   * `project("member").artifact("key")`.
   */
  public val artifact: ArtifactInput? = null,
  /**
   * A file, a directory or a glob of this project, relative to the project root. A file lands
   * under its own name; a directory contributes its contents; a glob each file it matches, at its
   * path below the pattern's last directory written without a wildcard.
   */
  public val from: String? = null,
  /**
   * Directory inside the archive the entry lands in; empty is the root.
   */
  public val into: String = "",
  /**
   * Permission bits of every file of the entry, e.g. `0o755`. Absent keeps `0o755` for a file that
   * is executable on disk and `0o644` for any other.
   */
  public val mode: Long? = null,
)

/**
 * An archive of other artifacts and project files, written to `.dev/artifacts`.
 *
 * Entries are written in the order declared, the files of one entry sorted by path, every one
 * stamped 1980-01-01 and owned by `0:0`: unchanged inputs give identical bytes.
 */
@Serializable
@SerialName("elide.artifacts.Archive")
public data class Archive(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * File name of the archive without its extension; absent takes the artifact's name. The
   * extension follows [format] and [compression]: `.tar`, `.tar.gz`, `.tar.zst`, `.tar.xz`, `.zip`.
   */
  public val name: String? = null,
  /**
   * Container format of the archive.
   */
  public val format: ArchiveFormat = ArchiveFormat.Tar,
  /**
   * Compression of a `tar`; absent is `gzip`. Not set on a `zip`.
   */
  public val compression: ArchiveCompression? = null,
  /**
   * What the archive carries. An entry needs no type name: `new { from = "LICENSE"; into = "licenses" }`.
   */
  public val entries: List<ArchiveEntry> = emptyList(),
) : Artifact

/**
 * A software bill of materials of the project's resolved dependencies, the document
 * `elide project sbom` prints, written to `.dev/artifacts/sbom/<key>/` after dependency resolution.
 */
@Serializable
@SerialName("elide.artifacts.Sbom")
public data class Sbom(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Format the document is written in.
   */
  public val format: SbomFormat = SbomFormat.Cyclonedx,
  /**
   * File name of the document; absent is `<key>.cdx.json` for CycloneDX, `<key>.spdx.json` for SPDX.
   */
  public val name: String? = null,
  /**
   * Whether to list Elide's own components as the tool's, as `elide project sbom --include-elide` does.
   */
  public val includeElide: Boolean = false,
) : Artifact

/**
 * Key an artifact is declared under in `artifacts`; it names the build task too.
 */
public typealias ArtifactName = String

/**
 * Name of a project within a workspace.
 */
public typealias ProjectName = String

/**
 * A product an artifact consumes: an artifact of this project by key, or one of another
 * workspace project (`project("member").artifact("key")`; the key may be omitted when that
 * project declares exactly one artifact the field accepts).
 */
@Serializable
@SerialName("elide.artifacts.ArtifactInput")
public sealed interface ArtifactInput {
  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : ArtifactInput {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.artifacts.ArtifactInput.OfString") {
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
 * The artifacts of a project, by name.
 */
public typealias Artifacts = Map<String, Artifact>

/**
 * Container format of an [Archive].
 */
@Serializable
@SerialName("elide.artifacts.ArchiveFormat")
public enum class ArchiveFormat {
  @SerialName("tar")
  Tar,
  @SerialName("zip")
  Zip,
}

/**
 * Compression of a `tar` [Archive]. A `zip` deflates its entries and takes none.
 */
@Serializable
@SerialName("elide.artifacts.ArchiveCompression")
public enum class ArchiveCompression {
  @SerialName("gzip")
  Gzip,
  @SerialName("zstd")
  Zstd,
  @SerialName("xz")
  Xz,
  @SerialName("none")
  None,
}

/**
 * A directory inside an archive: `/`-separated segments, none of them `.` or `..`, never
 * absolute; empty is the archive's root.
 */
public typealias ArchiveDirectory = String

/**
 * Document format of an [Sbom]: CycloneDX 1.6 JSON or SPDX 2.3 JSON.
 */
@Serializable
@SerialName("elide.artifacts.SbomFormat")
public enum class SbomFormat {
  @SerialName("cyclonedx")
  Cyclonedx,
  @SerialName("spdx")
  Spdx,
}
