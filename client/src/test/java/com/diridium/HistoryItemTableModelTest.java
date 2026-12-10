// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

/** The Snapshots and Prune list: its columns, the history counts, and their header tooltips. */
public class HistoryItemTableModelTest {

    private static HistoryItemInfo item(int rows, int revisions) {
        HistoryItemInfo info = new HistoryItemInfo();
        info.setItemId("A");
        info.setName("Alpha");
        info.setType(DeletedItemInfo.TYPE_CHANNEL);
        info.setHistoryRows(rows);
        info.setRevisions(revisions);
        return info;
    }

    @Test
    public void testTheColumnsIncludeBothCounts() {
        HistoryItemListPanel.HistoryItemTableModel model = new HistoryItemListPanel.HistoryItemTableModel(List.of(item(12, 9)));
        assertEquals(6, model.getColumnCount());
        assertEquals("History rows", model.getColumnName(4));
        assertEquals("Revisions", model.getColumnName(5));
        assertEquals(12, model.getValueAt(0, 4));
        assertEquals(9, model.getValueAt(0, 5));
        assertEquals("None", model.getValueAt(0, 3));
    }

    @Test
    public void testAnItemWithHistoryShowsTheDateOfItsNewestRow() {
        HistoryItemInfo info = item(1, 1);
        info.setLastHistoryDate(86_400_000L);
        Object shown = new HistoryItemListPanel.HistoryItemTableModel(List.of(info)).getValueAt(0, 3);
        assertTrue(String.valueOf(shown), String.valueOf(shown).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"));
    }

    @Test
    public void testTheCountsSortAsNumbers() {
        HistoryItemListPanel.HistoryItemTableModel model = new HistoryItemListPanel.HistoryItemTableModel(List.of());
        assertEquals(Integer.class, model.getColumnClass(4));
        assertEquals(Integer.class, model.getColumnClass(5));
        assertEquals(String.class, model.getColumnClass(1));
        assertEquals(String.class, model.getColumnClass(3));
    }

    @Test
    public void testOnlyTheCountsHaveATooltip() {
        assertEquals(HistoryItemListPanel.HistoryItemTableModel.HISTORY_ROWS_TIP, HistoryItemListPanel.HistoryItemTableModel.toolTip(4));
        assertEquals(HistoryItemListPanel.HistoryItemTableModel.REVISIONS_TIP, HistoryItemListPanel.HistoryItemTableModel.toolTip(5));
        for (int column = 0; column < 4; column++) {
            assertNull(HistoryItemListPanel.HistoryItemTableModel.toolTip(column));
        }
        assertTrue(HistoryItemListPanel.HistoryItemTableModel.REVISIONS_TIP.contains("Keep the newest N revisions"));
    }
}
