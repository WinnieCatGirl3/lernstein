# Lernstein

[![Build Android APK](https://github.com/WinnieCatGirl3/lernstein/actions/workflows/build-apk.yml/badge.svg)](https://github.com/WinnieCatGirl3/lernstein/actions/workflows/build-apk.yml)

**Lernstein** is an Android study companion built around "learning bricks": small,
focused units of theory and practice that stack into decks, paths and towers.
It combines AI-generated study content with deterministic learning mechanics —
quizzes, spaced progress tracking, a daily study goal and reminders — so the
learning flow stays reliable even when the AI does not.

> The name comes from *Lernstein* ("study brick"): every deck is a wall of
> bricks, and you master them one by one.

## Features

### Learning content
- **Decks & bricks** — theory and worksheet bricks with goals, examples,
  pronunciations and three layout modes (wall, tower, path).
- **AI-generated content** (Firebase AI / Gemini) — scan or upload sheets to
  create decks, generate quizzes, get help explanations and build full
  **language courses** (a 14-brick guided path per course).
- **Reliable quizzes** — every AI-generated quiz passes a validation layer
  (answer-key checks, option de-duplication, usability gates). Invalid output is
  rejected, retried once and finally replaced by a **deterministic fallback
  quiz**, so a quiz is never broken.
- **Endless language progression** — courses are organized as friendly steps
  ("Schritt 1 · Erste Schritte", "Schritt 2 · Alltag & Gespräche", …).
  Finishing a course automatically generates the next step in the background
  while the completed course stays fully intact — an endless ladder from the
  very first words onwards.

### Study workflow
- **Automatic study-time tracking** — time counts while the app is in use
  (no manual timer); idle or background pauses it. Daily goal, session stats and
  a 7-day history chart in the statistics view.
- **Daily reminder & goal notifications** — configurable time and quota alert,
  posted once per day; tapping a notification opens the app directly on the
  statistics screen.
- **Statistics** — per-subject progress, difficulty breakdown, theory vs.
  worksheet mastery and topic history.

### Collaboration & accounts
- **Roles** — student, teacher, admin and language-learner profiles.
- **Classrooms** — teachers create classes, assign decks and review bricks;
  students join and sync progress via Firestore.
- **Sign-in** — Google and Keycloak/OpenID Connect on top of Firebase Auth,
  protected by Firebase App Check (reCAPTCHA).

### App maintenance
- **In-app update check** — compares the installed version against the latest
  GitHub Release, shows an update dialog and, in the background (every 6 hours),
  posts a single notification per new release.
- **Fully localized UI** — German, English, French and Spanish, switchable
  in-app (notifications follow the chosen language, not the system locale).

## Tech stack

| Area | Technology |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Persistence | Room, Preferences DataStore |
| Background work | WorkManager (reminders, update checks) |
| Backend | Firebase Auth, Firestore, App Check, Firebase AI (Gemini) |
| Auth federation | Google Sign-In, Keycloak / OIDC (Credentials API) |
| Build | Gradle (Kotlin DSL), JDK 17 |

## Building

**Prerequisites:** JDK 17, Android SDK, and a Firebase project.

1. Place `app/google-services.json` in the repo (download it from the Firebase
   console). CI injects it from the `GOOGLE_SERVICES_JSON` secret instead.
2. Build a debug APK:

   ```bash
   ./gradlew :app:assembleDebug
   ```

3. Run the unit tests:

   ```bash
   ./gradlew :app:testDebugUnitTest
   ```

Version metadata can be overridden for CI builds:

```bash
./gradlew :app:assembleRelease \
  -PversionCode=42 \
  -PversionName=1.1.42 \
  -PgithubRepo=owner/repository
```

## Continuous delivery

Every push to `main` runs [.github/workflows/build-apk.yml](.github/workflows/build-apk.yml):

1. builds a signed APK (release keystore from secrets, falling back to a
   deterministic debug keystore),
2. validates `google-services.json` (Web OAuth client + registered signing
   SHA-1),
3. uploads the APK as a workflow artifact and
4. publishes a GitHub Release tagged `v1.1.<run_number>` with the APK attached
   and generated release notes.

The in-app updater watches the latest release of the configured repository, so
a finished CI run is picked up by installed apps automatically.

### Required GitHub secrets

| Secret | Purpose |
| --- | --- |
| `GOOGLE_SERVICES_JSON` | Firebase config (JSON or Base64) |
| `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD` | Release signing (optional; debug fallback otherwise) |
| `DEBUG_KEYSTORE_BASE64` | Deterministic debug keystore for CI installs |
| `FIREBASE_APPCHECK_DEBUG_TOKEN` | App Check debug provider for CI builds |
| `RECAPTCHA_SITE_KEY` | App Check reCAPTCHA Enterprise site key |

## Project layout

```
app/src/main/java/com/example/
  ai/        AI service, prompts, quiz validation & deterministic fallback
  data/      Room entities/DAO, repository, preferences, study timer, levels
  notify/    Notifications, reminder & update-check workers
  ui/        Compose screens, view model, reusable components
  update/    GitHub release update checker
  util/      Locale helpers and misc utilities
functions/   Optional Cloud Function (Keycloak claims; not deployed on Spark)
scripts/     Admin scripts (Firebase custom claims)
```

Localization lives in `app/src/main/res/values{,-en,-fr,-es}/strings.xml`.

## License

No license file has been published yet — all rights reserved by the author
unless stated otherwise.
