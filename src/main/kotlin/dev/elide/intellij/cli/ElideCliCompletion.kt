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
package dev.elide.intellij.cli

import com.intellij.util.execution.ParametersListUtil
import dev.elide.intellij.Constants
import dev.elide.intellij.cli.ElideCli.FlagValue
import dev.elide.intellij.project.model.ElideBuildTaskInfo
import dev.elide.intellij.project.model.ElideEntrypointInfo
import dev.elide.intellij.project.model.ElideProjectInfo
import dev.elide.intellij.project.model.fullCommandLine

/**
 * Completion variants for an Elide command line, derived from the [ElideCli] schema.
 *
 * The functions here are pure and take the tokens *preceding* the word being completed, so the run configuration
 * editor and the "run anything" popup offer the same suggestions for the same input.
 */
object ElideCliCompletion {
  /**
   * A single completion variant.
   *
   * @param text Text inserted when the variant is chosen.
   * @param descriptionKey Key of the variant's description in the plugin's string bundle.
   * @param descriptionArgs Arguments formatted into the description, in the order the string takes them.
   */
  data class Variant(
    val text: String,
    val descriptionKey: String,
    val descriptionArgs: List<String> = emptyList(),
  )

  /**
   * Returns the tokens of [text] that precede the word at [caret], which is the context [tasks] and [flags] complete
   * against.
   *
   * The word under the caret is excluded: it is the prefix the completion popup filters variants by, and is not yet
   * a decided argument. A caret that sits right after whitespace starts a new word, so nothing is dropped.
   */
  fun context(text: String, caret: Int): List<String> {
    val offset = caret.coerceIn(0, text.length)
    val tokens = ParametersListUtil.parse(text.substring(0, offset))

    return if (text.getOrNull(offset - 1)?.isWhitespace() != false) tokens else tokens.dropLast(1)
  }

  /**
   * Returns the commands, entrypoints and positional arguments that may follow [typed].
   *
   * With nothing typed yet, the project's entrypoints come first, followed by every command. After a command, only
   * the arguments that command accepts are offered, which for `build` includes the tasks [info] lists for the
   * project. A project that has not been synced (or none at all) contributes nothing, leaving the CLI's own schema.
   */
  fun tasks(typed: List<String>, info: ElideProjectInfo?): List<Variant> {
    val schema = Schema.of(info?.capabilities?.capabilities)
    val invocation = schema.parse(typed)
    if (invocation.passthroughIndex >= 0 || typed.endsWithFlagValue(invocation)) return emptyList()

    val entrypoints = info?.entrypoints.orEmpty()
    val command = invocation.command ?: return entrypoints.map { it.variant(it.fullCommandLine) } +
      schema.commands.map { Variant(it.name, it.descriptionKey) }

    // `elide run` takes a file or a named manifest script as its positional; the project's JVM entrypoint is what a
    // bare `run` resolves to, so it has no positional form of its own
    if (command.name == ElideCli.RUN.name) {
      val positionals = entrypoints.filter {
        it.kind == ElideEntrypointInfo.Kind.Script || it.kind == ElideEntrypointInfo.Kind.Generic
      }

      return positionals.map { it.variant(ParametersListUtil.join(it.value)) } + passthroughVariant()
    }

    val positionals = command.positionals.map { name ->
      val key = "cli.positional.${command.name}.$name"
      Variant(name, if (Constants.Strings.messageOrNull(key) != null) key else DYNAMIC_DESCRIPTION)
    }

    // `elide build` takes any number of task names, of which only the four task groups are known statically; the
    // rest name artifacts, source sets and dependency sets, and are listed by the CLI during sync. A task already
    // on the command line is dropped: naming it twice runs it once either way
    if (command.name == ElideCli.BUILD.name) {
      val selected = ElideCli.buildTargets(typed, invocation.copy(command = ElideCli.BUILD)).toSet()
      val projectTasks = info?.buildTasks.orEmpty().filter { it.name !in selected }.map { it.variant() }

      return (projectTasks + positionals).distinctBy { it.text } + passthroughVariant()
    }

    return positionals + if (command.passthrough) passthroughVariant() else emptyList()
  }

  /**
   * Returns the flags accepted at the end of [typed], omitting those already given unless they are repeatable.
   *
   * For `elide build`, the options declared by the tasks already named as targets are offered on top of the
   * command's own flags: the CLI only accepts a task's options once that task is on the command line.
   *
   * Short forms are only offered when [includeShort] is set; the completion table shows long forms alone, since it
   * lists one row per variant and the short forms would double its length.
   */
  fun flags(typed: List<String>, info: ElideProjectInfo?, includeShort: Boolean): List<Variant> {
    val invocation = Schema.of(info?.capabilities?.capabilities).parse(typed)
    if (invocation.passthroughIndex >= 0 || typed.endsWithFlagValue(invocation)) return emptyList()

    val declared = invocation.applicableFlags()
      .filter { flag -> flag.repeatable || ElideCli.flagIndex(typed, invocation, flag) < 0 }
      .flatMap { it.variants(includeShort) }

    return taskOptions(typed, invocation, info) + declared
  }

  /**
   * Returns the options declared by the build tasks [typed] names as targets.
   *
   * The listing the options come from says nothing about whether they take a value, so each is offered in its bare
   * form; an option already on the command line, in any form, is left out.
   */
  private fun taskOptions(
    typed: List<String>,
    invocation: ElideCli.Invocation,
    info: ElideProjectInfo?,
  ): List<Variant> {
    if (invocation.command?.name != ElideCli.BUILD.name) return emptyList()
    val selected = ElideCli.buildTargets(typed, invocation.copy(command = ElideCli.BUILD)).toSet()

    return info?.buildTasks.orEmpty()
      .filter { it.name in selected }
      .flatMap { task -> task.options.map { task.name to it } }
      .filter { (_, option) -> typed.none { it == option.option || it.startsWith("${option.option}=") } }
      .map { (task, option) -> option.variant(task) }
      .distinctBy { it.text }
  }

  /** Returns whether the last token is a flag whose value is the word currently being completed. */
  private fun List<String>.endsWithFlagValue(invocation: ElideCli.Invocation): Boolean {
    val last = lastOrNull() ?: return false
    return invocation.applicableFlags().any { it.takesNextToken(last) }
  }

  /** Returns the ways this flag can be written, most specific first. */
  private fun ElideCli.Flag.variants(includeShort: Boolean): List<Variant> {
    val forms = buildList {
      if (includeShort) shortOption?.let { add(it) }

      when (value) {
        // a value-less flag and a `--flag value` flag are both written as the bare option
        FlagValue.NONE, FlagValue.REQUIRED, FlagValue.OPTIONAL_EQUALS -> add(option)
        // the CLI rejects `--flag value` for these, so the `=` is part of the variant
        FlagValue.REQUIRED_EQUALS -> add("$option=")
      }

      values.mapTo(this) { "$option=$it" }
    }

    return forms.map { Variant(it, descriptionKey) }
  }

  private fun ElideEntrypointInfo.variant(text: String): Variant =
    Variant(text, "execution.completion.tasks.entrypoint.description", listOf(descriptiveName))

  /** Returns the variant for a project task, described by the CLI's own text where it declares one. */
  private fun ElideBuildTaskInfo.variant(): Variant = when {
    description.isEmpty() -> Variant(name, "execution.completion.tasks.buildTask.undescribed")
    else -> Variant(name, "execution.completion.tasks.buildTask.description", listOf(description))
  }

  /** Returns the variant for an option of the build task named [task], which the description names as its owner. */
  private fun ElideBuildTaskInfo.Option.variant(task: String): Variant = when {
    description.isEmpty() -> Variant(option, "execution.completion.flags.taskOption.undescribed", listOf(task))
    else -> Variant(option, "execution.completion.flags.taskOption.description", listOf(description, task))
  }

  /** Description of a command, subcommand or flag the installed Elide reports but the plugin does not describe. */
  private const val DYNAMIC_DESCRIPTION = "cli.dynamic.description"

  /**
   * The commands completion offers: the static [ElideCli] model as reported by the installed Elide when the project
   * was synced, or the static model alone before the first sync.
   */
  private class Schema(val commands: List<ElideCli.Command>) {
    private val byName: Map<String, ElideCli.Command> = buildMap {
      for (command in commands) {
        put(command.name, command)
        command.aliases.forEach { putIfAbsent(it, command) }
      }
    }

    fun parse(typed: List<String>): ElideCli.Invocation = ElideCli.parse(typed) { byName[it] }

    companion object {
      private val STATIC = Schema(ElideCli.COMMANDS)

      fun of(capabilities: ElideCapabilities?): Schema {
        if (capabilities == null) return STATIC
        val globalNames = capabilities.globalFlags.flatMap { it.names }.toSet()
        val staticGlobals = ElideCli.GLOBAL_FLAGS.flatMap { listOfNotNull(it.longOption, it.shortOption) }.toSet()

        fun reported(flags: List<ElideCapabilities.Flag>, known: Set<String>): List<ElideCli.Flag> =
          flags.filter { flag -> flag.names.none { it in known } }.mapNotNull { it.toFlag() }

        fun merge(static: ElideCli.Command?, name: String, entry: ElideCapabilities.Command): ElideCli.Command {
          val entryNames = entry.flags.flatMap { it.names }.toSet()
          val staticFlags = static?.flags.orEmpty()
          val kept = staticFlags.filter { flag ->
            listOfNotNull(flag.longOption, flag.shortOption).any { it in entryNames || it in globalNames }
          }
          val known = staticFlags.flatMap { listOfNotNull(it.longOption, it.shortOption) }.toSet() + staticGlobals
          return ElideCli.Command(
            name = name,
            aliases = (static?.aliases.orEmpty() + entry.aliases).distinct(),
            flags = (kept + reported(entry.flags, known) + reported(capabilities.globalFlags, known + entryNames)).distinct(),
            positionals = (static?.positionals.orEmpty() + entry.commands.keys).distinct(),
            passthrough = static?.passthrough ?: false,
            descriptionKey = static?.descriptionKey ?: DYNAMIC_DESCRIPTION,
          )
        }

        val statics = ElideCli.COMMANDS.filter { it.name in capabilities.commands }
          .map { merge(it, it.name, capabilities.commands.getValue(it.name)) }
        val staticNames = ElideCli.COMMANDS.mapTo(HashSet()) { it.name }
        val dynamic = capabilities.commands.filter { (name, entry) -> name !in staticNames && !entry.advanced }
          .map { (name, entry) -> merge(null, name, entry) }
        return Schema(statics + dynamic)
      }

      private fun ElideCapabilities.Flag.toFlag(): ElideCli.Flag? {
        val long = names.firstOrNull { it.startsWith("--") }?.removePrefix("--")
        val short = names.firstOrNull { it.length == 2 && it[0] == '-' && it[1] != '-' }?.get(1)
        if (long == null && short == null) return null
        return ElideCli.Flag(
          long = long,
          short = short,
          value = if (takesValue) FlagValue.REQUIRED else FlagValue.NONE,
          values = choices.orEmpty(),
          descriptionKey = DYNAMIC_DESCRIPTION,
        )
      }
    }
  }

  private fun passthroughVariant(): List<Variant> =
    listOf(Variant(ElideCli.PASSTHROUGH, "execution.completion.tasks.passthrough.description"))
}
