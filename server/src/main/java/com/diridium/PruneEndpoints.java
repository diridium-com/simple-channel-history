// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.Response.Status;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.core.ClientException;
import com.mirth.connect.client.core.api.MirthApiException;
import com.mirth.connect.model.ServerEvent.Outcome;

/**
 * The servlet's prune and multi-purge endpoints: the request checks (the rule, the user's channel restrictions),
 * the call to {@link HistoryPruner} and the event. The servlet hands in what only it can do, since the user and
 * the restrictions come from the engine's servlet base class.
 */
class PruneEndpoints {

    private static final Logger log = LoggerFactory.getLogger(PruneEndpoints.class);

    private final HistoryPruner pruner;
    private final ChannelRefusals refusals;
    private final BiConsumer<Map<String, String>, Outcome> audit;

    /**
     * @param audit writes the request's event with its outcome; it never throws (see {@link Events}), and each
     *        request calls it once its work is done
     */
    PruneEndpoints(HistoryPruner pruner, ChannelRefusals refusals, BiConsumer<Map<String, String>, Outcome> audit) {
        this.pruner = pruner;
        this.refusals = refusals;
        this.audit = audit;
    }

    private static <T> Set<T> orEmpty(Set<T> ids) {
        return ids != null ? ids : Collections.emptySet();
    }

    private static HistoryPruner.Rule parseRule(String rule, int keep, long before) {
        try {
            return HistoryPruner.Rule.parse(rule, keep, before);
        } catch (IllegalArgumentException e) {
            throw new MirthApiException(Response.status(Status.BAD_REQUEST).type(MediaType.TEXT_PLAIN)
                    .entity(e.getMessage()).build());
        }
    }

    // ========== Prune ==========
    // The restriction check comes before any lookup. A preview writes no event.

    PruneResult pruneChannelsPreview(Set<String> channelIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        refusals.checkChannels("Preview a prune of channel history", channelIds);
        try {
            return pruner.previewChannels(orEmpty(channelIds), parsed);
        } catch (Exception e) {
            log.error("failed to preview a prune of channel history", e);
            throw new ClientException(e);
        }
    }

    PruneResult pruneChannels(Set<String> channelIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        refusals.checkChannels("Prune channel history", channelIds);
        HistoryPruner.Pruned pruned;
        try {
            pruned = pruner.pruneChannels(orEmpty(channelIds), parsed);
        } catch (Exception e) {
            log.error("failed to prune channel history", e);
            throw new ClientException(e);
        }
        audit.accept(HistoryPruner.pruneEvent("Channel history rows pruned", parsed, pruned),
                HistoryPruner.outcome(pruned.result().getFailed()));
        return pruned.result();
    }

    PruneResult pruneCodeTemplatesPreview(Set<String> codeTemplateIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        try {
            return pruner.previewCodeTemplates(orEmpty(codeTemplateIds), parsed);
        } catch (Exception e) {
            log.error("failed to preview a prune of code template history", e);
            throw new ClientException(e);
        }
    }

    PruneResult pruneCodeTemplates(Set<String> codeTemplateIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        HistoryPruner.Pruned pruned;
        try {
            pruned = pruner.pruneCodeTemplates(orEmpty(codeTemplateIds), parsed);
        } catch (Exception e) {
            log.error("failed to prune code template history", e);
            throw new ClientException(e);
        }
        audit.accept(HistoryPruner.pruneEvent("Code template history rows pruned", parsed, pruned),
                HistoryPruner.outcome(pruned.result().getFailed()));
        return pruned.result();
    }

    // ========== Purge several deleted items ==========

    int purgeDeletedChannels(Set<Long> ids) throws ClientException {
        synchronized (HistoryPruner.PURGE_LOCK) {
            return purgeChannels(orEmpty(ids));
        }
    }

    private int purgeChannels(Set<Long> wanted) throws ClientException {
        Map<Long, DeletedItemInfo> found = Lookups.orReport(() -> pruner.findDeletedChannels(wanted),
                "deleted channel snapshots");
        // The whole request is refused if any snapshot is missing or outside the user's restrictions, as for a
        // single purge, so a restricted user can't learn which row numbers exist.
        if (refusals.restricted()) {
            for (Long id : wanted) {
                DeletedItemInfo info = found.get(id);
                if (info == null || refusals.outside(info.getItemId())) {
                    throw refusals.refuse("Purge deleted channel snapshots", wanted.size());
                }
            }
        }
        int purged;
        try {
            purged = pruner.purgeDeletedChannels(wanted);
        } catch (Exception e) {
            log.error("failed to purge deleted channel snapshots", e);
            throw new ClientException(e);
        }
        audit.accept(HistoryPruner.purgeEvent("Deleted channel snapshots purged", purged, found.values()), Outcome.SUCCESS);
        return purged;
    }

    int purgeDeletedCodeTemplates(Set<Long> ids) throws ClientException {
        synchronized (HistoryPruner.PURGE_LOCK) {
            return purgeCodeTemplates(orEmpty(ids));
        }
    }

    private int purgeCodeTemplates(Set<Long> wanted) throws ClientException {
        Map<Long, DeletedItemInfo> found = Lookups.orReport(() -> pruner.findDeletedCodeTemplates(wanted),
                "deleted code template snapshots");
        int purged;
        try {
            purged = pruner.purgeDeletedCodeTemplates(wanted);
        } catch (Exception e) {
            log.error("failed to purge deleted code template snapshots", e);
            throw new ClientException(e);
        }
        audit.accept(HistoryPruner.purgeEvent("Deleted code template snapshots purged", purged, found.values()),
                Outcome.SUCCESS);
        return purged;
    }
}
