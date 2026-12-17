// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import org.junit.Test;

import com.mirth.connect.client.core.ClientException;

public class LookupsTest {

    @Test
    public void testALookupReturnsWhatItFound() throws ClientException {
        assertEquals("found", Lookups.orReport(() -> "found", "a thing"));
        assertNull(Lookups.orReport(() -> null, "a thing"));
    }

    @Test
    public void testADatabaseErrorIsReportedAsAFailure() {
        IllegalStateException cause = new IllegalStateException("database down");
        ClientException e = assertThrows(ClientException.class, () -> Lookups.orReport(() -> {
            throw cause;
        }, "a thing"));
        assertSame(cause, e.getCause());
    }
}
