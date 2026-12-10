// Run from webadmin/: node --test test/schi-core.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import {
    idSetXml, pruneParams, normalizePruneResult, normalizeSnapshotResult, describeFailure, purgedText, listItem,
    HISTORY_ROWS_TIP, REVISIONS_TIP, progressText, asSentence
} from '../web/schi-core.js';

test('idSetXml escapes all five XML entities', () => {
    assert.equal(idSetXml(['a&b<c>d"e\'f']), '<set><string>a&amp;b&lt;c&gt;d&quot;e&apos;f</string></set>');
});

test('idSetXml escapes an ampersand once, not twice', () => {
    assert.equal(idSetXml(['&lt;']), '<set><string>&amp;lt;</string></set>');
});

test('idSetXml with the long element, several ids, none, and numbers', () => {
    assert.equal(idSetXml([1, 22], 'long'), '<set><long>1</long><long>22</long></set>');
    assert.equal(idSetXml(new Set(['x', 'y'])), '<set><string>x</string><string>y</string></set>');
    assert.equal(idSetXml([]), '<set></set>');
});

test('pruneParams sends only the parameter its rule uses', () => {
    assert.deepEqual(pruneParams({ kind: 'keepRevisions', keep: 10 }), { rule: 'keepRevisions', keep: '10' });
    assert.deepEqual(pruneParams({ kind: 'olderThan', before: 1780000000000 }), { rule: 'olderThan', before: '1780000000000' });
});

const FAILED_SHAPES = [
    ['array', ['a: x', 'b: y'], ['a: x', 'b: y']],
    ['bare string', 'a: x', ['a: x']],
    ['{string: "..."}', { string: 'a: x' }, ['a: x']],
    ['{string: [...]}', { string: ['a: x', 'b: y'] }, ['a: x', 'b: y']],
    ['empty array', [], []],
    ['empty string', '', []],
    ['missing', undefined, []],
    ['null', null, []]
];

test('normalizeSnapshotResult: every shape of failed, bare and wrapped', () => {
    for (const [name, failed, expected] of FAILED_SHAPES) {
        const bare = { snapshotted: 3, unchanged: 2, failed };
        const want = { snapshotted: 3, unchanged: 2, failed: expected };
        assert.deepEqual(normalizeSnapshotResult(bare), want, `bare, ${name}`);
        assert.deepEqual(normalizeSnapshotResult({ 'com.diridium.SnapshotResult': bare }), want, `wrapped, ${name}`);
    }
});

test('normalizeSnapshotResult: missing, empty and non-numeric input', () => {
    const zero = { snapshotted: 0, unchanged: 0, failed: [] };
    assert.deepEqual(normalizeSnapshotResult(undefined), zero);
    assert.deepEqual(normalizeSnapshotResult(null), zero);
    assert.deepEqual(normalizeSnapshotResult({}), zero);
    assert.deepEqual(normalizeSnapshotResult(''), zero);
    assert.deepEqual(normalizeSnapshotResult({ snapshotted: 'x', unchanged: '4' }), { snapshotted: 0, unchanged: 4, failed: [] });
});

test('normalizePruneResult: every shape of failed, bare and wrapped', () => {
    for (const [name, failed, expected] of FAILED_SHAPES) {
        const bare = { rows: 7, items: 2, failed };
        const want = { rows: 7, items: 2, failed: expected };
        assert.deepEqual(normalizePruneResult(bare), want, `bare, ${name}`);
        assert.deepEqual(normalizePruneResult({ 'com.diridium.PruneResult': bare }), want, `wrapped, ${name}`);
    }
});

test('normalizePruneResult: missing, empty and string-number input', () => {
    const zero = { rows: 0, items: 0, failed: [] };
    assert.deepEqual(normalizePruneResult(undefined), zero);
    assert.deepEqual(normalizePruneResult(null), zero);
    assert.deepEqual(normalizePruneResult({}), zero);
    assert.deepEqual(normalizePruneResult({ rows: '12', items: '3' }), { rows: 12, items: 3, failed: [] });
});

test('describeFailure: 403 in words, anything else as its message', () => {
    assert.equal(describeFailure({ status: 403, message: 'Forbidden' }), 'You are not authorized.');
    assert.equal(describeFailure({ status: 500, message: 'Server error' }), 'Server error');
    assert.equal(describeFailure(new Error('network down')), 'network down');
    assert.equal(describeFailure(new Error('')), 'unknown error');
    assert.equal(describeFailure(undefined), 'unknown error');
});

test('purgedText: all purged, or fewer than selected', () => {
    assert.equal(purgedText(3, 3), 'Purged 3 snapshots.');
    assert.equal(purgedText(2, 5), '2 of 5 snapshots purged. The others were already purged.');
    assert.equal(purgedText(0, 2), '0 of 2 snapshots purged. The others were already purged.');
});

test('listItem: the date and both counts become numbers, so they sort as numbers', () => {
    const item = listItem({ itemId: 'A', name: 'Alpha', lastHistoryDate: '1765400000000', historyRows: '12', revisions: '9' }, 'Channel');
    assert.deepEqual(item, { itemId: 'A', name: 'Alpha', type: 'Channel', lastHistoryDate: 1765400000000, historyRows: 12, revisions: 9 });
    assert.ok(listItem({ historyRows: '12' }, 'Channel').historyRows > listItem({ historyRows: '9' }, 'Channel').historyRows);
});

test('listItem: missing or empty values are 0', () => {
    assert.deepEqual(listItem({ itemId: 'B' }, 'Code Template'),
        { itemId: 'B', type: 'Code Template', lastHistoryDate: 0, historyRows: 0, revisions: 0 });
    assert.equal(listItem({ historyRows: '', revisions: 'x' }, 'Channel').revisions, 0);
});

test('the count tooltips say what each column counts', () => {
    assert.match(HISTORY_ROWS_TIP, /snapshots included/);
    assert.match(REVISIONS_TIP, /Keep the newest N revisions/);
});

test('progressText counts items in the right form', () => {
    assert.equal(progressText('Snapshotting', 1), 'Snapshotting 1 item...');
    assert.equal(progressText('Pruning', 12), 'Pruning 12 items...');
    assert.equal(progressText('Checking', 0), 'Checking 0 items...');
});

test('asSentence ends a part with a full stop unless it already has closing punctuation', () => {
    assert.equal(asSentence('Channels: You are not authorized'), 'Channels: You are not authorized.');
    assert.equal(asSentence('Channels: You are not authorized.'), 'Channels: You are not authorized.');
    assert.equal(asSentence('Really?'), 'Really?');
    assert.equal(asSentence('Stop!'), 'Stop!');
});
