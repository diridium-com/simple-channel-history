// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.text.DecimalFormatSymbols;
import java.util.Locale;

import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;

import org.junit.Test;

public class PrunePanelTest {

    private static JFormattedTextField field(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    @Test
    public void testTheKeepFieldShowsPlainDigits() {
        JSpinner spinner = PrunePanel.createKeepSpinner();
        assertEquals("10", field(spinner).getText());
        spinner.setValue(1000);
        assertEquals("1000", field(spinner).getText());
        assertEquals(4, field(spinner).getColumns());
    }

    /** The pattern alone writes the default locale's digits, which Prune's text check refuses. */
    @Test
    public void testTheKeepFieldShowsAsciiDigitsWhateverTheDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));
            // The control: this JDK writes Arabic-Indic digits for that locale.
            assertNotEquals("10", new java.text.DecimalFormat("#", DecimalFormatSymbols.getInstance()).format(10));
            JSpinner spinner = PrunePanel.createKeepSpinner();
            assertEquals("10", field(spinner).getText());
            assertNull(UiText.keepProblem(field(spinner).getText()));
            spinner.setValue(25);
            assertEquals("25", field(spinner).getText());
            assertNull(UiText.keepProblem(field(spinner).getText()));
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    public void testTextThatIsNotAValidValueStaysInTheKeepField() {
        JSpinner spinner = PrunePanel.createKeepSpinner();
        assertEquals(JFormattedTextField.COMMIT, field(spinner).getFocusLostBehavior());
        for (String typed : new String[] {"0", "-1", "abc", "2147483648", ""}) {
            field(spinner).setText(typed);
            assertEquals(typed, field(spinner).getText());
        }
    }
}
