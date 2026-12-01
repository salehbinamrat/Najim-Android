# Architecture — incremental refactoring

## Phase 23A
MainActivity: 488 to 406 lines (split on newline; source line count only, not an overall code reduction). Keep Android lifecycle, system picker, audio and network bindings in Activity. SettingsStore is worker-only persistence; AppearancePreferences implements the existing Android adapter; SettingsController owns immutable SettingsState and serial commands; owner dispatch publishes one state snapshot. No credential, network identity or approval stored there. Audio remains fail-silent on feedback write failure; speech failure leaves existing opted-in tone fallback. Preference I/O already started may finish after disposal; late results cannot update the destroyed owner. No new dependency, no format migration. Seven JVM tests cover owner delivery, overlapping independent writes, failed writes/load, rejected executor and disposal. Physical UI/lifecycle acceptance remains pending.

## Next steps
23B: consolidate screen inputs and actions; explicit transient credential state without saved-state persistence. 23C: adaptive Arabic UI and accessibility. 23D: integration and lifecycle audit. No claim of full MVVM conversion or performance improvement yet.
