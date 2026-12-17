// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import org.junit.Test;

public class SnapshotPlanTest {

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
}
