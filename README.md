# Wannamia Store (`com.wannlabs.wannamia.store`)

Native Kotlin + Jetpack Compose **Open Federated App Store** for **Wannamia OS** and stock Android 8–16.

## Highlights

- **Wannamia Official Store + Open Third-Party Stores:** Subscribe to any Ed25519-signed `wannamia-store-v1` store OR standard **F-Droid `index-v2.json`** repository by URL or `wannamia://add-store` / `fdroidrepo://` deep link.
- **Launch Your Own Store & Publish Apps:** Create a cryptographically signed store and publish releases straight from the **Publish** tab.
- **Cryptographic Security:** Verifies Ed25519 manifest signatures, SHA-256 APK hashes, and signing-certificate pinning so no store can hijack an installed app.
- **Dual-Mode Installer:** Uses silent privileged installation (`INSTALL_PACKAGES`) automatically on **Wannamia OS**, and standard Android `PackageInstaller.Session` on stock Android.
- **Wannamia OS OTA Updates:** Checks and displays system OTA builds for your device.

## Build & Test

```bash
chmod +x scripts/build-apk.sh
./scripts/build-apk.sh
```
