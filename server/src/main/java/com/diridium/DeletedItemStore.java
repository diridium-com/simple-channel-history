// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.List;

/**
 * The deleted-item snapshots in the database, as the Deleted Items endpoints read and purge them one at a time
 * (DatabaseHistoryRepository). Each method throws on a database error.
 */
interface DeletedItemStore {

    List<DeletedItemInfo> getDeletedChannels();

    List<DeletedItemInfo> getDeletedCodeTemplates();

    String getDeletedChannelContent(long id);

    String getDeletedCodeTemplateContent(long id);

    /** The snapshot with this row ID, or null when there is none. */
    DeletedItemInfo getDeletedChannelInfo(long id);

    /** The snapshot with this row ID, or null when there is none. */
    DeletedItemInfo getDeletedCodeTemplateInfo(long id);

    /** @return the rows deleted: 0 when the snapshot was already gone */
    int purgeDeletedChannel(long id);

    /** @return the rows deleted: 0 when the snapshot was already gone */
    int purgeDeletedCodeTemplate(long id);
}
