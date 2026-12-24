@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.base

import kotlin.String
import kotlin.Suppress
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
 * A semantic version: `1.4.2`, `2.0.0-rc.1` or `1.0.0+build.5`.
 */
public typealias SemanticVersion = String

/**
 * A semantic version, optionally after `^`, `~`, `>`, `>=`, `<` or `<=`: `^1.4.2`.
 */
public typealias SemanticVersionRange = String

/**
 * A version named by what it is instead of by number.
 */
@Serializable
@SerialName("elide.base.SymbolicVersion")
public enum class SymbolicVersion {
  @SerialName("latest")
  Latest,
  @SerialName("stable")
  Stable,
  @SerialName("snapshot")
  Snapshot,
}

/**
 * Version of a package: an exact version, a range or a [SymbolicVersion].
 */
@Serializable
@SerialName("elide.base.PackageVersion")
public sealed interface PackageVersion {
  @Serializable(with = OfSymbolicVersion.Companion::class)
  @JvmInline
  public value class OfSymbolicVersion(
    public val `value`: SymbolicVersion,
  ) : PackageVersion {
    public companion object : KSerializer<OfSymbolicVersion> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.base.PackageVersion.OfSymbolicVersion") {
        element<SymbolicVersion>("value",isOptional=false)
      }

      override fun serialize(encoder: Encoder, `value`: OfSymbolicVersion) {
        encoder.encodeStructure(descriptor) {
          encodeSerializableElement(descriptor,0,serializer<SymbolicVersion>(),value.value)
        }
      }

      override fun deserialize(decoder: Decoder): OfSymbolicVersion = decoder.decodeStructure(descriptor) {
        var value: SymbolicVersion? = null
        while (true) {
          when (val index = decodeElementIndex(descriptor)) {
            0 -> value = decodeSerializableElement(descriptor,0,serializer<SymbolicVersion>())
            CompositeDecoder.DECODE_DONE -> break
            else -> error("""Unexpected index: $index""")
          }
        }
        OfSymbolicVersion(value!!)
      }
    }
  }

  @Serializable(with = OfString.Companion::class)
  @JvmInline
  public value class OfString(
    public val `value`: String,
  ) : PackageVersion {
    public companion object : KSerializer<OfString> {
      override val descriptor: SerialDescriptor =
          buildClassSerialDescriptor("elide.base.PackageVersion.OfString") {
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
 * Name a dependency repository is declared under.
 */
public typealias RepositoryName = String

/**
 * URL of a dependency repository, such as `https://repo.example.com/releases`.
 */
public typealias RepositoryUrl = String

/**
 * Path of a file or directory, relative to the project root unless absolute.
 */
public typealias FilePath = String

/**
 * Command line run by the shell, such as `elide run src/main.ts`.
 */
public typealias ShellCommand = String

/**
 * A domain name, such as `docs.example.com`, or `localhost`.
 */
public typealias DomainName = String

/**
 * Name of a file, without a directory: no `/`, `\` or other character a file system reserves.
 */
public typealias FileName = String

/**
 * Name of an executable.
 */
public typealias BinName = String

/**
 * A package URL (purl), such as `pkg:npm/react@19.0.0`.
 */
public typealias Purl = String
