import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { validate, renderAndroid, renderApple, removeAndroidOwned, sync } from './sync_localizations.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const catalog = JSON.parse(await fs.readFile(path.join(root, 'localization/shared.json'), 'utf8'));
const copy = () => structuredClone(catalog);

test('all 25 approved selections retain their wording and scheduled list context', () => {
  const selected = ['重新排序','未来','星标','提醒事项','无模板','晚上','包括','包含的列表','从','至','日','取消置顶','详情','详情','永不','紧急提醒闹钟','完成提醒','发送信息时','通讯录','English','群组','构建版本','阶段','共享','提醒事项'];
  assert.equal(catalog.approvedChoices.length, selected.length);
  for (const [index, expected] of selected.entries()) {
    const choice = catalog.approvedChoices[index];
    assert.equal(choice.number, index + 1);
    assert.equal(choice.selected, expected);
    const message = catalog.messages.find(message => message.id === choice.messageId);
    // Choice 2 refers to upcoming countdowns. The scheduled reminders list has a distinct label.
    const scheduled = message.id === 'smart_list.upcoming';
    if (scheduled) assert.deepEqual(message.android, ['smart_list_scheduled']);
    assert.equal(message.translations['zh-Hans'], scheduled ? '计划' : expected);
  }
});

test('context-dependent labels do not overwrite each other', () => {
  const message = id => catalog.messages.find(value => value.id === id);
  assert.equal(message('filters.include').translations['zh-Hans'], '包括');
  assert.equal(message('groups.included_lists').translations['zh-Hans'], '包含的列表');
  assert.equal(message('template.include').translations['zh-Hans'], '包含');
  assert.equal(message('repeat.never').translations['zh-Hans'], '永不');
  assert.equal(message('sync.never').translations['zh-Hans'], '从未');
  assert.ok(!message('reminder.complete').ios.app.includes('Complete'));
  assert.ok(!message('relative_unit.day').ios.app.includes('Day'));
});

test('duplicate mappings and incomplete language translations are rejected', () => {
  const duplicate = copy();
  duplicate.messages[1].android.push(duplicate.messages[0].android[0]);
  assert.throws(() => validate(duplicate), /Duplicate Android/);
  const missing = copy();
  delete missing.messages[0].translations['zh-Hans'];
  assert.throws(() => validate(missing), /Missing translation/);
  const apple = copy();
  apple.messages[1].ios.app.push(apple.messages[0].ios.app[0]);
  assert.throws(() => validate(apple), /Duplicate iOS/);
});

test('Android escapes XML, quotes, apostrophes and whitespace', () => {
  const fixture = copy();
  fixture.messages[0].translations.en = '  Tom\'s "list" & <items>\n@home  ';
  const result = renderAndroid(fixture, 'en');
  assert.ok(result.includes('"  Tom\\\'s \\"list\\" &amp; &lt;items&gt;\\n@home  "'));
});

test('migration preserves comments and unrelated Android resources byte-for-byte', () => {
  const source = '<resources>\r\n<!-- <string name="owned">example</string> -->\r\n    <string name="owned">old</string>\r\n    <string name="other">Untouched &amp; original</string>\r\n</resources>\r\n';
  const expected = source.replace('    <string name="owned">old</string>\r\n', '');
  assert.equal(removeAndroidOwned(source, new Set(['owned'])), expected);
});

test('Apple migration preserves comments, unrelated text and line endings, and is idempotent', () => {
  const original = '// "Reorder" is only an example.\r\n"Reorder" = "old";\r\n"Other" = "untouched";\r\n"Complete" = "完成";\r\n';
  const generated = renderApple(catalog, 'app', 'zh-Hans', original);
  assert.ok(generated.includes('// "Reorder" is only an example.\r\n'));
  assert.ok(generated.includes('"Other" = "untouched";\r\n'));
  assert.ok(generated.includes('"Complete" = "完成";\r\n'));
  assert.equal(generated.match(/"Reorder"\s*=/g).length, 1);
  assert.equal(renderApple(catalog, 'app', 'zh-Hans', generated), generated);
});

test('an added language generates both native formats and check mode never writes', async t => {
  const tempRoot = await fs.realpath(os.tmpdir());
  const directory = await fs.mkdtemp(path.join(tempRoot, 'chrono-l10n-'));
  t.after(async () => {
    const resolved = await fs.realpath(directory);
    if (!resolved.startsWith(tempRoot + path.sep)) throw new Error('Unsafe fixture cleanup path');
    await fs.rm(resolved, { recursive: true, force: true });
  });
  const fixture = copy();
  fixture.locales.push({ tag: 'ja', android: 'values-ja', ios: 'ja' });
  for (const message of fixture.messages) message.translations.ja = '日本語のテスト';
  await fs.mkdir(path.join(directory, 'localization'));
  await fs.writeFile(path.join(directory, 'localization/shared.json'), JSON.stringify(fixture));
  const appleRoot = path.join(directory, 'ITD');
  await fs.mkdir(appleRoot);
  const pending = await sync({ root: directory, appleRoot });
  assert.ok(pending.changed.includes('todo/src/main/res/values-ja/shared_strings.xml'));
  assert.ok(pending.changed.includes('ITD/TodoReminders/ja.lproj/Localizable.strings'));
  await assert.rejects(fs.access(path.join(directory, 'todo')), { code: 'ENOENT' });
  await sync({ root: directory, appleRoot, write: true });
  assert.equal((await sync({ root: directory, appleRoot })).changed.length, 0);
  const xml = path.join(directory, 'todo/src/main/res/values-ja/shared_strings.xml');
  const crlf = (await fs.readFile(xml, 'utf8')).replace(/\r?\n/g, '\r\n');
  await fs.writeFile(xml, crlf);
  assert.deepEqual((await sync({ root: directory, appleRoot })).changed, []);
  await fs.writeFile(xml, crlf.replace('日本語のテスト', '変更'));
  assert.deepEqual((await sync({ root: directory, appleRoot })).changed, ['todo/src/main/res/values-ja/shared_strings.xml']);
});

test('checked-in generated resources match the shared catalog', async () => {
  assert.deepEqual((await sync({ androidOnly: true })).changed, []);
});
