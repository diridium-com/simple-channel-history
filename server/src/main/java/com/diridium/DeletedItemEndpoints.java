// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.ws.rs.core.Response.Status;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.core.ClientException;
import com.mirth.connect.client.core.api.MirthApiException;

/**
 * The servlet's Deleted Items endpoints for one snapshot at a time: the lists, the content and the purge. A deleted
 * channel's snapshot is addressed by its row number, so the engine's @CheckAuthorizedChannelId can't see which
 * channel it belongs to; these endpoints apply the user's channel restrictions themselves (an authorization plugin
 * such as rbac sets them). The purges of several snapshots are in PruneEndpoints.
 */
class DeletedItemEndpoints {

    private static final Logger log = LoggerFactory.getLogger(DeletedItemEndpoints.class);

    private final DeletedItemStore store;
    private final ChannelRefusals refusals;
    private final Consumer<Map<String, String>> audit;

    /** @param audit writes a purge's SUCCESS event, once the purge is done; it never throws (see {@link Events}) */
    DeletedItemEndpoints(DeletedItemStore store, ChannelRefusals refusals, Consumer<Map<String, String>> audit) {
        this.store = store;
        this.refusals = refusals;
        this.audit = audit;
    }

    /**
     * Refuses a restricted user a snapshot of a channel outside their restrictions. A snapshot that can't be found
     * is refused too, so a restricted user can't learn which row numbers exist.
     */
    private void checkAllowed(DeletedItemInfo info) {
        if (info == null || refusals.outside(info.getItemId())) {
            throw new MirthApiException(Status.FORBIDDEN);
        }
    }

    private DeletedItemInfo channelInfo(long id) throws ClientException {
        return Lookups.orReport(() -> store.getDeletedChannelInfo(id), "deleted channel id " + id);
    }

    private DeletedItemInfo codeTemplateInfo(long id) throws ClientException {
        return Lookups.orReport(() -> store.getDeletedCodeTemplateInfo(id), "deleted code template id " + id);
    }

    List<DeletedItemInfo> getDeletedChannels() throws ClientException {
        try {
            List<DeletedItemInfo> items = store.getDeletedChannels();
            if (refusals.restricted()) {
                items.removeIf(item -> refusals.outside(item.getItemId()));
            }
            return items;
        } catch (Exception e) {
            log.error("failed to get deleted channels", e);
            throw new ClientException(e);
        }
    }

    /** Unrestricted users skip the lookup. */
    String getDeletedChannelContent(long id) throws ClientException {
        if (refusals.restricted()) {
            checkAllowed(channelInfo(id));
        }
        try {
            return store.getDeletedChannelContent(id);
        } catch (Exception e) {
            log.error("failed to get deleted channel content for id {}", id, e);
            throw new ClientException(e);
        }
    }

    /** @return false when there was nothing to purge: the snapshot was already gone */
    boolean purgeDeletedChannel(long id) throws ClientException {
        synchronized (HistoryPruner.PURGE_LOCK) {
            DeletedItemInfo info = channelInfo(id);
            if (refusals.restricted()) {
                checkAllowed(info);
            }
            try {
                if (info == null || store.purgeDeletedChannel(id) == 0) {
                    return false;
                }
            } catch (Exception e) {
                log.error("failed to purge deleted channel id {}", id, e);
                throw new ClientException(e);
            }
            Map<String, String> attributes = new LinkedHashMap<>();
            attributes.put("channel", "Channel[id=" + info.getItemId() + ",name=" + info.getName() + "]");
            audit.accept(attributes);
            return true;
        }
    }

    List<DeletedItemInfo> getDeletedCodeTemplates() throws ClientException {
        try {
            return store.getDeletedCodeTemplates();
        } catch (Exception e) {
            log.error("failed to get deleted code templates", e);
            throw new ClientException(e);
        }
    }

    String getDeletedCodeTemplateContent(long id) throws ClientException {
        try {
            return store.getDeletedCodeTemplateContent(id);
        } catch (Exception e) {
            log.error("failed to get deleted code template content for id {}", id, e);
            throw new ClientException(e);
        }
    }

    /** @return false when there was nothing to purge: the snapshot was already gone */
    boolean purgeDeletedCodeTemplate(long id) throws ClientException {
        synchronized (HistoryPruner.PURGE_LOCK) {
            DeletedItemInfo info = codeTemplateInfo(id);
            try {
                if (info == null || store.purgeDeletedCodeTemplate(id) == 0) {
                    return false;
                }
            } catch (Exception e) {
                log.error("failed to purge deleted code template id {}", id, e);
                throw new ClientException(e);
            }
            Map<String, String> attributes = new LinkedHashMap<>();
            attributes.put("Code Template", info.getName());
            attributes.put("Code Template ID", info.getItemId());
            audit.accept(attributes);
            return true;
        }
    }
}
