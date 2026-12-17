// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.Test;

public class PrunePlanTest {

    private static PruneResult result(int rows, int items, String... failed) {
        PruneResult r = new PruneResult();
        r.setRows(rows);
        r.setItems(items);
        r.getFailed().addAll(List.of(failed));
        return r;
    }

    @Test
    public void testKeepRevisionsRule() {
        PrunePlan.Rule rule = PrunePlan.keepRevisions(10);
        assertEquals("keepRevisions", rule.rule());
        assertEquals(10, rule.keep());
        assertEquals(1, PrunePlan.keepRevisions(1).keep());
    }

    @Test
    public void testKeepRevisionsBelowOneIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> PrunePlan.keepRevisions(0));
        assertThrows(IllegalArgumentException.class, () -> PrunePlan.keepRevisions(-3));
    }

    @Test
    public void testOlderThanIsTheStartOfTheDayInTheGivenZone() {
        PrunePlan.Rule utc = PrunePlan.olderThan(LocalDate.of(2026, 12, 1), ZoneOffset.UTC);
        assertEquals("olderThan", utc.rule());
        assertEquals(1796083200000L, utc.before());
        // Three hours east of UTC the same date starts three hours earlier.
        PrunePlan.Rule east = PrunePlan.olderThan(LocalDate.of(2026, 12, 1), ZoneOffset.ofHours(3));
        assertEquals(1796083200000L - 3 * 3600_000L, east.before());
    }

    @Test
    public void testOlderThanNeedsADateAfterTheEpoch() {
        ZoneId utc = ZoneOffset.UTC;
        assertThrows(IllegalArgumentException.class, () -> PrunePlan.olderThan(null, utc));
        assertThrows(IllegalArgumentException.class, () -> PrunePlan.olderThan(LocalDate.of(1970, 1, 1), utc));
        assertThrows(IllegalArgumentException.class, () -> PrunePlan.olderThan(LocalDate.of(1960, 5, 5), utc));
        assertEquals(86400000L, PrunePlan.olderThan(LocalDate.of(1970, 1, 2), utc).before());
    }

    @Test
    public void testDefaultDateIs90DaysBeforeToday() {
        assertEquals(LocalDate.of(2026, 9, 10), PrunePlan.defaultDate(LocalDate.of(2026, 12, 9)));
        assertEquals(90, PrunePlan.DEFAULT_DAYS);
        assertEquals(10, PrunePlan.DEFAULT_KEEP);
    }

    @Test
    public void testConfirmationNamesBothTypes() {
        assertEquals("Delete 12 history rows from 3 channels and 2 code templates?\nThis cannot be undone.",
                PrunePlan.confirmation(result(8, 3), result(4, 2)));
    }

    @Test
    public void testConfirmationOmitsAZeroPart() {
        assertEquals("Delete 8 history rows from 3 channels?\nThis cannot be undone.",
                PrunePlan.confirmation(result(8, 3), result(0, 0)));
        assertEquals("Delete 4 history rows from 2 code templates?\nThis cannot be undone.",
                PrunePlan.confirmation(result(0, 0), result(4, 2)));
    }

    @Test
    public void testConfirmationUsesSingularForms() {
        assertEquals("Delete 2 history rows from 1 channel and 1 code template?\nThis cannot be undone.",
                PrunePlan.confirmation(result(1, 1), result(1, 1)));
        assertEquals("Delete 1 history row from 1 channel?\nThis cannot be undone.",
                PrunePlan.confirmation(result(1, 1), result(0, 0)));
    }

    @Test
    public void testConfirmationLeavesOutATypeWithItemsButNoRows() {
        // The server reports items only where rows go, but the text must not depend on that.
        assertEquals("Delete 3 history rows from 2 channels?\nThis cannot be undone.",
                PrunePlan.confirmation(result(3, 2), result(0, 4)));
        assertEquals("Delete 0 history rows?\nThis cannot be undone.",
                PrunePlan.confirmation(result(0, 1), result(0, 1)));
    }

    @Test
    public void testOnlyATypeWhosePreviewCountedRowsIsPruned() {
        List<String> ids = List.of("a", "b");
        assertEquals(ids, PrunePlan.idsToPrune(ids, result(3, 2)));
        assertEquals(List.of(), PrunePlan.idsToPrune(ids, result(0, 0)));
        assertEquals(List.of(), PrunePlan.idsToPrune(ids, result(0, 2)));
    }

    @Test
    public void testResultText() {
        assertEquals("12 history rows deleted.", PrunePlan.result(result(12, 3)));
        assertEquals("1 history row deleted.", PrunePlan.result(result(1, 1)));
        assertEquals("0 history rows deleted.", PrunePlan.result(result(0, 0)));
        // The failures are listed apart, not in the text.
        assertEquals("5 history rows deleted.", PrunePlan.result(result(5, 1, "c2: boom")));
    }

    @Test
    public void testPreviewFailureTextSaysNothingWasDeleted() {
        assertEquals("The prune could not be previewed. Nothing was deleted.", PrunePlan.PREVIEW_FAILED);
    }

    @Test
    public void testNothingToPruneText() {
        assertEquals("Nothing to prune: the selected items have no rows the rule removes.", PrunePlan.NOTHING_TO_PRUNE);
    }

    @Test
    public void testTheWarningsForAnUnusableRuleAreTheSharedTexts() {
        ZoneId utc = ZoneOffset.UTC;
        assertEquals("Keep at least 1 revision.",
                assertThrows(IllegalArgumentException.class, () -> PrunePlan.keepRevisions(0)).getMessage());
        assertEquals("Pick a date.",
                assertThrows(IllegalArgumentException.class, () -> PrunePlan.olderThan(null, utc)).getMessage());
        assertEquals("Pick a date after January 1, 1970.",
                assertThrows(IllegalArgumentException.class,
                        () -> PrunePlan.olderThan(LocalDate.of(1970, 1, 1), utc)).getMessage());
    }
}
