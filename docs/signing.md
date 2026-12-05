# Persistent test APK signing
The public repository must never contain a private signing key, passwords, or base64 key data. Create a separate Site key offline and securely retain the original keystore and passwords. The workflow never generates a replacement key and refuses to publish if configuration or the certificate fingerprint is missing.

Example offline setup with JDK 17 (choose your own strong password when prompted):
```sh
keytool -genkeypair -keystore tarkastussite-test.p12 -storetype PKCS12 -alias tarkastussite -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Tarkastus Site Test"
keytool -list -v -keystore tarkastussite-test.p12 -alias tarkastussite
```
Store the following as GitHub Actions repository secrets:
- SITE_KEYSTORE_B64: base64 encoding of the keystore (not encrypted by base64 itself; use a strong keystore password).
- SITE_KEYSTORE_PASSWORD: keystore password.
- SITE_KEY_ALIAS: tarkastussite, or the actual chosen alias.
- SITE_KEY_PASSWORD: key password (same as store password for normal PKCS12).
As repository Actions variable SITE_CERT_SHA256, set the public SHA-256 certificate fingerprint as 64 hex digits, without colons. Keep an offline backup. Do not send passwords in chat, publish keys or use a publicly known test key. Use the same key and increment versionCode for all sideloaded updates.

Run the Site signed ARM64 test APK workflow manually on main, only after inspecting CI and accepting any emulator test limitations. It runs JVM tests, assembles the ARM64 release, aligns and signs with the configured key, verifies certificate fingerprint, package, SDK and native ABI, and uploads APK plus verification files and checksum. No AAB or store publication. This sideload key is not automatically the Google Play App Signing key; migration to a Play-distributed app requires planning to preserve update compatibility.
