// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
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
 * The Channel History settings tab's Deleted Items sub-tab: viewing and managing deleted channel/code template
 * snapshots.
 */
public class DeletedItemsPanel extends JPanel {

    private static final Logger log = LoggerFactory.getLogger(DeletedItemsPanel.class);

    private static final String[] COLUMN_NAMES = {"Type", "Name", "Item ID", "Deleted By", "Date Deleted"};
    private static final int NAME_COLUMN = 1;

    // Set on the refresh worker's thread and read on the UI thread.
    private volatile ChannelHistoryServletInterface servlet;
    private MirthTable table;
    private DeletedItemTableModel model;
    private List<DeletedItemInfo> allItems = Collections.emptyList();
    private List<DeletedItemInfo> shown = Collections.emptyList();
    private final KeptSelection<DeletedItemInfo, String> selection = new KeptSelection<>(DeletedItemsPanel::selectionKey);
    private final ListControls controls;
    private final Consumer<Boolean> onPurgingChange;
    private JButton btnViewXml;
    private JButton btnDiff;
    private JButton btnDownload;
    private JButton btnPurge;
    private boolean purging;
    // Counts the list loads started, so a load that finishes after a newer one started is dropped.
    private int listGeneration;

    /** @param onPurgingChange told true when a purge request starts and false when it ends */
    public DeletedItemsPanel(Consumer<Boolean> onPurgingChange) {
        this.onPurgingChange = onPurgingChange;
        controls = new ListControls(UiText.DELETED_ITEMS_DESCRIPTION, this::applyFilter);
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

        model = new DeletedItemTableModel(Collections.emptyList());
        table.setModel(model);
        setColumnDecorations(table);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !selection.isRestoring()) {
                selection.remember(shown, selectedItems());
                updateButtonStates();
            }
        });

        selection.replaceOnPlainClick(table, this::selectedItems);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                // Swing still delivers clicks to a disabled table, so a purge running is checked here.
                if (e.getClickCount() == 2 && !purging && table.getSelectedRowCount() == 1) {
                    viewXml();
                }
            }
        });

        btnViewXml = new JButton("View XML");
        btnViewXml.setEnabled(false);
        btnViewXml.addActionListener(e -> viewXml());
        controls.addToToolbar(btnViewXml);

        btnDiff = new JButton("Show Diff");
        btnDiff.setEnabled(false);
        btnDiff.addActionListener(e -> showDiff());
        controls.addToToolbar(btnDiff);

        btnDownload = new JButton("Download XML");
        btnDownload.setEnabled(false);
        btnDownload.addActionListener(e -> downloadXml());
        controls.addToToolbar(btnDownload);

        btnPurge = new JButton("Purge");
        btnPurge.setEnabled(false);
        btnPurge.addActionListener(e -> purge());
        controls.addToToolbar(btnPurge);

        add(controls.top(), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(controls.countLabel(), BorderLayout.SOUTH);
        showCount();
    }

    private ChannelHistoryServletInterface getServlet() {
        if (servlet == null) {
            try {
                servlet = PlatformUI.MIRTH_FRAME.mirthClient.getServlet(ChannelHistoryServletInterface.class);
            } catch (Exception e) {
                log.error("Failed to get servlet", e);
            }
        }
        return servlet;
    }

    public void refresh() {
        int mine = ++listGeneration;
        // A list that fails to load is said so on the panel, rather than shown as an empty list. A list the
        // user's role doesn't cover isn't requested at all.
        List<String> failures = new ArrayList<>();
        boolean loadChannels = RoleAccess.allows(ChannelHistoryTasks.VIEW_DELETED_CHANNELS);
        boolean loadCodeTemplates = RoleAccess.allows(ChannelHistoryTasks.VIEW_DELETED_CODE_TEMPLATES);
        new SwingWorker<List<DeletedItemInfo>, Void>() {
            @Override
            protected List<DeletedItemInfo> doInBackground() throws Exception {
                List<DeletedItemInfo> all = new ArrayList<>();
                ChannelHistoryServletInterface svc = getServlet();
                if (svc == null) {
                    failures.add("Deleted items could not be loaded.");
                    return all;
                }
                if (loadChannels) {
                    try {
                        List<DeletedItemInfo> channels = svc.getDeletedChannels();
                        for (DeletedItemInfo info : channels) {
                            info.setType(DeletedItemInfo.TYPE_CHANNEL);
                        }
                        all.addAll(channels);
                    } catch (Exception e) {
                        log.error("Failed to load deleted channels", e);
                        failures.add(UiText.listLoadFailure("Deleted channels", UiText.describe(e)));
                    }
                }
                if (loadCodeTemplates) {
                    try {
                        List<DeletedItemInfo> codeTemplates = svc.getDeletedCodeTemplates();
                        for (DeletedItemInfo info : codeTemplates) {
                            info.setType(DeletedItemInfo.TYPE_CODE_TEMPLATE);
                        }
                        all.addAll(codeTemplates);
                    } catch (Exception e) {
                        log.error("Failed to load deleted code templates", e);
                        failures.add(UiText.listLoadFailure("Deleted code templates", UiText.describe(e)));
                    }
                }
                // Sort newest-first
                all.sort((a, b) -> Long.compare(b.getDateDeleted(), a.getDateDeleted()));
                return all;
            }

            @Override
            protected void done() {
                if (mine != listGeneration) {
                    return;
                }
                try {
                    allItems = get();
                } catch (Exception e) {
                    log.error("Failed to refresh deleted items", e);
                    allItems = Collections.emptyList();
                    failures.add(UiText.listLoadFailure("Deleted items", UiText.describe(e)));
                }
                selection.clear();
                controls.showFailures(failures);
                applyFilter();
            }
        }.execute();
    }

    /** Channels and code templates are numbered apart, each from 1, so a row is identified by type and number. */
    static String selectionKey(DeletedItemInfo info) {
        return info.getType() + ":" + info.getId();
    }

    private void applyFilter() {
        shown = ItemLists.filter(allItems, DeletedItemInfo::getType, DeletedItemInfo::getName,
                controls.selectedType(), controls.searchText());
        model = new DeletedItemTableModel(shown);
        selection.show(table, model, shown, DeletedItemsPanel::setColumnDecorations);
        showCount();
        updateButtonStates();
    }

    private void showCount() {
        controls.countLabel().setText(shown.size() + " item(s)");
    }

    /** The selected items that are listed now, in the order the table shows them. */
    private List<DeletedItemInfo> selectedItems() {
        List<DeletedItemInfo> selected = new ArrayList<>();
        for (int row : table.getSelectedRows()) {
            selected.add(model.getItemAt(table.convertRowIndexToModel(row)));
        }
        return selected;
    }

    /** While a purge request runs, the actions on the selection are off, so a second click can't send a second one. */
    private void setPurging(boolean purging) {
        this.purging = purging;
        table.setEnabled(!purging);
        onPurgingChange.accept(purging);
        updateButtonStates();
    }

    private void updateButtonStates() {
        int count = table.getSelectedRowCount();
        btnViewXml.setEnabled(!purging && count == 1);
        btnDownload.setEnabled(!purging && count == 1);
        btnPurge.setEnabled(!purging && count >= 1);

        // Diff enabled when exactly 2 rows selected with the same type
        boolean canDiff = false;
        if (count == 2) {
            int[] rows = table.getSelectedRows();
            DeletedItemInfo a = model.getItemAt(table.convertRowIndexToModel(rows[0]));
            DeletedItemInfo b = model.getItemAt(table.convertRowIndexToModel(rows[1]));
            canDiff = a.getType().equals(b.getType());
        }
        btnDiff.setEnabled(!purging && canDiff);
    }

    private void showDiff() {
        int[] rows = table.getSelectedRows();
        if (rows.length != 2) return;

        ChannelHistoryServletInterface svc = getServlet();
        if (svc == null) return;

        DeletedItemInfo a = model.getItemAt(table.convertRowIndexToModel(rows[0]));
        DeletedItemInfo b = model.getItemAt(table.convertRowIndexToModel(rows[1]));

        // Assign older/newer by date
        DeletedItemInfo older = a.getDateDeleted() <= b.getDateDeleted() ? a : b;
        DeletedItemInfo newer = a.getDateDeleted() <= b.getDateDeleted() ? b : a;

        try {
            String left;
            String right;
            boolean isChannel = DeletedItemInfo.TYPE_CHANNEL.equals(newer.getType());

            if (isChannel) {
                left = svc.getDeletedChannelContent(older.getId());
                right = svc.getDeletedChannelContent(newer.getId());
            } else {
                left = svc.getDeletedCodeTemplateContent(older.getId());
                right = svc.getDeletedCodeTemplateContent(newer.getId());
            }

            String leftLabel = "Old - " + older.getName() + " (deleted " + DateLabels.format(older.getDateDeleted()) + ")";
            String rightLabel = "New - " + newer.getName() + " (deleted " + DateLabels.format(newer.getDateDeleted()) + ")";
            String title = "Deleted " + newer.getType() + " Diff - " + newer.getName();

            if (isChannel) {
                try {
                    ChannelXmlDecomposer.DecomposeResult leftResult = ChannelXmlDecomposer.decomposeWithNames(left);
                    ChannelXmlDecomposer.DecomposeResult rightResult = ChannelXmlDecomposer.decomposeWithNames(right);
                    DecomposedDiffWindow dw = DecomposedDiffWindow.create(null, title,
                            leftLabel, rightLabel, leftResult, rightResult, left, right);
                    DiffWindow.showOverAdministrator(dw);
                } catch (Exception decompositionEx) {
                    log.warn("Channel decomposition failed, falling back to raw diff: {}", decompositionEx.getMessage(), decompositionEx);
                    DiffWindow dw = DiffWindow.create(title, leftLabel, rightLabel, left, right);
                    DiffWindow.showOverAdministrator(dw);
                }
            } else {
                DiffWindow dw = DiffWindow.create(title, leftLabel, rightLabel, left, right);
                DiffWindow.showOverAdministrator(dw);
            }
        } catch (Exception e) {
            RoleAccess.alertFailure(this, e, UiText.REFUSED_VIEW_SNAPSHOTS);
        }
    }

    private void viewXml() {
        int row = table.getSelectedRow();
        if (row < 0) return;

        ChannelHistoryServletInterface svc = getServlet();
        if (svc == null) return;

        DeletedItemInfo info = model.getItemAt(table.convertRowIndexToModel(row));
        try {
            String xml;
            boolean isChannel = DeletedItemInfo.TYPE_CHANNEL.equals(info.getType());

            if (isChannel) {
                xml = svc.getDeletedChannelContent(info.getId());
            } else {
                xml = svc.getDeletedCodeTemplateContent(info.getId());
            }

            if (xml == null) {
                PlatformUI.MIRTH_FRAME.alertError(this, "No content found for this deleted item.");
                return;
            }

            String label = info.getName() + " (deleted " + DateLabels.format(info.getDateDeleted()) + ")";
            String title = "Deleted " + info.getType() + " - " + info.getName();

            if (isChannel) {
                try {
                    ChannelXmlDecomposer.DecomposeResult result = ChannelXmlDecomposer.decomposeWithNames(xml);
                    DecomposedDiffWindow dw = DecomposedDiffWindow.createViewOnly(null, title, label, result, xml);
                    DiffWindow.showOverAdministrator(dw);
                } catch (Exception decompositionEx) {
                    log.warn("Channel decomposition failed, falling back to raw view: {}", decompositionEx.getMessage(), decompositionEx);
                    DiffWindow dw = DiffWindow.createViewOnly(title, label, xml);
                    DiffWindow.showOverAdministrator(dw);
                }
            } else {
                DiffWindow dw = DiffWindow.createViewOnly(title, label, xml);
                DiffWindow.showOverAdministrator(dw);
            }
        } catch (Exception e) {
            RoleAccess.alertFailure(this, e, UiText.REFUSED_VIEW_SNAPSHOT);
        }
    }

    private void downloadXml() {
        int row = table.getSelectedRow();
        if (row < 0) return;

        ChannelHistoryServletInterface svc = getServlet();
        if (svc == null) return;

        DeletedItemInfo info = model.getItemAt(table.convertRowIndexToModel(row));
        try {
            String xml;
            if (DeletedItemInfo.TYPE_CHANNEL.equals(info.getType())) {
                xml = svc.getDeletedChannelContent(info.getId());
            } else {
                xml = svc.getDeletedCodeTemplateContent(info.getId());
            }

            if (xml == null) {
                PlatformUI.MIRTH_FRAME.alertError(this, "No content found for this deleted item.");
                return;
            }

            // The engine's own export: it asks before overwriting, adds .xml, and encrypts the file when the
            // server's encryption.export setting is on, as an exported channel or code template is.
            PlatformUI.MIRTH_FRAME.exportFile(xml, info.getName(), "XML", "Deleted " + info.getType().toLowerCase(Locale.ROOT) + " snapshot");
        } catch (Exception e) {
            RoleAccess.alertFailure(this, e, UiText.REFUSED_DOWNLOAD_SNAPSHOT);
        }
    }

    private void purge() {
        new DeletedItemPurger(this, this::getServlet, this::refresh, this::setPurging).purge(selectedItems());
    }

    // ========== Table Model ==========

    /** The order of the Name column, by name ignoring case as in the other lists. Set again after every setModel. */
    static void setColumnDecorations(JXTable table) {
        for (int i = 0; i < table.getColumnCount(); i++) {
            TableColumnExt column = table.getColumnExt(i);
            if (column.getModelIndex() == NAME_COLUMN) {
                column.setComparator(ItemLists.NAME_ORDER);
            }
        }
    }

    static class DeletedItemTableModel extends AbstractTableModel {

        private final List<DeletedItemInfo> items;

        DeletedItemTableModel(List<DeletedItemInfo> items) {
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
            DeletedItemInfo info = items.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> info.getType();
                case 1 -> info.getName();
                case 2 -> info.getItemId();
                case 3 -> info.getDeletedBy();
                case 4 -> ListControls.formatTime(info.getDateDeleted());
                default -> throw new IllegalArgumentException("unknown column " + columnIndex);
            };
        }

        DeletedItemInfo getItemAt(int row) {
            return items.get(row);
        }
    }
}
