/*
 * The pure parts of the Prune sub-tab: turning the rule fields into the rule the server takes, and the
 * text for fields that are not valid. No React and no platform, so they can run on their own.
 */

import { keepProblem, javaTrim, PICK_DATE, PICK_DATE_AFTER_1970 } from './ui-text.js';

const two = (n) => String(n).padStart(2, '0');

// The value of a date input (YYYY-MM-DD) for the day 'days' before 'now', in the browser's time zone.
export function defaultPruneDate(now = new Date(), days = 90) {
    const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - days);
    return `${d.getFullYear()}-${two(d.getMonth() + 1)}-${two(d.getDate())}`;
}

// The start of that day in the browser's time zone, in milliseconds since 1970; null if it is not a date.
export function startOfDayMillis(dateText) {
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(dateText || ''));
    if (!m) return null;
    const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
    const date = new Date(y, mo - 1, d);
    if (date.getFullYear() !== y || date.getMonth() !== mo - 1 || date.getDate() !== d) return null;
    const ms = date.getTime();
    return ms > 0 ? ms : null;
}

// kind is 'keepRevisions' or 'olderThan'. Returns the rule for the API calls, or null while the
// value is not valid (a whole number from 1 to the largest keep, or a real date after 1970).
export function pruneRuleFrom(kind, keepText, dateText) {
    if (kind === 'keepRevisions') {
        return keepProblem(keepText) ? null : { kind, keep: Number(javaTrim(String(keepText))) };
    }
    const before = startOfDayMillis(dateText);
    return before === null ? null : { kind: 'olderThan', before };
}

// The text to show when the fields do not make a valid rule, or null when they do.
export function pruneRuleProblem(kind, keepText, dateText) {
    if (pruneRuleFrom(kind, keepText, dateText)) return null;
    if (kind === 'keepRevisions') return keepProblem(keepText);
    const year = /^(\d{4})-\d{2}-\d{2}$/.exec(String(dateText || ''));
    return year && Number(year[1]) <= 1970 ? PICK_DATE_AFTER_1970 : PICK_DATE;
}
