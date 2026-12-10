// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.List;

/**
 * What a prune, or its preview, found: history rows deleted (or to be deleted), the items they belong to, and
 * items that failed.
 */
public class PruneResult {

    private int rows;
    private int items; // items with at least one row deleted or to be deleted
    private List<String> failed = new ArrayList<>(); // "id: reason", as in SnapshotResult

    public PruneResult() {
    }

    public int getRows() {
        return rows;
    }

    public void setRows(int rows) {
        this.rows = rows;
    }

    public int getItems() {
        return items;
    }

    public void setItems(int items) {
        this.items = items;
    }

    public List<String> getFailed() {
        return failed;
    }

    public void setFailed(List<String> failed) {
        this.failed = failed;
    }

    /** Adds another request's counts and failures to these. */
    public void add(PruneResult other) {
        rows += other.rows;
        items += other.items;
        if (other.failed != null) {
            failed.addAll(other.failed);
        }
    }
}
