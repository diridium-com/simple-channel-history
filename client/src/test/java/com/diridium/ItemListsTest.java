// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.swing.JTable;
import javax.swing.SortOrder;

import org.jdesktop.swingx.JXTable;

import org.junit.Test;

public class ItemListsTest {

    private static HistoryItemInfo item(String id, String name, String type) {
        HistoryItemInfo info = new HistoryItemInfo();
        info.setItemId(id);
        info.setName(name);
        info.setType(type);
        return info;
    }

    // Built in each test, not once in a static field: PIT runs many mutants in one JVM, and items built
    // before a mutated class was loaded would hide the mutant.
    private static List<HistoryItemInfo> items() {
        return List.of(
                item("c1", "ADT Inbound", DeletedItemInfo.TYPE_CHANNEL),
                item("c2", "Lab Results", DeletedItemInfo.TYPE_CHANNEL),
                item("t1", "adt helpers", DeletedItemInfo.TYPE_CODE_TEMPLATE),
                item("t2", null, DeletedItemInfo.TYPE_CODE_TEMPLATE));
    }

    private static List<HistoryItemInfo> filter(List<HistoryItemInfo> items, String type, String search) {
        return ItemLists.filter(items, HistoryItemInfo::getType, HistoryItemInfo::getName, type, search);
    }

    @Test
    public void testFilterByTypeAndName() {
        assertEquals(4, filter(items(), null, "").size());
        assertEquals(2, filter(items(), DeletedItemInfo.TYPE_CHANNEL, null).size());
        List<HistoryItemInfo> adt = filter(items(), null, "  ADT ");
        assertEquals(List.of("c1", "t1"), adt.stream().map(HistoryItemInfo::getItemId).toList());
        assertEquals(List.of("t1"), filter(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE, "adt")
                .stream().map(HistoryItemInfo::getItemId).toList());
        // An item without a name matches only a blank search.
        assertEquals(List.of("t2"), filter(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE, "")
                .stream().map(HistoryItemInfo::getItemId).filter("t2"::equals).toList());
    }

    @Test
    public void testIdsOfTypeKeepsOrderAndSkipsTheOtherType() {
        assertEquals(List.of("c1", "c2"), ItemLists.idsOfType(items(), DeletedItemInfo.TYPE_CHANNEL));
        assertEquals(List.of("t1", "t2"), ItemLists.idsOfType(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE));
        assertEquals(List.of(), ItemLists.idsOfType(List.of(), DeletedItemInfo.TYPE_CHANNEL));
    }

    @Test
    public void testNamesByIdAreOfOneType() {
        Map<String, String> channels = ItemLists.namesById(items(), DeletedItemInfo.TYPE_CHANNEL);
        assertEquals(Map.of("c1", "ADT Inbound", "c2", "Lab Results"), channels);
        Map<String, String> templates = ItemLists.namesById(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE);
        assertEquals(2, templates.size());
        assertEquals("adt helpers", templates.get("t1"));
        assertNull(templates.get("t2"));
    }

    /** A channel and a code template can share an ID; a request's failures take the names of its own type. */
    @Test
    public void testFailuresAreNamedFromTheRequestsOwnType() {
        List<HistoryItemInfo> selected = List.of(item("same", "The Channel", DeletedItemInfo.TYPE_CHANNEL),
                item("same", "The Template", DeletedItemInfo.TYPE_CODE_TEMPLATE),
                item("only-template", "Other Template", DeletedItemInfo.TYPE_CODE_TEMPLATE));
        List<String> failed = List.of("same: no longer exists", "only-template: no longer exists");
        assertEquals(List.of("The Channel: no longer exists", "only-template: no longer exists"),
                ItemLists.failuresNamed(failed, selected, DeletedItemInfo.TYPE_CHANNEL));
        assertEquals(List.of("The Template: no longer exists", "Other Template: no longer exists"),
                ItemLists.failuresNamed(failed, selected, DeletedItemInfo.TYPE_CODE_TEMPLATE));
        assertEquals(List.of(), ItemLists.failuresNamed(null, selected, DeletedItemInfo.TYPE_CHANNEL));
    }

    private static DeletedItemInfo deleted(long id, String type, String name) {
        DeletedItemInfo info = new DeletedItemInfo();
        info.setId(id);
        info.setType(type);
        info.setName(name);
        return info;
    }

    // Built in each test, as items() is.
    private static List<DeletedItemInfo> deletedItems() {
        return List.of(deleted(7, DeletedItemInfo.TYPE_CHANNEL, "ADT Inbound"),
                deleted(3, DeletedItemInfo.TYPE_CODE_TEMPLATE, "labHelpers"),
                deleted(5, DeletedItemInfo.TYPE_CHANNEL, "Lab Results"));
    }

    @Test
    public void testFilterDeletedItems() {
        assertEquals(List.of(7L, 3L, 5L), ItemLists.filter(deletedItems(), DeletedItemInfo::getType,
                DeletedItemInfo::getName, null, "").stream().map(DeletedItemInfo::getId).toList());
        assertEquals(List.of(3L, 5L), ItemLists.filter(deletedItems(), DeletedItemInfo::getType,
                DeletedItemInfo::getName, null, "  LAB ").stream().map(DeletedItemInfo::getId).toList());
        assertEquals(List.of(3L), ItemLists.filter(deletedItems(), DeletedItemInfo::getType,
                DeletedItemInfo::getName, DeletedItemInfo.TYPE_CODE_TEMPLATE, "lab")
                .stream().map(DeletedItemInfo::getId).toList());
        // The name column allows null: a search skips such an item, a blank search lists it.
        List<DeletedItemInfo> nameless = List.of(deleted(1, DeletedItemInfo.TYPE_CHANNEL, null));
        assertEquals(1, ItemLists.filter(nameless, DeletedItemInfo::getType, DeletedItemInfo::getName, null, "").size());
        assertEquals(0, ItemLists.filter(nameless, DeletedItemInfo::getType, DeletedItemInfo::getName, null, "x").size());
    }

    /** The database row IDs of the selected snapshots of one type, in the selection's order. */
    @Test
    public void testIdsOfTypeOfDeletedItems() {
        assertEquals(List.of(7L, 5L), ItemLists.idsOfType(deletedItems(), DeletedItemInfo::getType,
                DeletedItemInfo::getId, DeletedItemInfo.TYPE_CHANNEL));
        assertEquals(List.of(3L), ItemLists.idsOfType(deletedItems(), DeletedItemInfo::getType,
                DeletedItemInfo::getId, DeletedItemInfo.TYPE_CODE_TEMPLATE));
        assertTrue(ItemLists.idsOfType(List.<DeletedItemInfo>of(), DeletedItemInfo::getType, DeletedItemInfo::getId,
                DeletedItemInfo.TYPE_CHANNEL).isEmpty());
    }

    @Test
    public void testTheListsStartSortedByTypeThenNameIgnoringCase() {
        List<String[]> rows = new ArrayList<>(List.of(
                new String[]{"Code Template", "zeta"}, new String[]{"Channel", "beta"},
                new String[]{"Code Template", null}, new String[]{"Channel", "Alpha"}, new String[]{"Channel", "alpha2"}));
        rows.sort((a, b) -> ItemLists.compareTypeThenName(a[0], a[1], b[0], b[1]));
        assertEquals(List.of("Alpha", "alpha2", "beta", "", "zeta"),
                rows.stream().map(r -> r[1] == null ? "" : r[1]).toList());
        assertEquals("Channel", rows.get(0)[0]);
        assertEquals("Code Template", rows.get(3)[0]);
    }

    @Test
    public void testAMissingNameComparesAsEmpty() {
        assertTrue(ItemLists.compareTypeThenName("Channel", null, "Channel", "a") < 0);
        assertTrue(ItemLists.compareTypeThenName("Channel", "a", "Channel", null) > 0);
        assertEquals(0, ItemLists.compareTypeThenName("Channel", null, "Channel", ""));
    }

    @Test
    public void testNoHistoryIsTheOldestLastHistoryRow() {
        assertTrue(ItemLists.LAST_HISTORY_ROW_ORDER.compare("None", "2026-01-01 00:00:00") < 0);
        assertTrue(ItemLists.LAST_HISTORY_ROW_ORDER.compare("2026-01-01 00:00:00", "None") > 0);
        assertEquals(0, ItemLists.LAST_HISTORY_ROW_ORDER.compare("None", "None"));
        assertTrue(ItemLists.LAST_HISTORY_ROW_ORDER.compare("2025-12-31 23:59:59", "2026-01-01 00:00:00") < 0);
        assertEquals(0, ItemLists.LAST_HISTORY_ROW_ORDER.compare("2026-01-01 00:00:00", "2026-01-01 00:00:00"));
    }

    private static HistoryItemInfo withHistory(String id, long lastHistoryDate) {
        HistoryItemInfo info = item(id, id, DeletedItemInfo.TYPE_CHANNEL);
        info.setLastHistoryDate(lastHistoryDate);
        return info;
    }

    /**
     * The "Last history row" column as the list's own table sorts it: "None" first ascending, last descending. The
     * comparator is installed by the panel's setColumnDecorations, on the table's own sorter.
     */
    @Test
    public void testTheColumnSortsNoHistoryFirstAscendingAndLastDescending() {
        List<HistoryItemInfo> items = List.of(withHistory("new", 2_000_000_000_000L), withHistory("none", 0),
                withHistory("old", 86_400_000L));
        JXTable table = new JXTable(new HistoryItemListPanel.HistoryItemTableModel(items));
        HistoryItemListPanel.setColumnDecorations(table);

        table.setSortOrder(3, SortOrder.ASCENDING);
        assertEquals(List.of("none", "old", "new"), namesInViewOrder(table));
        table.setSortOrder(3, SortOrder.DESCENDING);
        assertEquals(List.of("new", "old", "none"), namesInViewOrder(table));
    }

    /** The other columns keep their own order, and the two counts get their header tooltips. */
    @Test
    public void testTheOtherColumnsSortAsUsualAndTheCountsHaveTooltips() {
        // A channel named "None" sorts as a name, not as the date column's "no history row".
        List<HistoryItemInfo> items = List.of(withHistory("beta", 0), withHistory("None", 0),
                withHistory("alpha", 86_400_000L));
        JXTable table = new JXTable(new HistoryItemListPanel.HistoryItemTableModel(items));
        HistoryItemListPanel.setColumnDecorations(table);
        table.setSortOrder(1, SortOrder.ASCENDING);
        assertEquals(List.of("alpha", "beta", "None"), namesInViewOrder(table));
        assertEquals(HistoryItemListPanel.HistoryItemTableModel.HISTORY_ROWS_TIP, table.getColumnExt(4).getToolTipText());
        assertEquals(HistoryItemListPanel.HistoryItemTableModel.REVISIONS_TIP, table.getColumnExt(5).getToolTipText());
        assertNull(table.getColumnExt(1).getToolTipText());
    }

    /** The counts sort as numbers, not as text, which would put "10" before "9". */
    @Test
    public void testTheCountsSortAsNumbers() {
        HistoryItemInfo nine = withHistory("nine", 0);
        nine.setHistoryRows(9);
        HistoryItemInfo ten = withHistory("ten", 0);
        ten.setHistoryRows(10);
        JXTable counts = new JXTable(new HistoryItemListPanel.HistoryItemTableModel(List.of(ten, nine)));
        HistoryItemListPanel.setColumnDecorations(counts);
        counts.setSortOrder(4, SortOrder.ASCENDING);
        assertEquals(List.of("nine", "ten"), namesInViewOrder(counts));
    }

    /**
     * Only the Name column of Deleted Items sorts as the names do; the other text columns keep the table's own order,
     * which puts an accented letter beside its plain one, as the web's localeCompare does.
     */
    @Test
    public void testDeletedItemsSortsOnlyTheNameColumnAsNames() {
        List<DeletedItemInfo> items = new ArrayList<>();
        for (String by : new String[] {"f", "\u00C9mile"}) {
            DeletedItemInfo info = new DeletedItemInfo();
            info.setType(DeletedItemInfo.TYPE_CHANNEL);
            info.setName("Feed " + by);
            info.setDeletedBy(by);
            items.add(info);
        }
        JXTable table = new JXTable(new DeletedItemsPanel.DeletedItemTableModel(items));
        DeletedItemsPanel.setColumnDecorations(table);
        table.setSortOrder(3, SortOrder.ASCENDING);
        assertEquals("\u00C9mile", table.getValueAt(0, 3));
        table.setSortOrder(1, SortOrder.ASCENDING);
        assertEquals("Feed f", table.getValueAt(0, 1));
    }

    /** The text sorts as text, which puts "None" after the digits: the comparator is what moves it first. */
    @Test
    public void testWithoutTheComparatorNoHistorySortsAsText() {
        List<HistoryItemInfo> items = List.of(withHistory("new", 2_000_000_000_000L), withHistory("none", 0),
                withHistory("old", 86_400_000L));
        JXTable table = new JXTable(new HistoryItemListPanel.HistoryItemTableModel(items));
        table.setSortOrder(3, SortOrder.ASCENDING);
        assertEquals(List.of("old", "new", "none"), namesInViewOrder(table));
    }

    private static List<String> namesInViewOrder(JTable table) {
        List<String> names = new ArrayList<>();
        for (int row = 0; row < table.getRowCount(); row++) {
            names.add((String) table.getValueAt(row, 1));
        }
        return names;
    }
}
