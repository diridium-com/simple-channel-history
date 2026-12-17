// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;

public class RevertNotesTest {

    @Test
    public void testTheNoteNamesTheRevision() {
        assertEquals("(reverted to Rev 5 by admin at 2026-12-17 10:00:00)",
                RevertNotes.entry(5, "admin", "2026-12-17 10:00:00"));
        assertEquals("(reverted to Rev 0 by admin at x)", RevertNotes.entry(0, "admin", "x"));
    }

    @Test
    public void testARevisionThatCannotBeReadIsLeftOut() {
        assertEquals("(reverted by admin at 2026-12-17 10:00:00)", RevertNotes.entry(-1, "admin", "2026-12-17 10:00:00"));
        Map<String, String> attributes = new LinkedHashMap<>();
        RevertNotes.putRevision(attributes, -1);
        assertEquals(Map.of(), attributes);
        RevertNotes.putRevision(attributes, 0);
        assertEquals(Map.of("Reverted to revision", "0"), attributes);
        RevertNotes.putRevision(attributes, 5);
        assertEquals(Map.of("Reverted to revision", "5"), attributes);
    }
}
