// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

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
    private final BiConsumer<String, Set<String>> checkChannelsAuthorized;
    private final BiFunction<String, Integer, MirthApiException> refuse;
    private final BooleanSupplier hasChannelRestrictions;
    private final Predicate<String> isChannelRedacted;
    private final BiConsumer<Map<String, String>, Outcome> audit;

    /**
     * @param checkChannelsAuthorized refuses the request (HTTP 403, with a FAILURE event naming the action) if any
     *                                channel is outside the user's restrictions
     * @param refuse                  writes the FAILURE event for an action and the number of items it named, and
     *                                returns the HTTP 403 to throw
     * @param audit                   writes the request's event with its outcome
     */
    PruneEndpoints(HistoryPruner pruner, BiConsumer<String, Set<String>> checkChannelsAuthorized,
            BiFunction<String, Integer, MirthApiException> refuse, BooleanSupplier hasChannelRestrictions,
            Predicate<String> isChannelRedacted, BiConsumer<Map<String, String>, Outcome> audit) {
        this.pruner = pruner;
        this.checkChannelsAuthorized = checkChannelsAuthorized;
        this.refuse = refuse;
        this.hasChannelRestrictions = hasChannelRestrictions;
        this.isChannelRedacted = isChannelRedacted;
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
        checkChannelsAuthorized.accept("Preview a prune of channel history", channelIds);
        try {
            return pruner.previewChannels(orEmpty(channelIds), parsed);
        } catch (Exception e) {
            log.warn("failed to preview a prune of channel history", e);
            throw new ClientException(e);
        }
    }

    PruneResult pruneChannels(Set<String> channelIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        checkChannelsAuthorized.accept("Prune channel history", channelIds);
        try {
            HistoryPruner.Pruned pruned = pruner.pruneChannels(orEmpty(channelIds), parsed);
            audit.accept(HistoryPruner.pruneEvent("Channel history rows pruned", parsed, pruned),
                    HistoryPruner.outcome(pruned.result().getFailed()));
            return pruned.result();
        } catch (Exception e) {
            log.warn("failed to prune channel history", e);
            throw new ClientException(e);
        }
    }

    PruneResult pruneCodeTemplatesPreview(Set<String> codeTemplateIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        try {
            return pruner.previewCodeTemplates(orEmpty(codeTemplateIds), parsed);
        } catch (Exception e) {
            log.warn("failed to preview a prune of code template history", e);
            throw new ClientException(e);
        }
    }

    PruneResult pruneCodeTemplates(Set<String> codeTemplateIds, String rule, int keep, long before) throws ClientException {
        HistoryPruner.Rule parsed = parseRule(rule, keep, before);
        try {
            HistoryPruner.Pruned pruned = pruner.pruneCodeTemplates(orEmpty(codeTemplateIds), parsed);
            audit.accept(HistoryPruner.pruneEvent("Code template history rows pruned", parsed, pruned),
                    HistoryPruner.outcome(pruned.result().getFailed()));
            return pruned.result();
        } catch (Exception e) {
            log.warn("failed to prune code template history", e);
            throw new ClientException(e);
        }
    }

    // ========== Purge several deleted items ==========

    int purgeDeletedChannels(Set<Long> ids) throws ClientException {
        Set<Long> wanted = orEmpty(ids);
        Map<Long, DeletedItemInfo> found;
        try {
            found = pruner.findDeletedChannels(wanted);
        } catch (Exception e) {
            log.warn("failed to look up deleted channel snapshots", e);
            throw new ClientException(e);
        }
        // The whole request is refused if any snapshot is missing or outside the user's restrictions, as for a
        // single purge, so a restricted user can't learn which row numbers exist.
        if (hasChannelRestrictions.getAsBoolean()) {
            for (Long id : wanted) {
                DeletedItemInfo info = found.get(id);
                if (info == null || isChannelRedacted.test(info.getItemId())) {
                    throw refuse.apply("Purge deleted channel snapshots", wanted.size());
                }
            }
        }
        try {
            int purged = pruner.purgeDeletedChannels(wanted);
            audit.accept(HistoryPruner.purgeEvent("Deleted channel snapshots purged", purged, found.values()),
                    Outcome.SUCCESS);
            return purged;
        } catch (Exception e) {
            log.warn("failed to purge deleted channel snapshots", e);
            throw new ClientException(e);
        }
    }

    int purgeDeletedCodeTemplates(Set<Long> ids) throws ClientException {
        try {
            Set<Long> wanted = orEmpty(ids);
            Map<Long, DeletedItemInfo> found = pruner.findDeletedCodeTemplates(wanted);
            int purged = pruner.purgeDeletedCodeTemplates(wanted);
            audit.accept(HistoryPruner.purgeEvent("Deleted code template snapshots purged", purged, found.values()),
                    Outcome.SUCCESS);
            return purged;
        } catch (Exception e) {
            log.warn("failed to purge deleted code template snapshots", e);
            throw new ClientException(e);
        }
    }
}
