# Google Sign-in for Drive favourite sync (isolated, not wired to the public UI)

Google Credential Manager, with GetSignInWithGoogleOption, is explicitly invoked
by a user action backed by a nonce from the official Drive origin. No sign-in
on launch, no browser session or email identifier reused, and no Gmail or Drive
authorization scopes. The local APK build requires no client IDs; the adapter
can be compiled separately by setting driveCompileGoogleAdapter=true (does not
configure any client and cannot launch a working login). The public Google Web
OAuth client ID is injected via driveGoogleWebClientId only when provisioned.
Do not place any Google client secret in the Android project or app.

Use package pt.ignispyro.drive, release signing certificate:
SHA-1 9B:BE:A9:1E:49:85:57:68:66:99:8D:A3:66:41:31:73:E2:2F:A2:81.
Cloud must independently verify provider signature, issuer, audience, Android
authorized party, expiry and nonce use, and key data by Google subject. Never
assume the returned email address or any Google claim is trusted by Android.
Only a Drive-issued short opaque token following successful exchange is
accepted for favourite APIs. The Google token is not saved. If the short Drive
session expires or remote sign-out cannot be confirmed, prompt only after a new
user action; no automatic background refresh or uploads.

The Drive token optionally persists only in a private Android Keystore AES-GCM
envelope. Android backup remains disabled. Logout clears local session and
credential-provider state and requests revocation. Cloud/anonymous local data
stay separate. No favourite call before user opt-in for the authenticated
session epoch; after review, confirm the proposed five-slot merge explicitly.
Validate revision and current local state immediately before PUT and reject any
result completed under an older session epoch. Conflict resolution must preserve
the two copies explicitly unless the person chooses otherwise. Never transmit
GPS/history, reports, analytics or app feedback in account requests.

Go-live checks: approve the correct Cloud project; verify web and Android OAuth
clients (with package/signing binding), approved domain and consent screen;
perform sign-in and Drive nonce exchange in two authorised test accounts;
validate signed production ID tokens and audience/nonce/issuer/expiry; verify
overlapping favourite slots never cross account boundaries, expired/replayed
tokens rejected, stale write/delete returns 409 and no silent overwrite, local
offline mode isolated and sign-out clears credentials. Test Credential Manager
configuration on physical supported Google devices and the no-provider path on
Android. Build currently tests real library compilation/lint and uses mock HTTPS
only; no end-to-end account sign-in yet and no APK produced.

Official documentation:
https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation
https://developers.google.com/identity/sign-in/android/backend-auth
https://developer.android.com/privacy-and-security/keystore