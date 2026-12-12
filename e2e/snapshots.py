# SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
# SPDX-License-Identifier: MPL-2.0

"""The Snapshots tab's server side, end to end: the lists, snapshots of items with no history, unchanged items
skipped or written on request and labelled, and the rbac checks. Called from scenarios.py."""

import time

import content as c

N_CHANNEL = "SCH e2e N"
N_TEMPLATE = "schE2eN"
N_LIBRARY = "SCH e2e N library"


def items_before_install(r, api):
    """Channel N and code template NT, made before the plugin is installed, so they have no history: every
    item on an engine the plugin is newly installed on is like that."""
    sn = {"N": c.new_id(), "NT": c.new_id(), "NL": c.new_id()}
    r.check("before the install: create channel N", c.create_channel(api, sn["N"], N_CHANNEL, "made before the install"))
    ok, detail = c.bulk_update(api, c.libraries(api) + [c.new_library(sn["NL"], N_LIBRARY)])
    r.check("before the install: create library NL", ok, detail)
    ok, detail = c.save_template(api, sn["NL"], sn["NT"], N_TEMPLATE, "made before the install")
    r.check("before the install: save code template NT", ok, detail)
    return sn


def _labels(rows):
    """(revision, snapshot flag) per history row, newest first."""
    return [(row.get("revision"), row.get("snapshot")) for row in rows]


def _expect(r, label, got, want):
    status, result, text = got
    r.check(label, status == 200 and result == want, f"HTTP {status}: {result} from {text[:300]}")


def checks(r, api, sn, channel_a):
    """After the install. channel_a: a channel whose newest history row is its current version."""
    # The lists, with the date of each item's newest history row (0 for none) and a code template's library.
    status, rows = c.snapshot_list(api, "channel")
    by_id = {row.get("itemId"): row for row in rows or []}
    n = by_id.get(sn["N"], {})
    r.check("the channel list has channel N, with no history row", status == 200 and n.get("name") == N_CHANNEL
            and n.get("type") == "Channel" and n.get("lastHistoryDate") == "0" and n.get("historyRows") == "0"
            and n.get("revisions") == "0", f"HTTP {status}: {n}")
    a = by_id.get(channel_a, {})
    r.check("the channel list gives channel A's newest history row a date", int(a.get("lastHistoryDate") or 0) > 0, str(a))
    channel_count = len(rows or [])
    status, rows = c.snapshot_list(api, "template")
    nt = next((row for row in rows or [] if row.get("itemId") == sn["NT"]), {})
    r.check("the code template list has code template NT in library NL, with no history row",
            status == 200 and nt.get("name") == N_TEMPLATE and nt.get("type") == "Code Template"
            and nt.get("library") == N_LIBRARY and nt.get("lastHistoryDate") == "0", f"HTTP {status}: {nt}")
    from scenarios import check_json_list
    check_json_list(r, api, "the channel snapshot list", "/channelSnapshotList", None, "com.diridium.HistoryItemInfo",
                    ("itemId", "name", "type", "lastHistoryDate", "historyRows", "revisions"), channel_count)

    for kind, key in (("channel", "N"), ("template", "NT")):
        item = sn[key]
        _expect(r, f"snapshot {kind} {key}, which has no history: 1 snapshotted",
                c.snapshot(api, kind, [item], False), {"snapshotted": 1, "unchanged": 0, "failed": []})
        rows = c.history(api, kind, item)
        r.check(f"{kind} {key} has 1 history row, not labelled a snapshot",
                len(rows) == 1 and rows[0].get("snapshot") == "false", str(_labels(rows)))
        if rows:
            r.check(f"{kind} {key}'s row holds its XML", item in c.content(api, kind, item, rows[0]["hash"]))
        _expect(r, f"snapshot {kind} {key} again: skipped as unchanged",
                c.snapshot(api, kind, [item], False), {"snapshotted": 0, "unchanged": 1, "failed": []})
        r.check(f"{kind} {key} still has 1 history row", len(c.history(api, kind, item)) == 1)
        _expect(r, f"snapshot {kind} {key} with unchanged items included: 1 snapshotted",
                c.snapshot(api, kind, [item], True), {"snapshotted": 1, "unchanged": 0, "failed": []})
        rows = c.history(api, kind, item)
        labels = _labels(rows)
        r.check(f"{kind} {key} has 2 rows of one revision, the newer labelled a snapshot",
                len(labels) == 2 and labels[0][0] == labels[1][0] and [s for _, s in labels] == ["true", "false"],
                str(labels))
        status, rows = c.snapshot_list(api, kind)
        listed = next((row for row in rows or [] if row.get("itemId") == item), {})
        r.check(f"the {kind} list counts {key}'s history as 2 rows over 1 revision",
                status == 200 and listed.get("historyRows") == "2" and listed.get("revisions") == "1", f"HTTP {status}: {listed}")

    gone = c.new_id()
    _expect(r, "snapshot N, A and an ID that doesn't exist: 2 unchanged, 1 failed",
            c.snapshot(api, "channel", [sn["N"], channel_a, gone], False),
            {"snapshotted": 0, "unchanged": 2, "failed": [f"{gone}: no longer exists"]})
    _expect(r, "an empty snapshot request does nothing", c.snapshot(api, "template", [], False),
            {"snapshotted": 0, "unchanged": 0, "failed": []})
    check_event(r, api, "Code templates snapshotted", N_TEMPLATE)


def after_restart(r, api, sn):
    """A code template's XML changes from one engine start to the next (its contexts are a HashSet); the
    comparison must still find it unchanged."""
    for kind, key in (("channel", "N"), ("template", "NT")):
        _expect(r, f"after the restart, {kind} {key} is still unchanged",
                c.snapshot(api, kind, [sn[key]], False), {"snapshotted": 0, "unchanged": 1, "failed": []})
        labels = _labels(c.history(api, kind, sn[key]))
        r.check(f"after the restart, {kind} {key}'s newer row is still labelled a snapshot",
                [s for _, s in labels] == ["true", "false"], str(labels))


def check_event(r, api, count_label, name):
    """The plugin's event for a snapshot request gives the counts, the names written, the user and the address."""
    deadline = time.time() + 15
    while True:
        event = next((e for e in c.plugin_events(api) if count_label in e and name in (e.get("Snapshotted") or "")), None)
        if event is not None or time.time() > deadline:
            break
        time.sleep(1)
    me = c.current_user_id(api)
    r.check(f"the snapshot event ({count_label}) names {name}, user {me} and an address",
            event is not None and event[count_label] == "1" and event["userId"] == me and bool(event["ipAddress"]),
            str(event))


def rbac_checks(r, api, users, ids):
    """users: restricted (manage channels, channels L1 and D1), templates_only, viewer (view channels only).
    ids: the live channels L1 and L2."""
    restricted, templates_only, viewer = users
    status, rows = c.snapshot_list(restricted, "channel")
    seen = {row.get("itemId") for row in rows or []}
    r.check("restricted user: the snapshot list has L1 and not L2", status == 200 and ids["L1"] in seen
            and ids["L2"] not in seen, f"HTTP {status}: {seen}")
    before = len(c.history(api, "channel", ids["L2"]))
    for label, request in (("L2", [ids["L2"]]), ("L1 and L2 together", [ids["L1"], ids["L2"]]),
                           ("a channel ID that doesn't exist", [c.new_id()])):
        status, _, text = c.snapshot(restricted, "channel", request, True)
        r.check(f"restricted user: snapshotting {label} is refused", status == 403, f"HTTP {status}: {text[:150]}")
    r.check("channel L2 has no new history row", len(c.history(api, "channel", ids["L2"])) == before)
    c.check_refusal_event(r, api, restricted, "Snapshot channels")
    _expect(r, "restricted user: snapshotting its own channel L1 works (unchanged)",
            c.snapshot(restricted, "channel", [ids["L1"]], False), {"snapshotted": 0, "unchanged": 1, "failed": []})

    status, _ = c.snapshot_list(restricted, "template")
    r.check("channels user (no manage code templates): the code template list is refused", status == 403, f"HTTP {status}")
    status, _, _ = c.snapshot(restricted, "template", [c.new_id()], True)
    r.check("channels user (no manage code templates): a code template snapshot is refused", status == 403, f"HTTP {status}")
    status, _ = c.snapshot_list(templates_only, "template")
    r.check("templates-only user: the code template list is allowed", status == 200, f"HTTP {status}")
    status, _ = c.snapshot_list(templates_only, "channel")
    r.check("templates-only user (no manage channels): the channel list is refused", status == 403, f"HTTP {status}")
    status, _ = c.snapshot_list(viewer, "channel")
    r.check("view-only user: the channel list is refused", status == 403, f"HTTP {status}")
    status, _, _ = c.snapshot(viewer, "channel", [ids["L2"]], True)
    r.check("view-only user: a channel snapshot is refused", status == 403, f"HTTP {status}")
    r.check("channel L2 still has no new history row", len(c.history(api, "channel", ids["L2"])) == before)
