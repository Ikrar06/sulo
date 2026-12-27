<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="apps/extension/assets/brand/lockup-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="apps/extension/assets/brand/lockup-light.svg">
    <img alt="Sulo" src="apps/extension/assets/brand/lockup-light.svg" width="320">
  </picture>
</p>

<p align="center">
  <a href="https://github.com/Ikrar06/sulo/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/Ikrar06/sulo/actions/workflows/ci.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-blue.svg"></a>
</p>

<p align="center"><a href="README.id.md">Bahasa Indonesia</a></p>

Sulo puts your SIKOLA tasks, deadlines and attendance and the Unhas academic calendar in one place, and reminds you before things are due. It is a browser extension (Chrome and Edge), an Android app and an iPhone app.

**Not an official Unhas app.** Sulo is an independent project, not affiliated with or endorsed by Universitas Hasanuddin. The name means "torch" in Buginese and Makassarese.

<p align="center">
  <picture>
    <source type="image/webp" media="(prefers-color-scheme: dark)" srcset="docs-publik/hero-dark.webp">
    <source type="image/webp" media="(prefers-color-scheme: light)" srcset="docs-publik/hero-light.webp">
    <source media="(prefers-color-scheme: dark)" srcset="docs-publik/hero-dark.png">
    <img alt="Sulo's dashboard on a laptop, showing today's tasks, the academic calendar and a 14-day workload strip, next to Sulo's phone app showing the nearest deadline, 3 hours left. Sample data." src="docs-publik/hero-light.png" width="88%">
  </picture>
  <br>
  <sub>Extension dashboard and phone app, with sample data. The phone frame is illustrative.</sub>
</p>

## Contents

- [What it does](#what-it-does)
- [How it works](#how-it-works)
- [Privacy](#privacy)
- [Install](#install)
- [Questions people ask](#questions-people-ask)
- [For developers](#for-developers)
- [Reporting a problem](#reporting-a-problem)
- [License](#license)

## What it does

- **Tasks from every course in one list**, grouped as overdue, today and tomorrow, this week and later. Mark a task as done, split it into steps, add a note or a due date of your own.
- **Reminders** before a due date. You pick when: 3 days, 1 day, 6 hours, 3 hours or 1 hour before. Quiet hours are on from the start (22:00 to 06:00, yours to change), and a morning summary is there if you want it.
- **Latest updates**: new tasks and materials, changed due dates, new grades or feedback, forum posts.
- **Attendance** as SIKOLA records it, per course and per session.
- **The Unhas academic calendar** next to your own deadlines. Its public calendars can be added to Google Calendar (and, from the extension, to Outlook or Apple Calendar).
- **Only the courses you follow**, each with a display name and color you choose.
- **Optional: NEOSIA.** Your class schedule, KRS status and grades, read from the NEOSIA pages you open yourself. Off until you turn it on. Grades stay hidden until you choose to show them.
- **Optional: Sipakamase.** Your MKPK progress in one card: activity credits not converted yet, passed courses not yet in NEOSIA, and reminders before the grade-entry deadline. Sulo only reads, and you sign in on Sipakamase's own page. Off until you connect it.
- **Watch for new tasks** (optional): the extension checks SIKOLA every 15 minutes while your computer is in use and each time you open it; the Android app checks in the background. On iPhone, new tasks show when you open Sulo.
- **On Android and iPhone:** the same on your phone, plus an optional app lock.
- **Home-screen widgets on Android:** "Upcoming tasks" lists your nearest tasks with the time left, and "Task focus" shows the most urgent one in large type. Tap a task to open it.
- Light and dark themes, Indonesian and English.

## How it works

Sulo reads what you could read yourself in SIKOLA and lays it out so nothing gets missed.

- **In the browser** it uses the sign-in your browser already has with SIKOLA (the session). Sign in to SIKOLA as usual, and Sulo picks it up. There is no Sulo account.
- **On a phone** (Android or iPhone) you sign in on SIKOLA's own page inside the app. Sulo keeps the session, never the password.
- **Everything is kept on your device.** There is no Sulo server for it to go to.
- **It changes things only when you ask.** Nothing on NEOSIA or Sipakamase ever changes. On SIKOLA, Sulo writes only for a tap of yours, and only for features the developer has opened: marking an update as read, ticking an activity as done, adding a private event to your calendar, handing in a file you picked, and taking a scanned attendance code to SIKOLA. Each feature can be switched off remotely. A file already handed in is replaced or removed, and a submission withdrawn, only in the extension, only when you choose it and confirm, and only before the deadline and before it is graded.

When SIKOLA signs you out, Sulo keeps showing the last data it has and asks you to sign in again. It never does that for you.

## Privacy

- **No password.** Sulo never asks for, reads or stores your username or password.
- **Read only.** No submitting, no marking as read, no KRS, no converting or claiming, and attendance is never recorded by Sulo itself: the phone's scanner only opens SIKOLA's own page for a code you have just scanned with the live camera. Sulo sends no request to NEOSIA at all: it only notes what NEOSIA's own page loads. In Sipakamase it reads five fixed pages of your MKPK data and nothing else.
- **Your data stays on your device.** No Sulo server, no analytics, no ads. On Android the SIKOLA session is encrypted with a key held in the Android Keystore and is left out of device backups. On iPhone it is kept in the Keychain for that iPhone only, and Sulo's files are left out of iCloud and computer backups.
- **Only the places it needs.** Sulo talks to SIKOLA, to its own public data repository for a small settings file and the academic calendar, and to Sipakamase only if you connect it. Those requests carry nothing about you. Every other link (Google Calendar, the official calendar PDF, the feedback form) opens in a new tab only when you click it.
- **Sensitive things are hidden by default.** Grades and GPA never appear in notifications, exports or copied lists.

The extension's full policy is in [PRIVACY.md](PRIVACY.md). The public page covers the extension, the Android app and the iPhone app, in [English](https://ikrar06.github.io/sulo-data/privacy.html) and [Indonesian](https://ikrar06.github.io/sulo-data/privasi.html).

## Install

Version 1.2.0 is out. The easiest way is [sulo.ikrar.dev](https://sulo.ikrar.dev): it gives the right file for your device and walks through each step. The files themselves are on this repository's [Releases](https://github.com/Ikrar06/sulo/releases) page and nowhere else.

**Extension (Chrome and Edge)**

In Chrome, install it from the [Chrome Web Store](https://chromewebstore.google.com/detail/mpemdmllhhomdkbjmoakagjpealajmnb). It updates itself from there.

Sulo is not in Edge Add-ons yet. In Edge, or to run the released file yourself, install it from the zip:

1. Download `sulo-<version>-ekstensi.zip` from the release page and unzip it. Keep the folder: the browser runs Sulo from it.
2. Open `chrome://extensions` (or `edge://extensions`) and turn on Developer mode.
3. Choose "Load unpacked" and select the unzipped folder.
4. Sulo opens a short guide. Sign in to SIKOLA when it asks, then pick the courses to follow.

Installed this way, Sulo does not update itself: for a new version, download the new zip and load it again. If you move to the store version later, remove this one so two copies are not running. To build it yourself instead, see [For developers](#for-developers); the built extension is the folder `.output/chrome-mv3`.

**Android**

Needs Android 8.0 or newer with an up-to-date Android System WebView (version 111 or newer). Releases are published as an APK on this repository's GitHub Releases and nowhere else. Before installing one, check that it is the file built here. Step 1 is enough for most people; step 2 is for those who have the Android SDK.

1. Compare the file's SHA-256 with the `.sha256` file next to it on the release page: `shasum -a 256 sulo-<version>-android.apk` (Windows: `certutil -hashfile sulo-<version>-android.apk SHA256`).
2. Check the signing certificate with `apksigner verify --print-certs sulo-<version>-android.apk` (apksigner comes with the Android SDK build-tools). The line "certificate SHA-256 digest" must read

   `43bfdbc74dc182c755977427fae9c495c55cca005cae87055df2bb651d87827f`

   Other tools show the same value as `43:BF:DB:C7:4D:C1:82:C7:55:97:74:27:FA:E9:C4:95:C5:5C:CA:00:5C:AE:87:05:5D:F2:BB:65:1D:87:82:7F`.

An APK with another fingerprint is not from this project.

**iPhone**

Needs iOS 16.4 or newer, a Windows or Mac laptop and an Apple ID (a free one works). Sulo is not on the App Store: you install `sulo-<version>-ios.ipa` from the release page with [Sideloadly](https://sideloadly.io), which signs it with your Apple ID. Your Apple ID password goes into Sideloadly, never into Sulo. With a free Apple ID the install lasts 7 days; Sulo reminds you the day before, and installing the same file again keeps your data. Step by step: [sulo.ikrar.dev/en/pasang/iphone](https://sulo.ikrar.dev/en/pasang/iphone).

The .ipa is unsigned (Sideloadly signs it on your laptop) and is built by this repository's "iPhone rilis" workflow. Compare its SHA-256 with the `.sha256` file next to it: `shasum -a 256 sulo-<version>-ios.ipa`.

## Questions people ask

**Is this from the university?** No. Sulo is made by one Unhas student, on their own time. Deadlines, grades and rules in SIKOLA, NEOSIA and from your academic advisor are the ones that count.

**Can Sulo hand in a task, or fill in attendance or KRS for me?** Never on its own. Once the developer opens these features, you can hand in a file you picked for your own task, and Sulo shows the file and waits for you to press Send. On the phone, scanning your lecturer's QR code takes that code to SIKOLA with your account, and SIKOLA records your attendance there. Sulo never does any of this on a schedule or for someone else, and never touches KRS.

**Does Sulo see my password?** No. You sign in on SIKOLA's own page. Sulo only uses the session that sign-in creates.

**Why does it ask me to sign in to SIKOLA again?** SIKOLA ends a session after some hours without activity. If you turn on "Watch for new tasks", SIKOLA counts its checks as activity, so your session stays active (in the extension, while the browser is open). On iPhone, "Keep the SIKOLA session" does this only when the iPhone gives it time in the background, so you may be asked more often. Without it Sulo does not keep the session; an update you start yourself still counts as activity, just like opening SIKOLA.

**Does it put load on SIKOLA?** Sulo asks one thing at a time, never in parallel, stays under a daily limit, and backs off when SIKOLA is slow or refuses. The maintainer can pause every installation remotely.

**How do I delete my data?** In the extension: Settings, "Delete data", then "Delete all data". On a phone: More, Settings, "Sign out and delete data". Nothing in SIKOLA is touched.

**What if Sulo shows something wrong?** It can be out of date or incomplete. Check SIKOLA, then [tell us](#reporting-a-problem).

## For developers

### Requirements and setup

Node.js 24 or newer and pnpm 10 (the exact pnpm version is pinned in `package.json`). The Android build also needs JDK 21 and the Android SDK; `pnpm mobile:doctor` says what is missing.

```sh
pnpm install --frozen-lockfile
git config core.hooksPath .githooks   # scans every commit for personal or session data
```

| Command | What it does |
| --- | --- |
| `pnpm dev` | The extension with hot reload |
| `pnpm build` | Production build of the extension in `.output/chrome-mv3` |
| `pnpm test` | Unit tests of the extension, the shared logic it uses, and the Android app (Vitest) |
| `pnpm typecheck` | TypeScript, strict, for every package |
| `pnpm lint` | UI rules, the core's no-platform rule and the personal-data scan |
| `pnpm mobile:web` | The Android app's interface in a desktop browser, with a synthetic demo account |
| `pnpm mobile:apk:debug` | A debug APK |
| `pnpm --filter @sulo/mobile ios:sim` | The iPhone app in the iOS simulator, with synthetic data (macOS and Xcode) |
| `pnpm --filter @sulo/mobile ios:ipa --data=rilis` | The unsigned release .ipa, checked by `scripts/ios-verify.mjs` |
| `pnpm shots:audit --out <dir>` | Screenshots of every screen and state, from synthetic data |

`pnpm mobile:web` is the quickest way to look around: it needs no SIKOLA account and makes no request to SIKOLA. For the extension, `pnpm dev` adds a preview page (`preview.html`) that shows the popup and the first-run guide from the same kind of synthetic data.

Tests live in `apps/extension/tests/` (they also cover `packages/core`) and `apps/mobile/tests/`. One file: `pnpm --filter @sulo/extension exec vitest run tests/backoff.test.ts`.

### Repository layout

```
packages/core/     shared logic, no browser or DOM APIs: the SIKOLA client, sync, tasks,
                   reminders, calendar, attendance, NEOSIA parsing, and every text (i18n)
packages/ui/       shared React components, icons and the mascot
apps/extension/    the browser extension (WXT, Manifest V3): popup, dashboard, onboarding
apps/mobile/       the phone app (Capacitor) for Android and iPhone, and its web mode for development
apps/mobile/android/  native Kotlin: SIKOLA's login screen, the encrypted session store,
                   the background watch worker
apps/mobile/ios/      native Swift: the same login screen and session store in the Keychain,
                   the session keeper iOS runs when it chooses
```

Stack: TypeScript, React, Tailwind CSS, Zod and Vitest, with WXT for the extension and Capacitor for Android and iPhone.

### Rules the code holds itself to

- **One door to SIKOLA.** Every request the extension makes, and every request the Android app makes while it is open, goes through `packages/core/src/moodle/client.ts`: an allowlist of Moodle functions (reads, plus five writes that each need your tap and a remote switch), a serial queue (never two requests at once), a daily budget, and a backoff of 3, 6, 12 and then 24 hours after failures. The numbers are in `packages/core/src/moodle/limits.ts`. The Android background check is a small native worker (`WatchWorker.kt`) that only follows a plan the shared logic writes (`packages/core/src/watch/plan.ts`): the same calls, the same budget and backoff.
- **Nothing trusted unchecked.** Every SIKOLA response is validated with Zod. A response that does not fit is reported to the user as a reading problem, never shown as an empty list.
- **Quiet in the background.** The extension updates about every 3 hours while you are using the computer, once more when you come back to it if the data is over an hour old, never between 00:00 and 06:00, and it does not extend the SIKOLA session. The Android app checks in the background only when the user turns on "Watch for new tasks": by default about every 20 minutes by day and every 110 minutes at night.
- **Zero requests to NEOSIA.** The optional module reads only the responses NEOSIA's own page asks for, keeps an allowlisted set of fields and drops the rest before anything is stored.
- **No real data in the repository.** Fixtures in `apps/extension/fixtures/synthetic/` are written by hand, and `pnpm check-leaks` runs before every commit and first in CI.
- **A remote off switch.** A public settings file can pause updates for every installation. It is data only, validated, and can never carry code.

### Permissions

| Where | Permission | Why |
| --- | --- | --- |
| Extension | `storage`, `alarms`, `notifications`, `idle` | keep data locally, schedule updates and reminders, show them, and stay quiet while you are away |
| Extension | host `https://sikola-v2.unhas.ac.id/*` | read SIKOLA with your session |
| Extension, optional | `scripting` and the NEOSIA host (`https://neosia.unhas.ac.id/*`) | only when you turn the NEOSIA module on; removed when you turn it off |
| Android | internet and network state | read SIKOLA and the public data repository |
| Android | notifications, restart and wake lock | reminders and background checks, rescheduled after a restart |
| Android | biometric | the optional app lock |
| iPhone | notifications | reminders, asked once during the introduction |
| iPhone | background app refresh (`BGTaskScheduler`) | "Keep the SIKOLA session", only when you turn it on; iOS decides when |
| iPhone | Face ID | the optional app lock |

The Android list is enforced on every release build by `apps/mobile/scripts/check-permissions.mjs`.

### Tests and CI

CI (`.github/workflows/ci.yml`) runs the personal-data scan, lint, typecheck, the unit tests, the production build of the extension and a debug build of the Android app. Layout checks that need a browser (`pnpm --filter @sulo/extension check:fit`, `pnpm --filter @sulo/mobile check:fit`, and `check:onboarding-layout` the same way) and the screenshot scripts run locally. Tests and screenshots use synthetic data only: never put real student data in a fixture, a screenshot, an issue or a commit.

## Reporting a problem

Open an issue with the bug report form. Leave out cookies, tokens, student numbers and screenshots that show personal data. For a security problem, follow [SECURITY.md](SECURITY.md) instead of opening an issue.

Thinking of contributing? Read [CONTRIBUTING.md](CONTRIBUTING.md) first; larger changes start as an issue. Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md). Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## License

The code is under the [MIT License](LICENSE).

- The bundled fonts, Instrument Sans, Inter and Plus Jakarta Sans, are under the SIL Open Font License 1.1 (`apps/extension/assets/fonts/*/OFL.txt`).
- The interface icons are from [Phosphor Icons](https://phosphoricons.com) (MIT License); see [NOTICE](NOTICE).
- The Sulo name, logo and mascot are not covered by the MIT License; see [TRADEMARK.md](TRADEMARK.md).

Sulo can be incomplete or out of date. For anything that matters, such as deadlines, grades or academic rules, the university's own systems and your academic advisor are authoritative.
