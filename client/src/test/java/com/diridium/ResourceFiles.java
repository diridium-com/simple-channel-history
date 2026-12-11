// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.assertNotNull;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Reads a file from the test resources. Its name doesn't start with "Test", so surefire doesn't take it for a
 * test class.
 */
final class ResourceFiles {

    private ResourceFiles() {
    }

    static String loadResource(String name) throws Exception {
        try (InputStream is = ResourceFiles.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull("Resource not found: " + name, is);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
