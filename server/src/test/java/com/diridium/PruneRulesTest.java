// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class PruneRulesTest {

    private static final long DAY = 86_400_000L;

    private static HistoryPruner.Rule keep(int n) {
        return HistoryPruner.Rule.parse("keepRevisions", n, 0);
    }

    private static HistoryPruner.Rule olderThan(long before) {
        return HistoryPruner.Rule.parse("olderThan", 0, before);
    }

    /** One row per revision, ids rising with the revision, as saves write them. */
    private static List<PruneRules.Row> saves(String item, long firstId, int... revisions) {
        List<PruneRules.Row> rows = new ArrayList<>();
        for (int i = 0; i < revisions.length; i++) {
            rows.add(new PruneRules.Row(firstId + i, item, revisions[i], (i + 1) * DAY));
        }
        return rows;
    }

    @Test
    public void testKeepTwoOfSixRevisions() {
        PruneRules.Selection s = PruneRules.select(saves("A", 1, 1, 2, 3, 4, 5, 6), keep(2));
        assertEquals(List.of(1L, 2L, 3L, 4L), s.ids());
        assertEquals(1, s.items());
    }

    @Test
    public void testRepeatedSnapshotRowsOfARevisionCountOnce() {
        // revision 1 four times, revision 2 twice, as snapshots of an unchanged item leave them
        List<PruneRules.Row> rows = saves("A", 1, 1, 1, 1, 1, 2, 2);
        assertEquals(List.of(1L, 2L, 3L, 4L), PruneRules.select(rows, keep(1)).ids());
        assertEquals(List.of(), PruneRules.select(rows, keep(2)).ids());
    }

    @Test
    public void testKeepingAsManyRevisionsAsThereAreDeletesNothing() {
        List<PruneRules.Row> rows = saves("A", 1, 1, 2, 3);
        assertEquals(List.of(), PruneRules.select(rows, keep(3)).ids());
        assertEquals(List.of(), PruneRules.select(rows, keep(50)).ids());
        assertEquals(0, PruneRules.select(rows, keep(50)).items());
    }

    @Test
    public void testAnEarlierItemsHigherRevisionsDontOutrankTheCurrentItems() {
        // A channel deleted while the plugin was off, then re-created with the same ID: its old rows (revisions 48,
        // 49) have lower ids than the new item's rows, which start again at revision 1. Each revision ranks by its
        // newest row, so the current item's revisions 3 and 2 are the newest two.
        List<PruneRules.Row> rows = new ArrayList<>(saves("A", 1, 48, 49));
        rows.addAll(saves("A", 10, 1, 2, 3));
        PruneRules.Selection s = PruneRules.select(rows, keep(2));
        assertEquals(List.of(1L, 2L, 10L), s.ids());
        assertEquals("keep 1 still keeps the newest row", List.of(1L, 2L, 10L, 11L), PruneRules.select(rows, keep(1)).ids());
    }

    @Test
    public void testOlderThanDeletesOlderRowsButNeverTheNewest() {
        List<PruneRules.Row> rows = saves("A", 1, 1, 2, 3); // dated day 1, 2, 3
        assertEquals(List.of(1L), PruneRules.select(rows, olderThan(2 * DAY)).ids());
        assertEquals("a date after every row still keeps the newest", List.of(1L, 2L),
                PruneRules.select(rows, olderThan(100 * DAY)).ids());
        assertEquals("a row exactly at the cut-off is not older", List.of(), PruneRules.select(rows, olderThan(DAY)).ids());
    }

    @Test
    public void testOlderThanKeepsARowWithNoDate() {
        List<PruneRules.Row> rows = List.of(new PruneRules.Row(1, "A", 1, null), new PruneRules.Row(2, "A", 2, null),
                new PruneRules.Row(3, "A", 3, DAY));
        assertEquals(List.of(), PruneRules.select(rows, olderThan(100 * DAY)).ids());
    }

    @Test
    public void testEachItemIsDecidedOnItsOwn() {
        List<PruneRules.Row> rows = new ArrayList<>(saves("A", 1, 1, 2, 3, 4));
        rows.addAll(saves("B", 20, 1, 2));
        rows.addAll(saves("C", 30, 7));
        PruneRules.Selection s = PruneRules.select(rows, keep(2));
        assertEquals(List.of(1L, 2L), s.ids());
        assertEquals(1, s.items());
        assertEquals(List.of("A"), List.copyOf(s.itemIds()));
        PruneRules.Selection all = PruneRules.select(rows, keep(1));
        assertEquals(List.of(1L, 2L, 3L, 20L), all.ids());
        assertEquals(2, all.items());
        // The items that lose rows, in the order their rows came; C keeps its only row.
        assertEquals(List.of("A", "B"), List.copyOf(all.itemIds()));
    }

    @Test
    public void testRowsInAnyOrder() {
        List<PruneRules.Row> rows = new ArrayList<>(saves("A", 1, 1, 2, 3, 4));
        java.util.Collections.reverse(rows);
        assertEquals(List.of(2L, 1L), PruneRules.select(rows, keep(2)).ids());
    }

    @Test
    public void testNoRows() {
        PruneRules.Selection s = PruneRules.select(List.of(), keep(1));
        assertEquals(List.of(), s.ids());
        assertEquals(0, s.items());
    }

    @Test
    public void testTheRuleExposesWhatItKeeps() {
        assertTrue(keep(4).keepsRevisions());
        assertEquals(4, keep(4).keep());
        assertFalse(olderThan(5 * DAY).keepsRevisions());
        assertEquals(5 * DAY, olderThan(5 * DAY).before());
    }
}
