# SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
# SPDX-License-Identifier: MPL-2.0

"""The chunks scenario: snapshots and prunes that need more than one chunk. Called from scenarios.py.

The server snapshots up to 1,000 items per chunk, prunes 100 items per chunk, and deletes the rows a prune picks
by ID, 1,000 per statement. The scenario goes past each of those sizes and checks the totals:

- 1,001 code templates, created in one library save, snapshotted unchanged and then with unchanged items
  included: two snapshot chunks each time, of 1,000 items and 1.
- 101 of them, given 10 more snapshot rows (12 rows each), pruned with a cut-off of now plus a day, which deletes
  every row but each one's newest: 1,111 rows in prune chunks of 100 items and 1. The first chunk's 1,100 rows go
  in two delete statements, of 1,000 IDs and 100.
- 101 channels, snapshotted and pruned the same way through the channel statements: prune chunks of 100 and 1.

Why it leaves Oracle out, and what guards the chunk sizes: docs/design-notes.md, Tests and Snapshots.
"""

import time

import content as c
import prune

TEMPLATES = 1001
PRUNED = 101
EXTRA_SNAPSHOTS = 10


def _counts(api, kind, ids):
    """Each item's history rows, as the Snapshots list reports them."""
    status, rows = c.snapshot_list(api, kind)
    by_id = {row.get("itemId"): row for row in rows or []}
    return status, [by_id.get(i, {}).get("historyRows") for i in ids]


def _check_counts(r, label, got, expected):
    status, counts = got
    return r.check(label, status == 200 and set(counts) == {expected},
                   f"HTTP {status}: {sorted(set(map(str, counts)))}")


def _snapshot(r, api, kind, ids, label, *, include_unchanged, snapshotted, unchanged):
    status, result, text = c.snapshot(api, kind, ids, include_unchanged)
    expected = {"snapshotted": snapshotted, "unchanged": unchanged, "failed": []}
    return r.check(label, status == 200 and result == expected, f"HTTP {status}: {result or (text or '')[:300]}")


def _prune(r, api, kind, ids, label, *, rows, items):
    """Previews and then prunes with a cut-off of now plus a day, which deletes every row but each item's newest."""
    before = prune._now_ms() + prune.DAY_MS
    prune._expect(r, f"the preview of {label} counts {rows:,} rows on {items} items",
                  c.prune_request(api, kind, ids, "olderThan", before=before, preview=True), rows, items)
    prune._expect(r, f"the prune of {label} deletes {rows:,} rows on {items} items",
                  c.prune_request(api, kind, ids, "olderThan", before=before), rows, items)


def _check_event(r, api, names):
    """The snapshot request's one event names every code template written, all 1,001 in one attribute."""
    event = c.poll(lambda: next((e for e in c.plugin_events(api)
                                 if e.get("Code templates snapshotted") == str(len(names))), None))
    written = set((event or {}).get("Snapshotted", "").split(", "))
    missing, extra = len(set(names) - written), len(written - set(names))
    r.check(f"the snapshot's event names all {len(names):,} code templates",
            event is not None and missing == 0 and extra == 0,
            "no event" if event is None else f"{missing} names missing, {extra} extra")


def _templates(r, api):
    tids = [c.new_id() for _ in range(TEMPLATES)]
    names = [f"schChunk{i:04d}" for i in range(TEMPLATES)]
    started = time.time()
    # One request saves all 1,001. On a busy machine it has run past the client's 300-second default request
    # timeout, so it is allowed 30 minutes.
    ok, detail = c.bulk_update(api, c.libraries(api) + [c.new_library(c.new_id(), "SCH e2e chunks", tids)],
                               updated=[c.template(tid, name, "chunk") for tid, name in zip(tids, names)],
                               timeout=1800)
    print(f"chunks: the library save of {TEMPLATES:,} code templates took {time.time() - started:.0f} s", flush=True)
    if not r.check(f"create {TEMPLATES:,} code templates in one library save", ok, detail):
        return
    _check_counts(r, f"each of the {TEMPLATES:,} code templates has 1 history row", _counts(api, "template", tids), "1")

    _snapshot(r, api, "template", tids, f"a snapshot of {TEMPLATES:,} unchanged code templates skips them all",
              include_unchanged=False, snapshotted=0, unchanged=TEMPLATES)
    if _snapshot(r, api, "template", tids, f"with unchanged items included, all {TEMPLATES:,} are snapshotted",
                 include_unchanged=True, snapshotted=TEMPLATES, unchanged=0):
        _check_event(r, api, names)

    pruned = tids[:PRUNED]
    for i in range(EXTRA_SNAPSHOTS):
        if not _snapshot(r, api, "template", pruned, f"extra snapshot {i + 1} of {EXTRA_SNAPSHOTS}, over {PRUNED} "
                         "code templates", include_unchanged=True, snapshotted=PRUNED, unchanged=0):
            return
    rows_each = 2 + EXTRA_SNAPSHOTS
    _check_counts(r, f"the {PRUNED} code templates to prune have {rows_each} history rows each",
                  _counts(api, "template", pruned), str(rows_each))

    _prune(r, api, "template", pruned, f"{PRUNED} code templates", rows=PRUNED * (rows_each - 1), items=PRUNED)
    status, counts = _counts(api, "template", tids)
    _check_counts(r, "each pruned code template keeps 1 row, its newest", (status, counts[:PRUNED]), "1")
    # The others keep the row of the library save and the row of the snapshot with unchanged items included.
    _check_counts(r, f"the other {TEMPLATES - PRUNED:,} code templates keep their 2 rows", (status, counts[PRUNED:]),
                  "2")


def _channels(r, api):
    cids = [c.new_id() for _ in range(PRUNED)]
    if not r.check(f"create {PRUNED} channels",
                   all(c.create_channel(api, cid, f"SCH e2e chunk {i:03d}", "chunk") for i, cid in enumerate(cids))):
        return
    _snapshot(r, api, "channel", cids, f"with unchanged items included, all {PRUNED} channels are snapshotted",
              include_unchanged=True, snapshotted=PRUNED, unchanged=0)
    _prune(r, api, "channel", cids, f"{PRUNED} channels", rows=PRUNED, items=PRUNED)
    _check_counts(r, "each pruned channel keeps 1 row, its newest", _counts(api, "channel", cids), "1")


def checks(r, api):
    """The code templates and the channels are checked separately, so a failure in one still runs the other."""
    _templates(r, api)
    _channels(r, api)
