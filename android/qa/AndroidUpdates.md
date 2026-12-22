# Android: check for a new GitHub release (local candidate; not shipped)

The GitHub build checks on open/resume at most once per 6 hours after success.
Failures back off for 15 minutes; the manual check is limited to once a minute.
Use only the official HTTPS GET /updates/android.json, no query or credentials.
Cached metadata 24 h at most. Keep a private local highest-seen version and
SHA-256 to reject rollback and replacement under the same release version.
No release popup while navigating. Show "Update available" in the app options
and let the person choose to open the exact GitHub APK link in the browser.

Expected properties: schema=1, packageName=pt.ignispyro.drive,
channel=github-beta, versionName, positive integer versionCode, exact apkUrl,
SHA-256 of the distribution APK as sha256, signerSha256, ISO UTC publishedAt.
The release/operator must verify the exact APK, package and signing certificate
against the pinned release identity before serving the manifest. Do not feed
this endpoint directly from an unverified pull request or arbitrary release URL.
A new immutable artifact requires a higher code and semantic version.

The client checks its own installed signature and the manifest pin, channel,
package, code, version, time and URL. It does not fetch the APK internally;
the file hash can be copied to verify externally. The installed app's identity
is enforced by Android Package Installer when the update is confirmed. No new
permission, background downloads, silent installations or tracking.

Play builds use -PdriveDistribution=play, which omits all GitHub update logic,
HTTP client, update links and installation controls. The app does not change
signing identity. No connection to account sync QA.

Release gate: publish a pinned, independently checked manifest only for a
publicly available APK; check two sequential signed release codes through a
native installed test and browser confirmation, and verify offline, forged
manifest and anti-rollback behavior. Do not publish this candidate or promise
notifications until the official endpoint and handoff have been tested.