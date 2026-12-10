// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

import com.mirth.connect.client.ui.PlatformUI;

/**
 * The result dialog of a snapshot or a prune: a summary line, and under it the failures in a scrolling area, so a
 * list of a thousand failed items doesn't make the dialog taller than the screen.
 */
final class ResultDialog {

    /** The failure lines shown before the area scrolls. */
    static final int MAX_VISIBLE_ROWS = 12;

    private ResultDialog() {
    }

    /** The rows the failure area shows: one per line, up to {@link #MAX_VISIBLE_ROWS}, and at least one. */
    static int visibleRows(int failures) {
        return Math.max(1, Math.min(failures, MAX_VISIBLE_ROWS));
    }

    /** Shows the summary as an information dialog, or as a warning with the failures listed under it. */
    static void show(Component parent, String summary, List<String> failures) {
        if (failures.isEmpty()) {
            PlatformUI.MIRTH_FRAME.alertInformation(parent, summary);
            return;
        }
        JTextArea area = new JTextArea(visibleRows(failures.size()), 60);
        area.setText(String.join("\n", failures));
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setCaretPosition(0);

        JPanel content = new JPanel(new BorderLayout(0, 6));
        JPanel top = new JPanel(new BorderLayout());
        top.add(new JLabel(summary), BorderLayout.NORTH);
        top.add(new JLabel(" "), BorderLayout.CENTER);
        top.add(new JLabel("Failed:"), BorderLayout.SOUTH);
        content.add(top, BorderLayout.NORTH);
        content.add(new JScrollPane(area), BorderLayout.CENTER);
        content.setBorder(BorderFactory.createEmptyBorder());
        JOptionPane.showMessageDialog(parent, content, "Warning", JOptionPane.WARNING_MESSAGE);
    }
}
