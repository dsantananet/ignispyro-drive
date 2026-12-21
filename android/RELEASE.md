# Android release gate

The debug CI artifact is a test build, not a released APK. A release must have a validated HTTPS `driveRoutingBase` without any embedded credential. The Gradle check validates configuration shape only; the passing CI example is not a request to a server and does not establish that the domain exposes the Android OSRM contract.

Before publishing: verify a real cross-border route (geometry and manoeuvres), routing unavailable, live traffic freshness and missing-data behavior, and install with the deliberate distribution signer on a target device. Verify the signed APK with Android tooling, record its application ID, version code and SHA-256, and never rename a debug build as a release.

Decide the owner's long-term signing identity before the first durable APK. GitHub Releases provide manual downloads, not automatic installation. If Google Play is selected later, verify the chosen track and target API requirement, and test the transition without removing the separately installed web app. Never store signing material or traffic provider secrets in this repository. Keep the current web origin available during cutover until the new origin is verified.
