// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.List;

import javax.swing.SortOrder;
import javax.swing.table.DefaultTableModel;

import org.jdesktop.swingx.JXTable;
import org.junit.Test;

public class KeptSelectionTest {

    private static HistoryItemInfo item(String id) {
        HistoryItemInfo info = new HistoryItemInfo();
        info.setItemId(id);
        info.setName(id);
        return info;
    }

    private static List<HistoryItemInfo> items(String... ids) {
        return Arrays.stream(ids).map(KeptSelectionTest::item).toList();
    }

    private static KeptSelection<HistoryItemInfo, String> selection() {
        return new KeptSelection<>(HistoryItemInfo::getItemId);
    }

    /** A filter change calls show, not remember: the kept keys include rows the filter hides. */
    @Test
    public void testAFilterChangeKeepsHiddenSelectedRowsAndSelectsThemAgainWhenListed() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        List<HistoryItemInfo> all = items("a", "b", "c");
        selection.remember(all, items("a", "c"));
        // A filter lists only b and c: c is selected, a is hidden but still kept.
        assertEquals(List.of(1), selection.positionsToSelect(items("b", "c")));
        assertEquals(List.of(0, 2), selection.positionsToSelect(all));
        assertEquals(List.of(0), selection.positionsToSelect(items("a", "b")));
    }

    @Test
    public void testAClickReplacesTheSelectionSoHiddenSelectedRowsAreDropped() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        selection.remember(items("a", "b", "c"), items("a", "c"));
        // With a hidden, the user clicks b: what is selected among the listed rows is all that is kept.
        selection.remember(items("b", "c"), items("b"));
        assertEquals(List.of(1), selection.positionsToSelect(items("a", "b", "c")));
        // Select None leaves nothing, hidden rows included.
        selection.remember(items("b", "c"), List.of());
        assertEquals(List.of(), selection.positionsToSelect(items("a", "b", "c")));
    }

    @Test
    public void testAnEventThatLeavesTheListedSelectionAsItWasKeepsHiddenRows() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        selection.remember(items("a", "b", "c"), items("a", "c"));
        // A filter lists b and c, and a sort re-selects c: a, hidden, is still kept.
        selection.remember(items("b", "c"), items("c"));
        assertEquals(List.of(0, 2), selection.positionsToSelect(items("a", "b", "c")));
    }

    @Test
    public void testSelectAllAndSelectNoneKeepExactlyWhatTheyChose() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        selection.remember(items("a", "b", "c"), items("a", "c"));
        // A filter lists only c, already selected: Select All changes no row, yet a, hidden, is dropped.
        selection.replace(items("c"));
        assertEquals(List.of(2), selection.positionsToSelect(items("a", "b", "c")));
        selection.replace(List.of());
        assertEquals(List.of(), selection.positionsToSelect(items("a", "b", "c")));
    }

    @Test
    public void testDeselectingAListedRowForgetsIt() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        selection.remember(items("a", "b"), items("a", "b"));
        selection.remember(items("a", "b"), items("b"));
        assertEquals(List.of(1), selection.positionsToSelect(items("a", "b")));
    }

    @Test
    public void testAReloadClearsTheSelection() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        selection.remember(items("a", "b"), items("a", "b"));
        selection.clear();
        assertEquals(List.of(), selection.positionsToSelect(items("a", "b", "c")));
    }

    private static DeletedItemInfo deleted(long id, String type) {
        DeletedItemInfo info = new DeletedItemInfo();
        info.setId(id);
        info.setType(type);
        info.setName(type + id);
        return info;
    }

    /** Deleted channels and deleted code templates are numbered apart, each from 1. */
    @Test
    public void testDeletedItemsWithTheSameNumberAreToldApart() {
        KeptSelection<DeletedItemInfo, String> selection = new KeptSelection<>(DeletedItemsPanel::selectionKey);
        DeletedItemInfo channel = deleted(4, DeletedItemInfo.TYPE_CHANNEL);
        DeletedItemInfo codeTemplate = deleted(4, DeletedItemInfo.TYPE_CODE_TEMPLATE);
        List<DeletedItemInfo> listed = List.of(channel, codeTemplate);
        selection.remember(listed, List.of(channel));

        JXTable table = new JXTable();
        selection.show(table, new DefaultTableModel(new Object[][]{{"c"}, {"t"}}, new Object[]{"Name"}), listed, t -> { });
        assertArrayEquals(new int[]{0}, table.getSelectedRows());
    }

    @Test
    public void testHistoryItemsWithTheSameIdAreToldApart() {
        KeptSelection<HistoryItemInfo, String> selection = new KeptSelection<>(HistoryItemListPanel::selectionKey);
        HistoryItemInfo channel = item("same");
        channel.setType(DeletedItemInfo.TYPE_CHANNEL);
        HistoryItemInfo codeTemplate = item("same");
        codeTemplate.setType(DeletedItemInfo.TYPE_CODE_TEMPLATE);
        selection.remember(List.of(channel, codeTemplate), List.of(codeTemplate));
        assertEquals(List.of(1), selection.positionsToSelect(List.of(channel, codeTemplate)));
    }

    @Test
    public void testShowSelectsTheKeptRowsInTheTableAndIsRestoringMeanwhile() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        selection.remember(items("a", "b", "c"), items("a", "c"));
        JXTable table = new JXTable();
        boolean[] restoringSeen = {false};
        table.getSelectionModel().addListSelectionListener(e -> restoringSeen[0] |= selection.isRestoring());
        List<HistoryItemInfo> listed = items("c", "b");
        DefaultTableModel model = new DefaultTableModel(new Object[][]{{"c"}, {"b"}}, new Object[]{"Name"});
        selection.show(table, model, listed, t -> { });
        assertFalse(selection.isRestoring());
        assertTrue(restoringSeen[0]);
        assertArrayEquals(new int[]{0}, table.getSelectedRows());
    }

    private static HistoryItemInfo history(String id, long lastHistoryDate) {
        HistoryItemInfo info = item(id);
        info.setLastHistoryDate(lastHistoryDate);
        return info;
    }

    /** A filter change replaces the model, which drops the sort; the user's sort comes back with the new rows. */
    @Test
    public void testAFilterChangeKeepsTheUsersSort() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        List<HistoryItemInfo> all = List.of(history("new", 2_000_000_000_000L), history("none", 0),
                history("old", 86_400_000L));
        JXTable table = new JXTable();
        selection.show(table, new HistoryItemListPanel.HistoryItemTableModel(all), all,
                HistoryItemListPanel::setColumnDecorations);
        table.setSortOrder(3, SortOrder.ASCENDING);
        assertEquals("none", table.getValueAt(0, 1));

        List<HistoryItemInfo> filtered = List.of(history("new", 2_000_000_000_000L), history("none", 0));
        selection.show(table, new HistoryItemListPanel.HistoryItemTableModel(filtered), filtered,
                HistoryItemListPanel::setColumnDecorations);
        assertEquals(SortOrder.ASCENDING, table.getSortOrder(3));
        assertEquals("None", table.getValueAt(0, 3));
        assertEquals("none", table.getValueAt(0, 1));
    }

    /** The Deleted Items table keeps its sort the same way. */
    @Test
    public void testAFilterChangeKeepsTheSortOfTheDeletedItemsTable() {
        KeptSelection<DeletedItemInfo, String> selection = new KeptSelection<>(DeletedItemsPanel::selectionKey);
        DeletedItemInfo b = deleted(1, DeletedItemInfo.TYPE_CHANNEL);
        b.setName("b");
        DeletedItemInfo a = deleted(2, DeletedItemInfo.TYPE_CHANNEL);
        a.setName("A");
        // Listed in ascending order, so only a descending sort puts "b" first.
        List<DeletedItemInfo> listed = List.of(a, b);
        JXTable table = new JXTable();
        selection.show(table, new DeletedItemsPanel.DeletedItemTableModel(listed), listed,
                DeletedItemsPanel::setColumnDecorations);
        table.setSortOrder(1, SortOrder.DESCENDING);
        assertEquals("b", table.getValueAt(0, 1));
        selection.show(table, new DeletedItemsPanel.DeletedItemTableModel(listed), listed,
                DeletedItemsPanel::setColumnDecorations);
        assertEquals(SortOrder.DESCENDING, table.getSortOrder(1));
        assertEquals("b", table.getValueAt(0, 1));
    }

    private static void click(JXTable table, int row, int modifiersEx, int button) {
        java.awt.Rectangle cell = table.getCellRect(row, 0, true);
        table.dispatchEvent(new MouseEvent(table, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), modifiersEx,
                cell.x + 2, cell.y + 2, 1, false, button));
    }

    /**
     * A filter hides a selected row; clicking the only selected listed row changes no selection, yet it replaces the
     * kept keys, so the hidden row is dropped.
     */
    @Test
    public void testAPlainClickReplacesTheKeptKeysEvenWhenNoRowChanges() {
        KeptSelection<HistoryItemInfo, String> selection = selection();
        List<HistoryItemInfo> all = items("a", "b", "c");
        selection.remember(all, items("a", "b"));
        List<HistoryItemInfo> listed = items("b", "c");
        JXTable table = new JXTable();
        selection.show(table, new DefaultTableModel(new Object[][]{{"b"}, {"c"}}, new Object[]{"Name"}), listed,
                t -> { });
        assertArrayEquals(new int[]{0}, table.getSelectedRows());
        selection.replaceOnPlainClick(table, () -> items("b"));

        // Ctrl and right clicks leave the kept keys alone.
        click(table, 0, InputEvent.CTRL_DOWN_MASK, MouseEvent.BUTTON1);
        click(table, 0, 0, MouseEvent.BUTTON3);
        assertEquals(List.of(0, 1), selection.positionsToSelect(all));

        click(table, 0, 0, MouseEvent.BUTTON1);
        assertEquals(List.of(1), selection.positionsToSelect(all));
    }
}
