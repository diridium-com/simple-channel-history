<!-- SPDX-License-Identifier: MPL-2.0 -->
<!-- Copyright (c) 2026 Diridium Technologies Inc. -->

# Releasing

Every release is signed. CI builds an unsigned draft, the signed build is made where the YubiKey is, and it replaces the draft's assets before anyone publishes.

## 1. Bump the version

Change both of these in the commit you tag. The release workflow fails, naming each one, if either does not match the tag:

- `<revision>` in the parent `pom.xml`
- `version` in `oie.json`

Everything else takes its version from `<revision>` when the zip is built: `plugin.xml`, the jar names and `webadmin/plugin.json`. The release workflow checks the version inside the built zip as well. `oie.json` stays separate because the store tooling reads it straight from the repo at the tag.

When the engine version the plugin is built for (`plugin.supported.mc.versions` in `pom.xml`, normally `${mc.version}`) changes, set `minEngineVersion` and `maxEngineVersion` in `oie.json` to it as well. The engine loads a plugin only on the exact version it was built for, and the release workflow fails if `oie.json` says otherwise.

CI builds the committed files as they are, the same way the signed build does.

## 2. Tag

Tag a commit on `main` whose CI run passed, the e2e jobs included. The release workflow runs the unit tests only, so its release job refuses a tag on a commit that isn't on `main` or has no passing Build run on `main`, before any release asset is uploaded.

```bash
git tag vX.Y.Z && git push origin vX.Y.Z
```

`.github/workflows/release.yml` builds and tests against the OIE release named by the POM's `mc.version` and stages a **draft** release holding the unsigned `simple-channel-history-X.Y.Z.zip` and its `.sha256` sidecar. CI never publishes it. It refuses a tag whose release is already published. It does not refuse a tag whose release is still a draft (see the re-run warning in step 4). The build and tests run in a job whose token can only read the repository; a second job, the only one that can write, downloads the zip and creates or updates the draft.

If the release workflow fails, or the draft turns out wrong before anyone publishes it, delete the draft and the tag and tag again. Nobody has an unpublished version, so it keeps its number:

```bash
gh release delete vX.Y.Z --yes          # the draft only, if one was made; never a published release
git push origin :refs/tags/vX.Y.Z
git tag -d vX.Y.Z
# fix on main, wait for its CI, then tag again
```

A clone that already fetched the old tag keeps it, so on the signing machine fetch with `git fetch --tags --force` and check that `git rev-parse "vX.Y.Z^{commit}"` is the new commit.

## 3. Build the signed zip

Check out the tag on the machine that will run the signing build. At Diridium that is the dev VM. The YubiKey is forwarded to it only for the length of the build, and the YubiKey's owner runs the build and types the PIN. Make sure the checkout is exactly the tag, with no local changes, so the signed zip is built from what CI tested:

```bash
git fetch --tags --force && git checkout vX.Y.Z
git status --porcelain                 # must print nothing
git describe --exact-match --tags      # must print vX.Y.Z
```

Before the build command, run `./scripts/install-engine-jars.sh`, every time. It checks the four engine jars against the tarball SHA-256 pinned in the pom (`oie.dist.sha256`) before installing them, so the signed build compiles against the same jars as CI, not whatever an earlier build left in the local Maven repository. Set `OIE_DIST_CACHE` to a writable folder outside the repo to keep the tarball between builds; the script also extracts the jars there. The default, `target/oie-dist/`, goes with every `mvn clean`. The `signing` profile needs `yubikey-pkcs11.cfg` (start from `yubikey-pkcs11.cfg.example`) and `certchain.pem` in the repo root. Both are gitignored. From the repo root:

```bash
./scripts/install-engine-jars.sh
read -rs PIN
mvn clean package -Psigning -Dsigning.storepass="$PIN"
unset PIN
```

`read -s` takes the PIN without echoing it or leaving it in your shell history. While the build runs, the PIN is on Maven's command line, which any process on the machine can read. Maven also copies its command line into the environment variable `MAVEN_CMD_LINE_ARGS`, so the processes the build starts (npm and the install scripts it runs) get the PIN too. We accept this because the PIN signs nothing without the key, a physical YubiKey rather than a cloud signing service, attached only for the signing build. What remains is code that runs in the signing build itself, which could use the PIN and the attached key while that build runs.

The signed zip is `package/target/simple-channel-history-X.Y.Z.zip`. Run the commands below and in step 4 from `package/target/`.

Check every jar before it goes anywhere, and write the zip's checksum only if all of them verify. Each jar must print `jar verified.` and be signed by Diridium's certificate. The check matches the certificate's name and organisation, not its city, which changed with the certificate issued in 2026. Step 4 checks the upload against the checksum file. The block runs in bash or zsh:

```bash
mkdir check-X.Y.Z && unzip -q simple-channel-history-X.Y.Z.zip -d check-X.Y.Z
n=0; bad=0
for j in check-X.Y.Z/simple-channel-history/*.jar; do
  [ -e "$j" ] || continue
  n=$((n + 1))
  if ! jarsigner -verify -strict "$j"; then
    echo "NOT SIGNED: $j"; bad=1
  elif ! keytool -printcert -jarfile "$j" | grep -q 'Owner: CN="Diridium Technologies, Inc.", OU=IT, O="Diridium Technologies, Inc.",'; then
    echo "NOT SIGNED BY DIRIDIUM: $j"; bad=1
  fi
done
if [ "$n" -gt 0 ] && [ "$bad" -eq 0 ]; then
  sha256sum simple-channel-history-X.Y.Z.zip > simple-channel-history-X.Y.Z.zip.sha256
  echo "All $n jars verified; wrote simple-channel-history-X.Y.Z.zip.sha256"
else
  echo "NO CHECKSUM WRITTEN: $n jars found, not all verified (or none found). Don't upload this zip."
fi
```

The `mkdir` fails if the folder already exists, so an earlier release's jars can't get mixed in.

`jarsigner -verify -verbose -certs` also prints when the signing certificate expires. The DigiCert timestamp keeps already-signed jars valid after that, but new releases need a current certificate.

## 4. Replace the draft's assets and publish

Check that the release workflow passed for the tag's commit, so the draft is the one CI made for it, and that the zip is still the one you verified. Only then replace both assets on the draft:

```bash
gh run list --workflow release.yml --commit "$(git rev-parse "vX.Y.Z^{commit}")" --status success --json databaseId --jq length   # must print 1 or more
sha256sum -c simple-channel-history-X.Y.Z.zip.sha256 && gh release upload vX.Y.Z simple-channel-history-X.Y.Z.zip simple-channel-history-X.Y.Z.zip.sha256 --clobber
```

Before publishing, download the draft's zip and check it against the same file:

```bash
mkdir draft-X.Y.Z && gh release download vX.Y.Z --pattern simple-channel-history-X.Y.Z.zip --dir draft-X.Y.Z
(cd draft-X.Y.Z && sha256sum -c ../simple-channel-history-X.Y.Z.zip.sha256)
```

Don't re-run the release workflow after the upload: it puts the unsigned CI zip back on the draft. Review the draft, then publish it by hand. Immutable releases are on for this repository, so GitHub refuses any change to a published release's assets; a fix needs a new version.

## 5. Submit to the OIE Community Store

The store lists packages from the [community catalog](https://github.com/gibson9583/oie-community-catalog). Open a PR there, from a fork, adding `manifests/plugins/simple-channel-history/X.Y.Z.json` and refreshing `meta.json` from `oie.json`. The catalog README describes both files. The `sha256` must be computed from the **published, signed** zip, never from the CI build. The catalog's CI downloads the zip and checks that digest before the PR can merge, and the index is rebuilt on merge.

On the Diridium dev VM, the `publish-to-oie-store` Claude Code skill does this end to end. It refuses a release with unsigned jars or a stale sidecar.

## 6. Test upgrades from it

Add the published release to `e2e/upgrade-sources.txt`: its version, the SHA-256 of the published zip, and its download URL. From then on the e2e tests install the signed zip and upgrade from it, the path every existing user takes to the next release.
