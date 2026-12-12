// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import org.junit.Test;

public class ResultDialogTest {

    @Test
    public void testVisibleRowsGrowWithTheFailuresUpToTwelve() {
        assertEquals(1, ResultDialog.visibleRows(0));
        assertEquals(1, ResultDialog.visibleRows(1));
        assertEquals(5, ResultDialog.visibleRows(5));
        assertEquals(12, ResultDialog.visibleRows(12));
        assertEquals(12, ResultDialog.visibleRows(13));
        assertEquals(12, ResultDialog.visibleRows(1000));
    }
}
