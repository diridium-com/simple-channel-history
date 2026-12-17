// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.Test;

public class ChunksTest {

    @Test
    public void testChunksStayUnderTheDatabasesParameterLimits() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 2500; i++) {
            ids.add("id" + i);
        }
        ids.add("id7"); // a repeat is dropped
        List<List<String>> chunks = Chunks.of(ids);
        assertEquals(List.of(1000, 1000, 500), chunks.stream().map(List::size).toList());
        assertEquals("id1000", chunks.get(1).get(0));
        assertEquals(List.of(), Chunks.of(List.of()));
    }

    @Test(timeout = 5000)
    public void testAChunkSizeBelowOneIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Chunks.of(List.of("a"), 0));
        assertEquals(List.of(List.of("a"), List.of("b")), Chunks.of(List.of("a", "b"), 1));
    }

    @Test
    public void testAFailedChunkGivesEachItemTheRootCause() {
        List<String> failed = new ArrayList<>();
        Chunks.addFailures(failed, List.of("c1", "c2"), new IllegalStateException("x", new SQLException("deadlock")));
        assertEquals(List.of("c1: SQLException: deadlock", "c2: SQLException: deadlock"), failed);
    }

    @Test
    public void testAFailedChunkGivesTheRootCauseNotTheStatement() {
        Exception mybatis = new PersistenceException("\n### Error updating database.  Cause: java.sql.SQLException: "
                + "Deadlock found\n### SQL: DELETE FROM channel_history WHERE id IN (?, ?, ?)",
                new SQLException("Deadlock found when trying to get lock"));
        assertEquals("SQLException: Deadlock found when trying to get lock", Chunks.reason(mybatis));
        assertEquals("IllegalStateException", Chunks.reason(new IllegalStateException()));
        assertEquals("IllegalStateException", Chunks.reason(new IllegalStateException("  ")));
    }

    @Test(timeout = 5000)
    public void testACauseChainThatLoopsStops() {
        Exception a = new IllegalStateException("a");
        Exception b = new IllegalArgumentException("b");
        a.initCause(b);
        b.initCause(a);
        assertEquals("IllegalArgumentException: b", Chunks.reason(a));
    }
}
