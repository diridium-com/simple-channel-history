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
 * and Prune sub-tabs. The settings tab loads once and hands the result to both. Call it off the UI thread, after
 * making the role checks on the UI thread.
 */
final class HistoryItemLoader {

    private static final Logger log = LoggerFactory.getLogger(HistoryItemLoader.class);

    private HistoryItemLoader() {
    }

    /** The items, and a line for each list that could not be loaded. */
    record Loaded(List<HistoryItemInfo> items, List<String> failures) {
    }

    /**
     * @param loadChannels      whether the role may see the channels; {@link RoleAccess#allows} asks the Administrator's
     *                          authorization controller, so the caller asks it on the UI thread
     * @param loadCodeTemplates the same for the code templates
     */
    static Loaded load(boolean loadChannels, boolean loadCodeTemplates) {
        // A list that fails to load is said so on the panel, rather than shown as an empty list. A list the
        // user's role doesn't cover isn't requested at all.
        List<HistoryItemInfo> all = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        if (!loadChannels && !loadCodeTemplates) {
            failures.add(UiText.NO_LIST_PERMISSION);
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
                failures.add(UiText.listLoadFailure("Channels", UiText.describe(e)));
            }
        }
        if (loadCodeTemplates) {
            try {
                all.addAll(svc.getCodeTemplateSnapshotList());
            } catch (Exception e) {
                log.error("Failed to load code templates for snapshots", e);
                failures.add(UiText.listLoadFailure("Code templates", UiText.describe(e)));
            }
        }
        all.sort((a, b) -> ItemLists.compareTypeThenName(a.getType(), a.getName(), b.getType(), b.getName()));
        return new Loaded(all, failures);
    }
}
