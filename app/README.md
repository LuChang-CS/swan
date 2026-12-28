# app

The application: `SwanApplication` (Hilt, image loader, crash log), `MainActivity` (launch splash, intents such as
"open with", voice search and "open Now Playing" from the widget / notification) and the Compose root.

- `ui/SwanApp.kt` — theme from settings and cover colors, the `NavHost` with every route, the bottom bar / side
  rail, and the Now Playing overlay with its back handling (see [ARCHITECTURE](../docs/ARCHITECTURE.md#ui)).
- `ui/Navigation.kt` — routes, tab switching, bottom bar / side rail, the `page(...)` wrapper every destination uses.
- `ui/AppViewModel.kt` — what the first frame needs (settings, onboarding), startup scan.
- `ui/OnboardingScreen.kt`, `ui/LibraryGuards.kt` (permission loss, mass removal confirmation), `ui/AppIcons.kt`.
