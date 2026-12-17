# Simple Channel History

Tracks **version history for channels and code templates** in Open Integration
Engine, and lets you diff, revert, snapshot, prune, and recover deleted items, from both
the classic Swing Administrator and the OIE web administrator, with full feature parity.

- **Automatic history**: every channel and code-template save records a revision
  (user + timestamp), stored in the engine's own database so history travels with
  your database backups.
- **Decomposed component diff**: a navigable tree breaks a channel into its parts
  (channel scripts, source/destination connectors, filter and transformer steps,
  plugin properties, destination order) with color-coded change indicators, plus a
  side-by-side XML diff with inline highlighting. Toggle to a raw-XML diff any time.
- **Revert**: roll a channel or code template back to any previous revision. A channel
  gets a revert-history note in its description, and keeps its enabled or disabled
  state, message pruning settings and tags as they are now.
- **Snapshots**: history starts with the first save after install, so a channel
  that already exists has none. The **Snapshots** sub-tab writes a history row for
  the channels and code templates you choose, as they are now, so their next change
  can be compared and reverted. Right after installing, snapshot every existing channel
  and code template: **Settings → Channel History → Snapshots**, **Select All**, then
  **Snapshot**.
- **Prune**: delete the revisions older than a chosen one from an item's history.
  The **Prune** sub-tab does it for many items at once: keep each one's newest N
  revisions, or delete the history rows older than a date. The rows are counted
  first and deleted only after you confirm, and an item's newest row always stays.
  The sub-tab has its own **Prune History** permission for Role-Based Access Control.
- **Counts**: the Snapshots and Prune lists show each item's newest history date
  and two counts. History rows counts every row, snapshots included. Revisions
  counts the different revision numbers, which is what "keep the newest N" counts.
- **Deleted items**: when a channel or code template is deleted, a final XML
  snapshot is captured. The **Deleted Items** sub-tab lists them with
  filter/search, and lets you view, diff, download, or purge one or several.

## Using it

- **Channels**: right-click a channel (or use the Channel Tasks pane) → **View
  History**.
- **Code templates**: right-click a code template (or the Code Template Tasks
  pane) → **View History**.
- **Deleted items, Snapshots and Prune**: **Settings → Channel History**, then the
  **Deleted Items**, **Snapshots** or **Prune** sub-tab.

## Supported databases

PostgreSQL, MySQL, Oracle, SQL Server, and Derby.

## Compatibility

Requires Open Integration Engine **4.7.0**. For OIE 4.6.0, use simple-channel-history 2.8.1.
The engine only loads a plugin built for its exact
version, so each OIE release gets a matching plugin release. The web administrator UI requires a web
admin build that provides the channel/code-template action extension points and the
Monaco-backed diff viewer (4.6+). A restart is required after install. See the
[README](https://github.com/diridium-com/simple-channel-history#readme) for details.
