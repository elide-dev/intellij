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
package dev.elide.intellij.execution

import com.intellij.build.BuildViewManager
import com.intellij.execution.Executor
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.target.LanguageRuntimeType
import com.intellij.execution.target.TargetEnvironmentAwareRunProfile
import com.intellij.execution.target.TargetEnvironmentConfiguration
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunConfiguration
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunnableState
import com.intellij.openapi.project.Project
import com.intellij.util.execution.ParametersListUtil
import dev.elide.intellij.Constants
import dev.elide.intellij.android.testing.ElideAndroidTestParser
import dev.elide.intellij.cli.ElideCli
import dev.elide.intellij.execution.coverage.ElideCoverageProgramRunner
import dev.elide.intellij.project.model.ElideEntrypointInfo
import dev.elide.intellij.project.model.ElideEntrypointInfo.Kind
import dev.elide.intellij.project.model.buildCommandLine
import org.jdom.Element
import javax.swing.Icon

/** Elide run configuration type. */
class ElideRunConfiguration(
  project: Project,
  factory: ConfigurationFactory,
  name: String
) : ExternalSystemRunConfiguration(
  /* externalSystemId = */ Constants.SYSTEM_ID,
  /* project = */ project,
  /* factory = */ factory,
  /* name = */ name,
), TargetEnvironmentAwareRunProfile {
  var entrypointKind: ElideEntrypointInfo.Kind? = null
  var entrypointValue: String? = null

  /**
   * Whether this configuration can be debugged over JDWP, which decides if the IDE offers the "Debug" action for it.
   *
   * JVM run/test entrypoints and explicit build targets can expose a JDWP server. Guest-language run entrypoints
   * activate CDP/DAP instead, neither of which the IDE's Java debugger speaks.
   */
  val supportsDebugger: Boolean
    get() = supportsDebugger(settings.taskNames, entrypointKind, entrypointValue)

  /**
   * The Elide command line backing this configuration.
   *
   * Parsing goes through [ParametersListUtil] so quoted arguments (entrypoint paths or script arguments containing
   * spaces) survive a round trip through the editor.
   */
  var rawCommandLine: String
    get() = ParametersListUtil.join(settings.taskNames)
    set(value) {
      settings.taskNames = ParametersListUtil.parse(value)
    }

  override fun getIcon(): Icon {
    return Constants.Icons.ELIDE
  }

  override fun checkConfiguration() {
    super.checkConfiguration()

    // an empty argument vector is not a run: the task manager has nothing to execute, and a bare `elide` would drop
    // the user into the interactive REPL
    if (settings.taskNames.none { it.isNotBlank() }) {
      throw RuntimeConfigurationError(Constants.Strings["execution.error.emptyCommandLine"])
    }
  }

  override fun canRunOn(target: TargetEnvironmentConfiguration): Boolean {
    return true
  }

  override fun getDefaultLanguageRuntimeType(): LanguageRuntimeType<*>? {
    return LanguageRuntimeType.EXTENSION_NAME.findExtension(ElideRuntimeType::class.java)
  }

  override fun getDefaultTargetName(): String? {
    return options.remoteTarget
  }

  override fun setDefaultTargetName(targetName: String?) {
    options.remoteTarget = targetName
  }

  override fun getState(executor: Executor, env: ExecutionEnvironment): RunProfileState? {
    // keyed on the runner rather than the executor: only ElideDebugRunner knows how to attach to the JDWP server the
    // debugger flag starts, and the platform's own debug runner needs the state it builds itself
    if (ElideDebugRunner.RUNNER_ID == env.runner.runnerId) {
      // the flags the IDE adds go on a *copy* of the settings: the command line the user typed is persisted as-is,
      // and re-running the same configuration without the debugger must not inherit the flag
      val debugSettings = settings.clone().apply { taskNames = debugCommandLine(taskNames) }

      // `debug = false` keeps the platform from allocating the debug port and fork socket its own debug runner needs;
      // ElideDebugRunnableState brings the connection the CLI's JDWP server expects instead
      return ElideDebugRunnableState(debugSettings, project, this, env).also { copyUserDataTo(it) }
    }

    // a run started under the coverage executor collects coverage, and a test run streams TAP so
    // ElideTestsExecutionConsoleManager can render it as a test tree; like the debugger flag both go on a copy of
    // the settings, leaving the persisted command line as the user wrote it
    val coverage = ElideCoverageProgramRunner.RUNNER_ID == env.runner.runnerId
    val commandLine = executionCommandLine(settings.taskNames, coverage) ?: settings.taskNames
    val runSettings = settings.clone().apply { taskNames = commandLine }

    // the debug flag mirrors the platform's own reading of the executor: this state differs from the one
    // `super.getState` builds only in the command line it runs
    val debug = DefaultDebugExecutor.EXECUTOR_ID == executor.id

    return ExternalSystemRunnableState(runSettings, project, debug, this, env).also { state ->
      copyUserDataTo(state)

      // a build belongs in the Build window, the way it does for every other build system: naming a progress
      // listener of its own sends the run's build tree there instead of to a view of the Run window, and the
      // platform's own runner hides the run content whose console that view would have been
      if (reportsToBuildView(commandLine) && ElideAndroidTestParser.targets(commandLine).isEmpty()) {
        state.putUserData(PROGRESS_LISTENER_KEY, BuildViewManager::class.java)
      }
    }
  }

  override fun readExternal(element: Element) {
    super.readExternal(element)
    element.readExternalString(ENTRYPOINT_VALUE_KEY) { entrypointValue = it }
    element.readExternalString(ENTRYPOINT_KIND_KEY) { kind ->
      // tolerate kinds written by a newer plugin version: an unknown name must not break workspace loading
      entrypointKind = ElideEntrypointInfo.Kind.entries.find { it.name == kind }
    }
  }

  override fun writeExternal(element: Element) {
    super.writeExternal(element)
    entrypointValue?.let { element.writeExternalString(ENTRYPOINT_VALUE_KEY, it) }
    entrypointKind?.let { element.writeExternalString(ENTRYPOINT_KIND_KEY, it.name) }
  }

  private fun Element.writeExternalString(key: String, value: String) {
    val childElement = Element(key)
    childElement.setText(value)
    this.addContent(childElement)
  }

  private fun Element.readExternalString(key: String, consumer: (String) -> Unit) {
    val childElement = getChild(key) ?: return
    val value = childElement.getText()
    consumer(value)
  }

  internal companion object {
    private const val ENTRYPOINT_VALUE_KEY = "elideEntrypointValue"
    private const val ENTRYPOINT_KIND_KEY = "elideEntrypointKind"

    /** Entrypoint file extensions that run on the JVM, and are therefore debuggable over JDWP. */
    private val JVM_ENTRYPOINT_EXTENSIONS = setOf("kt", "kts", "java", "jar", "class")

    /**
     * Returns the command line a debug run of [taskNames] executes.
     *
     * Everything an ordinary run of the same command line adds still applies: a debugged `elide test` keeps
     * `--reporter=tap`, so its results reach the test tree while the debugger is attached instead of piling up in a
     * console. Coverage is not collected: the coverage executor has a runner of its own, and this is not it.
     */
    fun debugCommandLine(taskNames: List<String>): List<String> {
      val commandLine = buildCommandLine(taskNames) ?: taskNames
      return debuggerCommandLine(executionCommandLine(commandLine, coverage = false) ?: commandLine)
    }

    /**
     * Returns [taskNames] with [ElideCli.DEBUGGER] in the command's option position. Build options follow their
     * explicit targets and precede passthrough arguments. Android debug targets establish JDWP themselves.
     */
    fun debuggerCommandLine(taskNames: List<String>): List<String> {
      val commandLine = buildCommandLine(taskNames) ?: taskNames
      val invocation = ElideCli.parse(commandLine)
      val targets = ElideCli.buildTargets(commandLine, invocation)
      if (invocation.command == ElideCli.BUILD) {
        require(targets.isNotEmpty()) { Constants.Strings["execution.error.debugBuildTargetRequired"] }
        if (targets.all { it.substringAfterLast(':').startsWith("android-debug-") }) return commandLine
      }
      if (ElideCli.flagIndex(commandLine, invocation, ElideCli.DEBUGGER) >= 0) return commandLine
      val index = when {
        invocation.command == ElideCli.BUILD -> invocation.passthroughIndex.takeIf { it >= 0 } ?: commandLine.size
        invocation.command != null -> invocation.commandIndex + 1
        else -> 0
      }

      return commandLine.toMutableList().apply { add(index, ElideCli.DEBUGGER.option) }
    }

    /** Returns whether the entrypoint described by [taskNames], [kind] and [value] runs on a debuggable JVM. */
    fun supportsDebugger(taskNames: List<String>, kind: Kind?, value: String?): Boolean {
      val commandLine = buildCommandLine(taskNames) ?: taskNames
      val invocation = ElideCli.parse(commandLine)
      val command = invocation.command
      if (command == ElideCli.BUILD) return ElideCli.buildTargets(commandLine, invocation).isNotEmpty()
      if (command != ElideCli.RUN && command != ElideCli.TEST) return false

      return when (kind) {
        Kind.JvmMainClass -> true
        // manifest scripts are shell commands, not guest code, so there is nothing to attach to
        Kind.Script -> false
        // `elide test --debugger` puts the test JVM behind the same suspended JDWP server `elide run` uses
        Kind.JvmTest -> true
        // Artifact entrypoints only support debugging through their explicit build invocation.
        Kind.Artifact -> false
        Kind.Generic -> value?.substringAfterLast('.')?.lowercase() in JVM_ENTRYPOINT_EXTENSIONS
        // hand-written command lines carry no entrypoint metadata, so the CLI's own resolution decides: `entrypoint`
        // from the manifest first, then `jvm.main`, and for a test run the test sources it discovers. A JVM project
        // therefore speaks JDWP; a guest one answers with CDP/DAP instead and the attach fails visibly
        null -> true
      }
    }

    /**
     * Returns the command line a run of [taskNames] executes, or `null` when it is the one the user typed.
     *
     * Two flags are added by the IDE rather than by hand: `--coverage`, when the run was started under the coverage
     * executor and [coverage] is therefore set, and `--reporter=tap`, which every test run the IDE renders as a
     * test tree needs. A run that needs neither keeps its command line, and with it the state the platform builds.
     */
    fun executionCommandLine(taskNames: List<String>, coverage: Boolean): List<String>? {
      val withCoverage = if (coverage) coverageCommandLine(taskNames) else null

      return tapCommandLine(withCoverage ?: taskNames) ?: withCoverage
    }

    /**
     * Returns [taskNames] with coverage collection turned on, or [taskNames] itself when it already asks for it.
     *
     * `--coverage` is a global flag, so it is placed right after the command the way `--reporter` is: before any
     * path narrowing the run, and before the `--` separator, past which it would belong to the test runner. A
     * command line that names the flag is left alone whatever value it carries — `--coverage=false` turns
     * collection off, and a run configuration that says so was written that way on purpose.
     */
    fun coverageCommandLine(taskNames: List<String>): List<String> {
      val invocation = ElideCli.parse(taskNames)
      if (ElideCli.flagIndex(taskNames, invocation, ElideCli.COVERAGE) >= 0) return taskNames

      return taskNames.toMutableList().apply { add(invocation.commandIndex + 1, ElideCli.COVERAGE.option) }
    }

    /**
     * Returns whether a run of [taskNames] can produce coverage the IDE can display.
     *
     * Only `elide test` writes coverage to disk: the flag is global, and `elide run --coverage` does report, but it
     * prints a summary table and leaves no report file behind, so there is nothing for the IDE to attach.
     */
    fun supportsCoverage(taskNames: List<String>): Boolean = ElideCli.parse(taskNames).command == ElideCli.TEST

    /**
     * Returns whether a run of [taskNames] builds or checks the project, and therefore belongs in the Build window.
     *
     * The vector is read the way the task manager runs it: a configuration created for a task of the tool window
     * carries the target's model name (`:compile-kotlin-main`), which reaches the CLI as `elide build`, so the
     * translation happens here too rather than only at the point of execution.
     */
    fun reportsToBuildView(taskNames: List<String>): Boolean {
      val commandLine = buildCommandLine(taskNames) ?: taskNames
      val command = ElideCli.parse(commandLine).command

      return command == ElideCli.BUILD || command == ElideCli.CHECK
    }

    /**
     * Returns [taskNames] with the TAP reporter selected, or `null` when the command line is not a test run the
     * IDE should take over the console of.
     *
     * A command line that already names a reporter to `test` is left alone, whichever one it names: the user asked
     * for that output, and `--reporter=tap` typed by hand is honoured the same way, so both reach the test tree. A
     * `--reporter` past the `--` separator belongs to the test runner and does not count as one.
     */
    fun tapCommandLine(taskNames: List<String>): List<String>? {
      val invocation = ElideCli.parse(taskNames)
      if (invocation.command != ElideCli.TEST) return null
      if (reporter(taskNames, invocation) != null) return null

      // the flag belongs to `test`, so it lands right after it, before any path narrowing the run and before the
      // `--` separator, where the CLI would hand it to the test runner instead
      // the saved reports are what a failed case is replayed from, so they are asked for unless the user chose
      val option = "${ElideCli.REPORTER.longOption}=$TAP_REPORTER"
      val end = invocation.passthroughIndex.takeIf { it >= 0 } ?: taskNames.size
      val chosen = taskNames.subList(0, end).any { it == "--report" || it.startsWith("--report=") || it == "--no-report" }
      return taskNames.toMutableList().apply {
        add(invocation.commandIndex + 1, option)
        if (!chosen) add(invocation.commandIndex + 2, "--report=$REPLAY_REPORTS")
      }
    }

    /** Returns whether a run of [taskNames] streams TAP 13 on standard output. */
    fun emitsTap(taskNames: List<String>): Boolean {
      val invocation = ElideCli.parse(taskNames)

      return invocation.command == ElideCli.TEST && reporter(taskNames, invocation) == TAP_REPORTER
    }

    /**
     * The reporter [taskNames] selects, in either the attached or the separated form, or `null` for none.
     *
     * Only the reporter Elide itself parses counts: [ElideCli.flagIndex] ignores a `--reporter` sitting past the
     * `--` separator, which the CLI forwards to the test runner, and one standing as another flag's value.
     *
     * A `--reporter` with no value token behind it reads as the empty reporter, the value its attached form
     * `--reporter=` carries. The CLI rejects either way of writing it, but the flag is named, and answering `null`
     * for it would have [tapCommandLine] add a second `--reporter` to a command line that already shows one.
     */
    private fun reporter(taskNames: List<String>, invocation: ElideCli.Invocation): String? {
      val index = ElideCli.flagIndex(taskNames, invocation, ElideCli.REPORTER)
      if (index < 0) return null

      val option = checkNotNull(ElideCli.REPORTER.longOption)
      val token = taskNames[index]
      // the separated form keeps its value in the next token, which a `--reporter` last on the line does not have
      if (token == option) return taskNames.getOrNull(index + 1) ?: ""

      return token.substringAfter('=')
    }

    /** Reports a test run saves: the pages, and the JSON its reproductions are replayed from. */
    const val REPLAY_REPORTS = "html,junit,json"

    /** Value of `--reporter` that makes the CLI stream TAP 13 on standard output. */
    private const val TAP_REPORTER = "tap"
  }
}
