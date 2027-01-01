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
package dev.elide.intellij.project

import dev.elide.intellij.Constants
import dev.elide.intellij.LocalPklDependencies
import dev.elide.intellij.cli.ElideCommandLine
import dev.elide.intellij.cli.install
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.HexFormat
import kotlin.io.path.exists
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * Installs the dependencies of a workspace where they are not in place: an install's inputs or a lockfile changed
 * since the last one, or a package it left is gone.
 *
 * The root's install covers the Maven dependencies of every member, but no member's npm and PyPI packages, which are
 * installed in the member.
 */
internal class ElideInstalls(
  private val elideHome: Path,
  private val elideVersion: String,
  private val flags: List<String>,
  private val classifiers: List<String>,
) {
  private val ran = mutableListOf<Pair<Path, String>>()

  /** Install what [projects], the workspace root first, are missing. */
  suspend fun install(
    projects: List<Path>,
    onInstall: (Path) -> Unit = {},
    onOutput: ((line: String, stderr: Boolean) -> Unit)? = null,
  ) {
    val workspace = projects.first()
    for (project in projects) {
      val isRoot = project == workspace
      val ecosystems = if (isRoot) emptyList() else listOf("npm", "pypi")
      val classifiers = if (isRoot) classifiers else emptyList()
      val inputs = withContext(Dispatchers.IO) {
        val manifests = (if (isRoot) projects else listOf(project)).map { it.resolve(Constants.MANIFEST_NAME) }
        inputsDigest(workspace, project, manifests, listOf(elideVersion, flags, classifiers, ecosystems).toString())
          .takeUnless { isInstalled(project, it) }
      } ?: continue
      onInstall(project)
      ElideCommandLine.at(elideHome, project, flags).install(classifiers, ecosystems, onOutput)
      ran += project to inputs
    }
  }

  /**
   * Record the installs that ran. Called once the sync has read the classpaths, which may add to the lockfile; a sync
   * that fails before that installs again.
   */
  suspend fun record() = withContext(Dispatchers.IO) {
    for ((project, inputs) in ran) {
      val record = JsonObject(
        mapOf(
          "inputs" to JsonPrimitive(inputs),
          "lockfiles" to JsonPrimitive(digest(project, lockfiles(project))),
          "packages" to JsonArray(installedPackages(project).map(::JsonPrimitive)),
        ),
      )
      val file = project.resolve(RECORD)
      Files.createDirectories(file.parent)
      Files.writeString(file, record.toString())
    }
  }

  private fun isInstalled(project: Path, inputs: String): Boolean {
    val record = try {
      Json.parseToJsonElement(Files.readString(project.resolve(RECORD))) as? JsonObject ?: return false
    } catch (_: IOException) {
      return false
    } catch (_: SerializationException) {
      return false
    }
    return record["inputs"]?.jsonPrimitive?.content == inputs &&
      record["lockfiles"]?.jsonPrimitive?.content == digest(project, lockfiles(project)) &&
      // follows links: a package linking into a store that is gone is not installed
      record["packages"]?.jsonArray.orEmpty().all { project.resolve(it.jsonPrimitive.content).exists() }
  }

  companion object {
    /** What the last successful install of a project was run with and left behind. */
    private const val RECORD = ".dev/ide/intellij-install.json"

    private val PACKAGE_LOCKFILE = Regex(
      """aube-lock\.yaml|pnpm-lock\.yaml|package-lock\.json|npm-shrinkwrap\.json|yarn\.lock|bun\.lockb?|pylock.*\.toml""",
    )
    private val INCLUDED_REQUIREMENTS =
      Regex("""^\s*(?:-r|-c|--requirement|--constraint)[=\s]*([^\s#]+)""", RegexOption.MULTILINE)
    private val WORKSPACES = Regex(""""workspaces"\s*:""")

    /**
     * The files `elide install` reads the npm and PyPI requirements of [project] from: the
     * [Constants.DEPENDENCY_FILES], listed whether or not they exist, the requirements files those include, and the
     * packages of an npm workspace.
     */
    fun dependencyInputs(project: Path): Set<Path> = buildSet {
      Constants.DEPENDENCY_FILES.mapTo(this, project::resolve)
      addIncludedRequirements(project.resolve("requirements.txt"))
      if (isNpmWorkspace(project)) addNpmPackages(project)
    }

    /** The lockfiles of [project]: Elide's own, and those of its npm and PyPI packages beside the manifest. */
    fun lockfiles(project: Path): List<Path> =
      entries(project.resolve(Constants.OUTPUT_DIR)).filter { Constants.isLockfileName(it.name) && it.isRegularFile() } +
        entries(project).filter { PACKAGE_LOCKFILE.matches(it.name) }

    private fun inputsDigest(workspace: Path, project: Path, manifests: List<Path>, request: String): String =
      digest(project, LocalPklDependencies.files(workspace, manifests) + dependencyInputs(project), request)

    private fun digest(project: Path, files: Collection<Path>, seed: String = ""): String {
      val digest = MessageDigest.getInstance("SHA-256")
      digest.update(seed.toByteArray())
      for (file in files.sorted()) {
        val content = try {
          Files.readAllBytes(file)
        } catch (_: IOException) {
          continue
        }
        digest.update("\u0000${project.relativize(file)}\u0000${content.size}\u0000".toByteArray())
        digest.update(content)
      }
      return HexFormat.of().formatHex(digest.digest())
    }

    /** Every installed npm and PyPI package, and what `.dev/dependencies` holds, relative to [project]. */
    private fun installedPackages(project: Path): List<String> {
      val dependencies = project.resolve(Constants.OUTPUT_DIR).resolve("dependencies")
      val npm = dependencyInputs(project).filter { it.name == "package.json" }.map { it.parent }
      val modules = (listOf(dependencies.resolve("npm")) + npm).map { it.resolve("node_modules") }
      return (listOf(dependencies, dependencies.resolve("pypi/site-packages")) + modules)
        .flatMap(::packages)
        .flatMap { if (it.name.startsWith("@")) packages(it) else listOf(it) }
        .map { project.relativize(it).toString() }
    }

    /** Entries of [directory] that are packages: tools keep caches of their own (`.vite`, `__pycache__`) beside them. */
    private fun packages(directory: Path): List<Path> =
      entries(directory).filter { !it.name.startsWith(".") && it.name != "__pycache__" }

    private fun entries(directory: Path): List<Path> = try {
      directory.listDirectoryEntries().sorted()
    } catch (_: IOException) {
      emptyList()
    }

    /** Add the local files [file] names with `-r` or `-c`, and those they name. */
    private fun MutableSet<Path>.addIncludedRequirements(file: Path) {
      for (match in INCLUDED_REQUIREMENTS.findAll(read(file))) {
        val named = match.groupValues[1]
        if ("://" in named) continue
        val included = try {
          file.resolveSibling(named).normalize()
        } catch (_: InvalidPathException) {
          continue
        }
        if (add(included)) addIncludedRequirements(included)
      }
    }

    private fun isNpmWorkspace(project: Path): Boolean =
      listOf("pnpm-workspace.yaml", "aube-workspace.yaml").any { project.resolve(it).exists() } ||
        WORKSPACES.containsMatchIn(read(project.resolve("package.json")))

    /** Add every `package.json` below [project]; one the workspace leaves out costs at most an idle install. */
    private fun MutableSet<Path>.addNpmPackages(project: Path) {
      Files.walkFileTree(
        project,
        object : SimpleFileVisitor<Path>() {
          override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult =
            if (dir != project && (dir.name == "node_modules" || dir.name.startsWith("."))) FileVisitResult.SKIP_SUBTREE
            else FileVisitResult.CONTINUE

          override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            if (file.name == "package.json") add(file)
            return FileVisitResult.CONTINUE
          }

          override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
        },
      )
    }

    private fun read(file: Path): String = try {
      Files.readString(file)
    } catch (_: IOException) {
      ""
    }
  }
}
