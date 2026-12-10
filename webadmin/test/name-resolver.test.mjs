// Run from webadmin/: node --test test/name-resolver.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { nameResolver } from '../web/name-resolver.js';

const withName = nameResolver([
    { itemId: 'id-1', name: 'ADT Feed' },
    { itemId: 'id-2', name: 'Lab: Results' }
]);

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
    assert.equal(nameResolver([])('id-1: x'), 'id-1: x');
});
