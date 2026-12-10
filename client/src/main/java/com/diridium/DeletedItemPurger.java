// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.Component;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.ui.PlatformUI;

/**
 * The Deleted Items sub-tab's Purge action. One selected snapshot is purged as before, by its own endpoint and
 * with its name in the question. Several are purged with one request per type, off the UI thread.
 */
class DeletedItemPurger {

    private static final Logger log = LoggerFactory.getLogger(DeletedItemPurger.class);

    private final Component parent;
    private final Supplier<ChannelHistoryServletInterface> servlet;
    private final Runnable refresh;
    private final Consumer<Boolean> busy;

    /**
     * @param parent  the component dialogs open over
     * @param servlet the servlet to call, or null when it can't be had
     * @param refresh reloads the list after a purge
     * @param busy    told true when a purge request starts and false when it ends, so the panel can disable the
     *                actions on the selection meanwhile
     */
    DeletedItemPurger(Component parent, Supplier<ChannelHistoryServletInterface> servlet, Runnable refresh,
            Consumer<Boolean> busy) {
        this.parent = parent;
        this.servlet = servlet;
        this.refresh = refresh;
        this.busy = busy;
    }

    static String confirmOne(String name) {
        return "Permanently delete the snapshot for \"" + name + "\"?\nThis action cannot be undone.";
    }

    static String confirmMany(int count) {
        return "Permanently delete " + count + " snapshots? This cannot be undone.";
    }

    static String partlyPurged(int purged, int requested) {
        return purged + " of " + requested + " snapshots purged. The others were already purged.";
    }

    /** What one type's purge request came to: how many snapshots it asked for and purged, or why it failed. */
    record TypeOutcome(String label, String kind, int requested, int purged, String failure) {
    }

    /**
     * The message for a purge of several snapshots, or null when every requested snapshot was purged. A type whose
     * request failed adds "Channels: You are not authorized." after what the other type purged.
     */
    static String manyMessage(List<TypeOutcome> outcomes) {
        List<String> parts = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        int requested = 0;
        int purged = 0;
        for (TypeOutcome outcome : outcomes) {
            requested += outcome.requested();
            purged += outcome.purged();
            if (outcome.failure() != null) {
                failures.add(SnapshotPlan.requestFailure(outcome.label(), outcome.failure()));
            } else if (outcome.requested() > 0) {
                String snapshots = outcome.kind() + (outcome.requested() == 1 ? " snapshot" : " snapshots");
                parts.add(outcome.purged() == outcome.requested()
                        ? outcome.purged() + " " + snapshots + " purged."
                        : outcome.purged() + " of " + outcome.requested() + " " + snapshots
                                + " purged. The others were already purged.");
            }
        }
        if (failures.isEmpty()) {
            return purged < requested ? partlyPurged(purged, requested) : null;
        }
        for (String failure : failures) {
            parts.add(sentence(failure));
        }
        return String.join(" ", parts);
    }

    /** The text with a full stop at the end if it has no closing punctuation, so the parts read as sentences. */
    static String sentence(String text) {
        return text.endsWith(".") || text.endsWith("!") || text.endsWith("?") ? text : text + ".";
    }

    /** The database row IDs of the selected snapshots of one type. */
    static Set<Long> idsOfType(List<DeletedItemInfo> items, String type) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DeletedItemInfo info : items) {
            if (type.equals(info.getType())) {
                ids.add(info.getId());
            }
        }
        return ids;
    }

    void purge(List<DeletedItemInfo> selected) {
        if (selected.isEmpty()) {
            return;
        }
        if (selected.size() == 1) {
            purgeOne(selected.get(0));
        } else {
            purgeMany(selected);
        }
    }

    private void purgeOne(DeletedItemInfo info) {
        int confirm = JOptionPane.showConfirmDialog(parent, confirmOne(info.getName()),
                "Confirm Purge",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (confirm != JOptionPane.YES_OPTION) return;

        ChannelHistoryServletInterface svc = servlet.get();
        if (svc == null) return;

        try {
            boolean purged = DeletedItemInfo.TYPE_CHANNEL.equals(info.getType())
                    ? svc.purgeDeletedChannel(info.getId())
                    : svc.purgeDeletedCodeTemplate(info.getId());
            if (!purged) {
                // Nothing was purged: someone else purged it first.
                PlatformUI.MIRTH_FRAME.alertInformation(parent, "The snapshot for \"" + info.getName() + "\" was already purged.");
            }
            refresh.run();
        } catch (Exception e) {
            RoleAccess.alertFailure(parent, e, "You don't have permission to purge this snapshot.");
        }
    }

    private void purgeMany(List<DeletedItemInfo> selected) {
        int confirm = JOptionPane.showConfirmDialog(parent, confirmMany(selected.size()),
                "Confirm Purge",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

        if (confirm != JOptionPane.YES_OPTION) return;

        ChannelHistoryServletInterface svc = servlet.get();
        if (svc == null) return;

        Set<Long> channelIds = idsOfType(selected, DeletedItemInfo.TYPE_CHANNEL);
        Set<Long> codeTemplateIds = idsOfType(selected, DeletedItemInfo.TYPE_CODE_TEMPLATE);

        // One request per type, off the UI thread. A type whose request fails is reported beside the other's result.
        busy.accept(true);
        new SwingWorker<List<TypeOutcome>, Void>() {
            @Override
            protected List<TypeOutcome> doInBackground() {
                List<TypeOutcome> outcomes = new ArrayList<>();
                outcomes.add(purgeType("Channels", "channel", channelIds,
                        () -> svc.purgeDeletedChannels(channelIds)));
                outcomes.add(purgeType("Code templates", "code template", codeTemplateIds,
                        () -> svc.purgeDeletedCodeTemplates(codeTemplateIds)));
                return outcomes;
            }

            @Override
            protected void done() {
                busy.accept(false);
                try {
                    List<TypeOutcome> outcomes = get();
                    String message = manyMessage(outcomes); // null when every requested snapshot was purged
                    if (message != null && outcomes.stream().anyMatch(o -> o.failure() != null)) {
                        PlatformUI.MIRTH_FRAME.alertWarning(parent, message);
                    } else if (message != null) {
                        PlatformUI.MIRTH_FRAME.alertInformation(parent, message);
                    }
                } catch (Exception e) {
                    log.error("Purge request failed", e);
                    PlatformUI.MIRTH_FRAME.alertThrowable(PlatformUI.MIRTH_FRAME, e);
                }
                refresh.run();
            }
        }.execute();
    }

    private interface PurgeCall {
        int purge() throws Exception;
    }

    private static TypeOutcome purgeType(String label, String kind, Set<Long> ids, PurgeCall call) {
        if (ids.isEmpty()) {
            return new TypeOutcome(label, kind, 0, 0, null);
        }
        try {
            return new TypeOutcome(label, kind, ids.size(), call.purge(), null);
        } catch (Exception e) {
            log.error("Purge request failed", e);
            return new TypeOutcome(label, kind, ids.size(), 0, HistoryItemListPanel.describe(e));
        }
    }
}
