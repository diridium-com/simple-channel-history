# SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
# SPDX-License-Identifier: MPL-2.0

"""The Prune tab's server side, end to end: keeping the newest revisions, deleting rows older than a date, the
refused rules, the event, purging several deleted items at once, and the rbac checks. Called from scenarios.py.

The API can't age history rows, so "older than" is tried with a date a day ahead (every row but each item's newest
is older) and a date a day back (none is)."""

import datetime
import time

import content as c

DAY_MS = 24 * 60 * 60 * 1000


def _now_ms():
    return int(time.time() * 1000)


def _instant(ms):
    """Milliseconds since 1970 as Java's Instant.toString() writes them, which the event's "older than" rule uses:
    2026-12-13T18:23:45.120Z, or 2026-12-13T18:23:45Z when there are no milliseconds."""
    whole = datetime.datetime.fromtimestamp(ms // 1000, tz=datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S")
    return f"{whole}{'' if ms % 1000 == 0 else f'.{ms % 1000:03d}'}Z"


def _revisions(api, kind, item):
    """The revision number of each history row, newest first."""
    return [row.get("revision") for row in c.history(api, kind, item)]


def _expect(r, label, got, rows, items):
    status, result, text = got
    r.check(label, status == 200 and result == {"rows": rows, "items": items, "failed": []},
            f"HTTP {status}: {result} from {text[:300]}")


def _channel(r, api, name, saves):
    """A channel with `saves` saves: one history row per revision, 1 to `saves`."""
    cid = c.new_id()
    r.check(f"create channel {name}", c.create_channel(api, cid, name, "v1"))
    for i in range(2, saves + 1):
        r.check(f"update channel {name} to v{i}", c.update_channel(api, cid, name, f"v{i}"))
    return cid


def _template(r, api, lid, name, saves):
    tid = c.new_id()
    for i in range(1, saves + 1):
        ok, detail = c.save_template(api, lid, tid, name, f"v{i}")
        r.check(f"save code template {name} v{i}", ok, detail)
    return tid


def _check_event(r, api, count_label, rule, rows, pruned):
    """The plugin's event for a prune request gives the rule, the counts, the names of the items that lost rows,
    the user and the address, with a SUCCESS outcome."""
    deadline = time.time() + 15
    while True:
        event = next((e for e in c.plugin_events(api) if e.get(count_label) == str(rows) and e.get("Rule") == rule),
                     None)
        if event is not None or time.time() > deadline:
            break
        time.sleep(1)
    me = c.current_user_id(api)
    r.check(f"the prune event ({count_label}) gives {rows} rows, the rule '{rule}', the item '{pruned}', user {me} "
            "and an address",
            event is not None and event["userId"] == me and bool(event["ipAddress"]) and "Items affected" in event
            and event.get("Pruned") == pruned and event["outcome"] == "SUCCESS", str(event))


def checks(r, api):
    """On a fresh install, as admin."""
    # Keep the newest N revisions: 6 revisions, keep 2.
    six = _channel(r, api, "SCH e2e prune six", 6)
    r.check("channel six has revisions 6 to 1", _revisions(api, "channel", six) == ["6", "5", "4", "3", "2", "1"],
            str(_revisions(api, "channel", six)))
    _expect(r, "preview: keep 2 of 6 revisions is 4 rows of 1 channel",
            c.prune_request(api, "channel", [six], "keepRevisions", keep=2, preview=True), 4, 1)
    r.check("a preview deletes nothing", len(_revisions(api, "channel", six)) == 6)
    _expect(r, "keep 6 of 6 revisions deletes nothing",
            c.prune_request(api, "channel", [six], "keepRevisions", keep=6, preview=True), 0, 0)
    _expect(r, "prune: keep 2 of 6 revisions deletes 4 rows of 1 channel",
            c.prune_request(api, "channel", [six], "keepRevisions", keep=2), 4, 1)
    r.check("channel six keeps revisions 6 and 5", _revisions(api, "channel", six) == ["6", "5"],
            str(_revisions(api, "channel", six)))
    _check_event(r, api, "Channel history rows pruned", "keep the newest 2 revisions", 4, "SCH e2e prune six")
    _expect(r, "prune again: nothing left to delete",
            c.prune_request(api, "channel", [six], "keepRevisions", keep=2), 0, 0)

    # N counts revisions, not rows: revision 1 has 4 rows and revision 2 has 2.
    repeats = _channel(r, api, "SCH e2e prune repeats", 1)
    for _ in range(3):
        status, result, text = c.snapshot(api, "channel", [repeats], True)
        r.check("snapshot channel repeats at revision 1", status == 200 and result["snapshotted"] == 1, text[:200])
    r.check("update channel repeats to revision 2", c.update_channel(api, repeats, "SCH e2e prune repeats", "v2"))
    status, result, text = c.snapshot(api, "channel", [repeats], True)
    r.check("snapshot channel repeats at revision 2", status == 200 and result["snapshotted"] == 1, text[:200])
    r.check("channel repeats has revision 1 four times and revision 2 twice",
            sorted(_revisions(api, "channel", repeats)) == ["1", "1", "1", "1", "2", "2"],
            str(_revisions(api, "channel", repeats)))
    _expect(r, "keep 1 revision of repeats: the 4 rows of revision 1",
            c.prune_request(api, "channel", [repeats], "keepRevisions", keep=1, preview=True), 4, 1)
    _expect(r, "keep 2 revisions of repeats: nothing",
            c.prune_request(api, "channel", [repeats], "keepRevisions", keep=2, preview=True), 0, 0)
    _expect(r, "keep 1 revision of repeats and of six together: 5 rows of 2 channels",
            c.prune_request(api, "channel", [repeats, six], "keepRevisions", keep=1, preview=True), 5, 2)

    # Code templates.
    lid = c.new_id()
    ok, detail = c.bulk_update(api, c.libraries(api) + [c.new_library(lid, "SCH e2e prune library")])
    r.check("create the prune library", ok, detail)
    tid = _template(r, api, lid, "schE2ePrune", 4)
    r.check("code template has revisions 4 to 1", _revisions(api, "template", tid) == ["4", "3", "2", "1"],
            str(_revisions(api, "template", tid)))
    _expect(r, "preview: keep 2 of 4 code template revisions is 2 rows",
            c.prune_request(api, "template", [tid], "keepRevisions", keep=2, preview=True), 2, 1)
    _expect(r, "prune: keep 2 of 4 code template revisions deletes 2 rows",
            c.prune_request(api, "template", [tid], "keepRevisions", keep=2), 2, 1)
    r.check("the code template keeps revisions 4 and 3", _revisions(api, "template", tid) == ["4", "3"],
            str(_revisions(api, "template", tid)))
    _check_event(r, api, "Code template history rows pruned", "keep the newest 2 revisions", 2, "schE2ePrune")

    # Older than a date: the newest row of each item always stays.
    three = _channel(r, api, "SCH e2e prune three", 3)
    future, past = _now_ms() + DAY_MS, _now_ms() - DAY_MS
    _expect(r, "older than a day ago: nothing",
            c.prune_request(api, "channel", [three, six], "olderThan", before=past, preview=True), 0, 0)
    _expect(r, "older than a day ahead: every row but the newest, 2 of channel three",
            c.prune_request(api, "channel", [three], "olderThan", before=future, preview=True), 2, 1)
    _expect(r, "prune older than a day ago deletes nothing",
            c.prune_request(api, "channel", [three], "olderThan", before=past), 0, 0)
    r.check("channel three still has 3 rows", len(_revisions(api, "channel", three)) == 3)
    _expect(r, "prune older than a day ahead deletes 2 rows of channel three",
            c.prune_request(api, "channel", [three], "olderThan", before=future), 2, 1)
    r.check("channel three keeps its newest row, revision 3", _revisions(api, "channel", three) == ["3"],
            str(_revisions(api, "channel", three)))
    _expect(r, "older than a day ahead again: a lone newest row is never deleted",
            c.prune_request(api, "channel", [three], "olderThan", before=future), 0, 0)
    _check_event(r, api, "Channel history rows pruned", "older than " + _instant(future), 2, "SCH e2e prune three")
    _expect(r, "prune older than a day ahead deletes 1 row of the code template, and its newest stays",
            c.prune_request(api, "template", [tid], "olderThan", before=future), 1, 1)
    r.check("the code template keeps revision 4", _revisions(api, "template", tid) == ["4"],
            str(_revisions(api, "template", tid)))
    # The newest row is the highest ID, not the highest revision: of repeats' 6 rows, the newest of revision 2 stays.
    _expect(r, "older than a day ahead: repeats loses all 5 rows but its newest",
            c.prune_request(api, "channel", [repeats], "olderThan", before=future, preview=True), 5, 1)

    # Refused rules: HTTP 400, and nothing deleted.
    before_rows = len(_revisions(api, "channel", repeats))
    for label, rule, keep, before in (("keepRevisions with keep 0", "keepRevisions", 0, None),
                                      ("keepRevisions without keep", "keepRevisions", None, 5),
                                      ("keepRevisions with keep -1", "keepRevisions", -1, None),
                                      ("olderThan without before", "olderThan", 3, None),
                                      ("olderThan with before 0", "olderThan", None, 0),
                                      ("an unknown rule", "deleteAll", 1, 1),
                                      ("an empty rule", "", 1, 1)):
        for kind, item in (("channel", repeats), ("template", tid)):
            for preview in (True, False):
                status, _, text = c.prune_request(api, kind, [item], rule, keep=keep, before=before, preview=preview)
                r.check(f"{kind} {'preview' if preview else 'prune'} with {label} is refused with 400",
                        status == 400 and "nothing was pruned" in text, f"HTTP {status}: {text[:200]}")
    r.check("the refused prunes deleted nothing", len(_revisions(api, "channel", repeats)) == before_rows)

    # An empty request, and an ID that doesn't exist.
    _expect(r, "an empty prune request does nothing",
            c.prune_request(api, "channel", [], "keepRevisions", keep=1), 0, 0)
    _expect(r, "an ID that doesn't exist has no rows to prune",
            c.prune_request(api, "channel", [c.new_id()], "keepRevisions", keep=1), 0, 0)

    purge_checks(r, api, lid)


def purge_checks(r, api, lid):
    """Several deleted snapshots purged in one request."""
    ids = [c.new_id() for _ in range(3)]
    for i, cid in enumerate(ids):
        r.check(f"create channel to delete {i}", c.create_channel(api, cid, f"SCH e2e purge {i}", "to be deleted"))
        c.delete_channel(api, cid)
    rows = {row["itemId"]: int(row["id"]) for row in c.deleted(api, "channel") if row.get("itemId") in ids}
    r.check("the 3 deleted channels have snapshots", len(rows) == 3, str(rows))
    status, purged, text = c.purge_many(api, "channel", [rows[ids[0]], rows[ids[1]]])
    r.check("purging 2 deleted channel snapshots in one request returns 2", status == 200 and purged == 2,
            f"HTTP {status}: {text[:200]}")
    left = {row["itemId"] for row in c.deleted(api, "channel")}
    r.check("the 2 are gone from the deleted list and the third is not",
            ids[0] not in left and ids[1] not in left and ids[2] in left, str(left))
    status, purged, text = c.purge_many(api, "channel", [rows[ids[0]], 999999999])
    r.check("purging a snapshot that is gone, and one that never existed, returns 0",
            status == 200 and purged == 0, f"HTTP {status}: {text[:200]}")
    status, purged, text = c.purge_many(api, "channel", [])
    r.check("purging no snapshots returns 0", status == 200 and purged == 0, f"HTTP {status}: {text[:200]}")
    _check_purge_event(r, api, "Deleted channel snapshots purged", 2, "SCH e2e purge 0, SCH e2e purge 1")

    tids = [c.new_id(), c.new_id()]
    for i, tid in enumerate(tids):
        ok, detail = c.save_template(api, lid, tid, f"schE2ePurge{i}", "to be removed")
        r.check(f"save code template to remove {i}", ok, detail)
        ok, detail = c.remove_template(api, lid, tid)
        r.check(f"remove code template {i}", ok, detail)
    trows = {row["itemId"]: int(row["id"]) for row in c.deleted(api, "template") if row.get("itemId") in tids}
    r.check("the 2 removed code templates have snapshots", len(trows) == 2, str(trows))
    status, purged, text = c.purge_many(api, "template", list(trows.values()))
    r.check("purging 2 deleted code template snapshots in one request returns 2", status == 200 and purged == 2,
            f"HTTP {status}: {text[:200]}")
    left = {row["itemId"] for row in c.deleted(api, "template")}
    r.check("the code template snapshots are gone from the deleted list", not (set(tids) & left), str(left))
    _check_purge_event(r, api, "Deleted code template snapshots purged", 2, "schE2ePurge0, schE2ePurge1")


def _check_purge_event(r, api, count_label, count, names):
    deadline = time.time() + 15
    while True:
        event = next((e for e in c.plugin_events(api) if e.get(count_label) == str(count)
                      and sorted((e.get("Purged") or "").split(", ")) == sorted(names.split(", "))), None)
        if event is not None or time.time() > deadline:
            break
        time.sleep(1)
    r.check(f"the purge event ({count_label}) names {names}", event is not None, str(event))


def rbac_checks(r, api, users, ids, snapshot):
    """users: restricted (manage channels, channels L1 and D1, no Prune History), templates_only (manage code
    templates, no Prune History), viewer (view channels only), pruner (Prune History and manage channels, channels
    L1 and D3). ids: the live channels L1 and L2 and the deleted D3 and D4. snapshot: deleted channel ID to its row."""
    restricted, templates_only, viewer, pruner = users
    keep = {"rule": "keepRevisions", "keep": 1}
    # Without Prune History: refused whatever else the role holds, for the preview and the prune.
    for label, user, kind, item in (("channels user with manage channels", restricted, "channel", ids["L1"]),
                                    ("templates-only user with manage code templates", templates_only, "template", c.new_id()),
                                    ("view-only user", viewer, "channel", ids["L1"])):
        for preview in (True, False):
            status, _, text = c.prune_request(user, kind, [item], preview=preview, **keep)
            r.check(f"{label} (no Prune History): a {kind} {'preview' if preview else 'prune'} is refused",
                    status == 403, f"HTTP {status}: {text[:150]}")

    # With it, restricted to L1: L2 is refused whole, before any lookup; L1 works.
    before = len(c.history(api, "channel", ids["L2"]))
    for label, request in (("L2", [ids["L2"]]), ("L1 and L2 together", [ids["L1"], ids["L2"]]),
                           ("a channel ID that doesn't exist", [c.new_id()])):
        for preview in (True, False):
            status, _, text = c.prune_request(pruner, "channel", request, preview=preview, **keep)
            r.check(f"pruner restricted to L1: {'previewing' if preview else 'pruning'} {label} is refused",
                    status == 403, f"HTTP {status}: {text[:150]}")
    r.check("channel L2 still has its history", len(c.history(api, "channel", ids["L2"])) == before)
    c.check_refusal_event(r, api, pruner, "Prune channel history")
    c.check_refusal_event(r, api, pruner, "Preview a prune of channel history")
    for preview in (True, False):
        _expect(r, f"pruner restricted to L1: {'previewing' if preview else 'pruning'} its own channel L1 works (nothing to delete)",
                c.prune_request(pruner, "channel", [ids["L1"]], preview=preview, **keep), 0, 0)
    status, _, text = c.prune_request(pruner, "template", [c.new_id()], **keep)
    r.check("pruner (no manage code templates, but Prune History): a code template prune is allowed",
            status == 200, f"HTTP {status}: {text[:150]}")

    # Several deleted snapshots at once: the whole request is refused if any is outside the restrictions or missing.
    d3, d4 = snapshot[ids["D3"]], snapshot[ids["D4"]]
    for label, request in (("D3 and D4 together", [d3, d4]), ("D3 and a number that doesn't exist", [d3, 999999999])):
        status, _, text = c.purge_many(pruner, "channel", request)
        r.check(f"pruner restricted to D3: purging {label} is refused", status == 403, f"HTTP {status}: {text[:150]}")
    left = {row["itemId"] for row in c.deleted(api, "channel")}
    r.check("D3 and D4 are both still there after the refused purges", ids["D3"] in left and ids["D4"] in left, str(left))
    c.check_refusal_event(r, api, pruner, "Purge deleted channel snapshots")
    status, _, text = c.purge_many(templates_only, "channel", [d4])
    r.check("templates-only user (no manage channels): purging several deleted channels is refused", status == 403,
            f"HTTP {status}: {text[:150]}")
    status, _, text = c.purge_many(viewer, "channel", [d4])
    r.check("view-only user: purging several deleted channels is refused", status == 403, f"HTTP {status}: {text[:150]}")
    status, _, text = c.purge_many(restricted, "template", [1])
    r.check("channels user (no manage code templates): purging several deleted code templates is refused",
            status == 403, f"HTTP {status}: {text[:150]}")
    status, purged, text = c.purge_many(pruner, "channel", [d3])
    r.check("pruner restricted to D3: purging D3 works", status == 200 and purged == 1, f"HTTP {status}: {text[:150]}")
    r.check("D4 is still there, for admin", ids["D4"] in {row["itemId"] for row in c.deleted(api, "channel")})
