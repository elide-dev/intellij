@file:Suppress("RedundantVisibilityModifier", "Unused")

package dev.elide.tooling.manifest.python

import kotlin.Boolean
import kotlin.String
import kotlin.Suppress
import kotlin.collections.Map
import kotlin.collections.emptyMap
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Python stub settings (`.dev/types/python/`).
 */
@Serializable
@SerialName("elide.python.PythonTypesSettings")
public data class PythonTypesSettings(
  /**
   * Whether `elide install` keeps generated Python stubs in `.dev/types/python/` current; follows
   * `dev.types` (on by default) when unset.
   */
  public val enabled: Boolean? = null,
  /**
   * Whether `elide install` writes Python stubs under `.dev/types/python/` for the Java and Kotlin
   * packages that `python.importMappings` names, and the types their API leads to; `elide check` and
   * editors read them. When unset, on only in builds that can load Java classes at run time.
   */
  public val interop: Boolean? = null,
)

/**
 * Settings of the `python` block.
 */
@Serializable
@SerialName("elide.python.PythonSettings")
public data class PythonSettings(
  /**
   * Editor and type-checker stub settings for Python.
   */
  public val types: PythonTypesSettings = PythonTypesSettings(),
  /**
   * Module-name aliases exposed to Python imports and type stubs (for example
   * `["jsoup"] = "jvm:org.jsoup"`).
   */
  public val importMappings: Map<String, String> = emptyMap(),
  /**
   * Whether Python can import the `jvm` package itself. `importMappings` aliases do not need it.
   * Applies from the next `elide install`; `--expose-jvm-package` does the same for one run.
   */
  public val exposeJvmPackage: Boolean = false,
)
