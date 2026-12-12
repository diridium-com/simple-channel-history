// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;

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

    private static final String FILTER_ALL = "All";
    private static final String FILTER_CHANNELS = "Channels";
    private static final String FILTER_CODE_TEMPLATES = "Code Templates";

    private static final Color FAILURE_COLOR = new Color(176, 0, 32);

    // Set on a worker's thread and read on the UI thread.
    private volatile ChannelHistoryServletInterface servlet;
    private MirthTable table;
    private HistoryItemTableModel model;
    private List<HistoryItemInfo> allItems = Collections.emptyList();
    private JComboBox<String> filterCombo;
    private JTextField searchField;
    private JButton btnSelectAll;
    private JButton btnSelectNone;
    private JPanel buttonPanel;
    private JPanel topPanel;
    private JLabel failureLabel;
    private JPanel progressPanel;
    private JProgressBar progressBar;
    private JLabel progressLabel;
    private boolean running;
    private final Runnable onStateChange;

    /**
     * @param onStateChange called when the selection, the shown list or the running state changes, so the sub-tab
     *                      can enable its buttons
     */
    HistoryItemListPanel(Runnable onStateChange) {
        this.onStateChange = onStateChange;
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
        setColumnToolTips();
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                onStateChange.run();
            }
        });

        buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttonPanel.add(new JLabel("Show:"));
        filterCombo = new JComboBox<>(new String[]{FILTER_ALL, FILTER_CHANNELS, FILTER_CODE_TEMPLATES});
        filterCombo.addActionListener(e -> applyFilter());
        buttonPanel.add(filterCombo);

        buttonPanel.add(new JLabel("  Filter:"));
        searchField = new JTextField(15);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        buttonPanel.add(searchField);

        btnSelectAll = new JButton("Select All");
        btnSelectAll.addActionListener(e -> table.selectAll());
        buttonPanel.add(btnSelectAll);

        btnSelectNone = new JButton("Select None");
        btnSelectNone.addActionListener(e -> table.clearSelection());
        buttonPanel.add(btnSelectNone);

        failureLabel = new JLabel();
        failureLabel.setForeground(FAILURE_COLOR);
        failureLabel.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
        failureLabel.setVisible(false);

        topPanel = new JPanel(new BorderLayout());
        topPanel.add(buttonPanel, BorderLayout.NORTH);
        topPanel.add(failureLabel, BorderLayout.SOUTH);

        progressBar = new JProgressBar();
        progressLabel = new JLabel();
        progressPanel = new JPanel(new BorderLayout(6, 0));
        progressPanel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        progressPanel.add(progressLabel, BorderLayout.WEST);
        progressPanel.add(progressBar, BorderLayout.CENTER);
        progressPanel.setVisible(false);

        add(topPanel, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(progressPanel, BorderLayout.SOUTH);
    }

    /** Adds a control to the end of the toolbar, after Select None. */
    void addToToolbar(Component component) {
        buttonPanel.add(component);
    }

    /** Puts a row of controls under the toolbar, above the failure line and the list. There is room for one. */
    void setRowUnderToolbar(Component row) {
        topPanel.add(row, BorderLayout.CENTER);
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

    /** The selected items, in the order the table shows them. */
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
        showFailures(loaded.failures());
        applyFilter();
    }

    /** A short reason for a failed request: a refused permission in words, anything else as its message. */
    static String describe(Throwable e) {
        if (RoleAccess.isRefusal(e)) {
            return "you are not authorized.";
        }
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }

    private void showFailures(List<String> failures) {
        failureLabel.setText(failures.isEmpty() ? "" : "<html>" + String.join("<br>", failures.stream()
                .map(f -> f.replace("&", "&amp;").replace("<", "&lt;")).toList()) + "</html>");
        failureLabel.setVisible(!failures.isEmpty());
    }

    private void applyFilter() {
        String typeFilter = (String) filterCombo.getSelectedItem();
        String type = FILTER_CHANNELS.equals(typeFilter) ? DeletedItemInfo.TYPE_CHANNEL
                : FILTER_CODE_TEMPLATES.equals(typeFilter) ? DeletedItemInfo.TYPE_CODE_TEMPLATE : null;
        model = new HistoryItemTableModel(SnapshotPlan.filter(allItems, type, searchField.getText()));
        table.setModel(model);
        setColumnToolTips();
        onStateChange.run();
    }

    /** Starts or ends a request: locks the list, and shows the progress line with the given text while running. */
    void setRunning(boolean running, String progressText) {
        this.running = running;
        filterCombo.setEnabled(!running);
        searchField.setEnabled(!running);
        btnSelectAll.setEnabled(!running);
        btnSelectNone.setEnabled(!running);
        table.setEnabled(!running);
        progressBar.setIndeterminate(running);
        progressLabel.setText(progressText == null ? "" : progressText);
        progressPanel.setVisible(running);
        onStateChange.run();
    }

    // ========== Table Model ==========

    /** The header tooltips of the two counts. Set again after every setModel, which builds new columns. */
    private void setColumnToolTips() {
        for (int i = 0; i < table.getColumnCount(); i++) {
            TableColumnExt column = table.getColumnExt(i);
            column.setToolTipText(HistoryItemTableModel.toolTip(column.getModelIndex()));
        }
    }

    static class HistoryItemTableModel extends AbstractTableModel {

        static final String HISTORY_ROWS_TIP = "How many rows this item's history has, snapshots included. "
                + "A prune lowers this count.";
        static final String REVISIONS_TIP = "How many different revision numbers this item's history has. \"Keep the "
                + "newest N revisions\" counts these. A snapshot of an unchanged item adds a row and leaves this "
                + "count the same.";

        // DateTimeFormatter is thread-safe, unlike the SimpleDateFormat a shared static would otherwise be.
        private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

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
            return time == 0 ? "None" : TIME_FORMAT.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
        }

        HistoryItemInfo getItemAt(int row) {
            return items.get(row);
        }
    }
}
