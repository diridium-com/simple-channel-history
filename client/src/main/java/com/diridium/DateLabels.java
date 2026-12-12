// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The time in the labels of the diff and view windows, as "2026-12-12 18:30", in the root locale. Under the
 * Administrator's own locale a Thai one gave the Buddhist year (2569) or Thai digits and a Japanese calendar gave
 * the era year, while the history and deleted-items tables beside those windows show the ISO date.
 */
final class DateLabels {

    private DateLabels() {
    }

    /** @param time milliseconds since 1970, shown in the default time zone */
    static String format(long time) {
        // A new formatter each time: SimpleDateFormat is not thread-safe, and labels are made one window at a time.
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(time));
    }
}
