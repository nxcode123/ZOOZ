# ZOOZ Project Directory Structure & Files

```text
ZOOZ/
├── .artifacts/
│   ├── implementation_plan.artifact.md
│   ├── task.artifact.md
│   └── walkthrough.artifact.md
├── .idea/
├── gradle/
│   ├── wrapper/
│   │   └── gradle-wrapper.jar
│   ├── gradle-wrapper.properties
│   └── libs.versions.toml
├── app/                                  # Modul Aplikasi Utama (:app)
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/java/com/nxc/zooz/
│       ├── MainActivity.kt
│       ├── ZoozApp.kt
│       ├── container/
│       │   └── ZoozDocumentsProvider.kt
│       ├── di/
│       │   └── AppContainer.kt
│       ├── navigation/
│       │   ├── ZoozNavGraph.kt
│       │   └── ZoozRoute.kt
│       └── splash/
│           └── ZoozSplashScreen.kt
├── core/                                 # Modul Inti (:core)
│   ├── common/                           # :core:common
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/
│   │       ├── container/model/ArchiveInspectionReport.kt
│   │       ├── core/arch/ArchiveInspector.kt
│   │       ├── core/arch/ElfArchChecker.kt
│   │       ├── core/coroutine/DispatcherProvider.kt
│   │       ├── core/fs/FileTreeCleaner.kt
│   │       ├── core/fs/ZoozPaths.kt
│   │       ├── core/permission/PermissionChecker.kt
│   │       ├── core/result/AppResult.kt
│   │       ├── core/shell/ShellEscaper.kt
│   │       └── core/system/MemoryMonitor.kt
│   ├── container/                        # :core:container
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/
│       │   ├── container/ProotPreferencesStore.kt
│       │   ├── container/model/
│       │   │   ├── BackupSnapshot.kt
│       │   │   ├── ProotConfig.kt
│       │   │   ├── ProotContainer.kt
│       │   │   ├── RootfsState.kt
│       │   │   ├── SystemAuditReport.kt
│       │   │   └── UserAccountConfig.kt
│       │   ├── container/repository/
│       │   │   ├── ConfigRepository.kt
│       │   │   ├── RootfsRepository.kt
│       │   │   └── RootfsRepositoryImpl.kt
│       │   ├── container/rootfs/
│       │   │   ├── LinuxUserProvisioner.kt
│       │   │   ├── OsReleaseParser.kt
│       │   │   ├── RootfsBackupManager.kt
│       │   │   ├── RootfsImporter.kt
│       │   │   ├── RootfsInitializer.kt
│       │   │   ├── RootfsSmokeTester.kt
│       │   │   └── ShellProfileInjector.kt
│       │   ├── container/usecase/
│       │   │   ├── InspectArchiveUseCase.kt
│       │   │   ├── InstallRootfsUseCase.kt
│       │   │   ├── ManageBackupUseCase.kt
│       │   │   └── RunSystemAuditUseCase.kt
│       │   └── core/proot/ProotCommandBuilder.kt
│   ├── nativebridge/                     # :core:nativebridge
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/data/nativebridge/
│       │   ├── AnsiViewportParser.kt
│       │   ├── NativeEvents.kt
│       │   ├── NativeModels.kt
│       │   ├── NativePtyBridge.kt
│       │   └── ZoozNativeBridge.kt
│   └── ui/                               # :core:ui
│       ├── build.gradle.kts
│       └── src/main/java/com/nxc/zooz/core/
│           ├── components/
│           │   ├── BadgeSeverity.kt
│           │   ├── ConfirmActionDialog.kt
│           │   ├── ConsoleLogViewer.kt
│           │   ├── StatusBadge.kt
│           │   └── StepperHeader.kt
│           └── theme/
│               ├── Color.kt
│               ├── Theme.kt
│               └── Type.kt
├── feature/                              # Modul Fitur (:feature)
│   ├── editor/                           # :feature:editor
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/editor/
│       │   ├── EditorModels.kt
│       │   ├── EditorMoreAction.kt
│       │   ├── EditorScreen.kt
│       │   ├── EditorThemes.kt
│       │   ├── EditorViewModel.kt
│       │   ├── SoraEditorView.kt
│       │   └── SoraTextMateManager.kt
│   ├── gui/                              # :feature:gui
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/gui/
│       │   ├── audio/
│       │   │   ├── GuiAudioPlayer.kt
│       │   │   └── PulseAudioCommandBuilder.kt
│       │   ├── environment/
│       │   │   ├── DesktopEnvironment.kt
│       │   │   └── GuiEnvironmentDetector.kt
│       │   ├── input/
│       │   │   ├── GuiInputBar.kt
│       │   │   ├── GuiKeySpec.kt
│       │   │   └── NoVncInputInjector.kt
│       │   ├── server/
│       │   │   ├── GuiDisplayMode.kt
│       │   │   ├── GuiServerManager.kt
│       │   │   └── GuiServerState.kt
│       │   ├── settings/
│       │   │   ├── GuiConfig.kt
│       │   │   ├── GuiConfigStore.kt
│       │   │   ├── GuiLauncherSheet.kt
│       │   │   └── GuiSettingsSection.kt
│       │   └── viewer/
│       │       ├── GuiViewerScreen.kt
│       │       ├── NoVncContent.kt
│       │       ├── VncExternalPanel.kt
│       │       └── X11ExternalPanel.kt
│   ├── home/                             # :feature:home
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/home/
│       │   ├── HomeScreen.kt
│       │   ├── HomeUiState.kt
│       │   └── HomeViewModel.kt
│   ├── settings/                         # :feature:settings
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/settings/
│       │   ├── SettingsScreen.kt
│       │   └── SettingsViewModel.kt
│   ├── terminal/                         # :feature:terminal
│   │   ├── build.gradle.kts
│   │   └── src/main/java/com/nxc/zooz/terminal/
│       │   ├── TerminalScreen.kt
│       │   ├── TerminalSessionRunner.kt
│       │   ├── TerminalUiState.kt
│       │   ├── TerminalViewModel.kt
│       │   ├── ZoozSessionService.kt
│       │   ├── components/
│       │   │   ├── TerminalBottomBar.kt
│       │   │   ├── TerminalCommandBar.kt
│       │   │   ├── TerminalErrorBadge.kt
│       │   │   ├── TerminalExtraKeysBar.kt
│       │   │   ├── TerminalMoreAction.kt
│       │   │   ├── TerminalSearchBar.kt
│       │   │   ├── TerminalTopBar.kt
│       │   │   └── TerminalViewport.kt
│       │   ├── dialogs/
│       │   │   └── TerminalConfirmDialog.kt
│       │   ├── model/
│       │   │   └── TerminalSessionState.kt
│       │   ├── repository/
│       │   │   ├── TerminalSessionRepository.kt
│       │   │   └── TerminalSessionRepositoryImpl.kt
│       │   ├── sheets/
│       │   │   ├── SessionManagerSheet.kt
│       │   │   ├── TerminalDiagnosticsSheet.kt
│       │   │   └── TerminalQuickSettingsSheet.kt
│       │   └── usecase/
│       │       └── ManageTerminalSessionUseCase.kt
│   └── wizard/                           # :feature:wizard
│       ├── build.gradle.kts
│       └── src/main/java/com/nxc/zooz/wizard/
│           ├── SetupWizardScreen.kt
│           ├── SetupWizardViewModel.kt
│           ├── WizardUiEffect.kt
│           ├── WizardUiState.kt
│           └── steps/
│               ├── InstallProgress.kt
│               ├── ReviewSummary.kt
│               ├── SelectArchive.kt
│               ├── SystemCheck.kt
│               └── SystemConfig.kt
├── rust/                                 # Modul Rust Backend
│   ├── Cargo.toml
│   └── zooz_backend/
│       ├── Cargo.toml
│       └── src/
│           └── session/
│               └── desktop.rs
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── local.properties
├── gradlew
└── gradlew.bat
