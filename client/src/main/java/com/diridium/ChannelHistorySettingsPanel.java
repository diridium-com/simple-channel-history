// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.ui.AbstractSettingsPanel;

/**
 * The "Channel History" settings tab. It holds the Deleted Items, Snapshots and Prune sub-tabs, each shown only when the
 * user's role can use it. Which ones to show is decided on every refresh, as Deleted Items decides which lists to
 * load, rather than when the Administrator builds the tab.
 */
public class ChannelHistorySettingsPanel extends AbstractSettingsPanel {

    private static final Logger log = LoggerFactory.getLogger(ChannelHistorySettingsPanel.class);

    private static final String DELETED_ITEMS = "Deleted Items";
    private static final String SNAPSHOTS = "Snapshots";
    private static final String PRUNE = "Prune";

    static final String NO_ACCESS = "Your role has no access to the channel history settings.";

    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel noAccess = new JLabel(NO_ACCESS);
    private DeletedItemsPanel deletedItems;
    private SnapshotsPanel snapshots;
    private PrunePanel prune;
    // Counts the list loads started, so a load that finishes after a newer one started is dropped.
    private int listGeneration;
    // True while a snapshot, a prune or a purge runs: the other sub-tabs can't be selected.
    private boolean locked;

    public ChannelHistorySettingsPanel(String tabName) {
        super(tabName);
        setLayout(new BorderLayout());
        noAccess.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    }

    @Override
    public void doRefresh() {
        // The Administrator refreshes the first settings tab from a background thread when Settings opens; the
        // sub-tabs are Swing components, so the work happens on the UI thread.
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::doRefresh);
            return;
        }
        // A reload clears the selection and replaces the list, so a refresh while a snapshot, a prune or a purge
        // runs is skipped; the run reloads the lists itself when it ends.
        if (locked) {
            return;
        }
        boolean showDeletedItems = RoleAccess.allows(ChannelHistoryTasks.VIEW_DELETED_CHANNELS)
                || RoleAccess.allows(ChannelHistoryTasks.VIEW_DELETED_CODE_TEMPLATES);
        boolean showSnapshots = RoleAccess.allows(ChannelHistoryTasks.SNAPSHOT_CHANNELS)
                || RoleAccess.allows(ChannelHistoryTasks.SNAPSHOT_CODE_TEMPLATES);
        // The lists inside the Prune sub-tab are the Snapshots lists: a role without the rights to see either list
        // gets the sub-tab with a message saying so.
        boolean showPrune = RoleAccess.allows(ChannelHistoryTasks.PRUNE_HISTORY);

        if (showDeletedItems && deletedItems == null) {
            deletedItems = new DeletedItemsPanel(this::setLocked);
        }
        if (showSnapshots && snapshots == null) {
            snapshots = new SnapshotsPanel(this::reloadLists, this::setLocked);
        }
        if (showPrune && prune == null) {
            prune = new PrunePanel(this::reloadLists, this::setLocked);
        }
        showTabs(showDeletedItems ? deletedItems : null, showSnapshots ? snapshots : null, showPrune ? prune : null);

        if (showDeletedItems) {
            deletedItems.refresh();
        }
        if (showPrune) {
            prune.resetDefaultDate();
        }
        if (showSnapshots || showPrune) {
            reloadLists();
        }
    }

    /**
     * Loads the channels and code templates once and gives the same data to the Snapshots and Prune lists. A run on
     * either sub-tab calls this when it finishes, so both show fresh "Last history row" dates.
     */
    private void reloadLists() {
        int mine = ++listGeneration;
        // The authorization controller is asked here, on the UI thread, not in the worker.
        boolean loadChannels = RoleAccess.allows(ChannelHistoryTasks.SNAPSHOT_CHANNELS);
        boolean loadCodeTemplates = RoleAccess.allows(ChannelHistoryTasks.SNAPSHOT_CODE_TEMPLATES);
        new SwingWorker<HistoryItemLoader.Loaded, Void>() {
            @Override
            protected HistoryItemLoader.Loaded doInBackground() {
                return HistoryItemLoader.load(loadChannels, loadCodeTemplates);
            }

            @Override
            protected void done() {
                if (mine != listGeneration) {
                    return;
                }
                HistoryItemLoader.Loaded loaded;
                try {
                    loaded = get();
                } catch (Exception e) {
                    log.error("Failed to load the Snapshots and Prune lists", e);
                    loaded = new HistoryItemLoader.Loaded(List.of(),
                            List.of(UiText.listLoadFailure("Channels and code templates", UiText.describe(e))));
                }
                if (snapshots != null) {
                    snapshots.setData(loaded);
                }
                if (prune != null) {
                    prune.setData(loaded);
                }
            }
        }.execute();
    }

    /** Shows the given sub-tabs (null for one the role can't use), keeping the selected one where it still shows. */
    private void showTabs(DeletedItemsPanel deleted, SnapshotsPanel snapshot, PrunePanel prunePanel) {
        Component selected = tabs.getSelectedComponent();
        tabs.removeAll();
        if (deleted != null) {
            tabs.addTab(DELETED_ITEMS, deleted);
        }
        if (snapshot != null) {
            tabs.addTab(SNAPSHOTS, snapshot);
        }
        if (prunePanel != null) {
            tabs.addTab(PRUNE, prunePanel);
        }
        if (selected != null && tabs.indexOfComponent(selected) >= 0) {
            tabs.setSelectedComponent(selected);
        }
        applyLock();

        removeAll();
        add(tabs.getTabCount() > 0 ? tabs : noAccess, tabs.getTabCount() > 0 ? BorderLayout.CENTER : BorderLayout.NORTH);
        revalidate();
        repaint();
    }

    /** Locks the sub-tabs other than the selected one while a request runs, and unlocks them when it ends. */
    private void setLocked(boolean locked) {
        this.locked = locked;
        applyLock();
    }

    private void applyLock() {
        int selected = tabs.getSelectedIndex();
        for (int i = 0; i < tabs.getTabCount(); i++) {
            tabs.setEnabledAt(i, !locked || i == selected);
        }
    }

    @Override
    public boolean doSave() {
        // Nothing to save: the sub-tabs act immediately.
        return true;
    }
}
