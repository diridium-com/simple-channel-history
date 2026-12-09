// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.xml.sax.SAXParseException;

/**
 * What ChannelXmlDecomposer extracts from the parts of a channel the fixture files don't have: a source
 * connector with a script and steps, filters and response transformers, steps that lack a sequence number
 * or a name, and channels without connectors.
 */
public class ChannelXmlDecomposerStepsTest {

    private static final String JS_STEP = "com.mirth.connect.plugins.javascriptstep.JavaScriptStep";
    private static final String MAPPER_STEP = "com.mirth.connect.plugins.mapper.MapperStep";

    private static Map<String, DecomposedComponent> decompose(String xml) throws Exception {
        return ChannelXmlDecomposer.decomposeWithNames(xml).getComponents();
    }

    private static String loadResource(String name) throws Exception {
        try (InputStream is = ChannelXmlDecomposerStepsTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull("Resource not found: " + name, is);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** A step as the engine writes it. A null sequence or name leaves that element out. */
    private static String step(String tag, String sequence, String name, String script) {
        return "<" + tag + " version=\"3.9.1\">"
                + "<data><name>nested name</name><sequenceNumber>99</sequenceNumber></data>"
                + (sequence == null ? "" : "<sequenceNumber>" + sequence + "</sequenceNumber>")
                + (name == null ? "" : "<name>" + name + "</name>")
                + "<script>" + script + "</script>"
                + "</" + tag + ">";
    }

    private static String elements(String... steps) {
        return "<elements>" + String.join("", steps) + "</elements>";
    }

    private static String source(String properties, String filterBody, String transformerBody) {
        return "<sourceConnector version=\"3.9.1\"><metaDataId>0</metaDataId><name>sourceConnector</name>"
                + properties
                + "<filter version=\"3.9.1\">" + filterBody + "</filter>"
                + "<transformer version=\"3.9.1\">" + transformerBody + "</transformer>"
                + "</sourceConnector>";
    }

    private static String destination(String id, String name, String properties, String filterBody,
            String transformerBody, String responseBody) {
        return "<connector version=\"3.9.1\"><metaDataId>" + id + "</metaDataId><name>" + name + "</name>"
                + properties
                + "<filter version=\"3.9.1\">" + filterBody + "</filter>"
                + "<transformer version=\"3.9.1\">" + transformerBody + "</transformer>"
                + "<responseTransformer version=\"3.9.1\">" + responseBody + "</responseTransformer>"
                + "</connector>";
    }

    private static String channel(String sourceXml, String destinationsXml) {
        return "<channel version=\"3.9.1\"><id>test-id</id><name>test</name><revision>1</revision>"
                + sourceXml
                + (destinationsXml == null ? "" : "<destinationConnectors>" + destinationsXml + "</destinationConnectors>")
                + "</channel>";
    }

    @Test
    public void testEveryComponentKnowsItsOwnKey() throws Exception {
        for (String resource : List.of("channel-for-diffing-version1.xml", "channel-for-diffing-version2.xml")) {
            Map<String, DecomposedComponent> components = decompose(loadResource(resource));
            assertFalse(components.isEmpty());
            for (Map.Entry<String, DecomposedComponent> entry : components.entrySet()) {
                assertEquals(resource, entry.getKey(), entry.getValue().getKey());
            }
        }
    }

    @Test
    public void testSourceConnectorScriptAndStepsAreExtracted() throws Exception {
        String xml = channel(source(
                "<properties class=\"com.mirth.connect.connectors.js.JavaScriptReceiverProperties\">"
                        + "<script>return source();</script></properties>",
                elements(step(JS_STEP, "0", "Reject empty", "return false;")),
                elements(step(MAPPER_STEP, "0", "Copy id", "map()"))), null);

        Map<String, DecomposedComponent> components = decompose(xml);

        DecomposedComponent script = components.get("Source Connector/Script");
        assertNotNull(script);
        assertEquals("Script", script.getDisplayName());
        assertEquals("return source();", script.getContent());
        assertEquals("Source Connector", script.getParentGroup());

        DecomposedComponent filterStep = components.get("Source Connector/Filter/Step 0");
        assertNotNull(filterStep);
        assertEquals("Step 0: Reject empty", filterStep.getDisplayName());
        assertEquals("Source Connector/Filter", filterStep.getParentGroup());
        assertTrue(filterStep.getContent(), filterStep.getContent().contains("return false;"));

        DecomposedComponent transformerStep = components.get("Source Connector/Transformer/Step 0");
        assertNotNull(transformerStep);
        assertEquals("Step 0: Copy id", transformerStep.getDisplayName());
        assertEquals("Source Connector/Transformer", transformerStep.getParentGroup());

        // What was extracted is not left in the configuration.
        String config = components.get("Source Connector/Configuration").getContent();
        assertFalse(config, config.contains("source()"));
        assertFalse(config, config.contains("Reject empty"));
        assertFalse(config, config.contains("Copy id"));
    }

    @Test
    public void testDestinationFilterAndResponseTransformerStepsAreExtracted() throws Exception {
        String xml = channel(source("", "<elements/>", "<elements/>"),
                destination("3", "Out", "<properties class=\"x\"><script>send();</script></properties>",
                        elements(step(JS_STEP, "0", "Only ADT", "return true;")),
                        elements(step(MAPPER_STEP, "0", "Map it", "m()")),
                        elements(step(JS_STEP, "0", "Check response", "return r;"))));

        Map<String, DecomposedComponent> components = decompose(xml);

        assertEquals("send();", components.get("Destination [3]/Script").getContent());

        DecomposedComponent filterStep = components.get("Destination [3]/Filter/Step 0");
        assertNotNull(filterStep);
        assertEquals("Step 0: Only ADT", filterStep.getDisplayName());
        assertEquals("Destination [3]/Filter", filterStep.getParentGroup());

        DecomposedComponent transformerStep = components.get("Destination [3]/Transformer/Step 0");
        assertNotNull(transformerStep);
        assertEquals("Step 0: Map it", transformerStep.getDisplayName());

        DecomposedComponent responseStep = components.get("Destination [3]/Response Transformer/Step 0");
        assertNotNull(responseStep);
        assertEquals("Step 0: Check response", responseStep.getDisplayName());
        assertEquals("Destination [3]/Response Transformer", responseStep.getParentGroup());

        String config = components.get("Destination [3]/Configuration").getContent();
        assertFalse(config, config.contains("send();"));
        assertFalse(config, config.contains("Only ADT"));
        assertFalse(config, config.contains("Check response"));
    }

    @Test
    public void testStepKeyUsesItsSequenceNumberNotItsPosition() throws Exception {
        // The first step in the list carries sequence number 5: the key and the label follow the number.
        String xml = channel(source("", "<elements/>",
                elements(step(JS_STEP, "5", "First listed", "a()"), step(MAPPER_STEP, "2", "Second listed", "b()"))), null);

        Map<String, DecomposedComponent> components = decompose(xml);

        assertEquals("Step 5: First listed", components.get("Source Connector/Transformer/Step 5").getDisplayName());
        assertEquals("Step 2: Second listed", components.get("Source Connector/Transformer/Step 2").getDisplayName());
        assertNull(components.get("Source Connector/Transformer/Step 0"));
        assertNull(components.get("Source Connector/Transformer/Step 1"));
    }

    @Test
    public void testStepWithoutSequenceNumberOrNameFallsBackToPositionAndType() throws Exception {
        String xml = channel(source("", "<elements/>",
                elements(step(JS_STEP, null, null, "a()"), step(MAPPER_STEP, null, "", "b()"))), null);

        Map<String, DecomposedComponent> components = decompose(xml);

        // No sequence number: the position in the list. No name, or an empty one: the type from the tag.
        assertEquals("Step 0: JavaScriptStep", components.get("Source Connector/Transformer/Step 0").getDisplayName());
        assertEquals("Step 1: MapperStep", components.get("Source Connector/Transformer/Step 1").getDisplayName());
    }

    @Test
    public void testNameAndSequenceAreReadFromTheStepItselfNotFromNestedElements() throws Exception {
        // step() puts a <data> element with its own name and sequence number ahead of the step's.
        String xml = channel(source("", "<elements/>",
                elements(step(JS_STEP, "1", "Real name", "a()"))), null);

        DecomposedComponent step = decompose(xml).get("Source Connector/Transformer/Step 1");

        assertNotNull(step);
        assertEquals("Step 1: Real name", step.getDisplayName());
    }

    @Test
    public void testFilterWithoutElementsIsLeftInTheConfiguration() throws Exception {
        String xml = channel("<sourceConnector version=\"3.9.1\"><metaDataId>0</metaDataId><name>s</name>"
                + "<filter version=\"3.9.1\"/><transformer version=\"3.9.1\"/></sourceConnector>", null);

        Map<String, DecomposedComponent> components = decompose(xml);

        assertNotNull(components.get("Source Connector/Configuration"));
        assertNull(components.get("Source Connector/Filter/Step 0"));
        for (String key : components.keySet()) {
            assertFalse(key, key.startsWith("Source Connector/Filter/") || key.startsWith("Source Connector/Transformer/"));
        }
    }

    @Test
    public void testChannelWithoutConnectorsHasOnlyChannelProperties() throws Exception {
        Map<String, DecomposedComponent> components = decompose(channel("", null));

        assertEquals(List.of("Channel Properties"), new ArrayList<>(components.keySet()));
        String content = components.get("Channel Properties").getContent();
        assertTrue(content, content.contains("<id>test-id</id>"));
        assertTrue(content, content.contains("<name>test</name>"));
    }

    @Test
    public void testChannelPropertiesComeFirstThenDestinationOrder() throws Exception {
        String xml = channel(source("", "<elements/>", "<elements/>"),
                destination("1", "A", "", "<elements/>", "<elements/>", "<elements/>")
                        + destination("2", "B", "", "<elements/>", "<elements/>", "<elements/>"));

        List<String> keys = new ArrayList<>(decompose(xml).keySet());

        assertEquals("Channel Properties", keys.get(0));
        assertEquals("Destination Order", keys.get(1));
    }

    @Test
    public void testStepTypeNameFromTag() {
        assertEquals("Foo", ChannelXmlDecomposer.getStepTypeName("a.b.Foo"));
        assertEquals("Foo", ChannelXmlDecomposer.getStepTypeName(".Foo"));
        assertEquals("Foo.", ChannelXmlDecomposer.getStepTypeName("Foo."));
        assertEquals("a.", ChannelXmlDecomposer.getStepTypeName("a."));
        assertEquals("Foo", ChannelXmlDecomposer.getStepTypeName("Foo"));
        assertEquals("x", ChannelXmlDecomposer.getStepTypeName("a.x"));
    }

    @Test
    public void testComponentContentHasNoXmlDeclaration() throws Exception {
        Map<String, DecomposedComponent> components = decompose(loadResource("channel-for-diffing-version2.xml"));

        for (Map.Entry<String, DecomposedComponent> entry : components.entrySet()) {
            String content = entry.getValue().getContent();
            assertFalse(entry.getKey() + ": " + content, content.startsWith("<?xml"));
        }
        String properties = components.get("Channel Properties").getContent();
        assertTrue(properties, properties.startsWith("<channel"));
        assertTrue(properties, properties.contains("<name>"));
        assertTrue(components.get("Destination [2]/Transformer/Step 0").getContent().startsWith("<"));
    }

    @Test
    public void testMalformedXmlWritesNothingToTheConsole() throws Exception {
        // The parser prints "[Fatal Error]" to standard error unless it is given an error handler.
        PrintStream original = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setErr(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            assertThrows(SAXParseException.class, () -> ChannelXmlDecomposer.decomposeWithNames("<channel><unclosed></channel>"));
        } finally {
            System.setErr(original);
        }
        assertEquals("", captured.toString(StandardCharsets.UTF_8));
    }
}
