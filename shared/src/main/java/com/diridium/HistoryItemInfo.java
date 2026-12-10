// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

/**
 * A current channel or code template in the Snapshots list: what it is, and when its newest history row
 * was written. The type uses DeletedItemInfo's TYPE_CHANNEL and TYPE_CODE_TEMPLATE.
 */
public class HistoryItemInfo {

    private String itemId;
    private String name;
    private String type;
    private String library;      // code templates only: the library holding it, or null
    private long lastHistoryRow; // date of the newest history row, 0 when the item has none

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

    public long getLastHistoryRow() {
        return lastHistoryRow;
    }

    public void setLastHistoryRow(long lastHistoryRow) {
        this.lastHistoryRow = lastHistoryRow;
    }
}
