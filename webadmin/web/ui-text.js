/*
 * The texts the Channel History tabs show, as constants and functions with no React and no platform,
 * so a test can check them against test/ui-text.json, which the Swing Administrator's tests check
 * too. Change a text there and here.
 */

export const NOTHING_TO_PRUNE = 'Nothing to prune: the selected items have no rows the rule removes.';
export const PREVIEW_FAILED = 'The prune could not be previewed. Nothing was deleted.';
export const NO_ACCESS = 'Your role has no access to the channel history settings.';
export const KEEP_AT_LEAST_ONE = 'Keep at least 1 revision.';
export const KEEP_AT_MOST = 'Keep at most 2147483647 revisions.';
// The largest keep the server takes: its parameter is a Java int.
export const MAX_KEEP = 2147483647;
export const NO_LIST_PERMISSION = "You don't have permission to see channels or code templates.";
export const PICK_DATE = 'Pick a date.';
export const PICK_DATE_AFTER_1970 = 'Pick a date after January 1, 1970.';

// The header tooltips of the two counts, as in the Swing Administrator.
export const HISTORY_ROWS_TIP = "How many rows this item's history has, snapshots included. A prune lowers this count.";
export const REVISIONS_TIP = "How many different revision numbers this item's history has. \"Keep the newest N revisions\" "
    + 'counts these. A snapshot of an unchanged item adds a row and leaves this count the same.';

export const DELETED_ITEMS_DESCRIPTION = 'Final XML snapshots captured when a channel or code template was deleted. Select one to view, '
    + 'download, or purge it; select two of the same type to compare them; select several to purge them together.';
const LIST_DESCRIPTION = 'The list shows every channel and code template with the date of its newest history row, how many '
    + 'history rows it has and how many revisions. Hover over a heading to see what each count means. ';
export const SNAPSHOTS_DESCRIPTION = LIST_DESCRIPTION
    + 'Select items and click Snapshot to write a history row for each as it is now. An item whose history '
    + 'already has a row for its current revision is skipped unless Include unchanged items is ticked.';
export const PRUNE_DESCRIPTION = LIST_DESCRIPTION
    + 'Select items, choose a rule and click Prune. The rows the rule deletes are counted first, and '
    + 'deleted only after you confirm. The newest history row of an item is never deleted.';

// What a request refused for want of a permission (HTTP 403) says, one sentence per action.
export const REFUSED_VIEW_SNAPSHOTS = "You don't have permission to view these snapshots.";
export const REFUSED_VIEW_SNAPSHOT = "You don't have permission to view this snapshot.";
export const REFUSED_DOWNLOAD_SNAPSHOT = "You don't have permission to download this snapshot.";
export const REFUSED_PURGE_SNAPSHOT = "You don't have permission to purge this snapshot.";
export const REFUSED_VIEW_CHANNEL_HISTORY = "You don't have permission to view this channel's history.";
export const REFUSED_VIEW_CODE_TEMPLATE_HISTORY = "You don't have permission to view this code template's history.";
export const REFUSED_REVERT_CHANNEL = "You don't have permission to revert this channel.";
export const REFUSED_REVERT_CODE_TEMPLATE = "You don't have permission to revert this code template.";
export const REFUSED_PRUNE_CHANNEL_HISTORY = "You don't have permission to prune this channel's history.";
export const REFUSED_PRUNE_CODE_TEMPLATE_HISTORY = "You don't have permission to prune this code template's history.";

const CANNOT_UNDO = '\nThis cannot be undone.';
const plural = (n, one, many) => (n === 1 ? one : many);
const rowsText = (n) => `${n} history ${plural(n, 'row', 'rows')}`;

// Java's String.trim: strips only the characters up to U+0020, not non-breaking or other Unicode spaces.
export function javaTrim(text) {
    let start = 0, end = text.length;
    while (start < end && text.charCodeAt(start) <= 0x20) start++;
    while (end > start && text.charCodeAt(end - 1) <= 0x20) end--;
    return text.slice(start, end);
}

// Java's String.isBlank: empty, or only characters Character.isWhitespace accepts (no non-breaking spaces).
const BLANK = /^[\t\n\u000B\f\r\u001C-\u001F \u1680\u2000-\u2006\u2008-\u200A\u2028\u2029\u205F\u3000]*$/;
const hasText = (s) => typeof s === 'string' && !BLANK.test(s);

// A request that failed as a whole, as one short reason: a refused permission (HTTP 403) in words,
// anything else as its message, or the error's type name when it has none or a blank one. Lowercase, as
// it follows "could not be loaded: "; requestFailure capitalizes it.
export function describeFailure(e) {
    if (e && e.status === 403) return 'you are not authorized.';
    if (e && hasText(e.message)) return e.message;
    return (e && e.name) || 'Error';
}

// What a failed single-row action tells the user: the sentence for a refused request (HTTP 403), else
// the error's message, else the fallback when it has none or a blank one.
export function failureToast(e, refusal, fallback) {
    if (e && e.status === 403) return refusal;
    return e && hasText(e.message) ? e.message : fallback;
}

// The warning for the keep field of "Keep the newest N revisions", or null when it is usable. Only
// digits count, from 1 to MAX_KEEP.
export function keepProblem(keepText) {
    const text = javaTrim(String(keepText));
    if (!/^\d+$/.test(text)) return KEEP_AT_LEAST_ONE;
    const keep = Number(text);
    if (keep > MAX_KEEP) return KEEP_AT_MOST;
    return keep >= 1 ? null : KEEP_AT_LEAST_ONE;
}

// The text with a full stop at the end if it has no closing punctuation, so joined parts read as sentences.
export function asSentence(text) {
    return /[.!?]$/.test(text) ? text : `${text}.`;
}

const capitalize = (text) => text.charAt(0).toUpperCase() + text.slice(1);

// "Code templates: You are not authorized." for one type's request that failed.
export function requestFailure(what, reason) {
    return `${what}: ${asSentence(capitalize(reason))}`;
}

// "Channels could not be loaded: you are not authorized."
export function listLoadFailure(what, reason) {
    return `${what} could not be loaded: ${reason}`;
}

// The line under the list when it shows 'shown' rows and 'selected' of them are selected.
export function selectionCount(selected, shown) {
    return `${selected} of ${shown} selected`;
}

// The progress line while a request runs: "Snapshotting 1 item...", "Pruning 12 items...".
export function progressText(verb, items) {
    return `${verb} ${items} ${plural(items, 'item', 'items')}...`;
}

export function snapshotSummary(snapshotted, unchanged, includeUnchanged) {
    return includeUnchanged ? `${snapshotted} snapshotted.` : `${snapshotted} snapshotted, ${unchanged} already up to date.`;
}

// previews: { channels, codeTemplates }, each the { rows, items } the preview returned, or null when
// that type was not asked.
export function confirmPruneText(previews) {
    const rows = (previews.channels?.rows || 0) + (previews.codeTemplates?.rows || 0);
    const parts = [];
    const channels = previews.channels?.rows > 0 ? previews.channels.items : 0;
    const templates = previews.codeTemplates?.rows > 0 ? previews.codeTemplates.items : 0;
    if (channels > 0) parts.push(`${channels} ${plural(channels, 'channel', 'channels')}`);
    if (templates > 0) parts.push(`${templates} ${plural(templates, 'code template', 'code templates')}`);
    const from = parts.length ? ` from ${parts.join(' and ')}` : '';
    return `Delete ${rowsText(rows)}${from}?${CANNOT_UNDO}`;
}

export function prunedText(rows) {
    return `${rowsText(rows)} deleted.`;
}

// Pruning the rows older than one history row of one item, as the history list's context menu does.
export function singlePruneConfirm(rows, revision) {
    return `Delete ${rowsText(rows)} older than ${revision}?${CANNOT_UNDO}`;
}

export function singlePruneResult(rows) {
    return `Deleted ${rows} older history ${plural(rows, 'row', 'rows')}.`;
}

export function purgeConfirmOne(name) {
    return `Permanently delete the snapshot for "${name}"?${CANNOT_UNDO}`;
}

export function purgeConfirmMany(count) {
    return `Permanently delete ${count} snapshots?${CANNOT_UNDO}`;
}

export function purgeAlreadyGone(name) {
    return `The snapshot for "${name}" was already purged.`;
}

// The toast after purging several deleted items: purged of requested.
export function purgedText(purged, requested) {
    return purged < requested
        ? `${purged} of ${requested} snapshots purged. The others were already purged.`
        : `Purged ${purged} snapshots.`;
}

// The toast after purging several deleted items when a type's request was refused or failed. outcomes
// has one entry per type asked: { label: 'Channels', kind: 'channel', requested, purged, failure }, with
// failure the reason (see describeFailure) or null. A type that went through reads "2 channel snapshots
// purged.", or "1 of 2 channel snapshots purged. The others were already purged."; one that failed reads
// "Code templates: You are not authorized." The types that went through come first, then the failures,
// each in the order asked.
export function purgeManyRefused(outcomes) {
    const text = (o) => {
        const snapshots = `${o.kind} ${plural(o.requested, 'snapshot', 'snapshots')}`;
        return o.purged === o.requested
            ? `${o.purged} ${snapshots} purged.`
            : `${o.purged} of ${o.requested} ${snapshots} purged. The others were already purged.`;
    };
    return [
        ...outcomes.filter((o) => !o.failure).map(text),
        ...outcomes.filter((o) => o.failure).map((o) => requestFailure(o.label, o.failure))
    ].join(' ');
}
