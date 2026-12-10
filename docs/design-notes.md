# Design notes

Why the plugin works the way it does: what is deliberate, how it interacts with the engine, and what the tests cover. Written 2026-10-12, for 2.8.1. Later changes add to this page.

## What history keeps

Every save of a channel or code template stores its XML as a row in a history table in the engine's own database, so history travels with database backups. The plugin's four tables are the history and the deleted-item snapshots, each for channels and for code templates.

A channel's history row contains the channel's definition only. The engine keeps a channel's settings (enabled or disabled, message pruning) and its tags separately, and strips them from the channel before the plugin sees a save.

## Revert

A revert restores the channel as saved in that revision: connectors, scripts, filters, transformers, and channel properties such as initial state and message storage. A note is added to the channel's description.

The channel's enabled or disabled state, its message pruning settings and its tags stay as they are now. They aren't part of the revision, so the revert sends the current ones along with the reverted channel, as the channel editor does on every save. Before 2.8.1 a revert reset them to defaults: enabled, no pruning, no tags.

A revert counts as a change made now by the reverting user. If someone had the channel open in the channel editor, the engine refuses their next save as stale. The Swing Administrator then asks before overwriting, unless the editor's user is the one who reverted. In that case it overwrites without asking. That is the Swing Administrator's own rule for saves by the same user, and it applies to any change that user made elsewhere, not only to reverts.

Reverting to a revision that uses a connector or plugin which is no longer installed saves the channel as invalid, as importing that channel would. Install the connector again, or revert to a later revision.

## Prune and purge

Prune deletes every revision older than the one you pick. The cut-off must be one of the item's own revisions; any other number is refused and nothing is deleted.

Purge deletes one deleted-item snapshot. When the snapshot is already gone, it says so rather than reporting a purge.

### Prune by rule

Added 2026-12-09, for 2.10.0.

The Prune sub-tab deletes history for many items at once. The user picks one of two rules: keep each item's newest N revisions, or delete rows older than a date. N counts revision numbers, so when snapshots of an unchanged item repeat a revision, all rows of that revision count as one. Neither rule deletes an item's newest row, the one with its highest ID. The date rule deletes every row created before the date, snapshots included, whatever its revision number, and keeps a row with no date.

The Snapshots and Prune lists show the date of each item's newest history row and how many history rows and revisions it has. One grouped query per type reads all three: `MAX(date_created)`, `COUNT(*)` and `COUNT(DISTINCT revision)`.

Keeping the newest row by ID, and not only by revision, matters when an item's history contains rows of an earlier item with the same ID. If a channel is deleted while the plugin is switched off, its history stays, and a new channel with that ID starts again at revision 1, below the old rows. Counting revisions alone would then delete the new channel's rows and keep the old ones. `PruneRulesTest` covers that case.

The server works out which rows go. For each chunk of 100 items it reads the keys of their history rows (ID, item, revision and date, never the XML), applies the rule in `PruneRules`, and deletes the chosen rows by ID, 1,000 at a time. A single SQL statement with a subquery per row is the obvious alternative, and on Derby it was far slower: for one channel with 2,001 rows, counting what "keep the newest 10 revisions" removes took 717 seconds, or 15 seconds with an extra index on item, revision and ID. With the keys read once, the same count took 0.3 seconds on the same engine (2026-12-10).

Pruning that channel to its newest 10 revisions deleted 1,981 rows in 1.8 seconds, without a new index. A save of another channel, started 0.2 seconds into that prune, finished in 0.9 seconds. Counting and pruning all 413 channels down to each one's newest revision took 1.1 and 2.5 seconds. The statements are a plain `SELECT` and `DELETE ... WHERE id IN (...)`, which the e2e tests run on all six databases.

A chunk reads its items' keys into memory and holds the lock while it deletes, so its cost depends on how many history rows its items have. On PostgreSQL (2026-12-12), keeping the newest 10 revisions of 100 channels with 128 revisions each deleted 11,700 of 12,800 rows in 1.4 seconds, a save made meanwhile waited about a second, and the engine's memory use did not grow. (Each channel kept 11 rows: the probe's copies of old revisions had higher IDs than the originals, so each channel's newest row was one of them, and that row always stays.) Ranking the revisions in SQL and deleting in one statement took about 0.1 second to count and 1 second to delete the same rows, against 0.2 and 1.4 seconds for the current code, so deciding in the database would save little at that size. With 2,048 revisions per channel (203,700 rows deleted, same rule) the prune took 34 seconds, the save waited all of it, and the keys took about 130 MB of the engine's default 256 MB heap. We don't expect histories that long, so rows per chunk have no limit; if they turn up, the fix is a row budget per chunk or ranking in SQL.

Derby is much slower with histories that large. Keeping the newest 10 revisions of 100 channels with 128 revisions each, most revisions in 15 or 16 rows (182,800 of 198,400 rows deleted), took 5 minutes, saves waited throughout, and the engine's heap, which also holds Derby's cache, reached 255 of 256 MB without running out. The code does not work around this; the README lists it as a known issue.

Both Administrators first ask the server for a count, one request per type for the whole selection, show it ("Delete 12 history rows from 3 channels? This cannot be undone.") and send the prune only after the user confirms. Channels or code templates whose count is zero are not sent to the prune. If a save happens between the count and the confirm, "keep the newest N" can delete one more revision for each such save than the dialog said, and the result shows the real count. Each chunk of the prune runs in one transaction and takes the engine controller's lock, the lock snapshots take, so no save, delete, snapshot or other prune of the same type runs between the read and the deletes. Pruning one item from its history list takes the same lock.

The race test for prune ran on PostgreSQL, MySQL and SQL Server (Microsoft driver) on 2026-12-10, three minutes per run: three threads saving channels, one creating and deleting channels, one taking snapshots, and two pruning all channels with the two rules in turn. With the lock, none of about 1,250 to 2,100 prunes per database failed. Without it, two overlapping prunes deadlocked once on PostgreSQL in 6,388 prunes, and the database rolled back that chunk of 21 items; MySQL and SQL Server had none. In every run each channel still had the row for its current revision.

Prune has its own permission, **Prune History**, for channels and code templates; a role can edit channels without it. It only has an effect with an authorization plugin such as Role-Based Access Control. The Prune sub-tab uses the Snapshots lists, so it also needs manage channels or manage code templates. If a request names a channel outside the user's restrictions, the server refuses the whole request before looking anything up. Pruning one item from its history list still needs manage channels or manage code templates.

Deleted Items can purge several snapshots at once, with one request per type and one statement per chunk. For a user with channel restrictions, the server refuses the request if any named snapshot is missing or outside them, the same rule as for a single purge.

## Deleted items

When a channel or code template is deleted, the plugin saves a final snapshot, then deletes the item's history. If the snapshot can't be saved, the history is still deleted. An insert failing there means the database itself is failing, and the plugin never blocks the engine's delete.

Channel snapshots and code template snapshots are numbered separately, both from 1.

## Snapshots

Added 2026-12-08, for 2.10.0.

History starts with the first save after the plugin is installed. Items that already exist have no row until someone saves them, and that first row already contains the edited version, so the first change can't be compared or reverted. The engine writes a save to its own table before it calls the plugin, so the plugin never sees the version being replaced and can't record it then.

The Snapshots sub-tab writes a row for the items a user picks, as they are now. Snapshots run only when a user clicks the button, and the README tells people to snapshot everything right after installing. A snapshot copies each item's XML from the engine's own `CHANNEL` or `CODE_TEMPLATE` table into the history table, inside the database. The row records the user who clicked and the time of the click. The XML never passes through the plugin, so a channel with a large message template costs only a copy inside the database.

An item is skipped when its history already has a row with its current revision, unless "Include unchanged items" is ticked. Every save raises the revision and writes a row. An identical re-save, or a change to only a channel's settings or tags, does neither. A probe on OIE 4.7.0 (2026-12-09) compared this test with the one the engine uses to decide that a save changed nothing. On all six databases the two agreed for saves, updates, reverts, identical re-saves, settings-only changes, an import, a save made while the plugin was switched off, and an engine upgraded from 4.6.0. The test reads the item's revision from the engine's table and the revisions in its history from the plugin's table, and matches them in Java. One statement comparing the two tables failed for every item when the tables had different collations (measured 2026-12-12). On MySQL that happens when the engine's tables are in utf8mb4_general_ci, as in a database restored from MySQL 5.7, and the plugin's tables get MySQL 8's default. On SQL Server it happens after the database's collation changes. The end-to-end collation scenario covers both. Comparing the XML text doesn't work: a code template keeps its contexts in a `HashSet`, so their order in the XML changes from one engine start to the next.

The copy is the engine's stored text. For a channel it is the same text a save writes to history. For a code template the contexts may be listed in another order, as they already are in rows saved across engine restarts. On an upgraded engine the engine has migrated its stored XML to the new version, so a snapshot contains the migrated XML while rows written before the upgrade keep the old format. The engine's two tables have kept their layout since 2015. Their names are written in upper case, as the engine creates them, because MySQL table names are case-sensitive on Linux. The e2e tests on all six databases would catch a change to either.

A snapshot of an unchanged item has the same revision as the row before it. Saves and reverts both raise the revision, so a repeated revision always comes from a snapshot. The history list labels such a row "(snapshot)". The plugin works the label out from the rows; the table has no column for it. The oldest row left after a prune is never labelled, since there is nothing older to repeat.

Both Administrators send the whole selection in one request per type. The server splits a long list into chunks of 1,000 IDs, since Oracle allows at most 1,000 values in an `IN` list and SQL Server 2,100 parameters in a statement, and copies each chunk in one transaction. On Derby, one request for 405 channels of about 34 KB each took 0.5 seconds with unchanged items skipped and 2.1 seconds with all of them copied, timed from the client (2026-12-09). Each request is one entry in the engine's event log, with the counts, whether unchanged items were included, and the names of the items written. The snapshot operations are marked as not auditable, so the engine writes no event of its own for them. The engine's event would look up every listed channel separately, which cost seconds per request on an engine with 400 channels. A chunk that fails reports each of its items with the root cause's class and message; the full error, with the statement, goes to the server log once.

Each chunk takes the engine's channel or code template controller lock, which the engine also takes for the whole of every save and delete. A save writes the engine's table, then calls the plugin's hook, which writes the history row. A delete removes the engine's row, then calls the hook, which removes the history. A snapshot taken between those two steps would write a second row for the revision the save is about to record, or a history row for an item the delete has just removed. If the item were later restored from its export, that row would reappear in its history.

A race test on PostgreSQL ran three threads saving and two snapshotting for three minutes. It found 410 duplicate rows without the lock and none with it. Stray rows didn't appear in about 2,900 deletes over three runs, with or without the lock: the engine does other work between deleting its row and calling the hook, so the gap is rarely open. The engine's delete takes the same lock, so the lock covers that case too; that comes from reading the engine's code, not from a measurement. Saves and deletes wait while a chunk is in progress.

Snapshotting channels needs manage channels; snapshotting code templates needs manage code templates. The channel list leaves out channels outside the user's restrictions, and a request naming any of them is refused whole, before anything is looked up, so a restricted user can't learn which channels exist.

## Permissions

Every endpoint declares the engine permission it needs: view or manage channels, or view or manage code templates. The plugin also registers each endpoint under that permission, so an authorization plugin such as Role-Based Access Control enforces it: a role needs view channels to see a channel's history, manage channels to revert or prune it or to use deleted channels, and the same for code templates. Before 2.8.1 the endpoints weren't registered, and rbac, which allows operations it has no permission for, let any role use them.

Each permission also carries the plugin's UI tasks (`ChannelHistoryTasks`), which rbac passes to both Administrators. A role that can't revert or prune doesn't see Revert or the Prune menu. The Channel History tab shows only the sub-tabs the role can use, and each loads only the lists the role covers. If the server refuses a request anyway, say because a role changed while the Administrator was open, the Swing Administrator says so in one sentence instead of an error dialog.

The Channel History tab has a task entry of its own, tied to view channels. All settings tabs share one refresh task, and a tab without its own entry gets whatever permission another plugin registered for that task. With Role-Based Access Control 1.1.3 that was the Data Pruner's View Settings, which hid the tab from every role without it. The tab was called "Channel History: Deleted Items" before 2.10.0. Roles in Role-Based Access Control store permissions only, so renaming the tab changes no role.

The channel history endpoints apply the engine's per-channel restrictions. A deleted channel's snapshot is looked up by its snapshot number, which the engine's check can't map to a channel, so the plugin applies the restrictions itself: the list leaves out channels outside them, and reading or purging one of those snapshots is refused.

Stock OIE gives every user every permission and has no channel restrictions. Both matter with an authorization plugin such as [Role-Based Access Control](https://github.com/diridium-com/role-based-access-control), and the e2e tests check the permissions and the channel restrictions with it installed.

Snapshots, reverts, prunes and purges are written to the engine's event log with the user and address. A snapshot, a prune by rule or a purge of several snapshots writes one entry per request. The entry gives the counts, the rule if there is one, and the names of the items changed. Its outcome is FAILURE when any item or chunk of the request failed. A preview writes none. When the plugin refuses a snapshot, prune or purge of several items because one of them is a channel the user's restrictions exclude, it writes a FAILURE entry with the action, the number of items named and the IDs of the excluded channels. The engine writes no entry for these operations, which aren't auditable, so a request that Role-Based Access Control refuses for a missing permission leaves none. Viewing history or a diff is not logged, so comparing revisions doesn't fill the log.

## Engine version

The engine loads a plugin only on an engine version listed in its `plugin.xml`, and the build lists exactly one: the version it was built against. Each OIE release therefore needs a plugin release, and `oie.json` names that one engine version as both the minimum and the maximum.

The engine's libraries are compile-time dependencies, at the versions the engine ships, and none are bundled. Unit tests can't tell when they drift from the engine; the e2e tests can, because they run the plugin inside the released engine.

**2.9.0 is a deliberate exception** (2026-10-16). It targets OIE 4.7.0 but compiles against the 4.6.0 engine jars, because 4.7.0 wasn't published when 2.9.0 shipped and its jars couldn't be downloaded. That is safe only because the zip contains no engine jars and a comparison of the two engines' libraries found nothing this plugin uses had changed; the log4j pin follows 4.7.0's 2.26.1. Until 4.7.0 is published, CI runs the e2e tests on 4.6.0 with a copy of each zip whose `plugin.xml` names 4.6.0 (`--label-as`), since the engine loads only a plugin built for its exact version. The plugin was tested on OIE 4.7.0 built from engine commit `f9ba73e28` (the engine's `main` on 2026-10-17, before 4.7.0 was tagged), on all six databases on Java 21, including an upgrade from each earlier release across the engine upgrade. The next release compiles against 4.7.0 and drops the relabelling.

**Compiled against 4.7.0 again** (2026-10-25). OIE 4.7.0 was published on 2026-10-21. Its tag is commit `f9ba73e28`, and its `oie_unix_4_7_0.tar.gz` has the SHA-256 `ab08558873dc6be1e474afaacc46efe94d29c945cd3381c10d0ae548ecb429de`, the same commit and tarball 2.9.0 was tested against, so that testing applies to the published engine. `mc.version` is now 4.7.0 and `plugin.supported.mc.versions` is back to `${mc.version}`, which ends the exception above. CI's e2e runs no longer relabel the zips: they install them into 4.7.0 itself, and an upgrade from a release built for an older engine starts on that engine (`e2e/engines.txt`) and upgrades it to 4.7.0 under the plugin. The tarball's SHA-256 is now pinned in the POM (`oie.dist.sha256`). `scripts/install-engine-jars.sh`, which CI now runs as well, checks the download against it, and so does CI's e2e job. Before, each check compared the tarball with the release's `sha256sums` fetched during the run, which shows only that the download matches what the release lists that day, not that it is the tarball the plugin was tested on.

## Diffs

The diff breaks a channel into components (scripts, connector settings, filter and transformer steps, plugin properties) and compares each one. Steps are compared by position: inserting a step at the top shows every later step as changed. When a group's steps are all the same and only their order changed, the group is labelled "(steps reordered)". The raw XML diff is always exact.

The web administrator's decomposition is a port of the Swing one. The two can differ slightly, for example on elements that contain only whitespace.

## Swing Administrator

The history dialogs, and the single-row actions in Deleted Items (view, compare, download, purge one), call the server from the Administrator's UI thread, so the Administrator pauses for each call. With normal channels on a local network the pause is short. Moving those calls to a background thread touches every action in those screens, and was left for a later release. The Snapshots and Prune sub-tabs, the Deleted Items list and the purge of several rows make their calls in the background.

## Tests

- **Unit tests** cover the client's diff logic: the decomposer, the diff view's alignment, change and reorder detection, time labels and the Deleted Items filter. They cover the snapshot label rule and the Snapshots panel's filter and result message. For prune they check the rules themselves (`PruneRules`: revisions counted once, the newest row kept, dates, several items), the statements MyBatis builds, and the messages the Prune panel and the multi-purge show. They also check that every endpoint and UI task is registered under the permission it needs, and that the web administrator uses the same task names. The web administrator's text and parsing helpers have their own tests (`webadmin/test`, run with Node's built-in runner by the Maven build).
- **End-to-end tests** (`e2e/run.py`, on every pull request) install the zip into the released OIE engine through its own installer, on Derby, PostgreSQL, MySQL, SQL Server (jTDS and Microsoft driver) and Oracle, with the engine on Java 17 and on Java 21. They cover a fresh install, upgrades from earlier releases (on the older engine an earlier release was built for, then across the engine upgrade), uninstall, an install alongside Role-Based Access Control, and, on MySQL and SQL Server, the engine's and the plugin's tables under different collations. They drive the plugin through its REST API, including the JSON the web administrator reads, and check the database and the engine's log. On a fresh install, a channel and a code template are created before the plugin goes in, so they have no history. The tests snapshot them, snapshot them again to check that they are skipped as unchanged, then snapshot them with unchanged items included and check the label. After a restart they check that the items are still unchanged. The fresh install also prunes by both rules, with repeated snapshot rows and code templates, and checks the counts, the rows left and the event. It purges several deleted channels in one request. The rbac install checks the Snapshots lists and requests, and the Prune and multi-purge requests, against restricted roles and a role without Prune History. CI also checks the zip itself: the version inside it, and that every client library `plugin.xml` names is in it.
- **Not covered by automated tests:** a snapshot of an item that has history but changed since its newest row. Only a save made while the plugin is switched off leaves one, which needs the plugin disabled and the engine restarted twice; the probe in the Snapshots section measured that case on all six databases. End to end, the date rule is tested with cut-offs of tomorrow and yesterday, since the API can't age a row; rows dated before the cut-off are covered by the `PruneRules` unit tests. A chunk that the database refuses partway, or a snapshot copy that writes fewer rows than it selected, rolls the chunk back; neither path has a test, since both need a database that fails on demand. Also not covered: the races between snapshots or prunes and saves or deletes (measured by hand with the race tests above), and the Swing and web screens themselves, which are checked by hand before each release, and the signed build, which is made and checked on the signing machine (see [RELEASING.md](../RELEASING.md)).

## Expected build warnings

A clean `mvn clean package` prints three warnings, all expected:

- `JAR will be empty - no content was marked for inclusion!` The `package` module only assembles the zip; the jar it also produces is empty and unused.
- `Parameter 'finalName' is read-only, must not be used in configuration`, from the assembly plugin in the `package` module. It names the zip and works.
- npm's `install-scripts` notice about `esbuild` (`postinstall: node install.js`). esbuild's install script checks that its binary for the build machine is in place.
