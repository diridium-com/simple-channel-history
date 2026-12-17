// SPDX-FileCopyrightText: Copyright 2024 Kiran Ayyagari
// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.List;
import java.util.Set;

import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;

import com.mirth.connect.client.core.Operation.ExecuteType;
import com.mirth.connect.client.core.ClientException;
import com.mirth.connect.client.core.Permissions;
import com.mirth.connect.client.core.api.BaseServletInterface;
import com.mirth.connect.client.core.api.MirthOperation;
import com.mirth.connect.client.core.api.Param;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * @author Kiran Ayyagari (kayyagari@apache.org)
 */
@Path("/extensions/simple-channel-history")
@Tag(name = "Simple Channel History Extension")
@Consumes({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
@Produces({MediaType.APPLICATION_JSON, MediaType.APPLICATION_XML})
public interface ChannelHistoryServletInterface extends BaseServletInterface {
    String PLUGIN_NAME = "Simple Channel History";

    @GET
    @Path("/history")
    @Operation(summary = "Returns a List of all revisions of the given channel")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "getHistory", display = "Get all revisions of a channel", permission = Permissions.CHANNELS_VIEW, type = ExecuteType.ASYNC, auditable = false)
    List<RevisionInfo> getHistory(@Param("channelId") @Parameter(description = "The ID of the channel", required = true) @QueryParam("channelId") String channelId) throws ClientException;

    @GET
    @Path("/content")
    @Produces(MediaType.APPLICATION_XML)
    @Operation(summary = "Returns the content of the given channel at the specified revision")
    @MirthOperation(name = "getContent", display = "Get the content of the channel at a specific revision", permission = Permissions.CHANNELS_VIEW, type = ExecuteType.SYNC, auditable = false)
    String getContent(@Param("channelId") @Parameter(description = "The ID of the channel", required = true) @QueryParam("channelId") String channelId,
            @Param("revision") @Parameter(description = "The revision ID", required = true) @QueryParam("revision") String revision) throws ClientException;

    @POST
    @Path("/revertChannel")
    @Operation(summary = "Revert the given Channel to the specified revision")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "revertChannel", display = "Revert the given Channel to the specified revision", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.SYNC)
    boolean revertChannel(@Param("channelId") @Parameter(description = "The ID of the Channel", required = true) @QueryParam("channelId") String channelId,
            @Param("revision") @Parameter(description = "The value of revision", required = true) @QueryParam("revision") String revision) throws ClientException;

    @GET
    @Path("/codeTemplateHistory")
    @Operation(summary = "Returns a List of all revisions of the given code template")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "getCodeTemplateHistory", display = "Get all revisions of a code template", permission = Permissions.CODE_TEMPLATES_VIEW, type = ExecuteType.ASYNC, auditable = false)
    List<RevisionInfo> getCodeTemplateHistory(@Param("codeTemplateId") @Parameter(description = "The ID of the code template", required = true) @QueryParam("codeTemplateId") String codeTemplateId) throws ClientException;

    @GET
    @Path("/codeTemplateContent")
    @Produces(MediaType.APPLICATION_XML)
    @Operation(summary = "Returns the content of the given code template at the specified revision")
    @MirthOperation(name = "getCodeTemplateContent", display = "Get the content of the code template at a specific revision", permission = Permissions.CODE_TEMPLATES_VIEW, type = ExecuteType.SYNC, auditable = false)
    String getCodeTemplateContent(@Param("codeTemplateId") @Parameter(description = "The ID of the code template", required = true) @QueryParam("codeTemplateId") String codeTemplateId,
            @Param("revision") @Parameter(description = "The value of revision", required = true) @QueryParam("revision") String revision) throws ClientException;

    @POST
    @Path("/revertCodeTemplate")
    @Operation(summary = "Revert the given CodeTemplate to the specified revision")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "revertCodeTemplate", display = "Revert the given CodeTemplate to the specified revision", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.SYNC)
    boolean revertCodeTemplate(@Param("codeTemplateId") @Parameter(description = "The ID of the CodeTemplate", required = true) @QueryParam("codeTemplateId") String codeTemplateId,
            @Param("revision") @Parameter(description = "The value of revision", required = true) @QueryParam("revision") String revision) throws ClientException;

    @POST
    @Path("/pruneChannelHistory")
    @Operation(summary = "Delete channel revisions older than the specified revision")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "pruneChannelHistory", display = "Prune older channel revisions", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.SYNC)
    int pruneChannelHistory(@Param("channelId") @Parameter(description = "The ID of the Channel", required = true) @QueryParam("channelId") String channelId,
            @Param("revision") @Parameter(description = "Keep this revision and newer, delete older", required = true) @QueryParam("revision") String revision) throws ClientException;

    @POST
    @Path("/pruneCodeTemplateHistory")
    @Operation(summary = "Delete code template revisions older than the specified revision")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "pruneCodeTemplateHistory", display = "Prune older code template revisions", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.SYNC)
    int pruneCodeTemplateHistory(@Param("codeTemplateId") @Parameter(description = "The ID of the CodeTemplate", required = true) @QueryParam("codeTemplateId") String codeTemplateId,
            @Param("revision") @Parameter(description = "Keep this revision and newer, delete older", required = true) @QueryParam("revision") String revision) throws ClientException;

    // ========== Deleted Item Endpoints ==========

    @GET
    @Path("/deletedChannels")
    @Operation(summary = "Returns a list of all deleted channel snapshots")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "getDeletedChannels", display = "Get deleted channel snapshots", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.ASYNC, auditable = false)
    List<DeletedItemInfo> getDeletedChannels() throws ClientException;

    @GET
    @Path("/deletedChannelContent")
    @Produces(MediaType.APPLICATION_XML)
    @Operation(summary = "Returns the XML content of a deleted channel snapshot")
    @MirthOperation(name = "getDeletedChannelContent", display = "Get deleted channel content", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.SYNC, auditable = false)
    String getDeletedChannelContent(@Param("id") @Parameter(description = "The database row ID of the deleted channel snapshot", required = true) @QueryParam("id") long id) throws ClientException;

    @POST
    @Path("/purgeDeletedChannel")
    @Operation(summary = "Permanently remove a deleted channel snapshot")
    @MirthOperation(name = "purgeDeletedChannel", display = "Purge deleted channel snapshot", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.SYNC)
    boolean purgeDeletedChannel(@Param("id") @Parameter(description = "The database row ID of the deleted channel snapshot", required = true) @QueryParam("id") long id) throws ClientException;

    @POST
    @Path("/purgeDeletedChannels")
    @Operation(summary = "Permanently remove several deleted channel snapshots")
    @MirthOperation(name = "purgeDeletedChannels", display = "Purge deleted channel snapshots", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.SYNC, auditable = false)
    int purgeDeletedChannels(@Param("ids") @RequestBody(description = "The database row IDs of the deleted channel snapshots", required = true) Set<Long> ids) throws ClientException;

    @GET
    @Path("/deletedCodeTemplates")
    @Operation(summary = "Returns a list of all deleted code template snapshots")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "getDeletedCodeTemplates", display = "Get deleted code template snapshots", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.ASYNC, auditable = false)
    List<DeletedItemInfo> getDeletedCodeTemplates() throws ClientException;

    @GET
    @Path("/deletedCodeTemplateContent")
    @Produces(MediaType.APPLICATION_XML)
    @Operation(summary = "Returns the XML content of a deleted code template snapshot")
    @MirthOperation(name = "getDeletedCodeTemplateContent", display = "Get deleted code template content", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.SYNC, auditable = false)
    String getDeletedCodeTemplateContent(@Param("id") @Parameter(description = "The database row ID of the deleted code template snapshot", required = true) @QueryParam("id") long id) throws ClientException;

    @POST
    @Path("/purgeDeletedCodeTemplate")
    @Operation(summary = "Permanently remove a deleted code template snapshot")
    @MirthOperation(name = "purgeDeletedCodeTemplate", display = "Purge deleted code template snapshot", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.SYNC)
    boolean purgeDeletedCodeTemplate(@Param("id") @Parameter(description = "The database row ID of the deleted code template snapshot", required = true) @QueryParam("id") long id) throws ClientException;

    @POST
    @Path("/purgeDeletedCodeTemplates")
    @Operation(summary = "Permanently remove several deleted code template snapshots")
    @MirthOperation(name = "purgeDeletedCodeTemplates", display = "Purge deleted code template snapshots", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.SYNC, auditable = false)
    int purgeDeletedCodeTemplates(@Param("ids") @RequestBody(description = "The database row IDs of the deleted code template snapshots", required = true) Set<Long> ids) throws ClientException;

    // ========== Snapshot Endpoints ==========

    // The snapshot operations aren't auditable: the servlet writes one event per request with the user, the address,
    // the counts and the names written. The engine's own event for an auditable operation looks up every channel in
    // a channelIds parameter one at a time, each look-up refreshing its channel cache, which made each request
    // several times slower on an engine with 400 channels (measured 2026-12-09).

    @GET
    @Path("/channelSnapshotList")
    @Operation(summary = "Returns the current channels, each with the date of its newest history row")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "getChannelSnapshotList", display = "Get channels for snapshots", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.ASYNC, auditable = false)
    List<HistoryItemInfo> getChannelSnapshotList() throws ClientException;

    @POST
    @Path("/snapshotChannels")
    @Operation(summary = "Writes a history row for each given channel as it is now")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "snapshotChannels", display = "Snapshot channel history", permission = Permissions.CHANNELS_MANAGE, type = ExecuteType.SYNC, auditable = false)
    SnapshotResult snapshotChannels(@Param("channelIds") @RequestBody(description = "The IDs of the channels to snapshot", required = true) Set<String> channelIds,
            @Param("includeUnchanged") @Parameter(description = "If false, a channel whose history already has a row for its current revision is skipped") @QueryParam("includeUnchanged") boolean includeUnchanged) throws ClientException;

    @GET
    @Path("/codeTemplateSnapshotList")
    @Operation(summary = "Returns the current code templates, each with its library and the date of its newest history row")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "getCodeTemplateSnapshotList", display = "Get code templates for snapshots", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.ASYNC, auditable = false)
    List<HistoryItemInfo> getCodeTemplateSnapshotList() throws ClientException;

    @POST
    @Path("/snapshotCodeTemplates")
    @Operation(summary = "Writes a history row for each given code template as it is now")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "snapshotCodeTemplates", display = "Snapshot code template history", permission = Permissions.CODE_TEMPLATES_MANAGE, type = ExecuteType.SYNC, auditable = false)
    SnapshotResult snapshotCodeTemplates(@Param("codeTemplateIds") @RequestBody(description = "The IDs of the code templates to snapshot", required = true) Set<String> codeTemplateIds,
            @Param("includeUnchanged") @Parameter(description = "If false, a code template whose history already has a row for its current revision is skipped") @QueryParam("includeUnchanged") boolean includeUnchanged) throws ClientException;

    // ========== Prune Endpoints ==========

    // One permission, ChannelHistoryTasks.PRUNE_HISTORY_PERMISSION, covers channels and code templates. A prune is
    // chosen by a rule, not by a revision: "keepRevisions" keeps the newest `keep` distinct revision numbers of each
    // item, and "olderThan" deletes rows created before `before` but always keeps each item's newest row. Any other
    // rule, a `keep` below 1 or a `before` of 0 or less is refused with HTTP 400. Like the snapshot operations, these
    // aren't auditable: the servlet writes one event per prune request, and none for a preview.

    String RULE_DESCRIPTION = "keepRevisions or olderThan";

    @POST
    @Path("/pruneChannelsPreview")
    @Operation(summary = "Counts the history rows a prune of the given channels would delete")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "pruneChannelsPreview", display = "Preview a prune of channel history", permission = ChannelHistoryTasks.PRUNE_HISTORY_PERMISSION, type = ExecuteType.SYNC, auditable = false)
    PruneResult pruneChannelsPreview(@Param("channelIds") @RequestBody(description = "The IDs of the channels to prune", required = true) Set<String> channelIds,
            @Param("rule") @Parameter(description = RULE_DESCRIPTION, required = true) @QueryParam("rule") String rule,
            @Param("keep") @Parameter(description = "For keepRevisions: how many of the newest revisions to keep, at least 1") @QueryParam("keep") int keep,
            @Param("before") @Parameter(description = "For olderThan: the date, in milliseconds since 1970, that rows must be older than; above 0") @QueryParam("before") long before) throws ClientException;

    @POST
    @Path("/pruneChannels")
    @Operation(summary = "Deletes the history rows the rule selects for each given channel")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "pruneChannels", display = "Prune channel history", permission = ChannelHistoryTasks.PRUNE_HISTORY_PERMISSION, type = ExecuteType.SYNC, auditable = false)
    PruneResult pruneChannels(@Param("channelIds") @RequestBody(description = "The IDs of the channels to prune", required = true) Set<String> channelIds,
            @Param("rule") @Parameter(description = RULE_DESCRIPTION, required = true) @QueryParam("rule") String rule,
            @Param("keep") @Parameter(description = "For keepRevisions: how many of the newest revisions to keep, at least 1") @QueryParam("keep") int keep,
            @Param("before") @Parameter(description = "For olderThan: the date, in milliseconds since 1970, that rows must be older than; above 0") @QueryParam("before") long before) throws ClientException;

    @POST
    @Path("/pruneCodeTemplatesPreview")
    @Operation(summary = "Counts the history rows a prune of the given code templates would delete")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "pruneCodeTemplatesPreview", display = "Preview a prune of code template history", permission = ChannelHistoryTasks.PRUNE_HISTORY_PERMISSION, type = ExecuteType.SYNC, auditable = false)
    PruneResult pruneCodeTemplatesPreview(@Param("codeTemplateIds") @RequestBody(description = "The IDs of the code templates to prune", required = true) Set<String> codeTemplateIds,
            @Param("rule") @Parameter(description = RULE_DESCRIPTION, required = true) @QueryParam("rule") String rule,
            @Param("keep") @Parameter(description = "For keepRevisions: how many of the newest revisions to keep, at least 1") @QueryParam("keep") int keep,
            @Param("before") @Parameter(description = "For olderThan: the date, in milliseconds since 1970, that rows must be older than; above 0") @QueryParam("before") long before) throws ClientException;

    @POST
    @Path("/pruneCodeTemplates")
    @Operation(summary = "Deletes the history rows the rule selects for each given code template")
    @ApiResponse(content = {
            @Content(mediaType = MediaType.APPLICATION_XML),
            @Content(mediaType = MediaType.APPLICATION_JSON) })
    @MirthOperation(name = "pruneCodeTemplates", display = "Prune code template history", permission = ChannelHistoryTasks.PRUNE_HISTORY_PERMISSION, type = ExecuteType.SYNC, auditable = false)
    PruneResult pruneCodeTemplates(@Param("codeTemplateIds") @RequestBody(description = "The IDs of the code templates to prune", required = true) Set<String> codeTemplateIds,
            @Param("rule") @Parameter(description = RULE_DESCRIPTION, required = true) @QueryParam("rule") String rule,
            @Param("keep") @Parameter(description = "For keepRevisions: how many of the newest revisions to keep, at least 1") @QueryParam("keep") int keep,
            @Param("before") @Parameter(description = "For olderThan: the date, in milliseconds since 1970, that rows must be older than; above 0") @QueryParam("before") long before) throws ClientException;
}
