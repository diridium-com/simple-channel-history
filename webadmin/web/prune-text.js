/*
 * The pure parts of the Prune sub-tab: turning the rule fields into the rule the server takes, and the
 * texts shown before and after a prune. No React and no platform, so they can run on their own.
 */

export const NOTHING_TO_PRUNE = 'Nothing to prune: the selected items have no rows the rule removes.';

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

// The largest keep the server takes: its parameter is a Java int.
export const MAX_KEEP = 2147483647;

// kind is 'keepRevisions' or 'olderThan'. Returns the rule for the API calls, or null while the
// value is not valid (a whole number from 1 to MAX_KEEP, or a real date after 1970).
export function pruneRuleFrom(kind, keepText, dateText) {
    if (kind === 'keepRevisions') {
        const text = String(keepText).trim();
        const keep = /^\d+$/.test(text) ? Number(text) : 0;
        return keep >= 1 && keep <= MAX_KEEP ? { kind, keep } : null;
    }
    const before = startOfDayMillis(dateText);
    return before === null ? null : { kind: 'olderThan', before };
}

const rowsText = (n) => `${n} history ${n === 1 ? 'row' : 'rows'}`;

// previews: { channels, codeTemplates }, each the { rows, items } the preview returned, or null when
// that type was not asked.
export function confirmPruneText(previews) {
    const rows = (previews.channels?.rows || 0) + (previews.codeTemplates?.rows || 0);
    const parts = [];
    const channels = previews.channels?.rows > 0 ? previews.channels.items : 0;
    const templates = previews.codeTemplates?.rows > 0 ? previews.codeTemplates.items : 0;
    if (channels > 0) parts.push(`${channels} ${channels === 1 ? 'channel' : 'channels'}`);
    if (templates > 0) parts.push(`${templates} ${templates === 1 ? 'code template' : 'code templates'}`);
    const from = parts.length ? ` from ${parts.join(' and ')}` : '';
    return `Delete ${rowsText(rows)}${from}? This cannot be undone.`;
}

export function prunedText(rows) {
    return `${rowsText(rows)} deleted.`;
}
