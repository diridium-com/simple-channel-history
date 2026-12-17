// Run from webadmin/: node --test test/list-logic.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { sortItems, rowsOlderThan, compareNames, selectionAfterClick } from '../web/list-logic.js';

const ITEMS = [
    { type: 'Code Template', name: 'beta', lastHistoryDate: 5 },
    { type: 'Channel', name: 'Zulu', lastHistoryDate: 0 },
    { type: 'Channel', name: 'alpha', lastHistoryDate: 9 },
    { type: 'Code Template', name: 'alpha', lastHistoryDate: 2 }
];
const names = (list) => list.map((i) => `${i.type}/${i.name}`);

test('sorted by type, then name, as the lists start', () => {
    assert.deepEqual(names(sortItems(ITEMS, 'type', 1, ['type', 'name'])),
        ['Channel/alpha', 'Channel/Zulu', 'Code Template/alpha', 'Code Template/beta']);
});

test('descending by type keeps the names ascending within a type', () => {
    assert.deepEqual(names(sortItems(ITEMS, 'type', -1, ['type', 'name'])),
        ['Code Template/alpha', 'Code Template/beta', 'Channel/alpha', 'Channel/Zulu']);
});

test('an item with no history (0, shown as None) is the oldest', () => {
    assert.equal(sortItems(ITEMS, 'lastHistoryDate', 1, ['type', 'name'])[0].name, 'Zulu');
    assert.equal(sortItems(ITEMS, 'lastHistoryDate', -1, ['type', 'name'])[3].name, 'Zulu');
});

test('rows equal in the sorted column follow thenBy, and sorting leaves the input alone', () => {
    const copy = ITEMS.map((i) => i);
    assert.deepEqual(names(sortItems(ITEMS, 'name', 1, ['type', 'name'])),
        ['Channel/alpha', 'Code Template/alpha', 'Code Template/beta', 'Channel/Zulu']);
    assert.deepEqual(ITEMS, copy);
});

test('without thenBy, equal rows keep their order', () => {
    const list = [{ k: 1, n: 'b' }, { k: 1, n: 'a' }];
    assert.deepEqual(sortItems(list, 'k', 1).map((i) => i.n), ['b', 'a']);
});

test('a missing value sorts before text', () => {
    assert.deepEqual(sortItems([{ n: 'b' }, {}], 'n', 1).map((i) => i.n), [undefined, 'b']);
});

test('rowsOlderThan: the rows with a lower history ID, as the server deletes them', () => {
    const rows = [{ hash: '30' }, { hash: '21' }, { hash: '9' }, { hash: '2' }];
    assert.deepEqual(rowsOlderThan(rows, { hash: '21' }).map((r) => r.hash), ['9', '2']);
    assert.deepEqual(rowsOlderThan(rows, { hash: '2' }), []);
    assert.equal(rowsOlderThan(rows, { hash: '30' }).length, 3);
});

test('names order as Java String.CASE_INSENSITIVE_ORDER: by code unit, ignoring case, then by length', () => {
    assert.ok(compareNames('alpha', 'Beta') < 0);
    assert.equal(compareNames('beta', 'Beta'), 0);
    assert.ok(compareNames('_x', 'alpha') < 0, '_ (95) is before a (97)');
    assert.ok(compareNames('Zed', 'zz') < 0);
    assert.ok(compareNames('zz', '\u00C9mile') < 0, 'accented letters sort after plain ones, not beside them');
    assert.ok(compareNames('ab', 'abc') < 0);
    assert.equal(compareNames('\u00DF', '\u00DF'), 0, 'a unit whose case mapping is longer stays as it is');
    assert.ok(compareNames('\u0130zmir', 'ib') > 0, 'U+0130 lowers to i in Java, and zmir sorts after b');
    assert.ok(compareNames('\u0130a', 'ib') < 0, 'U+0130 compares as i, so ia is before ib');
    assert.ok(compareNames('\uFF21wide', '\u00C9mile') > 0, 'a full-width letter sorts by its code point');
    assert.ok(compareNames('\uFF21', '\uFF41') === 0, 'full-width letters ignore case');
    assert.ok(compareNames('\u{1F600}smile', '\uFF21wide') > 0, 'a surrogate pair is one character, above U+FF21');
    assert.ok(compareNames('\u{10400}', '\u{10428}') === 0, 'a case pair outside the basic plane ignores case');
    assert.ok(compareNames('a\u{1F600}', 'a\uFFFF') > 0, 'by code point, not by the first surrogate unit');
});

test('a name column sort uses that order and is stable', () => {
    const list = [{ name: '\u00C9mile', n: 1 }, { name: 'beta', n: 2 }, { name: 'Beta', n: 3 }, { name: 'zz', n: 4 }];
    assert.deepEqual(sortItems(list, 'name', 1).map((i) => i.n), [2, 3, 4, 1]);
});

test('a plain click selects only that row, dropping rows the filter hides', () => {
    assert.deepEqual([...selectionAfterClick(new Set(['a', 'hidden']), ['a', 'b'], 'b', false)], ['b']);
});

test('a ctrl-click toggles one row and drops the selected rows the filter hides', () => {
    assert.deepEqual([...selectionAfterClick(new Set(['a', 'hidden']), ['a', 'b'], 'b', true)].sort(), ['a', 'b']);
    assert.deepEqual([...selectionAfterClick(new Set(['a', 'b', 'hidden']), ['a', 'b'], 'a', true)], ['b']);
});
