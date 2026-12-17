// Run from webadmin/: node --test test/name-resolver.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { nameResolver } from '../web/name-resolver.js';

const withName = nameResolver([
    { type: 'Channel', itemId: 'id-1', name: 'ADT Feed' },
    { type: 'Channel', itemId: 'id-2', name: 'Lab: Results' },
    { type: 'Channel', itemId: 'id-3', name: null },
    { type: 'Channel', itemId: 'id-4' }
], 'Channel');

test('replaces a leading ID with the item name and keeps the rest', () => {
    assert.equal(withName('id-1: could not be read'), 'ADT Feed: could not be read');
    assert.equal(withName('id-2: x'), 'Lab: Results: x');
});

test('leaves a line unchanged when the ID is unknown, has no colon, or starts with a colon', () => {
    assert.equal(withName('id-9: gone'), 'id-9: gone');
    assert.equal(withName('id-1'), 'id-1');
    assert.equal(withName(': id-1'), ': id-1');
    assert.equal(withName(''), '');
});

test('only the first colon splits, and non-strings are shown as text', () => {
    assert.equal(withName('id-1:a:b'), 'ADT Feed:a:b');
    assert.equal(withName(42), '42');
});

test('an empty selection resolves nothing', () => {
    assert.equal(nameResolver([], 'Channel')('id-1: x'), 'id-1: x');
});

test('an item with no name keeps its ID, not "null"', () => {
    assert.equal(withName('id-3: could not be read'), 'id-3: could not be read');
    assert.equal(withName('id-4: could not be read'), 'id-4: could not be read');
});

test('only the names of the request type resolve, so a channel and a code template with one ID do not mix', () => {
    const chosen = [
        { type: 'Channel', itemId: 'same-id', name: 'The Channel' },
        { type: 'Code Template', itemId: 'same-id', name: 'The Template' }
    ];
    assert.equal(nameResolver(chosen, 'Channel')('same-id: failed'), 'The Channel: failed');
    assert.equal(nameResolver(chosen, 'Code Template')('same-id: failed'), 'The Template: failed');
    assert.equal(nameResolver(chosen.slice(0, 1), 'Code Template')('same-id: failed'), 'same-id: failed');
});
