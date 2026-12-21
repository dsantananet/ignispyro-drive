import assert from 'node:assert/strict';import {readFileSync} from 'node:fs';import {navLinks,coord} from './dist/routes.mjs';
const urls=navLinks('Castelo Branco, Portugal','Fundão, Portugal');
assert.equal(new URL(urls.google).searchParams.get('origin'),'Castelo Branco, Portugal');
assert.equal(new URL(urls.google).searchParams.get('destination'),'Fundão, Portugal');
assert.equal(new URL(urls.google).searchParams.get('travelmode'),'driving');
assert.equal(new URL(urls.apple).searchParams.get('saddr'),'Castelo Branco, Portugal');
assert.equal(new URL(urls.waze).searchParams.get('q'),'Fundão, Portugal');
assert.equal(new URL(urls.waze).searchParams.get('origin'),null);
assert.deepEqual(coord('39.82,-7.49'),[39.82,-7.49]);
assert.equal(new URL(navLinks('', '39.82,-7.49').waze).searchParams.get('ll'),'39.82,-7.49');
assert.equal(new URL(navLinks('', 'Fundão').google).searchParams.has('origin'),false);
assert.throws(()=>navLinks('', ' '),TypeError);assert.throws(()=>navLinks('', '91,-7'),RangeError);
assert.equal(new URL(navLinks('', 'x&key=a#<script>').google).origin,'https://www.google.com');
const page=readFileSync(new URL('./dist/index.html',import.meta.url),'utf8');
assert.match(page,/Sem feed em direto/);assert.match(page,/Ilustração/);assert.doesNotMatch(page,/<script[^>]+https?:/);
const m=JSON.parse(readFileSync(new URL('./dist/manifest.webmanifest',import.meta.url),'utf8'));assert.equal(m.display,'standalone');assert.equal(m.scope,'./');
console.log('17/17: destinos, URLs, parâmetros, ficheiros e rótulos.')
