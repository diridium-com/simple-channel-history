// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.concurrent.Callable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.core.ClientException;

/** The lookups a request makes before its work. */
final class Lookups {

    private static final Logger log = LoggerFactory.getLogger(Lookups.class);

    private Lookups() {
    }

    /**
     * Runs the query. A database error is logged and reported as the request failing, never read as "not found": a
     * purge must not tell the user a snapshot was already purged while the database is failing.
     *
     * @param what what is looked up, for the log
     */
    static <T> T orReport(Callable<T> query, String what) throws ClientException {
        try {
            return query.call();
        } catch (Exception e) {
            log.error("failed to look up {}", what, e);
            throw new ClientException(e);
        }
    }
}
