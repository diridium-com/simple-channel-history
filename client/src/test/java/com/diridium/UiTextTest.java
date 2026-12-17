// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.List;
import java.util.Map;

import org.junit.Test;

import com.mirth.connect.client.core.ClientException;
import com.mirth.connect.client.core.ForbiddenException;

public class UiTextTest {

    @Test
    public void testProgressCountsItemsInTheRightForm() {
        assertEquals("Snapshotting 1 item...", UiText.progress("Snapshotting", 1));
        assertEquals("Pruning 12 items...", UiText.progress("Pruning", 12));
        assertEquals("Checking 0 items...", UiText.progress("Checking", 0));
    }

    @Test
    public void testFailuresNameTheItemWhenTheServerGaveItsId() {
        List<String> failed = List.of("c2: no longer exists",
                "Lab Results: the history row could not be written; see the server log",
                "unknown-id: no longer exists", "Connection refused");
        assertEquals(List.of("Lab Results: no longer exists",
                "Lab Results: the history row could not be written; see the server log",
                "unknown-id: no longer exists", "Connection refused"),
                UiText.failures(failed, Map.of("c2", "Lab Results")));
        assertEquals(List.of(), UiText.failures(List.of(), Map.of("c2", "Lab Results")));
    }

    @Test
    public void testRequestFailureIsOneLineWithACapitalReason() {
        assertEquals("Channels: You are not authorized.", UiText.requestFailure("Channels", "you are not authorized."));
        assertEquals("Code templates: Connection refused.", UiText.requestFailure("Code templates", "connection refused"));
        assertEquals("Channels: Really?", UiText.requestFailure("Channels", "really?"));
        assertEquals("an empty reason doesn't throw", "Channels: .", UiText.requestFailure("Channels", ""));
    }

    @Test
    public void testListLoadFailureKeepsTheReasonAsGiven() {
        assertEquals("Channels could not be loaded: you are not authorized.",
                UiText.listLoadFailure("Channels", UiText.NOT_AUTHORIZED));
        assertEquals("Deleted items could not be loaded: Connection refused",
                UiText.listLoadFailure("Deleted items", "Connection refused"));
    }

    @Test
    public void testDescribeGivesTheMessageOrTheClassName() {
        assertEquals("boom", UiText.describe(new IllegalStateException("boom")));
        assertEquals("IllegalStateException", UiText.describe(new IllegalStateException()));
        assertEquals("a blank message counts as none", "IllegalStateException", UiText.describe(new IllegalStateException(" ")));
    }

    @Test
    public void testDescribeNamesARefusal() {
        assertEquals(UiText.NOT_AUTHORIZED, UiText.describe(new ForbiddenException("HTTP/1.1 403 Forbidden")));
        assertEquals("as the client wraps it", UiText.NOT_AUTHORIZED,
                UiText.describe(new ClientException(new ForbiddenException("HTTP/1.1 403 Forbidden"))));
    }

    @Test
    public void testKeepProblemAndValue() {
        assertNull(UiText.keepProblem("1"));
        assertNull(UiText.keepProblem(" 007 "));
        assertEquals(7, UiText.keepValue(" 007 "));
        assertEquals(Integer.MAX_VALUE, UiText.keepValue("2147483647"));
        assertEquals(PrunePlan.KEEP_AT_LEAST_ONE, UiText.keepProblem("000"));
        assertEquals(PrunePlan.KEEP_AT_LEAST_ONE, UiText.keepProblem(null));
        assertEquals(PrunePlan.KEEP_AT_LEAST_ONE, UiText.keepProblem("+5"));
        assertEquals(PrunePlan.KEEP_AT_LEAST_ONE, UiText.keepProblem("1 2"));
        assertEquals(PrunePlan.KEEP_AT_LEAST_ONE, UiText.keepProblem("\u0663"));
        assertEquals(PrunePlan.KEEP_AT_MOST, UiText.keepProblem("2147483648"));
        assertThrows(IllegalArgumentException.class, () -> UiText.keepValue("0"));
    }

    @Test
    public void testSelectionCount() {
        assertEquals("0 of 0 selected", UiText.selectionCount(0, 0));
        assertEquals("2 of 5 selected", UiText.selectionCount(2, 5));
    }

    @Test
    public void testSinglePruneCountsHistoryRowsInTheRightForm() {
        assertEquals("Delete 4 history rows older than Rev 6?\nThis cannot be undone.",
                UiText.singlePruneConfirm(4, "Rev 6"));
        assertEquals("Delete 1 history row older than Rev 2 (snapshot)?\nThis cannot be undone.",
                UiText.singlePruneConfirm(1, "Rev 2 (snapshot)"));
        assertEquals("Deleted 4 older history rows.", UiText.singlePruneResult(4));
        assertEquals("Deleted 1 older history row.", UiText.singlePruneResult(1));
    }

    @Test
    public void testEachPartEndsAsASentence() {
        assertEquals("Ends here.", UiText.sentence("Ends here"));
        assertEquals("Ends here.", UiText.sentence("Ends here."));
        assertEquals("Really?", UiText.sentence("Really?"));
        assertEquals("Stop!", UiText.sentence("Stop!"));
    }
}
