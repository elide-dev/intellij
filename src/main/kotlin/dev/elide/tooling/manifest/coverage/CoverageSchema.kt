@file:Suppress("RedundantVisibilityModifier", "Unused", "EnumEntryName")

package dev.elide.tooling.manifest.coverage

import kotlin.Boolean
import kotlin.Double
import kotlin.String
import kotlin.Suppress
import kotlin.collections.List
import kotlin.collections.emptyList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A coverage report in one format.
 */
public interface CoverageReport {
  /**
   * Name of the report; its format's unless set.
   */
  public val name: String
}

/**
 * Report format written by the JVM collector (JaCoCo).
 */
public interface JvmCoverageReport : CoverageReport

/**
 * JVM coverage as HTML pages.
 */
@Serializable
@SerialName("elide.coverage.HtmlCoverageReport")
public data class HtmlCoverageReport(
  /**
   * Name of the report; its format's unless set.
   */
  override val name: String,
) : JvmCoverageReport

/**
 * JVM coverage as XML.
 */
@Serializable
@SerialName("elide.coverage.XmlCoverageReport")
public data class XmlCoverageReport(
  /**
   * Name of the report; its format's unless set.
   */
  override val name: String,
) : JvmCoverageReport

/**
 * JVM coverage as CSV.
 */
@Serializable
@SerialName("elide.coverage.CsvCoverageReport")
public data class CsvCoverageReport(
  /**
   * Name of the report; its format's unless set.
   */
  override val name: String,
) : JvmCoverageReport

/**
 * Minimum JVM coverage for `elide test` to pass, over every analyzed class in the run. Unset
 * ratios are not enforced; a set one fails the run when coverage is missing or measured nothing.
 */
@Serializable
@SerialName("elide.coverage.JvmCoverageMinimum")
public data class JvmCoverageMinimum(
  /**
   * Minimum ratio of covered lines.
   */
  public val line: Double? = null,
  /**
   * Minimum ratio of covered branches.
   */
  public val branch: Double? = null,
)

/**
 * Minimum guest JavaScript/TypeScript coverage for `elide test` to pass. Unset ratios are not
 * enforced; a set one fails the run when coverage is missing or measured nothing.
 */
@Serializable
@SerialName("elide.coverage.JsCoverageMinimum")
public data class JsCoverageMinimum(
  /**
   * Minimum ratio of covered lines.
   */
  public val line: Double? = null,
)

/**
 * Minimum guest Python coverage for `elide test` to pass. Unset ratios are not enforced; a set one
 * fails the run when coverage is missing or measured nothing.
 */
@Serializable
@SerialName("elide.coverage.PythonCoverageMinimum")
public data class PythonCoverageMinimum(
  /**
   * Minimum ratio of covered lines.
   */
  public val line: Double? = null,
)

/**
 * Settings for JVM coverage, collected by JaCoCo.
 */
@Serializable
@SerialName("elide.coverage.JvmCoverageSettings")
public data class JvmCoverageSettings(
  /**
   * Coverage reports to be generated; each collecting task writes them under its own report root.
   */
  public val reports: List<JvmCoverageReport> = emptyList(),
  /**
   * Class-name patterns the agent must not instrument, in JaCoCo's own syntax (`*` and `?`
   * wildcards). Generated and build-time-only code belongs here: instrumenting it costs startup
   * and reports coverage nothing can exercise.
   */
  public val excludes: List<String> = emptyList(),
  /**
   * Minimum coverage enforced by `elide test`; reports are still written when it is not met.
   */
  public val minimum: JvmCoverageMinimum = JvmCoverageMinimum(),
)

/**
 * Settings for guest JavaScript/TypeScript coverage.
 */
@Serializable
@SerialName("elide.coverage.JsCoverageSettings")
public data class JsCoverageSettings(
  /**
   * Source roots to report coverage for; empty reports everything under the project root.
   */
  public val paths: List<String> = emptyList(),
  /**
   * Minimum coverage enforced by `elide test`; reports are still written when it is not met.
   */
  public val minimum: JsCoverageMinimum = JsCoverageMinimum(),
)

/**
 * Settings for guest Python coverage. Virtual environments, installed packages and the standard
 * library are never reported.
 */
@Serializable
@SerialName("elide.coverage.PythonCoverageSettings")
public data class PythonCoverageSettings(
  /**
   * Source roots to report coverage for; empty reports everything under the project root.
   */
  public val paths: List<String> = emptyList(),
  /**
   * Minimum coverage enforced by `elide test`; reports are still written when it is not met.
   */
  public val minimum: PythonCoverageMinimum = PythonCoverageMinimum(),
)

/**
 * Coverage settings for a project, independent of the task that measures it.
 */
@Serializable
@SerialName("elide.coverage.CoverageSettings")
public data class CoverageSettings(
  /**
   * Whether coverage is collected. Off by default: enable it here, or pass `--coverage`.
   */
  public val enabled: Boolean = false,
  /**
   * Which tasks collect when [enabled]. Instrumenting a program run forks a JVM and attaches an
   * agent, which a project reporting coverage for its tests never asked to pay for, so `tests` is
   * the default; `--coverage` always collects from whichever task it was passed to.
   */
  public val scope: CoverageScope = CoverageScope.Tests,
  /**
   * Reports, exclusions and minimum for JVM code.
   */
  public val jvm: JvmCoverageSettings = JvmCoverageSettings(),
  /**
   * Source roots and minimum for JavaScript and TypeScript.
   */
  public val js: JsCoverageSettings = JsCoverageSettings(),
  /**
   * Source roots and minimum for Python.
   */
  public val python: PythonCoverageSettings = PythonCoverageSettings(),
)

/**
 * A coverage ratio: covered over total, from `0.0` (nothing) to `1.0` (everything).
 */
public typealias CoverageRatio = Double

/**
 * Task kinds which collect coverage once it is enabled.
 */
@Serializable
@SerialName("elide.coverage.CoverageScope")
public enum class CoverageScope {
  @SerialName("tests")
  Tests,
  @SerialName("runs")
  Runs,
  @SerialName("all")
  All,
}
