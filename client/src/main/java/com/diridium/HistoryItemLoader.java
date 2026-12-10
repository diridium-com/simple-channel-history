// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.ui.PlatformUI;

/**
 * Loads the current channels and code templates, with the date of each one's newest history row, for the Snapshots
 * and Prune sub-tabs. The settings tab loads once and hands the result to both. Call it off the UI thread.
 */
final class HistoryItemLoader {

    private static final Logger log = LoggerFactory.getLogger(HistoryItemLoader.class);

    private HistoryItemLoader() {
    }

    /** The items, and a line for each list that could not be loaded. */
    record Loaded(List<HistoryItemInfo> items, List<String> failures) {
    }

    static Loaded load() {
        // A list that fails to load is said so on the panel, rather than shown as an empty list. A list the
        // user's role doesn't cover isn't requested at all.
        List<HistoryItemInfo> all = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        boolean loadChannels = RoleAccess.allows(ChannelHistoryTasks.SNAPSHOT_CHANNELS);
        boolean loadCodeTemplates = RoleAccess.allows(ChannelHistoryTasks.SNAPSHOT_CODE_TEMPLATES);
        if (!loadChannels && !loadCodeTemplates) {
            failures.add("You don't have permission to see channels or code templates.");
            return new Loaded(all, failures);
        }
        ChannelHistoryServletInterface svc;
        try {
            svc = PlatformUI.MIRTH_FRAME.mirthClient.getServlet(ChannelHistoryServletInterface.class);
        } catch (Exception e) {
            log.error("Failed to get servlet", e);
            failures.add("Channels and code templates could not be loaded.");
            return new Loaded(all, failures);
        }
        if (loadChannels) {
            try {
                all.addAll(svc.getChannelSnapshotList());
            } catch (Exception e) {
                log.error("Failed to load channels for snapshots", e);
                failures.add("Channels could not be loaded: " + HistoryItemListPanel.describe(e));
            }
        }
        if (loadCodeTemplates) {
            try {
                all.addAll(svc.getCodeTemplateSnapshotList());
            } catch (Exception e) {
                log.error("Failed to load code templates for snapshots", e);
                failures.add("Code templates could not be loaded: " + HistoryItemListPanel.describe(e));
            }
        }
        all.sort((a, b) -> {
            int byType = a.getType().compareTo(b.getType());
            return byType != 0 ? byType : String.CASE_INSENSITIVE_ORDER.compare(a.getName(), b.getName());
        });
        return new Loaded(all, failures);
    }
}
