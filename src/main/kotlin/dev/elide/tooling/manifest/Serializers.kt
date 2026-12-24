@file:Suppress("RedundantVisibilityModifier", "Unused")

package dev.elide.tooling.manifest

import dev.elide.tooling.manifest.android.AndroidAab
import dev.elide.tooling.manifest.android.AndroidAar
import dev.elide.tooling.manifest.android.AndroidActivity
import dev.elide.tooling.manifest.android.AndroidApk
import dev.elide.tooling.manifest.android.AndroidApplication
import dev.elide.tooling.manifest.android.AndroidComponent
import dev.elide.tooling.manifest.android.AndroidFeature
import dev.elide.tooling.manifest.android.AndroidProvider
import dev.elide.tooling.manifest.android.AndroidReceiver
import dev.elide.tooling.manifest.android.AndroidService
import dev.elide.tooling.manifest.android.AndroidTarget
import dev.elide.tooling.manifest.android.Libraries
import dev.elide.tooling.manifest.artifacts.Archive
import dev.elide.tooling.manifest.artifacts.Artifact
import dev.elide.tooling.manifest.artifacts.ArtifactInput
import dev.elide.tooling.manifest.artifacts.ProjectArtifact
import dev.elide.tooling.manifest.artifacts.Sbom
import dev.elide.tooling.manifest.containers.ContainerImage
import dev.elide.tooling.manifest.coverage.CoverageReport
import dev.elide.tooling.manifest.coverage.CsvCoverageReport
import dev.elide.tooling.manifest.coverage.HtmlCoverageReport
import dev.elide.tooling.manifest.coverage.JvmCoverageReport
import dev.elide.tooling.manifest.coverage.XmlCoverageReport
import dev.elide.tooling.manifest.dependencies.DependencyEntry
import dev.elide.tooling.manifest.dependencies.DependencyGroup
import dev.elide.tooling.manifest.dependencies.DependencyRecipe
import dev.elide.tooling.manifest.dependencies.DependencyRequest
import dev.elide.tooling.manifest.dependencies.NativeLibraryRequest
import dev.elide.tooling.manifest.dependencies.PlatformPackage
import dev.elide.tooling.manifest.dependencies.StructuredRequest
import dev.elide.tooling.manifest.extensions.ExtensionArchive
import dev.elide.tooling.manifest.ios.IosApp
import dev.elide.tooling.manifest.ios.IosTarget
import dev.elide.tooling.manifest.ios.SwiftLibrary
import dev.elide.tooling.manifest.ios.SwiftPackage
import dev.elide.tooling.manifest.jvm.Jar
import dev.elide.tooling.manifest.jvm.JavadocJar
import dev.elide.tooling.manifest.jvm.JvmApplication
import dev.elide.tooling.manifest.jvm.MavenCoordinateSpec
import dev.elide.tooling.manifest.jvm.MavenLibraryCoordinate
import dev.elide.tooling.manifest.jvm.MavenPackage
import dev.elide.tooling.manifest.jvm.MavenPackageDependency
import dev.elide.tooling.manifest.jvm.MavenPackageSpec
import dev.elide.tooling.manifest.jvm.MavenRepository
import dev.elide.tooling.manifest.jvm.MavenRepositorySpec
import dev.elide.tooling.manifest.jvm.Micronaut
import dev.elide.tooling.manifest.jvm.ShadowJar
import dev.elide.tooling.manifest.jvm.SourceJar
import dev.elide.tooling.manifest.jvm.SpringBoot
import dev.elide.tooling.manifest.kotlin.CustomKotlinToolchain
import dev.elide.tooling.manifest.kotlin.Framework
import dev.elide.tooling.manifest.kotlin.Klib
import dev.elide.tooling.manifest.kotlin.KotlinCompilerJvmOptions
import dev.elide.tooling.manifest.kotlin.KotlinCompilerOptions
import dev.elide.tooling.manifest.kotlin.KotlinToolchain
import dev.elide.tooling.manifest.kotlin.ManagedKotlinToolchain
import dev.elide.tooling.manifest.kotlin.NativeExecutable
import dev.elide.tooling.manifest.kotlin.NativeLibrary
import dev.elide.tooling.manifest.kotlin.NativeTarget
import dev.elide.tooling.manifest.nativeimage.NativeImage
import dev.elide.tooling.manifest.nativeimage.NativeImageArtifact
import dev.elide.tooling.manifest.nativeimage.NativeImageOptions
import dev.elide.tooling.manifest.nativeimage.NativeImageSettings
import dev.elide.tooling.manifest.nativeimage.WebImage
import dev.elide.tooling.manifest.project.BuildExtension
import dev.elide.tooling.manifest.project.ExtensionSpec
import dev.elide.tooling.manifest.publishing.CentralPortal
import dev.elide.tooling.manifest.publishing.PublishingMavenRepository
import dev.elide.tooling.manifest.publishing.PublishingRepository
import dev.elide.tooling.manifest.sources.ResourceEntry
import dev.elide.tooling.manifest.sources.ResourceRoot
import dev.elide.tooling.manifest.sources.SourceSet
import dev.elide.tooling.manifest.sources.SourceSetSpec
import dev.elide.tooling.manifest.testing.TestReport
import dev.elide.tooling.manifest.testing.XmlTestReport
import dev.elide.tooling.manifest.toolchain.ToolSettings
import dev.elide.tooling.manifest.toolchain.ToolSpec
import dev.elide.tooling.manifest.web.Bundle
import dev.elide.tooling.manifest.web.BundleSettings
import dev.elide.tooling.manifest.web.SiteBundleSettings
import dev.elide.tooling.manifest.web.StaticSite
import kotlin.Number
import kotlin.Suppress
import kotlin.text.Regex
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

public object RegexSerializer : KSerializer<Regex> {
  override val descriptor: SerialDescriptor =
      PrimitiveSerialDescriptor("pkl.base.Regex", PrimitiveKind.STRING)

  override fun serialize(encoder: Encoder, `value`: Regex) {
    encoder.encodeString(value.pattern)
  }

  override fun deserialize(decoder: Decoder): Regex {
    return Regex(decoder.decodeString())
  }
}

public object NumberSerializer : KSerializer<Number> {
  override val descriptor: SerialDescriptor =
      PrimitiveSerialDescriptor("pkl.base.Number", PrimitiveKind.DOUBLE)

  override fun serialize(encoder: Encoder, `value`: Number) {
    encoder.encodeDouble(value.toDouble())
  }

  override fun deserialize(decoder: Decoder): Number {
    return decoder.decodeDouble()
  }
}

public data object Serializers {
  public val serializersModule: SerializersModule = SerializersModule {
    contextual(Regex::class, RegexSerializer)
    contextual(Number::class, NumberSerializer)
    polymorphic(TestReport::class) {
      subclass(XmlTestReport::class)
    }
    polymorphic(Artifact::class) {
      subclass(ContainerImage::class)
      subclass(Jar::class)
      subclass(SourceJar::class)
      subclass(JavadocJar::class)
      subclass(JvmApplication::class)
      subclass(ShadowJar::class)
      subclass(AndroidApk::class)
      subclass(AndroidAab::class)
      subclass(AndroidAar::class)
      subclass(AndroidFeature::class)
      subclass(NativeImage::class)
      subclass(WebImage::class)
      subclass(IosApp::class)
      subclass(SwiftLibrary::class)
      subclass(StaticSite::class)
      subclass(Bundle::class)
      subclass(Klib::class)
      subclass(Framework::class)
      subclass(NativeExecutable::class)
      subclass(ExtensionArchive::class)
      subclass(Archive::class)
      subclass(Sbom::class)
    }
    polymorphic(MavenCoordinateSpec::class) {
      subclass(MavenPackageSpec::class)
      subclass(MavenLibraryCoordinate::class)
    }
    polymorphic(StructuredRequest::class) {
      subclass(MavenPackage::class)
      subclass(NativeLibrary::class)
    }
    polymorphic(DependencyRecipe::class) {
      subclass(SpringBoot::class)
      subclass(Micronaut::class)
      subclass(Libraries::class)
    }
    polymorphic(AndroidComponent::class) {
      subclass(AndroidActivity::class)
      subclass(AndroidService::class)
      subclass(AndroidReceiver::class)
      subclass(AndroidProvider::class)
    }
    polymorphic(AndroidTarget::class) {
      subclass(AndroidApk::class)
      subclass(AndroidAab::class)
      subclass(AndroidAar::class)
      subclass(AndroidFeature::class)
    }
    polymorphic(AndroidApplication::class) {
      subclass(AndroidApk::class)
      subclass(AndroidAab::class)
    }
    polymorphic(NativeImageOptions::class) {
      subclass(NativeImageSettings::class)
    }
    polymorphic(NativeImageArtifact::class) {
      subclass(NativeImage::class)
      subclass(WebImage::class)
    }
    polymorphic(PlatformPackage::class) {
      subclass(SwiftPackage::class)
    }
    polymorphic(IosTarget::class) {
      subclass(IosApp::class)
      subclass(SwiftLibrary::class)
    }
    polymorphic(BundleSettings::class) {
      subclass(SiteBundleSettings::class)
    }
    polymorphic(NativeLibraryRequest::class) {
      subclass(NativeLibrary::class)
    }
    polymorphic(CoverageReport::class) {
      subclass(HtmlCoverageReport::class)
      subclass(XmlCoverageReport::class)
      subclass(CsvCoverageReport::class)
    }
    polymorphic(JvmCoverageReport::class) {
      subclass(HtmlCoverageReport::class)
      subclass(XmlCoverageReport::class)
      subclass(CsvCoverageReport::class)
    }
    polymorphic(KotlinCompilerOptions::class) {
      subclass(KotlinCompilerJvmOptions::class)
    }
    polymorphic(NativeTarget::class) {
      subclass(Klib::class)
      subclass(Framework::class)
      subclass(NativeExecutable::class)
    }
    polymorphic(MavenPackageDependency::class) {
      subclass(MavenPackageSpec::class)
    }
    polymorphic(MavenRepository::class) {
      subclass(MavenRepositorySpec::class)
    }
    polymorphic(ToolSpec::class) {
      subclass(ToolSettings::class)
    }
    polymorphic(ResourceEntry::class) {
      subclass(ResourceRoot::class)
    }
    polymorphic(SourceSet::class) {
      subclass(SourceSetSpec::class)
    }
    polymorphic(PublishingRepository::class) {
      subclass(PublishingMavenRepository::class)
      subclass(CentralPortal::class)
    }
    polymorphic(BuildExtension::class) {
      subclass(ExtensionSpec::class)
    }
    polymorphic(DependencyRequest::class) {
      subclass(MavenPackage::class)
      subclass(NativeLibrary::class)
    }
    polymorphic(DependencyEntry::class) {
      subclass(DependencyGroup::class)
      subclass(MavenPackage::class)
      subclass(NativeLibrary::class)
      subclass(SpringBoot::class)
      subclass(Micronaut::class)
      subclass(Libraries::class)
      subclass(SwiftPackage::class)
    }
    polymorphic(KotlinToolchain::class) {
      subclass(ManagedKotlinToolchain::class)
      subclass(CustomKotlinToolchain::class)
    }
    polymorphic(ArtifactInput::class) {
      subclass(ProjectArtifact::class)
    }
  }
}
