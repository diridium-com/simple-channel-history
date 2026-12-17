// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * What the lists of the Deleted Items, Snapshots and Prune sub-tabs have in common: the description above the list,
 * the toolbar with the Show and Filter controls, the line for lists that could not be loaded, and the count under
 * the list. The sub-tab adds its own buttons to the toolbar.
 */
final class ListControls {

    private static final Color FAILURE_COLOR = new Color(176, 0, 32);

    // DateTimeFormatter is thread-safe, unlike the SimpleDateFormat a shared static would otherwise be.
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String FILTER_ALL = "All";
    private static final String FILTER_CHANNELS = "Channels";
    private static final String FILTER_CODE_TEMPLATES = "Code Templates";

    private final JPanel top = new JPanel(new BorderLayout());
    private final JPanel head = new JPanel(new BorderLayout());
    private final JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
    private final JComboBox<String> typeCombo =
            new JComboBox<>(new String[]{FILTER_ALL, FILTER_CHANNELS, FILTER_CODE_TEMPLATES});
    private final JTextField searchField = new JTextField(15);
    private final JLabel failureLabel = new JLabel();
    private final JLabel countLabel = new JLabel();

    /**
     * @param description    the text above the list; it wraps in the width there is
     * @param onFilterChange called when the Show choice or the Filter text changes
     */
    ListControls(String description, Runnable onFilterChange) {
        JTextArea text = new JTextArea(description);
        text.setEditable(false);
        text.setFocusable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));

        toolbar.add(new JLabel("Show:"));
        typeCombo.addActionListener(e -> onFilterChange.run());
        toolbar.add(typeCombo);
        toolbar.add(new JLabel("  Filter:"));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onFilterChange.run(); }
            @Override public void removeUpdate(DocumentEvent e) { onFilterChange.run(); }
            @Override public void changedUpdate(DocumentEvent e) { onFilterChange.run(); }
        });
        toolbar.add(searchField);

        failureLabel.setForeground(FAILURE_COLOR);
        failureLabel.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
        failureLabel.setVisible(false);

        countLabel.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        head.add(toolbar, BorderLayout.NORTH);
        head.add(failureLabel, BorderLayout.SOUTH);
        top.add(text, BorderLayout.NORTH);
        top.add(head, BorderLayout.CENTER);
    }

    /** The description, the toolbar and the failure line, to put above the list. */
    JPanel top() {
        return top;
    }

    JLabel countLabel() {
        return countLabel;
    }

    /** Adds a control to the end of the toolbar. */
    void addToToolbar(Component component) {
        toolbar.add(component);
    }

    /** Puts a row of controls under the toolbar, above the failure line. There is room for one. */
    void setRowUnderToolbar(Component row) {
        head.add(row, BorderLayout.CENTER);
    }

    /** DeletedItemInfo.TYPE_CHANNEL or TYPE_CODE_TEMPLATE for the Show choice, or null for All. */
    String selectedType() {
        String choice = (String) typeCombo.getSelectedItem();
        return FILTER_CHANNELS.equals(choice) ? DeletedItemInfo.TYPE_CHANNEL
                : FILTER_CODE_TEMPLATES.equals(choice) ? DeletedItemInfo.TYPE_CODE_TEMPLATE : null;
    }

    String searchText() {
        return searchField.getText();
    }

    /** Turns the Show and Filter controls on or off. */
    void setFiltersEnabled(boolean enabled) {
        typeCombo.setEnabled(enabled);
        searchField.setEnabled(enabled);
    }

    void showFailures(List<String> failures) {
        failureLabel.setText(failures.isEmpty() ? "" : "<html>" + String.join("<br>", failures.stream()
                .map(f -> f.replace("&", "&amp;").replace("<", "&lt;")).toList()) + "</html>");
        failureLabel.setVisible(!failures.isEmpty());
    }

    static String formatTime(long time) {
        return TIME_FORMAT.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
    }
}
