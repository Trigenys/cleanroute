# Pilot APK signing

The public pilot APK (`pilot-latest`) must always be signed with the same key. Android refuses to update an installed app whose signing certificate changed; the operator then has to uninstall, which wipes the local Room database and every collection, payment and customer entered in the field.

## Current contract

| Input | Where | Effect |
|---|---|---|
| `PILOT_KEYSTORE_BASE64` | GitHub secret | Base64 of the keystore file. Absent: the workflow warns and signs with the runner debug key (throwaway). |
| `PILOT_KEYSTORE_PASSWORD` | GitHub secret | Keystore password. |
| `PILOT_KEY_ALIAS` | GitHub secret | Key alias inside the keystore. |
| `PILOT_KEY_PASSWORD` | GitHub secret | Key password. |
| `PILOT_VERSION_CODE` | set by the workflow to the run number | Monotonic `versionCode`, so every published APK installs over the previous one. |

`app/build.gradle.kts` reads these through `PILOT_KEYSTORE_PATH` and the three password/alias variables; a local build without them is unchanged (debug key, `versionCode` 1).

## One-time setup (repository owner)

1. Generate the keystore on a trusted machine, outside the repository:

   ```bash
   keytool -genkeypair -v -keystore cleanroute-pilot.jks -alias cleanroute-pilot -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Store `cleanroute-pilot.jks` and its passwords in the team password manager. Losing the keystore means every pilot device must uninstall once more.
3. Add the four secrets in **Settings → Secrets and variables → Actions**:

   ```bash
   gh secret set PILOT_KEYSTORE_BASE64 -R Trigenys/cleanroute < <(base64 -w0 cleanroute-pilot.jks)
   gh secret set PILOT_KEYSTORE_PASSWORD -R Trigenys/cleanroute
   gh secret set PILOT_KEY_ALIAS -R Trigenys/cleanroute --body cleanroute-pilot
   gh secret set PILOT_KEY_PASSWORD -R Trigenys/cleanroute
   ```

4. Re-run the `Pilot APK` workflow on `main`. The step "Report pilot signing certificate" prints the certificate SHA-256; record it in `docs/pilot/README.md` so testers can verify a download.
5. Tell current testers to uninstall once: the first build with the stable key cannot update a debug-signed install.

## Rules

- The keystore and its passwords never enter Git, logs or release notes. The workflow deletes the decoded keystore at the end of the job.
- Rotating the key is a breaking change for installed devices: document it in `docs/pilot/` and plan a reinstall window.
- Never commit a keystore for local builds; local pilot builds keep the debug key.
