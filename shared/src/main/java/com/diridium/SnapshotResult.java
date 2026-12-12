// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.List;

/** What one snapshot request did: rows written, items skipped as unchanged, and items that failed. */
public class SnapshotResult {

    private int snapshotted;
    private int unchanged;
    private List<String> failed = new ArrayList<>(); // "id: reason"; the Administrators show a known ID as its name

    public SnapshotResult() {
    }

    public int getSnapshotted() {
        return snapshotted;
    }

    public void setSnapshotted(int snapshotted) {
        this.snapshotted = snapshotted;
    }

    public int getUnchanged() {
        return unchanged;
    }

    public void setUnchanged(int unchanged) {
        this.unchanged = unchanged;
    }

    public List<String> getFailed() {
        return failed;
    }

    public void setFailed(List<String> failed) {
        this.failed = failed;
    }

    /** Adds another request's counts and failures to these. */
    public void add(SnapshotResult other) {
        snapshotted += other.snapshotted;
        unchanged += other.unchanged;
        if (other.failed != null) {
            failed.addAll(other.failed);
        }
    }
}
