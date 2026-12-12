// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.core.ClientException;
import com.mirth.connect.model.ServerEvent.Outcome;

/**
 * The servlet's Snapshots endpoints: the lists, the user's channel restrictions, the call to
 * {@link HistorySnapshots} and the event. The servlet hands in what only it can do, since the user and the
 * restrictions come from the engine's servlet base class.
 */
class SnapshotEndpoints {

    private static final Logger log = LoggerFactory.getLogger(SnapshotEndpoints.class);

    private final HistorySnapshots snapshots;
    private final BiConsumer<String, Set<String>> checkChannelsAuthorized;
    private final BooleanSupplier hasChannelRestrictions;
    private final Predicate<String> isChannelRedacted;
    private final Supplier<Integer> userId;
    private final BiConsumer<Map<String, String>, Outcome> audit;

    /** @param audit writes the request's event with its outcome */
    SnapshotEndpoints(HistorySnapshots snapshots, BiConsumer<String, Set<String>> checkChannelsAuthorized,
            BooleanSupplier hasChannelRestrictions, Predicate<String> isChannelRedacted, Supplier<Integer> userId,
            BiConsumer<Map<String, String>, Outcome> audit) {
        this.snapshots = snapshots;
        this.checkChannelsAuthorized = checkChannelsAuthorized;
        this.hasChannelRestrictions = hasChannelRestrictions;
        this.isChannelRedacted = isChannelRedacted;
        this.userId = userId;
        this.audit = audit;
    }

    List<HistoryItemInfo> getChannelSnapshotList() throws ClientException {
        try {
            boolean restricted = hasChannelRestrictions.getAsBoolean();
            return snapshots.listChannels(id -> !restricted || !isChannelRedacted.test(id));
        } catch (Exception e) {
            log.warn("failed to list channels for snapshots", e);
            throw new ClientException(e);
        }
    }

    SnapshotResult snapshotChannels(Set<String> channelIds, boolean includeUnchanged) throws ClientException {
        checkChannelsAuthorized.accept("Snapshot channels", channelIds);
        try {
            List<String> written = new ArrayList<>();
            SnapshotResult result = snapshots.snapshotChannels(channelIds != null ? channelIds : Collections.emptySet(),
                    includeUnchanged, userId.get(), written);
            audit.accept(snapshotEvent("Channels snapshotted", includeUnchanged, result, written),
                    HistoryPruner.outcome(result.getFailed()));
            return result;
        } catch (Exception e) {
            log.warn("failed to snapshot channels", e);
            throw new ClientException(e);
        }
    }

    List<HistoryItemInfo> getCodeTemplateSnapshotList() throws ClientException {
        try {
            return snapshots.listCodeTemplates();
        } catch (Exception e) {
            log.warn("failed to list code templates for snapshots", e);
            throw new ClientException(e);
        }
    }

    SnapshotResult snapshotCodeTemplates(Set<String> codeTemplateIds, boolean includeUnchanged) throws ClientException {
        try {
            List<String> written = new ArrayList<>();
            SnapshotResult result = snapshots.snapshotCodeTemplates(codeTemplateIds != null ? codeTemplateIds : Collections.emptySet(),
                    includeUnchanged, userId.get(), written);
            audit.accept(snapshotEvent("Code templates snapshotted", includeUnchanged, result, written),
                    HistoryPruner.outcome(result.getFailed()));
            return result;
        } catch (Exception e) {
            log.warn("failed to snapshot code templates", e);
            throw new ClientException(e);
        }
    }

    /**
     * One event per snapshot request: the counts, and the names of the items a row was written for. The snapshot
     * operations aren't auditable (see ChannelHistoryServletInterface), so this is the request's only event.
     */
    static Map<String, String> snapshotEvent(String countLabel, boolean includeUnchanged, SnapshotResult result,
            List<String> written) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put(countLabel, String.valueOf(result.getSnapshotted()));
        attributes.put("Include unchanged items", String.valueOf(includeUnchanged));
        attributes.put("Skipped as unchanged", String.valueOf(result.getUnchanged()));
        attributes.put("Failed", String.valueOf(result.getFailed().size()));
        if (!written.isEmpty()) {
            attributes.put("Snapshotted", String.join(", ", written));
        }
        return attributes;
    }
}
