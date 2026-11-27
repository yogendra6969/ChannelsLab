# Kotlin Channels Lab

Android Studio project (Jetpack Compose + Material 3, Kotlin 2.0.21, AGP 8.7.3, Gradle 8.10.2, minSdk 24, compileSdk 35).

## Open and run
1. Android Studio Ladybug (2024.2) or newer -> File > Open -> select this folder.
2. Let Gradle sync (it downloads the wrapper distribution from gradle-wrapper.properties). Use JDK 17 (Settings > Build Tools > Gradle > Gradle JDK).
3. Run the `app` configuration. The launcher screen lets you choose the SIMPLE or the MODERATE module.

## Architecture
```
app/src/main/java/com/learn/channels/
  App.kt                      application + manual DI container (AppContainer)
  MainActivity.kt             single activity, edge-to-edge, Compose
  core/                       ConsoleLogger, Scenario/Variant model, DispatcherProvider, ChannelScenarios.kt (pure Kotlin)
  ui/launcher/                launcher: choose Simple or Moderate
  ui/navigation/              Navigation Compose graph
  ui/simple/                  LabScreen + LabViewModel (runs scenarios inside viewModelScope)
  ui/common/                  Section, OptionGroup, containerViewModel
  ui/theme/                   Material 3 theme
  moderate/                   domain + data classes (pure Kotlin, unit testable)
  moderate/ui/                ViewModels (StateFlow UiState) + Compose tabs
```
Pattern: single-activity, unidirectional data flow (UI -> ViewModel -> use case -> repository/data source; state flows back via StateFlow), constructor injection, injected dispatchers, `collectAsStateWithLifecycle`. The manual `AppContainer` maps 1:1 to a Hilt module if you want to migrate (see the PDF).

## How to use as a learning project
* Simple module: tap a variant button, read the console (time | thread | message). Every card has a "Try this" instruction: edit the code in `core/ChannelScenarios.kt`, re-run, compare the output.
* Moderate module: change the knobs (network mode, scope strategy, capacity, workers...) and observe behaviour.

## Scenarios
Simple: 13 experiments: rendezvous, capacities, conflated, close vs cancel, produce, fan-out/in, select, actor, receiveAsFlow, onUndeliveredElement.
Moderate: Order pipeline: fan-out workers, back-pressure via capacity, actor ledger, one-shot UI events with Channel.

Note: race-condition outputs depend on CPU cores and timing. Run on a physical multi-core device (or tap repeatedly) to see lost updates.
