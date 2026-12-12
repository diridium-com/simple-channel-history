// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.List;
import java.util.Map;

import org.junit.Test;

public class SnapshotPlanTest {

    private static HistoryItemInfo item(String id, String name, String type) {
        HistoryItemInfo info = new HistoryItemInfo();
        info.setItemId(id);
        info.setName(name);
        info.setType(type);
        return info;
    }

    // Built in each test, not once in a static field: PIT runs many mutants in one JVM, and items built
    // before a mutated class was loaded would hide the mutant.
    private static List<HistoryItemInfo> items() {
        return List.of(
                item("c1", "ADT Inbound", DeletedItemInfo.TYPE_CHANNEL),
                item("c2", "Lab Results", DeletedItemInfo.TYPE_CHANNEL),
                item("t1", "adt helpers", DeletedItemInfo.TYPE_CODE_TEMPLATE),
                item("t2", null, DeletedItemInfo.TYPE_CODE_TEMPLATE));
    }

    @Test
    public void testFilterByTypeAndName() {
        assertEquals(4, SnapshotPlan.filter(items(), null, "").size());
        assertEquals(2, SnapshotPlan.filter(items(), DeletedItemInfo.TYPE_CHANNEL, null).size());
        List<HistoryItemInfo> adt = SnapshotPlan.filter(items(), null, "  ADT ");
        assertEquals(List.of("c1", "t1"), adt.stream().map(HistoryItemInfo::getItemId).toList());
        assertEquals(List.of("t1"), SnapshotPlan.filter(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE, "adt")
                .stream().map(HistoryItemInfo::getItemId).toList());
        // An item without a name matches only a blank search.
        assertEquals(List.of("t2"), SnapshotPlan.filter(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE, "")
                .stream().map(HistoryItemInfo::getItemId).filter("t2"::equals).toList());
    }

    @Test
    public void testProgressCountsItemsInTheRightForm() {
        assertEquals("Snapshotting 1 item...", SnapshotPlan.progress("Snapshotting", 1));
        assertEquals("Pruning 12 items...", SnapshotPlan.progress("Pruning", 12));
        assertEquals("Checking 0 items...", SnapshotPlan.progress("Checking", 0));
    }

    @Test
    public void testSummary() {
        SnapshotResult result = new SnapshotResult();
        result.setSnapshotted(12);
        result.setUnchanged(30);
        assertEquals("12 snapshotted, 30 already up to date.", SnapshotPlan.summary(result, false));
        assertEquals("12 snapshotted.", SnapshotPlan.summary(result, true));
        // Failures are listed apart, not in the summary.
        result.getFailed().add("c2: no longer exists");
        assertEquals("12 snapshotted.", SnapshotPlan.summary(result, true));
    }

    @Test
    public void testFailuresNameTheItemWhenTheServerGaveItsId() {
        List<String> failed = List.of("c2: no longer exists",
                "Lab Results: the history row could not be written; see the server log",
                "unknown-id: no longer exists", "Connection refused");
        assertEquals(List.of("Lab Results: no longer exists",
                "Lab Results: the history row could not be written; see the server log",
                "unknown-id: no longer exists", "Connection refused"),
                SnapshotPlan.failures(failed, Map.of("c2", "Lab Results")));
        assertEquals(List.of(), SnapshotPlan.failures(List.of(), Map.of("c2", "Lab Results")));
    }

    @Test
    public void testRequestFailureIsOneLineWithACapitalReason() {
        assertEquals("Channels: You are not authorized.", SnapshotPlan.requestFailure("Channels", "you are not authorized."));
        assertEquals("Code templates: Connection refused", SnapshotPlan.requestFailure("Code templates", "Connection refused"));
        assertEquals("Channels: ", SnapshotPlan.requestFailure("Channels", ""));
    }

    @Test
    public void testIdsOfTypeKeepsOrderAndSkipsTheOtherType() {
        assertEquals(List.of("c1", "c2"), SnapshotPlan.idsOfType(items(), DeletedItemInfo.TYPE_CHANNEL));
        assertEquals(List.of("t1", "t2"), SnapshotPlan.idsOfType(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE));
        assertEquals(List.of(), SnapshotPlan.idsOfType(List.of(), DeletedItemInfo.TYPE_CHANNEL));
    }

    @Test
    public void testNamesById() {
        Map<String, String> names = SnapshotPlan.namesById(items());
        assertEquals(4, names.size());
        assertEquals("ADT Inbound", names.get("c1"));
        assertEquals("adt helpers", names.get("t1"));
        assertNull(names.get("t2"));
    }
}
