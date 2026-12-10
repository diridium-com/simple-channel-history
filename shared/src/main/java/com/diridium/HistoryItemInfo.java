// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

/**
 * A current channel or code template in the Snapshots and Prune lists: what it is, when its newest history row
 * was written, and how much history it has. The type uses DeletedItemInfo's TYPE_CHANNEL and TYPE_CODE_TEMPLATE.
 */
public class HistoryItemInfo {

    private String itemId;
    private String name;
    private String type;
    private String library;      // code templates only: the library holding it, or null
    private long lastHistoryDate; // date of the newest history row, 0 when the item has none
    private int historyRows;     // rows in the item's history, snapshots included: what a prune deletes
    private int revisions;       // different revision numbers among them: what "keep the newest N revisions" counts

    public HistoryItemInfo() {
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getLibrary() {
        return library;
    }

    public void setLibrary(String library) {
        this.library = library;
    }

    public long getLastHistoryDate() {
        return lastHistoryDate;
    }

    public void setLastHistoryDate(long lastHistoryDate) {
        this.lastHistoryDate = lastHistoryDate;
    }

    public int getHistoryRows() {
        return historyRows;
    }

    public void setHistoryRows(int historyRows) {
        this.historyRows = historyRows;
    }

    public int getRevisions() {
        return revisions;
    }

    public void setRevisions(int revisions) {
        this.revisions = revisions;
    }
}
