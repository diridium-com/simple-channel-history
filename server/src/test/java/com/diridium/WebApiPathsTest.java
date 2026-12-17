// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.QueryParam;

import org.junit.Test;

/** The web administrator's calls (makeApi in webadmin/web/schi-core.js) against the servlet's endpoints. */
public class WebApiPathsTest {

    /** Options the web client's api.get / api.post take, which are not query parameters. */
    private static final Set<String> OPTIONS = Set.of("params", "contentType", "timeoutMs", "accept", "raw", "wrapKey");

    private static String core() throws Exception {
        return new String(Files.readAllBytes(Paths.get("..", "webadmin", "web", "schi-core.js")), StandardCharsets.UTF_8);
    }

    /** Each endpoint's path, without the leading "/", and its query parameter names. */
    private static Map<String, Set<String>> endpoints() {
        Map<String, Set<String>> endpoints = new HashMap<>();
        for (Method method : ChannelHistoryServletInterface.class.getMethods()) {
            Path path = method.getAnnotation(Path.class);
            if (path == null) {
                continue;
            }
            Set<String> params = new HashSet<>();
            for (Annotation[] annotations : method.getParameterAnnotations()) {
                for (Annotation annotation : annotations) {
                    if (annotation instanceof QueryParam query) {
                        params.add(query.value());
                    }
                }
            }
            endpoints.put(path.value().replaceFirst("^/", ""), params);
        }
        return endpoints;
    }

    /** Each endpoint's path, without the leading "/", and its HTTP method. */
    private static Map<String, String> methods() {
        Map<String, String> methods = new TreeMap<>();
        for (Method method : ChannelHistoryServletInterface.class.getMethods()) {
            Path path = method.getAnnotation(Path.class);
            if (path != null) {
                methods.put(path.value().replaceFirst("^/", ""), method.isAnnotationPresent(GET.class) ? "GET"
                        : method.isAnnotationPresent(POST.class) ? "POST" : "other");
            }
        }
        return methods;
    }

    @Test
    public void testTheWebAdministratorCallsEveryEndpointByItsPathAndMethod() throws Exception {
        String core = core();
        // The snapshot and prune helpers post to the path their callers name.
        assertTrue(core.contains("const snapshot = async (path, ids, includeUnchanged) => normalizeSnapshotResult(await api.post(`${EXT}/${path}`"));
        assertTrue(core.contains("const prune = async (path, ids, rule) => normalizePruneResult(await api.post(`${EXT}/${path}`"));
        Map<String, String> called = new TreeMap<>();
        Matcher m = Pattern.compile("api\\.(get|getXml|post)\\(`\\$\\{EXT}/(\\w+)`|(?:snapshot|prune)\\('(\\w+)'").matcher(core);
        while (m.find()) {
            if (m.group(3) != null) {
                called.put(m.group(3), "POST");
            } else {
                called.put(m.group(2), m.group(1).equals("post") ? "POST" : "GET");
            }
        }
        assertEquals(methods(), called);
    }

    @Test
    public void testTheQueryParametersTheWebSendsAreTheEndpointsOwn() throws Exception {
        Map<String, Set<String>> endpoints = endpoints();
        Pattern call = Pattern.compile("\\$\\{EXT}/(\\w+)`(.*)");
        Pattern object = Pattern.compile("\\{([^{}]*)\\}");
        int checked = 0;
        for (String line : core().split("\n")) {
            Matcher m = call.matcher(line);
            if (!m.find()) {
                continue;
            }
            Matcher o = object.matcher(m.group(2));
            while (o.find()) {
                for (String entry : o.group(1).split(",")) {
                    String key = entry.split(":")[0].trim();
                    if (!key.isEmpty() && !OPTIONS.contains(key)) {
                        assertTrue("the web calls " + m.group(1) + ", which is no endpoint", endpoints.containsKey(m.group(1)));
                        assertTrue(m.group(1) + " has no query parameter " + key, endpoints.get(m.group(1)).contains(key));
                        checked++;
                    }
                }
            }
        }
        assertTrue("the calls with parameters were found", checked >= 10);
    }

    @Test
    public void testTheSnapshotAndPruneHelpersSendTheEndpointsParameters() throws Exception {
        Map<String, Set<String>> endpoints = endpoints();
        String core = core();
        assertTrue(core.contains("params: { includeUnchanged:"));
        for (String path : new String[] {"snapshotChannels", "snapshotCodeTemplates"}) {
            assertTrue(path, endpoints.get(path).contains("includeUnchanged"));
        }
        Matcher m = Pattern.compile("export function pruneParams\\(rule\\) \\{(.*?)\\n}", Pattern.DOTALL).matcher(core);
        assertTrue("pruneParams found", m.find());
        Set<String> sent = new TreeSet<>();
        Matcher key = Pattern.compile("(\\w+):").matcher(m.group(1));
        while (key.find()) {
            sent.add(key.group(1));
        }
        assertEquals(Set.of("rule", "keep", "before"), sent);
        for (String path : new String[] {"pruneChannelsPreview", "pruneChannels", "pruneCodeTemplatesPreview", "pruneCodeTemplates"}) {
            assertTrue(path, endpoints.get(path).containsAll(sent));
        }
    }
}
