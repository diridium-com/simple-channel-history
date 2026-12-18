# Simple Channel and Code Template History

[![GitHub release](https://img.shields.io/github/v/release/diridium-com/simple-channel-history)](https://github.com/diridium-com/simple-channel-history/releases/latest)
[![License: MPL-2.0](https://img.shields.io/badge/License-MPL_2.0-brightgreen.svg)](https://www.mozilla.org/en-US/MPL/2.0/)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-blue)](https://openjdk.org/projects/jdk/17/)
[![OIE 4.7.0](https://img.shields.io/badge/OIE-4.7.0-blue)](https://github.com/OpenIntegrationEngine/engine)

An Open Integration Engine plugin for tracking version history of Channels and Code Templates.

Running OIE 4.6.0? Use [simple-channel-history 2.8.1](https://github.com/diridium-com/simple-channel-history/releases/tag/v2.8.1).

## Features

- Automatic version history tracking when channels and code templates are saved
- Decomposed component diff view with navigable tree (scripts, connectors, filter/transformer steps, plugin properties)
- Side-by-side diff viewer with word-level inline highlighting
- Color-coded change indicators (added, removed, modified, unchanged)
- Revert to any previous version
- Prune older versions, one item at a time or many at once by a rule
- Deleted items tracking: automatically saves a final XML snapshot when channels or code templates are deleted
- Snapshots: save the current version of chosen channels and code templates to their history
- Database-backed storage (history travels with database backups)
- **Runs in both administrators**: the classic Swing Administrator and the OIE web administrator, with full feature parity

### Web administrator

The extension ships a web administrator UI in `webadmin/` (built to `webadmin/web/plugin.js` by the Maven build and packaged into the extension zip). Once installed, the OIE web admin discovers it automatically and adds:

- a **View History** action on the Channels view (right-click a channel, or the Channel Tasks pane) and on the Code Templates tree, and
- a **Channel History** tab under Settings, with **Deleted Items**, **Snapshots** and **Prune**.

The diff uses the web admin's Monaco-backed side-by-side viewer; decomposition, change detection, and reorder detection run in the browser (the plugin's servlet serves the same raw revision XML to both UIs). Requires OIE web administrator 4.6+ (which provides the `registerChannelAction` / `registerCodeTemplateAction` extension points and `createDiffEditor`).

<img src="https://raw.githubusercontent.com/wiki/diridium-com/simple-channel-history/images/4.jpg" alt="History dialog showing revision table" width="500">

<img src="https://raw.githubusercontent.com/wiki/diridium-com/simple-channel-history/images/5.jpg" alt="Decomposed component diff view with tree navigation and side-by-side comparison" width="700">

<img width="500" height="691" alt="image" src="https://github.com/user-attachments/assets/65577e17-7929-4a13-bded-a1248e97ed3c" />


## Supported Databases

- PostgreSQL
- MySQL
- Oracle
- SQL Server
- Derby

Known issue: pruning a large history is slow on SQL Server, MySQL and Derby, and slowest on SQL Server. PostgreSQL and Oracle are much faster. For example, a prune of 100 channels with 512 revisions each and about 66,700 characters of XML per revision, keeping the newest 10 revisions, completes on every database but takes much longer on those three. On SQL Server, most of that time is SQL Server deleting the stored XML. While a prune runs, channel saves wait on every database until it finishes, because the prune keeps the engine lock each save needs. In a separate Derby run of 100 channels with 2,048 revisions each, the channel lists and history views still opened during the prune, but slowly. With histories that large, prune a few channels at a time, or prune when nobody needs to save channels.

## Building

Requires Java 17+ and OIE libraries in your Maven repository (local or remote). The build also downloads Node.js v24.21.0 from nodejs.org, once, into your local Maven repository, to build the web administrator bundle. It fails unless that archive matches the SHA-256 pinned in `package/pom.xml` for your platform (Linux, macOS or Windows, on x64 or arm64). Maven runs with `-C` (`.mvn/maven.config`), strict checksums, so any file Maven downloads whose checksum doesn't match fails the build.

```bash
./scripts/install-engine-jars.sh
```

The script installs the 4 engine jars this plugin builds against (`mirth-server`, `donkey-server`, `mirth-client-core` and `mirth-client`) into your local Maven repository, taken from the published OIE release matching the POM's `mc.version` and checked against the SHA-256 pinned in the POM (`oie.dist.sha256`). CI runs the same script. Run it again after `mc.version` changes, and before every signed build (RELEASING.md, step 3).

### Development Build (unsigned)

```bash
mvn clean package
```

### Release Build (signed with YubiKey)

Signed builds require a YubiKey with a code signing certificate and the OpenSC PKCS#11 library. Set up once:

1. Copy `yubikey-pkcs11.cfg.example` to `yubikey-pkcs11.cfg` and update the library path for your system
2. Create `certchain.pem` containing your certificate chain (your cert + intermediate CA + root CA in PEM format)

Then build by [RELEASING.md](RELEASING.md), step 3: it installs the checked engine jars, builds with the `signing` profile and checks every jar before the zip goes anywhere.

### End-to-end tests

`e2e/run.py` installs a built zip into the released OIE engine through the engine's own installer and checks the plugin on a real database: a fresh install, an upgrade from each release in `e2e/upgrade-sources.txt` (a release built for an older engine runs on that engine first, from `e2e/engines.txt`, and the engine is upgraded under it), an uninstall, and an install alongside [Role-Based Access Control](https://github.com/diridium-com/role-based-access-control) (the release in `e2e/rbac-source.txt`), where a role limited to some channels must see only those channels' deleted snapshots. A `chunks` scenario (not on Oracle) snapshots and prunes enough items to need more than one chunk, and on MySQL and SQL Server a `collation` scenario puts the engine's and the plugin's tables under different collations. CI runs the tests on every push and pull request against Derby, PostgreSQL, MySQL, SQL Server (jTDS and Microsoft drivers) and Oracle, with the engine on Java 17 and on Java 21. While a release targets an engine that isn't published yet, CI runs it on the POM's `mc.version` engine with `--label-as`, which installs copies of the zips whose `plugin.xml` names that engine instead.

Locally it needs Java 17 or later, Docker for every database but Derby, and the distribution tarball of the engine the zip is built for (the `mirthVersion` in its `plugin.xml`). When that is the POM's `mc.version`, `scripts/install-engine-jars.sh` leaves a checked copy in `target/oie-dist/`; a `mvn clean` of the whole project deletes it, so run the script again after one:

```bash
python3 e2e/run.py --db postgres --zip package/target/simple-channel-history-<version>.zip \
    --tarball target/oie-dist/oie_unix_4_7_0.tar.gz --work /tmp/sch-e2e-1
```

`--work` must not exist yet. Each engine and its logs stay there. `--scenarios` runs only the named scenarios, and `--skip` leaves some out. CI's Java 21 jobs skip `chunks`. For a zip built for an engine that isn't published yet, use the `mc.version` tarball and add `--label-as <mc.version>`, as CI does.

The scenarios download the older engine an upgrade starts on and the releases they install, each checked against the SHA-256 pinned beside it. `--download-cache <folder>` (or `E2E_DOWNLOAD_CACHE`) takes them from that folder instead, and stores anything missing there, so they are downloaded once rather than on every run. Several folders can be given, separated by `:` (`;` on Windows); a download goes into the first. CI fills its cache with `python3 e2e/prefetch.py .e2e-downloads` and keeps it between runs, because every download from a release page also counts toward that release's download count.

## Installation

Install using the Extensions manager in the OIE Administrator, or manually extract
to the `extensions` directory. A restart is required after installation.

The plugin will create the necessary database tables on first startup.

History starts with the first save after the plugin is installed. Channels and code templates that already exist have no history, so their first change can't be compared or reverted. Right after installing, open **Settings > Channel History > Snapshots**, click **Select All**, then **Snapshot**.

## Usage

### Viewing History
- Select a channel and click "View History" in the Channel Tasks panel
- Or right-click a channel and select "View History"

### Comparing Versions
- Double-click a version to compare it with the one before it
- Or select two versions (Ctrl/Cmd-click) and click "Show Diff"

### Reverting
- Select a version in the history table
- Click "Revert to Selected"

Reverting a channel restores it as saved in that revision: connectors, scripts, filters, transformers, and channel properties such as initial state and message storage. Its enabled or disabled state, message pruning settings and tags stay as they are now.

### Pruning
To prune one item:
- Select a version in the history table
- Right-click and select "Prune older revisions"
- All versions older than the selected version will be deleted

To prune many items by a rule:
- Open **Settings > Channel History > Prune**. It lists the same channels and code templates as Snapshots
- Select the items and pick a rule: **Keep the newest N revisions**, or **Delete revisions older than** a date
- Click **Prune**. The rows the rule removes are counted first, and nothing is deleted until you confirm

N counts revision numbers, so several rows with the same revision count as one. The **Delete revisions older than** rule deletes every history row created before the date, snapshots included, whatever its revision number. Neither rule deletes an item's newest history row.

The list shows two counts for each item. **History rows** counts every row in its history, snapshots included. This is the count a prune reduces. **Revisions** counts the different revision numbers among them, which is what the **Keep the newest N revisions** rule counts. For example, a channel with 9 saved revisions and 3 snapshots taken while it was unchanged has 12 history rows and 9 revisions. Hovering over a column heading explains its count.

With [Role-Based Access Control](https://github.com/diridium-com/role-based-access-control) installed, the Prune sub-tab needs the **Prune History** permission, which the plugin adds. Its lists also need manage channels or manage code templates.

### Snapshots
- Open **Settings > Channel History > Snapshots**. It lists every channel and code template with the date of its newest history row, or "None", and its **History rows** and **Revisions** counts (see Pruning)
- Select the items (Ctrl/Cmd-click, or **Select All**) and click **Snapshot**
- An item whose history already has a row for its current revision is skipped as unchanged, unless **Include unchanged items** is ticked

A snapshot copies the item's XML from the engine's own table into its history, and the row records the user who clicked Snapshot. A snapshot of an unchanged item repeats the revision number of the row before it, and the history list shows it as, for example, "Rev 5 (snapshot)".

### Deleted items
- Open **Settings > Channel History > Deleted Items** to view, compare, download or purge the snapshot saved when a channel or code template was deleted
- Select several rows to purge them together

## Design notes

Why the plugin works the way it does, what is deliberate, and what the tests cover: [docs/design-notes.md](docs/design-notes.md).

## License

Mozilla Public License 2.0 (MPL-2.0)

Based on the original [git-ext](https://github.com/kayyagari/git-ext) plugin by Kiran Ayyagari.
