@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.containers

import dev.elide.tooling.manifest.artifacts.Artifact
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.emptyList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A container image holding a JAR with its runtime dependencies, or a native executable.
 */
@Serializable
@SerialName("elide.containers.ContainerImage")
public data class ContainerImage(
  /**
   * Artifacts of this project to build before this one.
   */
  override val dependsOn: List<String> = emptyList(),
  /**
   * Coordinate the image is built as; absent takes the project's name, else its directory's.
   */
  public val image: String? = null,
  /**
   * Image to build on; absent takes a Java 21 base for a JAR and a static base for a native executable.
   */
  public val base: String? = null,
  /**
   * Additional tags of the image.
   */
  public val tags: List<String> = emptyList(),
  /**
   * Where the image goes.
   */
  public val output: ContainerOutputMode = ContainerOutputMode.Daemon,
  /**
   * Manifest format the image is written in.
   */
  public val format: ContainerFormat = ContainerFormat.Docker,
  /**
   * The one artifact the image runs: a `Jvm.Jar` or a `NativeImage.NativeImage`.
   */
  public val from: List<String> = emptyList(),
) : Artifact

/**
 * Coordinate of an image, tag included or not: `my-app` or `eclipse-temurin:25-jre`.
 */
public typealias ContainerImageCoordinate = String

/**
 * Coordinate of an image without a tag or digest: `ghcr.io/example/my-app`.
 */
public typealias ContainerCoordinate = String

/**
 * Tag of an image, such as `latest` or `1.4.2`.
 */
public typealias ContainerTag = String

/**
 * Coordinate of an image with its tag or digest: `ghcr.io/example/my-app:1.4.2`.
 */
public typealias QualifiedContainerCoordinate = String

/**
 * Digest of an image, such as `sha256:…`.
 */
public typealias ContainerHash = String

/**
 * Where a built image goes.
 *
 * - `"daemon"`: loaded into the local Docker daemon.
 * - `"tarball"`: written to a tarball `docker load` reads.
 */
@Serializable
@SerialName("elide.containers.ContainerOutputMode")
public enum class ContainerOutputMode {
  @SerialName("daemon")
  Daemon,
  @SerialName("tarball")
  Tarball,
}

/**
 * Manifest format of an image.
 *
 * - `"oci"`: Open Container Initiative (OCI) image format.
 * - `"docker"`: Docker image format (Docker Image Manifest V2).
 */
@Serializable
@SerialName("elide.containers.ContainerFormat")
public enum class ContainerFormat {
  @SerialName("oci")
  Oci,
  @SerialName("docker")
  Docker,
}
