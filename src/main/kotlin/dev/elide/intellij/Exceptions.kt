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
package dev.elide.intellij

import com.intellij.openapi.externalSystem.model.ExternalSystemException
import com.intellij.openapi.util.io.toCanonicalPath
import java.nio.file.Path

/**
 * Base class for failures raised by the plugin during project resolution or task execution.
 *
 * Extending [ExternalSystemException] is deliberate: the external system infrastructure renders these with the build
 * tool window affordances (failure node, "original reason" text, quick fixes) instead of the generic internal error
 * report used for arbitrary runtime exceptions.
 */
sealed class ElidePluginException(message: String, cause: Throwable? = null) :
  ExternalSystemException(message, cause)

/** Raised when the configured Elide distribution does not contain a usable CLI binary. */
class InvalidElideHomeException(path: String) : ElidePluginException(
  Constants.Strings["errors.invalidElideHome", path],
) {
  constructor(path: Path) : this(path.toCanonicalPath())
}

/** Raised when a linked external project directory does not contain an Elide manifest. */
class MissingManifestException(projectPath: String) : ElidePluginException(
  Constants.Strings["errors.missingManifest", Constants.MANIFEST_NAME, projectPath],
)

/** Raised when a workspace manifest lists its own directory as one of its members. */
class WorkspaceMemberIsRootException(member: String) : ElidePluginException(
  Constants.Strings["errors.workspaceMemberIsRoot", member],
)

/**
 * Raised when two projects of one workspace declare the same name.
 *
 * The name is how a sibling's `project(…)` reference and the CLI's build targets address a project, so a workspace
 * that holds it twice describes no single project for either of them.
 */
class DuplicateProjectNameException(name: String, first: Path, second: Path) : ElidePluginException(
  Constants.Strings["errors.duplicateProjectName", name, first.toCanonicalPath(), second.toCanonicalPath()],
)

/**
 * Raised when the Elide CLI exits with a non-zero status. The captured [stderr] output is part of the message so the
 * sync log shows the actual failure reported by the CLI rather than only an exit code.
 */
class ElideCommandFailedException(
  val command: List<String>,
  val exitCode: Int,
  val stderr: String,
) : ElidePluginException(
  buildString {
    append(Constants.Strings["errors.commandFailed", command.joinToString(" "), exitCode])
    if (stderr.isNotBlank()) {
      append('\n')
      append(stderr)
    }
  },
)

/** Raised when the effective Elide is older than the oldest release the plugin supports. */
class UnsupportedElideVersionException(val found: String?) : ElidePluginException(
  Constants.Strings["errors.unsupportedVersion", found ?: Constants.Strings["errors.unsupportedVersion.unknown"]],
)

/** Raised when a command needs Elide components that are not installed; `elide setup` installs them. */
class MissingElideComponentException(val components: List<String>, val force: Boolean, val detail: String) :
  ElidePluginException(detail)

/** Raised when the project pins an Elide version that is not installed; `elide use` installs it. */
class MissingPinnedElideException(val version: String, val detail: String) : ElidePluginException(detail)

/** Raised when the project's `.elideversion` names no Elide version. */
class InvalidElidePinException(val detail: String) : ElidePluginException(detail)

/** Raised when the effective Elide does not satisfy the version the project manifest requires. */
class ElideVersionRejectedException(val detail: String) : ElidePluginException(detail)
