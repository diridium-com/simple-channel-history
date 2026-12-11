// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import org.junit.Test;

public class RevisionInfoTableModelTest {

    private static final String DATE_TIME = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}";

    @Test
    public void testSecondsAgo() {
        // 30 to 59 seconds back, so the run's own time can't push it to a minute or down to one second.
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 30_000);
        assertTrue(label, label.matches("[3-5]\\d seconds ago"));
    }

    @Test
    public void testOneMinuteIsSingular() {
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 90_000);
        assertEquals("1 minute ago", label);
    }

    @Test
    public void testMinutesAgo() {
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 5 * 60_000 - 10_000);
        assertEquals("5 minutes ago", label);
    }

    @Test
    public void testAnHourOrMoreIsADate() {
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 2 * 3_600_000);
        assertTrue(label, label.matches(DATE_TIME));
    }

    @Test
    public void testFutureTimeIsADate() {
        // A server clock ahead of the workstation's: shown as the date, not a negative age.
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() + 3_600_000);
        assertTrue(label, label.matches(DATE_TIME));
    }

    @Test
    public void testOneSecondIsSingular() {
        // Format once first. When this test runs first (alone, from an IDE, or in a PIT worker), the first call
        // loads the class and its date formatter, which can stall long enough for the half second of room below
        // to run out. In a full run an earlier test has already done it.
        RevisionInfoTableModel.formatTime(System.currentTimeMillis());
        // 1.5 seconds back: 1.0 to 1.99 with room for the run's own time.
        assertEquals("1 second ago", RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 1_500));
    }

    @Test
    public void testJustNowIsZeroSeconds() {
        // A time taken a moment ago is an age of zero, not a future time shown as a date. Most calls land in
        // the same millisecond as the time taken just before them, which is the zero-elapsed case.
        for (int i = 0; i < 2000; i++) {
            String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis());
            assertTrue(label, label.equals("0 seconds ago") || label.equals("1 second ago"));
        }
    }

    @Test
    public void testExactlyOneHourIsADate() {
        // An hour and a few seconds: 60 minutes, which is already a date and not "60 minutes ago".
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 3_600_000 - 5_000);
        assertTrue(label, label.matches(DATE_TIME));
    }

    @Test
    public void testJustUnderAnHourIsMinutes() {
        String label = RevisionInfoTableModel.formatTime(System.currentTimeMillis() - 59 * 60_000 - 10_000);
        assertEquals("59 minutes ago", label);
    }

    @Test
    public void testRowsShowRevisionUserAndAge() {
        RevisionInfo info = new RevisionInfo();
        info.setRevision(7);
        info.setCommitterName("alice");
        info.setTime(System.currentTimeMillis() - 5 * 60_000 - 10_000);
        RevisionInfoTableModel model = new RevisionInfoTableModel(java.util.List.of(info));
        assertEquals(1, model.getRowCount());
        assertEquals(3, model.getColumnCount());
        assertEquals("Revision", model.getColumnName(0));
        assertEquals("User", model.getColumnName(1));
        assertEquals("Date", model.getColumnName(2));
        assertEquals("Rev 7", model.getValueAt(0, 0));
        assertEquals("alice", model.getValueAt(0, 1));
        assertEquals("5 minutes ago", model.getValueAt(0, 2));
        assertSame(info, model.getRevisionAt(0));
        assertThrows(IllegalArgumentException.class, () -> model.getValueAt(0, 3));
    }
}
