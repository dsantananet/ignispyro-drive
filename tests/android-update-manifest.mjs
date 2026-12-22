import assert from 'node:assert/strict';
import {buildManifest} from '../scripts/android-update-manifest.mjs';
const m={packageName:'pt.ignispyro.drive',versionName:'0.3.17-beta.1',versionCode:22,publishedAt:'2026-12-22T00:00:00Z',apkUrl:'https://github.com/dsantananet/ignispyro-drive/releases/download/v0.3.17-beta.1/IGNISPYRO-Drive-0.3.17-beta.1.apk',sha256:'A'.repeat(64),signerSha256:'32D97B0A08836F388FECBD42DC69A3DB22084115AEB6A218D9D1EDA92F11E9D1'};
assert.equal(buildManifest(m).schema,1);
assert.equal(buildManifest(m).channel,'github-beta');
for(const delta of [{apkUrl:m.apkUrl+'?redirect=x'},{apkUrl:m.apkUrl.replace('dsantananet','other-account')},{versionName:'0.3.18-qa.1'},{signerSha256:'B'.repeat(64)},{sha256:'a'},{versionCode:0},{packageName:'pt.example.fake'},{publishedAt:'2026-02-31T00:00:00Z'}])assert.throws(()=>buildManifest({...m,...delta}));
console.log('PASS strict GitHub beta manifest URL, package, signer, checksum shape, version, date; no release written');
