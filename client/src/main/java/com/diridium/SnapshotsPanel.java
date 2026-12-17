// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.SwingWorker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.ui.PlatformUI;

/**
 * The Channel History settings tab's Snapshots sub-tab: the current channels and code templates with the date of
 * each one's newest history row, and a Snapshot button that writes a history row for the selected items as they
 * are now. Unchanged items are skipped unless "Include unchanged items" is ticked.
 */
public class SnapshotsPanel extends JPanel {

    private static final Logger log = LoggerFactory.getLogger(SnapshotsPanel.class);

    private final HistoryItemListPanel list;
    private final Runnable reloadLists;
    private JCheckBox chkIncludeUnchanged;
    private JButton btnSnapshot;

    /**
     * @param reloadLists asks the settings tab to reload the lists of both the Snapshots and the Prune sub-tab
     * @param busy        told true when a snapshot request starts and false when it ends
     */
    public SnapshotsPanel(Runnable reloadLists, Consumer<Boolean> busy) {
        this.reloadLists = reloadLists;
        setLayout(new BorderLayout());
        list = new HistoryItemListPanel(UiText.SNAPSHOTS_DESCRIPTION, this::updateButtonStates, busy);

        chkIncludeUnchanged = new JCheckBox("Include unchanged items");
        chkIncludeUnchanged.setToolTipText("Also write a row for items that haven't changed since their newest history row.");
        list.addToToolbar(chkIncludeUnchanged);

        btnSnapshot = new JButton("Snapshot");
        btnSnapshot.setToolTipText("Write a history row for each selected item as it is now.");
        btnSnapshot.setEnabled(false);
        btnSnapshot.addActionListener(e -> snapshot());
        list.addToToolbar(btnSnapshot);

        add(list, BorderLayout.CENTER);
    }

    /** Shows freshly loaded channels and code templates. */
    void setData(HistoryItemLoader.Loaded loaded) {
        list.setData(loaded);
    }

    private void updateButtonStates() {
        // The list may call this before the constructor has added the controls below it.
        if (btnSnapshot == null) {
            return;
        }
        chkIncludeUnchanged.setEnabled(!list.isRunning());
        btnSnapshot.setEnabled(!list.isRunning() && list.getSelectedCount() > 0);
    }

    private void snapshot() {
        ChannelHistoryServletInterface svc = list.getServlet();
        if (svc == null) {
            return;
        }
        List<HistoryItemInfo> selected = list.getSelectedItems();
        List<String> channelIds = ItemLists.idsOfType(selected, DeletedItemInfo.TYPE_CHANNEL);
        List<String> codeTemplateIds = ItemLists.idsOfType(selected, DeletedItemInfo.TYPE_CODE_TEMPLATE);
        boolean includeUnchanged = chkIncludeUnchanged.isSelected();
        list.setRunning(true, UiText.progress("Snapshotting", channelIds.size() + codeTemplateIds.size()));

        // One request per type: the server copies in the database, and splits a long list itself.
        new SwingWorker<SnapshotResult, Void>() {
            @Override
            protected SnapshotResult doInBackground() {
                SnapshotResult result = new SnapshotResult();
                if (!channelIds.isEmpty()) {
                    send(result, channelIds, true);
                }
                if (!codeTemplateIds.isEmpty()) {
                    send(result, codeTemplateIds, false);
                }
                return result;
            }

            /** A request that fails as a whole adds one failure line for the request. */
            private void send(SnapshotResult result, List<String> ids, boolean channels) {
                try {
                    SnapshotResult response = channels ? svc.snapshotChannels(new LinkedHashSet<>(ids), includeUnchanged)
                            : svc.snapshotCodeTemplates(new LinkedHashSet<>(ids), includeUnchanged);
                    // The server names a failed item by its ID: a channel's from the channels, not the templates.
                    response.setFailed(ItemLists.failuresNamed(response.getFailed(), selected,
                            channels ? DeletedItemInfo.TYPE_CHANNEL : DeletedItemInfo.TYPE_CODE_TEMPLATE));
                    result.add(response);
                } catch (Exception e) {
                    log.error("Snapshot request failed", e);
                    result.getFailed().add(UiText.requestFailure(channels ? "Channels" : "Code templates",
                            UiText.describe(e)));
                }
            }

            @Override
            protected void done() {
                list.setRunning(false, null);
                try {
                    SnapshotResult result = get();
                    ResultDialog.show(SnapshotsPanel.this, SnapshotPlan.summary(result, includeUnchanged),
                            result.getFailed());
                } catch (Exception e) {
                    PlatformUI.MIRTH_FRAME.alertThrowable(PlatformUI.MIRTH_FRAME, e);
                }
                reloadLists.run();
            }
        }.execute();
    }
}
