# Platform API usage

Inventory of the experimental, internal and deprecated IntelliJ Platform APIs the plugin calls, and what each one is
used for. Builds refer to the range declared by `intellij.sinceBuild` / `intellij.untilBuild` in
`gradle/libs.versions.toml` (253 to 263). The plugin compiles against the build named by `intellij.target-ide` (261).

Every usage is reported by `./gradlew verifyPlugin` under
`build/reports/pluginVerifier/IU-<build>/plugins/dev.elide/<version>/`, in `internal-api-usages.txt`,
`experimental-api-usages.txt` and `deprecated-usages.txt`.

## Internal APIs

| API | Used by | Used for |
|---|---|---|
| `ExternalSystemUnlinkedProjectAware.getLinkedProjectsPaths` | `ElideUnlinkedProjectAware` | Telling the IDE which Elide project paths are currently linked, so unlinked projects can be offered for import. The interface declares the method with a body that throws, so an implementation is mandatory |
| `GeneralIdBasedToSMTRunnerEventsConvertor` (class, constructor) | `ElideTestsExecutionConsole.startSession` | Publishing decoded TAP and Android instrumentation events into the native test tree, addressed by stable node ids. The only public route to the same class is `OutputToGeneralTestEventsConverter`, which reaches it by way of TeamCity service-message text and would mean re-encoding every decoded event as a string for the platform to parse back |
| `StartBuildEventImpl` (class, constructor) | `ElideTestsExecutionConsoleManager.quietened` | Re-issuing an `elide test` run's start event to the Build window with a descriptor that does not raise that window on failure, since a failed test fails the build and the failures are already shown in the test tree. `StartBuildEvent.builder` is the public replacement and is not declared on 253 |
| `StartEventImpl`, `FinishEventImpl` (classes, constructors), `AbstractBuildEvent` (class, constructor) | `ElideBuildEventPublisher`, `ElideDiagnosticEvent` | Publishing one build tree node per step of an Elide run, with the diagnostics that step printed. The public factories that replace them — `StartEvent.builder`, `FinishEvent.builder`, `MessageEvent.builder` — are declared from 261 and are absent on 253. The constructors taking an explicit event id and time are used, since the shorter ones are deprecated. `ElideDiagnosticEvent` extends `AbstractBuildEvent` and implements `MessageEvent` itself because `MessageEventImpl`'s constructor taking an id and time gained an `outputIds` parameter in 263, so no such constructor is declared on both 253 and 263; it implements `getNavigatable` to open the position its diagnostic named, which is what `FileMessageEventImpl` does with the position it carries; that class is deliberately not used, because the tree renders a file event as a node per file, named by the path, with the message a level under it |
| `OutputBuildEventImpl` (class, constructor) | `ElideTestsExecutionConsoleManager.plain`, `ElideBuildEventPublisher.output` | Re-issuing the CLI's log to the Build window as ordinary output rather than as the error output the stream it arrives on makes it, and writing the block a diagnostic was printed with to the console of its node, where the colour it is rendered with is decoded rather than shown. `OutputBuildEvent.builder` is the public replacement and is not declared on 253 |
| `CoverageEngine.coverageProjectViewStatisticsApplicableTo` | `ElideCoverageEngine` | Declaring that a file, but not a directory, carries a coverage percentage of its own in the Project view. The base implementation answers `false` for everything, which leaves an attached Elide suite with no per-file figures there; the method is the only way the platform asks |
| `ExternalSystemRunnableState.TASK_NOTIFICATION_LISTENER_KEY` | `ElideDebugRunnableState.execute` | Connecting external-task output to the JDWP banner listener, including Android's dynamically forwarded port |
| `DelayedRemoteConnectionImpl.getAttachRunnable` | `ElideDebugRunnableState.JdwpBannerListener` | Starting the deferred native JVM debugger attachment only after Elide announces its endpoint |

## Experimental APIs

| API | Used by | Used for |
|---|---|---|
| `AbstractOpenProjectProvider` (class, constructor, `systemId`, `isProjectFile`, `linkProject`) | `ElideOpenProjectProvider` | Recognising `elide.pkl` as a project file and linking its directory as an Elide external project |
| `AbstractOpenProjectProvider.linkToExistingProjectAsync` | `ElideUnlinkedProjectAware.linkAndLoadProjectAsync` | Linking and loading an Elide project from the unlinked project notification |
| `ExternalSystemProjectLinkListener` (interface, `onProjectLinked`, `onProjectUnlinked`) | `ElideUnlinkedProjectAware.subscribe` | Receiving link and unlink events for Elide projects |
| `ProjectResolverPolicy`, `ExternalSystemProjectResolver.resolveProjectInfo(…, ProjectResolverPolicy, …)` | `ElideProjectResolver.resolveProjectInfo` | Resolving the Elide manifest into the external system project model during sync |
| `Placeholder` (interface, `align`, `component`) | `ElideNewProjectWizardStep.setupUI`, `renderOptions` | Swapping the template option controls in the New Project wizard when a different template is selected |
| `BuildViewSettingsProvider` (interface, `isExecutionViewHidden`) | `ElideTestsExecutionConsole` | Yielding the run's build view to the test tree, so an `elide test` run shows results rather than a build log |
| `BuildProgressObservable.addListener` | `ElideTestsExecutionConsoleManager.forwardBuildEvents` | Subscribing to an `elide test` run's build events, so the events the test tree does not render are passed on to the Build window |
| `RunContentDescriptor.isHiddenContent` | `ElideCoverageProgramRunner.hideOutsideBuildView` | Keeping a coverage run of an external system configuration from publishing its content twice, exactly as the platform's own `ExternalSystemTaskRunner` does for an ordinary run |
| `ExternalSystemBuildEvent` (constructor) | `ElideTaskManager.executeTasks` | Carrying the build events decoded from the CLI's progress log to the run's build view, which is the notification type the platform's own task multicaster unwraps |
| `ExternalSystemExecutionConsoleManager.getCustomExecutionFilters` | `ElideExecutionConsoleManager`, `ElideTestsExecutionConsoleManager` | Installing `ElideSourceLinkFilter` in every console of an Elide run — the run's own, and the one the build tree shows beside each node — which is the only route the platform offers for filtering the latter, since it takes its filters from the build descriptor the run's console manager fills in |

## Third-party APIs

| API | Used by | Used for |
|---|---|---|
| LSP4IJ DAP (experimental): `DebugAdapterDescriptorFactory`, `DebugAdapterDescriptor` (`startServer`, `getServerReadyConfig`, `getDapParameters`), `ServerReadyConfig`, `DAPRunConfiguration`, `DebugMode`, the `com.redhat.devtools.lsp4ij.debugAdapterServer` extension point | `ElideDapDescriptorFactory`, `ElideDapDescriptor`, `ElideDapGuestDebugger` (`plugin-lsp4ij.xml`) | Debugging JavaScript, TypeScript and Python run by `elide run --debugger=dap`; LSP4IJ 0.31.1 is an optional dependency, and its DAP API is marked experimental |

## Deprecated APIs

| API | Used by | Used for |
|---|---|---|
| `ExternalSystemAutoImportAware.getAffectedExternalProjectFiles` | `ElideAutoImportAware`, `ElideManager` | Listing the manifest and lockfile the IDE watches for auto-import. Scheduled for removal on 262, which replaces it with `getAffectedExternalProjectFilePaths`; both classes declare the replacement as well, without `override`, because the 261 compile target does not declare it yet. The JVM dispatches to the replacement on 262, so the deprecated method is only reached on 253 to 261 |
| `ExternalSystemUnlinkedProjectAware.linkAndLoadProject` | `ElideUnlinkedProjectAware` | Not called by the plugin. The interface declares the method as a Kotlin default with `DeprecationLevel.ERROR`, and Kotlin emits the bridge for it in every implementing class |
| `FilePosition(File, int, int)` | `ElideBuildEventPublisher.filePosition` | Pointing a compiler diagnostic at the file, line and column it names. Scheduled for removal on 262, which replaces it with a `Path` constructor; that constructor is not declared on 253 to 261, so the file form is the only one available across the range |
| `XDebuggerManager.startSession`, `XDebugSession.getRunContentDescriptor` | `ElideNativeImageDebugRunner.execute` | Starting the GDB/LLDB session of a Native Image run and handing its content back to the platform. Deprecated on 261 in favour of `XDebuggerManager.newSessionBuilder`, which is not declared on 253 |
| `CommonProgramParametersPanel()` | `ElideNativeImageSettingsEditor` | The program arguments, working directory and environment fields of a Native Image run. Deprecated on 261 in favour of the constructors taking a `Project`, which widen the macros the fields complete and are not declared on 253 |
| `DefaultLiveTemplatesProvider` | `ElideBuildTemplates` | Supplying bundled build-extension live templates. Its extension point is non-dynamic, so plugin installation/update requires an IDE restart |
| `ReadAction.compute` | `ComposePreviewService` | Capturing editor buffers and project SDK information under the platform read lock before background preview compilation |
| `ActionToolbar.setLayoutPolicy` | `ComposePreviewPanel` | Keeping preview and console actions in compact native toolbars; the legacy layout-policy API is deprecated on the compile target |

## Signatures missing on part of the range

| Signature | Available | Handling in code |
|---|---|---|
| `CommonProgramParametersPanel(Project)` | from 261 | `ElideNativeImageSettingsEditor` uses the no-arg constructor, which is declared on the whole range |
| `ExternalSystemAutoImportAware.getAffectedExternalProjectFilePaths` | from 262 | `ElideAutoImportAware` and `ElideManager` declare a matching method without `override` |
| `AbstractOpenProjectProvider.getProjectDirectory` | internal on the whole range | `ElideOpenProjectProvider.linkProject` derives the project directory from the `VirtualFile` |

## Platform classes that move between class loaders

The SM test runner used by both TAP and Android instrumentation results (`SMTRunnerConsoleView`,
`SMTestRunnerResultsForm`, `GeneralIdBasedToSMTRunnerEventsConvertor`, `TestConsoleProperties`, and the
`sm.runner.events` types) sits on the core class path on 253, is the product module
`intellij.platform.smRunner` on 261, and belongs to the test-runner plugin from 262.

The optional legacy dependency below reaches that plugin through its published alias. Its public, required
content modules are visible to legacy plugin dependents; the native test UI was exercised on build `263.6800.24`.
On older builds without the alias, the dependency is skipped and the existing core classes remain available.

```xml
<depends optional="true">intellij.testRunner.plugin</depends>
```

A mandatory root module dependency would prevent loading on 253, where the module does not exist.
Putting `<dependencies><module>` in an optional `depends` subdescriptor does not solve this: the actual IDE loader
ignores it and logs a warning. Such a subdescriptor is therefore unnecessary. Plugin Verifier does not fully model
this class-loader behavior; changes to the dependency must also be exercised in a real IDE.
The verifier consequently reports one descriptor advisory: the optional dependency has no `config-file`.
It is left visible rather than adding an empty descriptor solely to suppress the warning.

## Stable alternatives in use

JVM `main` detection for the gutter run and debug actions is implemented in `dev.elide.intellij.psi`
(`findJvmMainClassName`, `findKotlinMainOwner`, `kotlinMainClassJvmName`, `findJavaMainClass`) over Java PSI, Kotlin
compiler PSI, `KotlinPsiHeuristics` and `ClassUtil.getJVMClassName`, instead of the internal
`KotlinMainFunctionDetector` and `KotlinRunConfigurationProducer.getMainClassJvmName`.

Project linking and re-sync use `ExternalSystemUtil.linkExternalProject(settings, ImportSpec)` and
`ExternalSystemUtil.refreshProject(path, ImportSpec)`; build output is streamed with
`ExternalSystemTaskNotificationListener.onTaskOutput(id, text, ProcessOutputType)`.

Kotlin facets use `K2JVMCompilerArguments` populated through `parseCommandLineArguments`, followed by
`updateMergedArguments`, so native analysis sees structured compiler options, not just a command-line string.
`JvmPlatforms.jvmPlatformByTargetVersion` also sets the facet's target platform from the parsed JVM target:
compiler arguments alone do not update the native analysis module's platform.
When `kotlin.features.compose` is enabled, `KotlinK2BundledCompilerPlugins.COMPOSE_COMPILER_PLUGIN` supplies
the IDE-compatible compiler plugin jar through `bundledJarLocation`. The build's Kotlin/Compose compiler jars are
not loaded into IDE analysis: the bundled plugin must match the IDE's compiler. Re-sync replaces the compiler
arguments, removing the Compose plugin when the feature is disabled. Facets are created through
`FacetManager.createFacet(KotlinFacetType.INSTANCE, …)` so Kotlin supplies its workspace-model bridge rather than
a manually constructed legacy facet. Existing facets publish `facetConfigurationChanged` after updating their
settings, keeping native analysis and compiler-plugin caches in sync.

This path was exercised in IDEA `263.6800.24`: native Analysis API lookup of
`androidx.compose.runtime.internal.ComposableFunction1` changed from unresolved to resolved after importing the
Compose-enabled facet, with the same Compose 1.7.8 runtime and Kotlin 2.2.21 standard-library roots. The native
analysis module's JVM target changed from the default 1.8 to the manifest's 17. Regression coverage also asks the
native compiler-plugin provider to load and remove the Compose FIR registrar across re-sync and checks the
analysis module's JVM target.

`ElideExecutionService` creates an external-system run configuration and dispatches it through
`ProgramRunnerUtil.executeConfiguration`. `ExternalSystemUtil.runTask` hard-codes the generic external-system runner
for Debug, bypassing Elide's delayed JDWP attach and waiting for the opposite handshake. The regular run-configuration
dispatch respects `ElideDebugRunner` for tool-window and Android shortcut actions.

Generic Android tooling is delegated through `ToolWindowManager` to the registered `Logcat`, `Device Manager 2`,
and `App Inspection` windows. Their IDs are declared by Android tooling's `logcat.xml`, `device-manager-v2.xml`,
and `app-inspection.xml`; Elide neither imports Android Studio implementation classes nor registers replacement
windows. Missing or unavailable windows produce a prerequisite message. Device selection for Elide deployment and
project-specific CLI tasks remain Elide-owned. IDEA's Compose code-insight/resource plugin does not expose a
composable-preview input contract for Elide projects. Elide therefore owns a preview-only standalone Komodo process,
using LSP document synchronization/discovery and authenticated loopback JSONL live rendering. This does not replace
IDEA's Kotlin tooling. The preview surface uses native `ActionToolbar`, toggle actions, and `ConsoleView` controls;
layout inspection and input operate on Komodo's measured nodes and live frames. Normal Elide compiler records supply
the Android platform/compiler classpath, and Maven source archives supply Compose inline-source mappings.
Refresh requests use a conflated coroutine channel: ordinary edits finish the active source update, then apply the
latest editor buffers; explicit rebuilds, cancellation, and lifecycle changes retire active work. Kotlin content-save
events do not invalidate build inputs. `KtPsiFactory` under a read action computes conservative discovery keys that
ignore plain runtime string literals but preserve annotations, imports, constants, and declarations. Komodo frame
barriers cover every hosted card. Swing cards retain their identity and repaint only changed canvases for frame-only
updates; unchanged PNGs reuse decoded images.

`ElideProjectSettingsControl` builds the distribution path field from `TextFieldWithBrowseButton` plus
`installFileCompletionAndBrowseDialog` instead of the experimental `Row.textFieldWithBrowseButton` shorthand;
`ElideNewProjectWizardStep` builds its distribution field the same way.

`ElideNewProjectWizardStep` renders the template combo box with a plain `ListCellRenderer`:
`SimpleListCellRenderer.create` is scheduled for removal on 262, and its replacement
`com.intellij.ui.dsl.listCellRenderer.textListCellRenderer` is internal on the whole range.

`AbstractExternalProjectSettingsControl`, `ExternalSystemReifiedRunConfigurationExtension`, the run configuration
command line and working directory fragments, and `com.intellij.ui.layout.selectedValueIs` carry no stability
annotation on any supported build and need no suppression.
