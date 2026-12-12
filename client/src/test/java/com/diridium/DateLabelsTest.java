// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.Test;

/** The time in the diff and view windows' labels, whatever locale the Administrator runs under. */
public class DateLabelsTest {

    @Test
    public void testTheLabelHasTheIsoYearAndAsciiDigitsInEveryLocale() {
        // SimpleDateFormat reads the FORMAT category, so only that and the time zone are changed and put back.
        Locale savedLocale = Locale.getDefault(Locale.Category.FORMAT);
        TimeZone savedZone = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            long time = Instant.parse("2026-12-12T18:30:00Z").toEpochMilli();
            // A Buddhist year, Thai digits and a Japanese era year are what the default locale gave.
            for (String tag : List.of("en-US", "th-TH", "th-TH-u-nu-thai", "ja-JP-u-ca-japanese")) {
                Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag(tag));
                assertEquals(tag, "2026-12-12 18:30", DateLabels.format(time));
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, savedLocale);
            TimeZone.setDefault(savedZone);
        }
    }
}
