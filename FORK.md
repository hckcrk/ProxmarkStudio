# Fork notes (hckcrk)

This fork of [RfidResearchGroup/ProxmarkStudio](https://github.com/RfidResearchGroup/ProxmarkStudio)
exists to ship extra key dictionaries and a stable Android signing key. Keep the
diff against upstream small so rebasing stays cheap.

## What differs from upstream

| Area | Change | Why |
| --- | --- | --- |
| `src-tauri/dictionaries/` | new, 5 `.dic` files | key dictionaries not shipped by the Proxmark3 client |
| `src-tauri/src/extra_dicts.rs` | new, ~40 lines | embeds those files and writes them into the workspace |
| `src-tauri/src/lib.rs` | +2 lines | re-apply on startup |
| `src-tauri/src/resources.rs` | +2 lines | re-apply after a resource install, which wipes `dictionaries/` |
| `scripts/update-dictionaries.sh` | new | regenerates the `.dic` files from upstream sources |
| `gen/android/app/build.gradle.kts` | `applicationId`, release `signingConfig` | coexist with an official build; stable certificate |
| `.github/workflows/build.yml` | keystore step, two `if:` guards, one `needs:` entry | iOS and the private signing pipeline are upstream-only |
| `.github/workflows/build.yml` | triggers cut to `workflow_dispatch` + `push: tags: v*` | no incidental CI runs on this fork |

The app id is `com.rfidresearchgroup.proxmarkstudio.hckcrk`, so this installs
alongside an official build. `namespace` deliberately stays upstream — it names
the Kotlin package and the JNI symbols. The `fileprovider` authority follows
`${applicationId}` on its own.

## Why the dictionaries are compiled in

The Proxmark3 client dictionaries are not in this repository. They are
downloaded at runtime from `xianglin1998/tauri-plugin-proxmark3` releases
(`resources.rs`), and `install_staging` replaces the **whole**
`dictionaries` folder on every install — so files copied in by hand do not
survive a resource update. `extra_dicts::install` therefore writes them from
`include_str!` data after each install and on startup. It never creates
`dictionaries/`; writing into a folder that does not exist yet would leave a
half-populated resource tree that `resource_status` could misread.

## Regenerating the dictionaries

```bash
bash scripts/update-dictionaries.sh ~/proxmark3   # or set PM3_REPO
```

Only keys the Proxmark3 client does not already ship are kept. Measured
2026-12-11: of the widely mirrored MIFARE Classic lists only Unleashed adds
anything (+2000 keys); MifareClassicTool, Momentum and Flipper OFW are strict
subsets of the client's own dictionary. Two traps the script handles — the
shipped dictionaries use trailing `# label` comments that a `$`-anchored regex
skips, and iClass keys are DES keys whose per-byte low bit is an ignored parity
bit, so the same key has two spellings.

## Release signing

Upstream signs release APKs with Gradle's auto-generated debug key, which is
regenerated on every CI runner — v0.0.25, v0.0.26 and v0.0.27 each carry a
different certificate. Android refuses an update signed by a different key, so
in-place updates are impossible. This fork signs with its own keystore instead.

Create it once:

```bash
keytool -genkeypair -v -keystore ~/pm3studio-release.jks -storetype PKCS12 \
  -alias pm3studio -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=Proxmark Studio Fork, O=hckcrk, C=US"
base64 -w0 ~/pm3studio-release.jks   # value for the secret
```

Repository secrets:

| Secret | Value |
| --- | --- |
| `PM3X_KEYSTORE_BASE64` | base64 of the `.jks` |
| `PM3X_KEYSTORE_PASSWORD` | store password |
| `PM3X_KEY_PASSWORD` | key password (omit if same as the store) |
| `PM3X_KEY_ALIAS` | alias, defaults to `pm3studio` |

Back the keystore up offline. Losing it means every installed copy has to be
uninstalled before it can be updated again. With the secret unset the build
still succeeds and falls back to the debug key, with a warning.

## Catching up with upstream

`origin` is the fork, `upstream` is RfidResearchGroup. Every fork change lives on
branch `hckcrk`, a single commit on top of upstream's `main`; `hckcrk` is the
fork's default branch and releases are tagged on it.

**Never push to the fork's `main`.** It still carries upstream's trigger block
(`push: branches: [main]`, `pull_request`), and GitHub evaluates triggers from
the workflow file *on the branch being pushed* — so updating it would start a
full desktop matrix plus four Android ABI builds regardless of what `hckcrk`
says. Nothing needs it: upstream is fetched directly.

```bash
git fetch upstream --tags
git rebase upstream/main                 # or: git merge upstream/main
bash scripts/update-dictionaries.sh ~/proxmark3
git tag -a v<upstream-version>-hckcrk1 -m "..." && git push origin --tags
```

A `v*` tag triggers a release build. `scripts/version.mjs` accepts a semver
prerelease suffix, so `v0.0.27-hckcrk1` becomes version `0.0.27-hckcrk1`.

Watch the Android `versionCode`: Tauri derives it from the three numeric parts
only, so `0.0.27-hckcrk1` and `0.0.27-hckcrk2` both get `27`. Obtainium
compares the version string and still sees an update; Android treats the install
as a same-version reinstall rather than a downgrade. If that turns out to be a
problem, bump the patch instead of the suffix.

## Obtainium

Add the fork's repository URL, then set **APK filter regex** to
`android-arm64\.apk$` for the smaller arm64-only build, or
`android-universal\.apk$` for all four ABIs. Leave prereleases off unless you
want the rolling `latest` development build as well.
