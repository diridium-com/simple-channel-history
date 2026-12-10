// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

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

    /** @param reloadLists asks the settings tab to reload the lists of both the Snapshots and the Prune sub-tab */
    public SnapshotsPanel(Runnable reloadLists) {
        this.reloadLists = reloadLists;
        setLayout(new BorderLayout());
        list = new HistoryItemListPanel(this::updateButtonStates);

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

    /** True while a snapshot request runs. */
    boolean isRunning() {
        return list.isRunning();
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
        List<String> channelIds = SnapshotPlan.idsOfType(selected, DeletedItemInfo.TYPE_CHANNEL);
        List<String> codeTemplateIds = SnapshotPlan.idsOfType(selected, DeletedItemInfo.TYPE_CODE_TEMPLATE);
        Map<String, String> nameById = SnapshotPlan.namesById(selected);
        boolean includeUnchanged = chkIncludeUnchanged.isSelected();
        list.setRunning(true, SnapshotPlan.progress("Snapshotting", channelIds.size() + codeTemplateIds.size()));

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
                    result.add(channels ? svc.snapshotChannels(new LinkedHashSet<>(ids), includeUnchanged)
                            : svc.snapshotCodeTemplates(new LinkedHashSet<>(ids), includeUnchanged));
                } catch (Exception e) {
                    log.error("Snapshot request failed", e);
                    result.getFailed().add(SnapshotPlan.requestFailure(channels ? "Channels" : "Code templates",
                            HistoryItemListPanel.describe(e)));
                }
            }

            @Override
            protected void done() {
                list.setRunning(false, null);
                try {
                    SnapshotResult result = get();
                    ResultDialog.show(SnapshotsPanel.this, SnapshotPlan.summary(result, includeUnchanged),
                            SnapshotPlan.failures(result.getFailed(), nameById));
                } catch (Exception e) {
                    PlatformUI.MIRTH_FRAME.alertThrowable(PlatformUI.MIRTH_FRAME, e);
                }
                reloadLists.run();
            }
        }.execute();
    }
}
