/*
 * Copyright (c) 2024-2025 Elide Technologies, Inc.
 *
 * Licensed under the MIT license (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 *   https://opensource.org/license/mit/
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under the License.
 */
package dev.elide.project.manifest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Pins the workspace half of the manifest contract: the member list a workspace root declares, and the references a
 * member writes as `project("model")` and `project("report").artifact("report")`.
 *
 * The fixtures are `elide project export` output, captured per project of a four-member workspace, so a regenerated model
 * that stops understanding either fails here rather than at project import time — which is exactly how a mismatch
 * surfaces: an unknown union branch is a hard decoding failure, not an ignorable unknown key.
 */
class ElideWorkspaceManifestTest {
  private fun manifest(name: String) = ElideManifests.parse(
    requireNotNull(ElideWorkspaceManifestTest::class.java.getResourceAsStream("/manifest/workspace/$name.json"))
      .use { it.reader().readText() },
  )

  @Test fun `a workspace root declares its members as relative directories`() {
    assertEquals(listOf("model", "parser", "report", "cli"), manifest("root").workspaceMembers)

    // members are declared by the root alone: Elide's workspaces are two layers deep
    assertEquals(emptyList(), manifest("parser").workspaceMembers)
  }

  @Test fun `a dependency on a sibling project decodes as a project reference`() {
    // the reference names no artifact: `model` declares exactly one, and resolving it is that project's own business
    assertEquals(
      listOf(ProjectReference(project = "model", artifact = null, test = false)),
      manifest("parser").projectReferences(),
    )

    // `.artifact(…)` narrows the reference to one of several a project may declare
    assertEquals(
      listOf(
        ProjectReference(project = "parser", artifact = null, test = false),
        ProjectReference(project = "report", artifact = "report", test = false),
      ),
      manifest("cli").projectReferences(),
    )

    // a coordinate is not a project reference, and the root declares those and nothing else
    assertEquals(emptyList(), manifest("root").projectReferences())
  }

  private fun ref(project: String) =
    """{"@type":"elide.dependencies.DependencyRequest.OfProjectArtifact","value":{"project":"$project"}}"""

  private fun group(project: String, use: String? = null, consumers: String? = null) = buildString {
    append("""{"@type":"elide.dependencies.DependencyGroup",""")
    use?.let { append(""""use":{"kind":"$it"},""") }
    consumers?.let { append(""""consumers":{"kind":"$it"},""") }
    append(""""requests":[${ref(project)}]}""")
  }

  private val bare = """{"@type":"elide.dependencies.DependencyEntry.OfProjectArtifact","value":{"project":"bare","artifact":"jar"}}"""

  @Test fun `project references follow the use and selection of their group`() {
    val manifest = ElideManifests.parse(
      """{
        "dependencies": [
          {"@type":"elide.dependencies.DependencyEntry.OfString","value":"maven:com.google.guava:guava:33.4.8-jre"},
          $bare,
          ${group("compile", use = "compileOnly")},
          ${group("processor", use = "annotationProcessor")},
          ${group("plugin", use = "kotlinCompilerPlugin")},
          ${group("host", consumers = "jvmHostTests")},
          ${group("tests", consumers = "tests")},
          ${group("instrumented", consumers = "androidInstrumentedTests")},
          ${group("native", consumers = "kotlinNative")}
        ],
        "sources": {
          "main": {"@type":"elide.sources.SourceSetSpec"},
          "test": {"@type":"elide.sources.SourceSetSpec","dependencies":[
            {"@type":"elide.dependencies.DependencyEntry.OfProjectArtifact","value":{"project":"testing"}},
            ${group("testCompile", use = "compileOnly")}
          ]},
          "androidTest": {"@type":"elide.sources.SourceSetSpec","dependencies":[
            {"@type":"elide.dependencies.DependencyEntry.OfProjectArtifact","value":{"project":"device"}}
          ]}
        }
      }""",
    )
    assertEquals(
      listOf(
        ProjectReference("bare", "jar", test = false),
        ProjectReference("compile", null, test = false, provided = true),
        ProjectReference("host", null, test = true),
        ProjectReference("tests", null, test = true),
        ProjectReference("testing", null, test = true, sourceSet = "test"),
        ProjectReference("testCompile", null, test = true, sourceSet = "test"),
      ),
      manifest.projectReferences(),
    )
    assertTrue(manifest.hasAnnotationProcessors)
  }

  @Test fun `runtime references follow the use and selection of a group`() {
    val manifest = ElideManifests.parse(
      """{"dependencies": [
        {"@type":"elide.dependencies.DependencyEntry.OfString","value":"maven:com.google.guava:guava:33.4.8-jre"},
        $bare,
        ${group("plain")},
        ${group("module", use = "modulePath")},
        ${group("runtime", use = "runtimeOnly")},
        ${group("recipe", use = "rewriteRecipe")},
        ${group("compile", use = "compileOnly")},
        ${group("processor", use = "annotationProcessor")},
        ${group("tests", consumers = "jvmHostTests")}
      ]}""",
    )
    assertEquals(
      listOf("bare" to "jar", "plain" to null, "module" to null, "runtime" to null, "recipe" to null),
      manifest.runtimeReferences().map { it.project to it.artifact },
    )
  }

  @Test fun `source set platforms are inferred only in projects declaring ios`() {
    val jvm = ElideManifests.parse("""{"sources":{"iosMain":{"@type":"elide.sources.SourceSetSpec"}}}""")
    assertEquals(dev.elide.tooling.manifest.sources.SourceSetPlatform.Jvm, jvm.platform("iosMain"))
    val mixed = ElideManifests.parse(
      """{"ios":{},"jvm":{},"sources":{"main":{"@type":"elide.sources.SourceSetSpec","platform":"common"}}}""",
    )
    assertEquals(dev.elide.tooling.manifest.sources.SourceSetPlatform.Common, mixed.platform("main"))
    assertEquals(dev.elide.tooling.manifest.sources.SourceSetPlatform.Common, mixed.platform("commonMain"))
    assertEquals(dev.elide.tooling.manifest.sources.SourceSetPlatform.Ios, mixed.platform("iosMain"))
    assertEquals(dev.elide.tooling.manifest.sources.SourceSetPlatform.Jvm, mixed.platform("test"))
    assertEquals(dev.elide.tooling.manifest.sources.SourceSetPlatform.Ios, ElideManifests.parse("""{"ios":{}}""").platform("main"))
  }

  @Test fun `an unnamed reference resolves to the single jar the referenced project declares`() {
    val model = manifest("model")

    assertEquals(listOf("main"), model.referencedSourceSets(artifact = null))
    assertEquals(listOf("main"), model.referencedSourceSets(artifact = "model"))

    // an artifact the project does not declare resolves to nothing; the CLI reports it when the build is configured
    assertEquals(emptyList(), model.referencedSourceSets(artifact = "fat"))
  }
}
