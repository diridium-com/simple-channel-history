/*
 * The "Prune" sub-tab of the Channel History settings tab. Lists the current channels and code
 * templates, and deletes history rows of the selected ones by one of two rules: keep the newest N
 * revisions, or delete revisions older than a date. The server counts first (a preview, nothing
 * deleted); the rows are deleted only after the user confirms. One request per type, as the server
 * splits a long list itself.
 */

import { makeApi, describeFailure, progressText } from './schi-core.js';
import {
    TYPE_CHANNEL, TYPE_CODE_TEMPLATE, nameResolver, useItemList, ItemListControls, ItemListErrors, ItemListTable
} from './item-list.jsx';
import { NOTHING_TO_PRUNE, defaultPruneDate, pruneRuleFrom, confirmPruneText, prunedText } from './prune-text.js';

export function createPrunePanel(platform) {
    const React = platform.React;
    const { toast, confirmDialog, taskButton } = platform.ui;
    const api = makeApi(platform.api);

    return function PrunePanel({ setTasks, onBusy }) {
        const [ruleKind, setRuleKind] = React.useState('keepRevisions');
        const [keepText, setKeepText] = React.useState('10');
        const [dateText, setDateText] = React.useState(() => defaultPruneDate());
        const [progress, setProgress] = React.useState(null);   // text while a preview or prune runs
        const [outcome, setOutcome] = React.useState(null);     // { text, failed: [], info } after a run
        const [working, setWorking] = React.useState(false); // also true while the confirmation is open
        const running = progress !== null;
        const runningRef = React.useRef(false);
        const list = useItemList(platform, api, { busy: running, noPermission: "You don't have permission to see channels or code templates." });
        const { load, selectedItems } = list;
        const rule = pruneRuleFrom(ruleKind, keepText, dateText);

        // Tells the tab to keep the sub-tab buttons disabled from the first count to the end of the prune.
        React.useEffect(() => { onBusy(working); }, [working]);

        // Once, when the sub-tab opens. A refresh during a run would drop the selection being worked on.
        React.useEffect(() => {
            load();
            setTasks('Prune Tasks', [taskButton('Refresh', 'refresh', () => { if (!runningRef.current) load(); })]);
        }, []);

        async function runPrune() {
            const chosen = selectedItems;
            if (!chosen.length || !rule) return;
            const withName = nameResolver(chosen);
            const jobs = [
                [TYPE_CHANNEL, 'channels', 'Channels', (ids) => api.pruneChannelsPreview(ids, rule), (ids) => api.pruneChannels(ids, rule)],
                [TYPE_CODE_TEMPLATE, 'codeTemplates', 'Code templates', (ids) => api.pruneCodeTemplatesPreview(ids, rule), (ids) => api.pruneCodeTemplates(ids, rule)]
            ].map(([type, key, label, preview, prune]) => ({ type, key, label, preview, prune, ids: chosen.filter((i) => i.type === type).map((i) => i.itemId) }))
                .filter((job) => job.ids.length);
            runningRef.current = true;
            setWorking(true);
            setOutcome(null);
            try {
                // 1. Count what the rule removes. Nothing is deleted yet.
                setProgress(progressText('Checking', chosen.length));
                const previews = { channels: null, codeTemplates: null };
                const failed = [];
                for (const job of jobs) {
                    try {
                        const r = await job.preview(job.ids);
                        previews[job.key] = r;
                        failed.push(...r.failed.map(withName));
                    } catch (e) {
                        failed.push(`${job.label}: ${describeFailure(e)}`);
                    }
                }
                if (failed.length) {
                    setOutcome({ text: 'Nothing was deleted.', failed });
                    toast(`Nothing was deleted. ${failed.length} failed.`, 'error');
                    return;
                }
                const rows = (previews.channels?.rows || 0) + (previews.codeTemplates?.rows || 0);
                if (rows === 0) {
                    setOutcome({ text: NOTHING_TO_PRUNE, failed: [] });
                    toast(NOTHING_TO_PRUNE, 'info');
                    return;
                }
                // 2. Ask.
                setProgress(null);
                const ok = await confirmDialog('Confirm Prune', confirmPruneText(previews), { danger: true, okLabel: 'Prune' });
                if (!ok) return;
                // 3. Prune, only the types that have rows to delete.
                const toPrune = jobs.filter((j) => previews[j.key]?.rows > 0);
                setProgress(progressText('Pruning', toPrune.reduce((n, j) => n + j.ids.length, 0)));
                let deleted = 0;
                for (const job of toPrune) {
                    try {
                        const r = await job.prune(job.ids);
                        deleted += r.rows;
                        failed.push(...r.failed.map(withName));
                    } catch (e) {
                        failed.push(`${job.label}: ${describeFailure(e)}`);
                    }
                }
                const text = prunedText(deleted);
                setOutcome({ text, failed });
                if (failed.length) toast(`${text} ${failed.length} failed.`, 'error');
                else toast(text, 'success');
                load();
            } finally {
                runningRef.current = false;
                setWorking(false);
                setProgress(null);
            }
        }

        const radio = { display: 'inline-flex', gap: 6, alignItems: 'center', fontSize: 12, whiteSpace: 'nowrap' };

        return (
            <div className="p-4" style={{ display: 'flex', flexDirection: 'column', gap: 10, height: '100%', minHeight: 0 }}>
                <div className="text-text-dim" style={{ fontSize: 12 }}>
                    The list shows every channel and code template with the date of its newest history row, how many
                    history rows it has and how many revisions. Hover over a heading to see what each count means.
                    Select items, choose a rule and click Prune. The rows the rule deletes are counted first, and
                    deleted only after you confirm. The newest history row of an item is never deleted.
                </div>
                <ItemListControls platform={platform} list={list} busy={running} />
                <div style={{ display: 'flex', gap: 24, alignItems: 'center', flexWrap: 'wrap' }}>
                    <label style={radio}>
                        <input type="radio" name="schi-prune-rule" checked={ruleKind === 'keepRevisions'} disabled={running}
                            onChange={() => setRuleKind('keepRevisions')} />
                        Keep the newest
                        <input type="number" min="1" step="1" value={keepText} style={{ width: 70 }}
                            disabled={running || ruleKind !== 'keepRevisions'} onChange={(e) => setKeepText(e.target.value)} />
                        revisions
                    </label>
                    <label style={radio}>
                        <input type="radio" name="schi-prune-rule" checked={ruleKind === 'olderThan'} disabled={running}
                            onChange={() => setRuleKind('olderThan')} />
                        Delete revisions older than
                        <input type="date" value={dateText}
                            disabled={running || ruleKind !== 'olderThan'} onChange={(e) => setDateText(e.target.value)} />
                    </label>
                    <button className="btn btn-danger" disabled={running || selectedItems.length === 0 || !rule} onClick={runPrune}>Prune</button>
                </div>

                <ItemListErrors platform={platform} list={list} />
                {progress !== null && <div style={{ fontSize: 12 }}>{progress}</div>}
                {outcome && (
                    <div style={{ fontSize: 12 }}>
                        <div>{outcome.text}</div>
                        {outcome.failed.length > 0 && (
                            <div style={{ color: 'var(--err)' }}>
                                Failed:
                                {outcome.failed.map((f, i) => <div key={i}>{f}</div>)}
                            </div>
                        )}
                    </div>
                )}

                <ItemListTable platform={platform} list={list} />
            </div>
        );
    };
}
