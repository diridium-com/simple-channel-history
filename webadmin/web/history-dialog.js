/*
 * Version History dialog — the web port of ChannelHistoryDialog /
 * CodeTemplateHistoryDialog. A revision table (Revision / User / Date), with:
 *   - double-click a row  → compare with the previous (older) revision
 *   - select two rows     → Show Diff
 *   - select one (non-latest) row → Revert to Selected
 *   - right-click a row   → Prune older revisions
 * Channels get the decomposed diff; code templates get a raw side-by-side diff.
 */

import { formatRevisionTime, formatDateTime, allows, TASKS } from './schi-core.js';
import {
    singlePruneConfirm, singlePruneResult, failureToast, REFUSED_VIEW_CHANNEL_HISTORY, REFUSED_VIEW_CODE_TEMPLATE_HISTORY,
    REFUSED_REVERT_CHANNEL, REFUSED_REVERT_CODE_TEMPLATE, REFUSED_PRUNE_CHANNEL_HISTORY, REFUSED_PRUNE_CODE_TEMPLATE_HISTORY
} from './ui-text.js';
import { rowsOlderThan } from './list-logic.js';
import { openDiff } from './diff-window.js';

// How the administrators label a revision: "Rev" and the item's revision number, marked when it is a
// snapshot (RevisionInfo.getShortHash). The server decides which rows are snapshots.
function shortHash(rev) {
    return `Rev ${rev.revision}${rev.snapshot === true || rev.snapshot === 'true' ? ' (snapshot)' : ''}`;
}

// Diff header label: "Old - Rev 3 (user: admin, time: 2026-01-02 14:23)".
function diffLabel(side, rev) {
    const ts = formatDateTime(rev.time).slice(0, 16);   // yyyy-MM-dd HH:mm
    return `${side} - ${shortHash(rev)} (user: ${rev.committerName || 'Unknown'}, time: ${ts})`;
}

export function openHistory(platform, api, { kind, id, name }) {
    const { h, modal, toast, confirmDialog } = platform.ui;
    const isChannel = kind === 'channel';
    const noun = isChannel ? 'channel' : 'code template';
    // Actions the user's role can't use are hidden rather than refused after a confirmation.
    const canRevert = allows(platform, isChannel ? TASKS.REVERT_CHANNEL : TASKS.REVERT_CODE_TEMPLATE);
    const canPrune = allows(platform, isChannel ? TASKS.PRUNE_CHANNEL_HISTORY : TASKS.PRUNE_CODE_TEMPLATE_HISTORY);

    const refusedView = isChannel ? REFUSED_VIEW_CHANNEL_HISTORY : REFUSED_VIEW_CODE_TEMPLATE_HISTORY;
    const refusedRevert = isChannel ? REFUSED_REVERT_CHANNEL : REFUSED_REVERT_CODE_TEMPLATE;
    const refusedPrune = isChannel ? REFUSED_PRUNE_CHANNEL_HISTORY : REFUSED_PRUNE_CODE_TEMPLATE_HISTORY;

    const ops = isChannel
        ? {
            history: () => api.getHistory(id),
            content: (rev) => api.getContent(id, rev),
            revert: (rev) => api.revertChannel(id, rev),
            prune: (rev) => api.pruneChannelHistory(id, rev)
        }
        : {
            history: () => api.getCodeTemplateHistory(id),
            content: (rev) => api.getCodeTemplateContent(id, rev),
            revert: (rev) => api.revertCodeTemplate(id, rev),
            prune: (rev) => api.pruneCodeTemplateHistory(id, rev)
        };

    let rows = [];   // newest-first (as the server returns)

    const table = new platform.ui.DataTable([
        // Sorting disabled (Swing RevisionInfoTable.setSortable(false)) — the list
        // stays newest-first as the server returns it.
        { key: 'revision', label: 'Revision', width: 120, sortable: false, render: (r) => shortHash(r) },
        { key: 'committerName', label: 'User', sortable: false, render: (r) => r.committerName || 'Unknown' },
        { key: 'time', label: 'Date', sortable: false, render: (r) => formatRevisionTime(r.time) }
    ], {
        selectable: 'multi',
        rowKey: (r) => String(r.hash),
        emptyText: 'No history for this item yet.',
        onSelect: () => updateButtons(),
        onActivate: (r) => compareWithPrevious(r),
        onContextMenu: (r, e) => rowMenu(r, e)
    });
    table.el.style.cssText = 'flex:1; min-height:0; overflow:auto; border:1px solid var(--line); border-radius:6px';

    const help = h('div', { style: 'font-size:11.5px; color:var(--text-dim); line-height:1.6; padding:2px 2px 8px' },
        h('div', 'Double-click a revision to compare with previous'),
        h('div', 'Ctrl/Cmd-click to select two revisions, then Show Diff'),
        canPrune ? h('div', 'Right-click for prune option') : null);

    const showDiffBtn = h('button.btn', { onClick: () => showDiffSelected() }, 'Show Diff');
    const revertBtn = h('button.btn', { onClick: () => revertSelected() }, 'Revert to Selected');
    const buttonBar = h('div', { style: 'display:flex; gap:8px; justify-content:flex-end; padding-top:10px' },
        showDiffBtn, canRevert ? revertBtn : null);

    // Fills the dialog; the dialog's width is set on the modal below.
    const body = h('div', { style: 'display:flex; flex-direction:column; width:100%; height:min(440px, calc(100vh - 160px))' },
        table.el, help, buttonBar);

    function isLatest(rev) { return rows.length > 0 && String(rows[0].hash) === String(rev.hash); }
    function olderThan(rev) { return rows.filter((r) => r.time < rev.time || (r.time === rev.time && r.revision < rev.revision)); }

    function updateButtons() {
        const sel = table.selectedRows();
        showDiffBtn.disabled = sel.length !== 2;
        revertBtn.disabled = !(sel.length === 1 && !isLatest(sel[0]));
    }

    async function reload() {
        try {
            rows = await ops.history();
        } catch (e) {
            toast(failureToast(e, refusedView, 'Failed to load history.'), 'error');
            rows = [];
        }
        table.setRows(rows);
        updateButtons();
    }

    // old = the earlier revision, new = the later one.
    async function showDiff(a, b) {
        const [older, newer] = a.time <= b.time ? [a, b] : [b, a];
        try {
            const [oldXml, newXml] = await Promise.all([ops.content(older.hash), ops.content(newer.hash)]);
            openDiff(platform, {
                title: `${isChannel ? 'Channel' : 'Code Template'} Diff - ${name}`,
                oldLabel: diffLabel('Old', older),
                newLabel: diffLabel('New', newer),
                oldXml, newXml,
                decompose: isChannel
            });
        } catch (e) {
            toast(failureToast(e, refusedView, 'Failed to load revision content.'), 'error');
        }
    }

    function showDiffSelected() {
        const sel = table.selectedRows();
        if (sel.length === 2) showDiff(sel[0], sel[1]);
    }

    function compareWithPrevious(rev) {
        const older = olderThan(rev);
        if (!older.length) { toast('No previous revision to compare to.', 'info'); return; }
        // Nearest older revision = the newest among those older than this one.
        const prev = older.reduce((best, r) => (r.time > best.time ? r : best));
        showDiff(prev, rev);
    }

    async function revertSelected() {
        const sel = table.selectedRows();
        if (sel.length !== 1 || isLatest(sel[0])) return;
        const rev = sel[0];
        // A channel revert restores the channel definition; the server keeps its enabled state, pruning and tags.
        const message = isChannel
            ? `Revert to revision ${shortHash(rev)}?\nThis restores the channel as saved in that revision: connectors, scripts, filters, transformers, and channel properties such as initial state and message storage.\nThese stay as they are now: enabled or disabled, message pruning, and tags.`
            : `Are you sure you want to revert to revision ${shortHash(rev)}?\nThis will overwrite the current ${noun}.`;
        const ok = await confirmDialog('Confirm Revert', message, { danger: true, okLabel: 'Revert' });
        if (!ok) return;
        try {
            const result = await ops.revert(rev.hash);
            if (result === false || result === 'false') { toast('Revert failed.', 'error'); return; }
            toast(`${isChannel ? 'Channel' : 'Code template'} reverted successfully.`, 'success');
            platform.events.emit(isChannel ? 'channels:changed' : 'codeTemplates:changed', { id });
            reload();
        } catch (e) {
            toast(failureToast(e, refusedRevert, 'Revert failed.'), 'error');
        }
    }

    function rowMenu(rev, e) {
        // Swing shows the menu with Prune older revisions disabled when the row has no older row or when several rows
        // are selected. The platform's context menu has no disabled item, so the web offers no menu there. A
        // right-click on a row outside the selection prunes that row alone; Swing first selects that row, the web
        // leaves the selection as it is.
        const selection = table.selectedRows();
        const inSelection = selection.some((r) => String(r.hash) === String(rev.hash));
        if (!canPrune || (inSelection && selection.length > 1) || !rowsOlderThan(rows, rev).length) return;
        platform.ui.contextMenu(e.clientX, e.clientY, [
            {
                label: 'Prune older revisions', icon: 'trash', danger: true,
                onClick: () => pruneOlder(rev, rowsOlderThan(rows, rev).length)
            }
        ]);
    }

    async function pruneOlder(rev, count) {
        const ok = await confirmDialog('Confirm Prune', singlePruneConfirm(count, shortHash(rev)), { danger: true, okLabel: 'Delete' });
        if (!ok) return;
        try {
            const deleted = await ops.prune(rev.hash);
            const n = parseInt(deleted, 10);
            toast(singlePruneResult(Number.isNaN(n) ? count : n), 'success');
            reload();
        } catch (e) {
            toast(failureToast(e, refusedPrune, 'Prune failed.'), 'error');
        }
    }

    updateButtons();
    const handle = modal({ title: `Version History - ${name}`, body, buttons: [{ label: 'Close', onClick: () => true }] });
    // 700 px, the width of the Swing history dialog.
    handle.el.style.width = 'min(700px, calc(100vw - 40px))';
    reload();
    return handle;
}
