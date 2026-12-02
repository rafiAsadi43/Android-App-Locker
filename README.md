# App Locker

A modern Android security utility built with **Kotlin** and **Jetpack Compose** that protects installed applications behind a cryptographically hashed Master PIN and Biometric authentication.

---

## Features

- **Real-Time App Monitoring**
  - Uses a persistent foreground service (`AppLockerService`) powered by `UsageStatsManager` to detect foreground app switches and display `LockOverlayActivity` over protected apps.
- **Cryptographic PIN & Biometric Unlock**
  - Master PINs (4–6 digits) are hashed with `PBKDF2WithHmacSHA256` (10,000 iterations, 16-byte random `SecureRandom` salt, constant-time `MessageDigest.isEqual` verification) and persisted in **Jetpack DataStore Preferences**.
  - Supports fingerprint and facial recognition via **AndroidX Biometric** (`BIOMETRIC_STRONG` and `BIOMETRIC_WEAK`).
- **Master Session Protection**
  - Enforces Master PIN or Biometric authentication (`MasterLockScreen`) every time App Locker itself is accessed, automatically locking the session in `onStop()`.
- **Anti-Uninstall Self-Protection**
  - Implements `AppLockerAdminReceiver` (`DeviceAdminReceiver`) to guard against unauthorized uninstallation or tampering. When deactivation is requested (`onDisableRequested`), the app intercepts the request and launches `LockOverlayActivity` for verification.
- **Auto-Start on Reboot**
  - `BootReceiver` (`directBootAware`) listens for `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`, `QUICKBOOT_POWERON`, and `MY_PACKAGE_REPLACED` broadcasts to restore protection automatically after a reboot.
- **App Management & Quick Controls**
  - Lists all launchable installed apps with search by app name or package name, filter chips (`All`, `Locked`, `Unlocked`), and bulk **Lock All** / **Unlock All** actions.
- **Security Settings & Permission Diagnostics**
  - Configure re-lock timeout policies, toggle biometric authentication, enable/disable the background protection service, toggle start-at-boot, update the Master PIN, and inspect live permission statuses (Usage Access, Overlay, Notifications, and Device Admin).
- **Guided Onboarding**
  - Two-step setup flow (`OnboardingScreen`) guiding users through Master PIN creation and granting required Android permissions.

---

## Tech Stack

| Category | Technology |
| --- | --- |
| **Language** | Kotlin (`2.2.10`) |
| **UI** | Jetpack Compose, Material Design 3, Edge-to-Edge |
| **Architecture** | MVVM (`AndroidViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| **Concurrency** | Kotlin Coroutines & Flow |
| **Persistence** | Jetpack DataStore Preferences |
| **Security & Auth** | `PBKDF2WithHmacSHA256`, `androidx.biometric:biometric`, `DeviceAdminReceiver` |
| **Background Execution** | Foreground Service (`specialUse`), `UsageStatsManager`, `BroadcastReceiver` |
| **Testing** | JUnit 4, Robolectric (`4.16.1`), Compose UI Test, Roborazzi |
| **SDK Targets** | `minSdk 26` (Android 8.0) · `targetSdk 36` · `compileSdk 36.1` |

---

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml
├── java/com/example/
│   ├── MainActivity.kt                  # Entry point, master lock gate & tab navigation
│   ├── model/
│   │   └── AppInfo.kt                   # Installed app model & FilterType enum
│   ├── receiver/
│   │   ├── AppLockerAdminReceiver.kt    # Device Administrator receiver for anti-uninstall
│   │   └── BootReceiver.kt              # Restarts protection service on device boot
│   ├── security/
│   │   ├── BiometricHelper.kt           # Biometric hardware check & prompt wrapper
│   │   └── SecurityManager.kt           # PBKDF2 PIN hashing, DataStore prefs & session state
│   ├── service/
│   │   └── AppLockerService.kt          # Foreground service polling foreground app usage
│   └── ui/
│       ├── lock/
│       │   └── LockOverlayActivity.kt   # Lock overlay UI triggered over protected apps
│       ├── screens/
│       │   ├── AppListScreen.kt         # App list, search, filter chips & bulk toggles
│       │   ├── MasterLockScreen.kt      # Master PIN/biometric gate for App Locker itself
│       │   ├── OnboardingScreen.kt      # Initial PIN setup & permission onboarding flow
│       │   └── SecuritySettingsScreen.kt# Protection settings, PIN change & diagnostics
│       ├── theme/                       # Material 3 color scheme, typography & theme
│       └── viewmodel/
│           └── AppListViewModel.kt      # UI state, permission checks & app lock actions
└── res/
    ├── values/strings.xml
    └── xml/device_admin_policies.xml    # Device admin policy declaration
```

---

## Permissions

Declared in `app/src/main/AndroidManifest.xml`:

- **`QUERY_ALL_PACKAGES`** — Queries installed launchable applications so users can select which apps to lock.
- **`PACKAGE_USAGE_STATS`** — Reads foreground app events via `UsageStatsManager` to detect when a protected app opens.
- **`SYSTEM_ALERT_WINDOW`** — Allows displaying the lock screen overlay over locked applications.
- **`FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE`** — Keeps the monitoring loop active reliably in the background.
- **`POST_NOTIFICATIONS`** — Displays the persistent foreground service notification on Android 13+ (API 33+).
- **`USE_BIOMETRIC`** — Enables fingerprint and face unlock prompts.
- **`RECEIVE_BOOT_COMPLETED`** — Restarts the protection service automatically when the device boots.
- **`BIND_DEVICE_ADMIN`** — Protects `AppLockerAdminReceiver` for optional anti-uninstall Device Administrator enforcement.

---

## Getting Started

### Prerequisites

- **Android Studio** (latest stable with JDK 11+)
- **Android SDK** with Platform 36
- **Gradle** (or Android Studio's embedded Gradle)

### Build the App

1. Clone the repository:
   ```bash
   git clone <your-repo-url>
   cd <repo-folder>
   ```
2. Build the debug APK:
   ```bash
   gradle assembleDebug
   ```
   *(If using a local project with Gradle Wrapper outside this environment, `./gradlew assembleDebug` also works.)*

### Run Unit Tests

The project includes JVM unit and Robolectric tests in `app/src/test/java/com/example/`:

```bash
gradle :app:testDebugUnitTest
```

### First-Launch Setup on Device / Emulator

1. Create a 4–6 digit **Master PIN** during onboarding.
2. Grant **Usage Access** (`Settings > Usage access`) and **Display over other apps**.
3. *(Android 13+)* Allow **Notifications** so the foreground protection service can run continuously.
4. *(Optional)* Enable **Anti-Uninstall Protection (Device Admin)** during onboarding or in **Security Settings**.

---

## License

Specify your preferred license here (e.g., MIT or Apache-2.0).
