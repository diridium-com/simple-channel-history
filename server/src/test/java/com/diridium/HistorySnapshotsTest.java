// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.Test;

public class HistorySnapshotsTest {

    private static List<RevisionInfo> rows(int... revisionsNewestFirst) {
        List<RevisionInfo> rows = new ArrayList<>();
        for (int revision : revisionsNewestFirst) {
            RevisionInfo row = new RevisionInfo();
            row.setRevision(revision);
            rows.add(row);
        }
        return rows;
    }

    private static String labels(List<RevisionInfo> rows) {
        StringBuilder labels = new StringBuilder();
        for (RevisionInfo row : rows) {
            labels.append(labels.length() > 0 ? ", " : "").append(row.getShortHash());
        }
        return labels.toString();
    }

    @Test
    public void testRowRepeatingTheOlderRowsRevisionIsASnapshot() {
        List<RevisionInfo> rows = rows(3, 3, 2, 1);
        HistorySnapshots.markSnapshots(rows);
        assertEquals("Rev 3 (snapshot), Rev 3, Rev 2, Rev 1", labels(rows));
    }

    @Test
    public void testEverySnapshotOfAnUnchangedItemIsMarkedButNotTheOriginal() {
        List<RevisionInfo> rows = rows(5, 5, 5, 4);
        HistorySnapshots.markSnapshots(rows);
        assertEquals("Rev 5 (snapshot), Rev 5 (snapshot), Rev 5, Rev 4", labels(rows));
    }

    @Test
    public void testSavesAndTheOldestRowAreNotSnapshots() {
        // A save raises the revision; the oldest row has nothing older to repeat, even after a prune.
        List<RevisionInfo> rows = rows(4, 3, 2);
        HistorySnapshots.markSnapshots(rows);
        assertEquals("Rev 4, Rev 3, Rev 2", labels(rows));

        List<RevisionInfo> one = rows(7);
        HistorySnapshots.markSnapshots(one);
        assertEquals("Rev 7", labels(one));

        HistorySnapshots.markSnapshots(new ArrayList<>());
    }

    @Test
    public void testChunksStayUnderTheDatabasesParameterLimits() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 2500; i++) {
            ids.add("id" + i);
        }
        ids.add("id7"); // a repeat is dropped
        List<List<String>> chunks = HistorySnapshots.chunks(ids);
        assertEquals(List.of(1000, 1000, 500), chunks.stream().map(List::size).toList());
        assertEquals("id1000", chunks.get(1).get(0));
        assertEquals(List.of(), HistorySnapshots.chunks(List.of()));
    }

    @Test
    public void testResultsAddUp() {
        SnapshotResult total = new SnapshotResult();
        SnapshotResult first = new SnapshotResult();
        first.setSnapshotted(2);
        first.setUnchanged(1);
        first.getFailed().add("A: no longer exists");
        SnapshotResult second = new SnapshotResult();
        second.setSnapshotted(3);
        // XStream builds an object without running its constructor, so a missing list arrives as null.
        second.setFailed(null);
        SnapshotResult third = new SnapshotResult();
        third.setFailed(new ArrayList<>(List.of("B: the history row could not be written")));
        total.add(first);
        total.add(second);
        total.add(third);
        assertEquals(5, total.getSnapshotted());
        assertEquals(1, total.getUnchanged());
        assertEquals(List.of("A: no longer exists", "B: the history row could not be written"), total.getFailed());
    }

    @Test
    public void testAFailedChunkGivesTheRootCauseNotTheStatement() {
        Exception mybatis = new PersistenceException("\n### Error updating database.  Cause: java.sql.SQLException: "
                + "Deadlock found\n### SQL: DELETE FROM channel_history WHERE id IN (?, ?, ?)",
                new SQLException("Deadlock found when trying to get lock"));
        assertEquals("SQLException: Deadlock found when trying to get lock", HistorySnapshots.reason(mybatis));
        assertEquals("IllegalStateException", HistorySnapshots.reason(new IllegalStateException()));
        assertEquals("IllegalStateException", HistorySnapshots.reason(new IllegalStateException("  ")));
    }

    @Test(timeout = 5000)
    public void testACauseChainThatLoopsStops() {
        Exception a = new IllegalStateException("a");
        Exception b = new IllegalArgumentException("b");
        a.initCause(b);
        b.initCause(a);
        assertEquals("IllegalArgumentException: b", HistorySnapshots.reason(a));
    }
}
