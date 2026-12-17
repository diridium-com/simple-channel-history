// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;

import org.jdesktop.swingx.JXTable;
import org.jdesktop.swingx.decorator.HighlighterFactory;
import org.jdesktop.swingx.table.TableColumnExt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.ui.PlatformUI;
import com.mirth.connect.client.ui.UIConstants;
import com.mirth.connect.client.ui.components.MirthTable;

/**
 * The list the Snapshots and Prune sub-tabs share: the current channels and code templates with the date of each
 * one's newest history row, a Show filter, a name filter, Select All and Select None, a failure line for lists that
 * could not be loaded, and a progress bar for a running request. The sub-tab adds its own controls to the toolbar,
 * or as a row under it, and tells the list when a request starts and ends.
 */
class HistoryItemListPanel extends JPanel {

    private static final Logger log = LoggerFactory.getLogger(HistoryItemListPanel.class);

    private static final String[] COLUMN_NAMES = {"Type", "Name", "Library", "Last history row", "History rows", "Revisions"};
    private static final int NAME_COLUMN = 1;
    private static final int LAST_HISTORY_ROW_COLUMN = 3;

    // Set on a worker's thread and read on the UI thread.
    private volatile ChannelHistoryServletInterface servlet;
    private MirthTable table;
    private HistoryItemTableModel model;
    private List<HistoryItemInfo> allItems = Collections.emptyList();
    private List<HistoryItemInfo> shown = Collections.emptyList();
    private final KeptSelection<HistoryItemInfo, String> selection = new KeptSelection<>(HistoryItemListPanel::selectionKey);
    private final ListControls controls;
    private JButton btnSelectAll;
    private JButton btnSelectNone;
    private JPanel progressPanel;
    private JProgressBar progressBar;
    private JLabel progressLabel;
    private boolean running;
    private final Runnable onStateChange;
    private final Consumer<Boolean> onRunningChange;

    /**
     * @param description     the text above the list
     * @param onStateChange   called when the selection, the shown list or the running state changes, so the sub-tab
     *                        can enable its buttons
     * @param onRunningChange told true when a request starts and false when it ends
     */
    HistoryItemListPanel(String description, Runnable onStateChange, Consumer<Boolean> onRunningChange) {
        this.onStateChange = onStateChange;
        this.onRunningChange = onRunningChange;
        controls = new ListControls(description, this::applyFilter);
        AllowedTypes.register();
        initComponents();
    }

    private void initComponents() {
        setLayout(new BorderLayout());

        table = new MirthTable();
        table.setHighlighters(HighlighterFactory.createAlternateStriping(
                UIConstants.HIGHLIGHTER_COLOR, UIConstants.BACKGROUND_COLOR));
        table.setSortable(true);
        table.setRowSelectionAllowed(true);
        table.setColumnSelectionAllowed(false);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        model = new HistoryItemTableModel(Collections.emptyList());
        table.setModel(model);
        setColumnDecorations(table);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !selection.isRestoring()) {
                selection.remember(shown, getSelectedItems());
                showCount();
                onStateChange.run();
            }
        });
        selection.replaceOnPlainClick(table, this::getSelectedItems);

        btnSelectAll = new JButton("Select All");
        btnSelectAll.addActionListener(e -> {
            table.selectAll();
            selection.replace(getSelectedItems());
        });
        controls.addToToolbar(btnSelectAll);

        btnSelectNone = new JButton("Select None");
        btnSelectNone.addActionListener(e -> {
            table.clearSelection();
            selection.replace(List.of());
        });
        controls.addToToolbar(btnSelectNone);

        progressBar = new JProgressBar();
        progressLabel = new JLabel();
        progressPanel = new JPanel(new BorderLayout(6, 0));
        progressPanel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        progressPanel.add(progressLabel, BorderLayout.WEST);
        progressPanel.add(progressBar, BorderLayout.CENTER);
        progressPanel.setVisible(false);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(controls.countLabel(), BorderLayout.NORTH);
        bottom.add(progressPanel, BorderLayout.SOUTH);

        add(controls.top(), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        showCount();
    }

    /** Adds a control to the end of the toolbar, after Select None. */
    void addToToolbar(Component component) {
        controls.addToToolbar(component);
    }

    /** Puts a row of controls under the toolbar, above the failure line and the list. There is room for one. */
    void setRowUnderToolbar(Component row) {
        controls.setRowUnderToolbar(row);
    }

    ChannelHistoryServletInterface getServlet() {
        if (servlet == null) {
            try {
                servlet = PlatformUI.MIRTH_FRAME.mirthClient.getServlet(ChannelHistoryServletInterface.class);
            } catch (Exception e) {
                log.error("Failed to get servlet", e);
            }
        }
        return servlet;
    }

    boolean isRunning() {
        return running;
    }

    int getSelectedCount() {
        return table.getSelectedRowCount();
    }

    /** The selected items that are listed now, in the order the table shows them. */
    List<HistoryItemInfo> getSelectedItems() {
        List<HistoryItemInfo> selected = new ArrayList<>();
        for (int row : table.getSelectedRows()) {
            selected.add(model.getItemAt(table.convertRowIndexToModel(row)));
        }
        return selected;
    }

    /** Shows freshly loaded channels and code templates, and the failures of the lists that did not load. */
    void setData(HistoryItemLoader.Loaded loaded) {
        allItems = loaded.items();
        selection.clear();
        controls.showFailures(loaded.failures());
        applyFilter();
    }

    /** A channel and a code template can share an item ID, so an item is identified by type and ID. */
    static String selectionKey(HistoryItemInfo info) {
        return info.getType() + ":" + info.getItemId();
    }

    private void applyFilter() {
        shown = ItemLists.filter(allItems, HistoryItemInfo::getType, HistoryItemInfo::getName,
                controls.selectedType(), controls.searchText());
        model = new HistoryItemTableModel(shown);
        selection.show(table, model, shown, HistoryItemListPanel::setColumnDecorations);
        showCount();
        onStateChange.run();
    }

    private void showCount() {
        controls.countLabel().setText(UiText.selectionCount(table.getSelectedRowCount(), shown.size()));
    }

    /** Starts or ends a request: locks the list, and shows the progress line with the given text while running. */
    void setRunning(boolean running, String progressText) {
        this.running = running;
        controls.setFiltersEnabled(!running);
        btnSelectAll.setEnabled(!running);
        btnSelectNone.setEnabled(!running);
        table.setEnabled(!running);
        progressBar.setIndeterminate(running);
        progressLabel.setText(progressText == null ? "" : progressText);
        progressPanel.setVisible(running);
        onRunningChange.accept(running);
        onStateChange.run();
    }

    // ========== Table Model ==========

    /**
     * The header tooltips of the two counts, the order of the Name column (ignoring case, as the lists start) and the
     * order of the "Last history row" column. Set again after every setModel, which builds new columns.
     */
    static void setColumnDecorations(JXTable table) {
        for (int i = 0; i < table.getColumnCount(); i++) {
            TableColumnExt column = table.getColumnExt(i);
            column.setToolTipText(HistoryItemTableModel.toolTip(column.getModelIndex()));
            if (column.getModelIndex() == NAME_COLUMN) {
                column.setComparator(ItemLists.NAME_ORDER);
            }
            if (column.getModelIndex() == LAST_HISTORY_ROW_COLUMN) {
                column.setComparator(ItemLists.LAST_HISTORY_ROW_ORDER);
            }
        }
    }

    static class HistoryItemTableModel extends AbstractTableModel {

        static final String HISTORY_ROWS_TIP = "How many rows this item's history has, snapshots included. "
                + "A prune lowers this count.";
        static final String REVISIONS_TIP = "How many different revision numbers this item's history has. \"Keep the "
                + "newest N revisions\" counts these. A snapshot of an unchanged item adds a row and leaves this "
                + "count the same.";

        private final List<HistoryItemInfo> items;

        HistoryItemTableModel(List<HistoryItemInfo> items) {
            this.items = items;
        }

        @Override
        public int getRowCount() {
            return items.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMN_NAMES.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMN_NAMES[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            HistoryItemInfo info = items.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> info.getType();
                case 1 -> info.getName();
                case 2 -> info.getLibrary() != null ? info.getLibrary() : "";
                case 3 -> lastHistoryDate(info.getLastHistoryDate());
                case 4 -> info.getHistoryRows();
                case 5 -> info.getRevisions();
                default -> throw new IllegalArgumentException("unknown column " + columnIndex);
            };
        }

        /** The counts sort as numbers. */
        @Override
        public Class<?> getColumnClass(int column) {
            return column >= 4 ? Integer.class : String.class;
        }

        /** The header tooltip of a model column, or null for one without. */
        static String toolTip(int column) {
            return switch (column) {
                case 4 -> HISTORY_ROWS_TIP;
                case 5 -> REVISIONS_TIP;
                default -> null;
            };
        }

        /** The date, sortable as text, or "None" for an item without history. */
        static String lastHistoryDate(long time) {
            return time == 0 ? ItemLists.NO_HISTORY : ListControls.formatTime(time);
        }

        HistoryItemInfo getItemAt(int row) {
            return items.get(row);
        }
    }
}
