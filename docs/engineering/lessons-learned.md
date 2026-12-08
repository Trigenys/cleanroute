# Engineering lessons learned

This file is part of the RAIDER failure-memory loop.

For every significant defect, deployment failure, security issue or near miss, record:

1. what happened;
2. the root cause;
3. why existing controls did not catch it;
4. the fix;
5. the reusable prevention rule added to code, CI, tests or documentation.

Do not turn this file into a raw error-log dump. The goal is institutional memory that prevents repeated mistakes.


## 2026-09-24 — Compose BOM exceeded the initial compile SDK

**What happened:** the first Android blueprint CI failed during AAR metadata validation.

**Root cause:** the September 2026 Compose BOM resolved Compose 1.12.1 and Lifecycle 2.11.0, whose metadata requires compileSdk 37 or newer, while the blueprint compiled against API 36.

**Why the control worked:** AppFactory validates the blueprint itself in CI before any product repository is provisioned, so the incompatibility never reached a generated application.

**Fix:** compile against API 37 while retaining targetSdk 36 until the product deliberately adopts the newer runtime behavior.

**Prevention rule:** whenever the Android dependency baseline is upgraded, the blueprint CI must run AAR metadata validation as part of lint/test/assemble; never infer compileSdk compatibility from targetSdk requirements.

## 2026-09-24 — Generated workflows used deprecated Node 20 action runtimes

**What happened:** CI warned that older GitHub Action majors were being force-run on Node 24 because their bundled Node 20 runtime is deprecated.

**Root cause:** the first blueprint draft reused action majors from older Trigenys workflows.

**Fix:** new Android workflows use the current action majors: checkout v7, setup-node v7 where applicable, setup-java v6, Gradle Actions v6 and upload-artifact v7.

**Prevention rule:** a newly introduced blueprint must pin supported current action majors; deprecation warnings are treated as engineering debt, not harmless log noise.


## 2026-09-27 — Explicit Compose `weight` import resolved to an internal symbol

**What happened:** both Android CI and Roborazzi failed to compile the design-system PR at the same `Modifier.weight(1f)` calls.

**Root cause:** `App.kt` explicitly imported `androidx.compose.foundation.layout.weight`. With the current Compose baseline, that name resolves to an internal implementation symbol instead of the public `RowScope.weight` extension intended for children inside a `Row`.

**Why two workflows failed:** Android CI and visual regression are different pipelines, but both compile the same application sources before doing their own work. One Kotlin compilation defect therefore surfaced twice.

**Fix:** remove the explicit `weight` import and let Kotlin resolve `Modifier.weight(...)` through the enclosing `RowScope`. The unused icon import discovered during the same pass was removed as well.

**Prevention rule:** never explicitly import `androidx.compose.foundation.layout.weight` in this Compose baseline. Use `Modifier.weight(...)` only inside a `RowScope` or `ColumnScope`, and treat duplicated compile failures across CI/visual workflows as one source failure until proven otherwise.


## 2026-09-27 — `RoomDatabase` is not a Kotlin `use {}` receiver

**What happened:** Android CI and Roborazzi both failed while compiling `RoomPersistenceTest`.

**Root cause:** the test wrapped `CleanRouteDatabase` in Kotlin's `use { }` helper. `RoomDatabase` exposes `close()`, but it is not a receiver type accepted by the `Closeable.use` extension in this build baseline, so Kotlin could not infer the generic receiver/result types.

**Why two workflows failed:** both pipelines compile the same unit-test sources before their own CI or screenshot tasks.

**Fix:** manage the database lifetime explicitly with `try/finally` and call `database.close()` in the `finally` block.

**Prevention rule:** do not assume that an API exposing `close()` implements Kotlin/JVM `Closeable`. For Room database lifecycle tests, use explicit `try/finally` unless the concrete API contract is verified to implement a compatible closeable interface.

## 2026-09-27 — In-memory Room tests did not prove restart durability

**What happened:** the existing repository tests proved collection/payment idempotency, but almost all of them used an in-memory Room database.

**Root cause:** in-memory databases are convenient and fast, but closing them destroys the state. A passing test therefore could not prove that a committed visit, payment or outbox operation survives process death or a device restart.

**Why existing controls did not catch it:** domain and repository assertions exercised the right business rules but never crossed a real persistence reopen boundary.

**Fix:** add file-backed Room resilience tests that write real customer/collection/payment/outbox data, close the database, reopen it from disk and then replay the same operations. Add a migration-preservation test for existing pilot records.

**Prevention rule:** every offline-first critical write path must have at least one file-backed close/reopen test. In-memory Room tests remain useful for business rules but are not accepted as evidence of restart durability.

## 2026-10-02 — Visual regression path filter watched a resource folder that does not exist

**What happened:** while migrating CI to AppFactory Impact-Aware CI, the inventory showed that `visual-regression.yml` triggered on `app/src/main/res/drawable/**`. The repository has no `drawable/` folder: its rendered assets live in `res/drawable-nodpi/` and `res/mipmap-anydpi-v26/`. A change to the logo or launcher icon therefore ran Android CI but never the Roborazzi golden suite. This was a near miss: no incorrect screenshot was merged.

**Root cause:** routing rules were hand-copied `paths:` lists duplicated across workflows, written against an assumed Android resource layout and never tested themselves. Nothing failed when a filter stopped matching the real tree.

**Why existing controls did not catch it:** a missing trigger produces no run and therefore no red signal; GitHub does not warn about `paths:` patterns that match nothing.

**Fix:** the routing policy now lives in one declarative file, `.github/appfactory-impact.json`, consumed by the AppFactory reusable impact analysis. The UI surface owns all of `app/src/main/res/**`, and unclassified paths fall back to every gate.

**Prevention rule:** routing rules are tested like code. `.github/appfactory-impact.cases.json` lists expected gates per change type (including a `drawable-nodpi` case) and the `impact-policy` gate replays them against the pinned AppFactory engine whenever the policy, the dispatcher or the verifier changes. New path-scoped gates must be expressed in the impact map with a case, not as a new copied `paths:` list.

**Generalized lesson:** a trigger filter that silently matches nothing is a disabled test. Prefer fail-safe routing (unknown paths run everything) and assertions on the routing table over per-workflow path lists.

## 2026-10-08 — Visual golden depended on the wall-clock month

**What happened:** `MoreVisualTest.paymentsTab` passed until the month rolled over, then failed `visual-regression` on every PR: the golden showed "Septembre 2026" while the render showed "Octobre 2026".

**Root cause:** the empty-ledger branch of `MoreRoute` called `YearMonth.now()` directly, so the captured pixels depended on the date the test ran. Other payment captures already pinned `YearMonth.of(2026, 9)`.

**Why existing controls did not catch it:** the golden was recorded and verified within the same month; no check flags time-dependent rendering.

**Fix:** `MoreRoute` takes `emptyLedgerPeriod` (default `YearMonth.now()`); the visual test pins September 2026.

**Prevention rule:** any screen captured by Roborazzi receives its date/period as a parameter; tests never read the system clock.

**Generalized lesson:** a golden that reads the clock is a test with an expiry date. Inject time at the boundary.

## 2026-11-10 — Cloudflare Pages served a stale pilot APK after a release refresh

**What happened:** `https://cleanroute.trigenys.com/CleanRoute-pilot.apk` still served a pre-Stitch build five weeks after the parity work merged, while `pilot-latest` on GitHub Releases held the current APK (`e1aed59`). Testers installing from the QR code saw the old interface.

**Root cause:** two independent builds react to the same push on `main`. Cloudflare Pages (Git integration) runs `site/build_cloudflare.py`, which downloads the APK from the `pilot-latest` release at build time. The `Pilot APK` workflow replaces that release asset about two minutes after the push. Cloudflare finished first and captured the previous asset. No later push happened, so the stale copy was never rebuilt.

**Why existing controls did not catch it:** `pages.yml` (GitHub Pages) runs on `workflow_run` after `Pilot APK` and is correctly ordered, but the production hostname moved to Cloudflare, which has no such ordering. The Cloudflare cutover checklist verifies the APK once, not after every release.

**Fix:** a push to `main` rebuilds Cloudflare against the now-stable release (this entry).

**Prevention rule:** anything that copies a release asset at build time must be triggered after the release is published, not by the same push. For Cloudflare: register a Deploy Hook on the Pages project, store its URL as a GitHub secret, and call it from the last step of `pilot-apk.yml`. Until then, verify `/CleanRoute-pilot.apk.sha256` against the release after every merge that touches `app/**`.

**Generalized lesson:** two consumers of one event with an implicit order between them is a race. Chain them explicitly or make the consumer idempotent against the final state.

## 2026-11-10 — Pilot APK followed the device dark theme and drew the top bar under the status bar

**What happened:** on a real phone the Stitch-aligned build rendered in dark colours and the custom top bar was partly hidden behind the status bar. Every Roborazzi golden looked right.

**Root cause:** `CleanRouteTheme` defaulted to `isSystemInDarkTheme()` although the product design is light-only, so any device with dark mode (manual, scheduled or battery saver) got an undesigned palette. `MainActivity` calls `enableEdgeToEdge()` (mandatory behaviour from targetSdk 35 anyway) but `CleanRouteTopBar` is a plain `Surface` + `Row`, not a Material `TopAppBar`, so nothing consumed the status-bar inset.

**Why existing controls did not catch it:** Robolectric renders with zero window insets and the visual tests pin `darkTheme` explicitly, so neither default was ever exercised by CI. No one had installed the parity build on a device before the owner did.

**Fix:** `CleanRouteTheme` defaults to light; `enableEdgeToEdge` forces light system bars (dark icons) on transparent backgrounds; the top bar row applies `statusBarsPadding()`.

**Prevention rule:** any custom app-shell component that replaces a Material component takes over its inset handling explicitly. A theme default is a product decision written in code, not inherited from the device. Before a release handed to a human, install the APK on one real device and check the four shell edges.

**Generalized lesson:** goldens prove layout, not the environment around it (insets, system theme, fonts). Keep one device smoke check in the release gate.

## 2026-12-08 — Pilot APK re-signed with a different key on every CI run

**What happened:** on 2026-11-10 a tester could not get the new pilot build to replace the installed one; the old interface stayed. Diagnosis showed `pilot-apk.yml` signs the `pilot` build type with `signingConfigs.getByName("debug")`, that is the debug keystore generated on each fresh GitHub runner.

**Root cause:** no stable signing identity for the pilot channel. Android treats a build signed with another certificate as a different publisher and refuses the update; the only path is uninstall, which also wipes the operator's local database.

**Why existing controls did not catch it:** CI only proves that the APK builds and publishes. Nothing compared the signing certificate between two releases, and the pilot runbook assumed installs over the air would simply update.

**Fix:** `app/build.gradle.kts` takes a keystore from the environment (`PILOT_KEYSTORE_PATH` plus passwords), `pilot-apk.yml` decodes it from secrets, sets a monotonic `versionCode` from the run number, prints the certificate fingerprint and deletes the key; without the secrets the build keeps the debug key and the workflow emits a warning. Procedure: `docs/deployment/pilot-signing.md`.

**Prevention rule:** a public install channel has one signing identity stored outside Git, and the release job prints that identity so a change is visible in the run log.

**Generalized lesson:** "it builds and publishes" is not "it updates in place". Any artifact installed over a previous version needs an identity (signature, package id, version ordering) treated as a contract.
