import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const enginePath = path.resolve(__dirname, '../lib/engine.js');

// Load engine.js with mocked getStorageMode so tests run cleanly without external npm packages
const engineSrc = fs.readFileSync(enginePath, 'utf8')
  .replace("import { getStorageMode } from './db.js';", "const getStorageMode = () => 'vercel-blob';");
const tmpFile = path.join(os.tmpdir(), `pw_engine_test_${Date.now()}.mjs`);
fs.writeFileSync(tmpFile, engineSrc, 'utf8');

try {
  const { createDemoStore, dispatchApi, LIMITS } = await import(pathToFileURL(tmpFile).href);
  const store = await createDemoStore();

  // 1. PINs are scrypt-hashed (no plaintext PIN)
  assert.equal(store.users.USR0001.pin, undefined);
  assert.equal(store.users.USR0001.pinHash.length, 64);

  // 2. Simultaneous Parent & Student sessions
  const pLogin = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9876543210', pin: '1234' }, null);
  const sLogin = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9123456780', pin: '1357' }, null);
  const pTok = pLogin.newSessionToken;
  const sTok = sLogin.newSessionToken;
  assert.ok(pTok && sTok && pTok !== sTok);

  // 3. Parent adds money & transfers ₹500 to Aarav -> Aarav immediately sees updated balance
  const balBefore = sLogin.data.state.user.balancePaise;
  await dispatchApi(store, 'POST', '/api/parent/add-money', {}, { amount: '1000', pin: '1234' }, pTok);
  await dispatchApi(store, 'POST', '/api/parent/transfer', {}, { childId: 'USR0002', amount: '500', note: 'Books', pin: '1234' }, pTok);
  const sState = await dispatchApi(store, 'GET', '/api/state', {}, {}, sTok);
  assert.equal(sState.data.user.balancePaise, balBefore + 50000);

  // 4. Jar create, Student pay, private note, receipt lookup
  await dispatchApi(store, 'POST', '/api/student/jars/create', {}, { title: 'Monitor', target: '5000', colorKey: 'travel' }, sTok);
  const pay = await dispatchApi(store, 'POST', '/api/student/pay', {}, { category: 'FOOD', method: 'MERCHANT', payee: 'Campus Cafe', amountRupeesStr: '150', pin: '1357' }, sTok);
  await dispatchApi(store, 'POST', '/api/notes/set', {}, { txnId: pay.data.txn.txnId, note: 'Team lunch' }, sTok);
  const rc = await dispatchApi(store, 'GET', '/api/receipts/find', { code: pay.data.txn.receiptCode }, {}, sTok);
  assert.equal(rc.data.myNote, 'Team lunch');

  // 5. Request create + Parent approve with raiseCap
  const req = await dispatchApi(store, 'POST', '/api/requests/create', {}, { amount: '300', category: 'FOOD', reason: 'Canteen' }, sTok);
  const app = await dispatchApi(store, 'POST', '/api/requests/approve', {}, { requestId: req.data.request.requestId, remark: 'Approved', raiseCap: true, pin: '1234' }, pTok);
  assert.ok(app.data.txn.txnId);

  // 6. Control-char injection rejected in validateText
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/notes/set', {}, { txnId: pay.data.txn.txnId, note: 'Line1\nInjected' }, sTok),
    /control characters/i
  );

  // 7. Register a real second family (Family B) and verify per-parent rollback isolation & name masking
  const famB = await dispatchApi(store, 'POST', '/api/auth/register', {}, { name: 'Meera Patel', mobile: '9888811111', pin: '4826' }, null);
  const pBTok = famB.newSessionToken;
  await dispatchApi(store, 'POST', '/api/parent/add-money', {}, { amount: '5000', pin: '4826' }, pBTok);
  const childB = await dispatchApi(store, 'POST', '/api/parent/add-child', {}, { name: 'Riya Patel', mobile: '9888822222', pin: '5917' }, pBTok);
  const childBId = childB.data.child.userId;

  // Toggle rollbackDemo on Family A (Mr Sharma) -> Family B transfer MUST succeed!
  await dispatchApi(store, 'POST', '/api/parent/rollback-demo', {}, { enabled: true }, pTok);
  const famBXfer = await dispatchApi(store, 'POST', '/api/parent/transfer', {}, { childId: childBId, amount: '500', note: 'Safe transfer', pin: '4826' }, pBTok);
  assert.equal(famBXfer.data.txn.status, 'SUCCESS');

  // Family A's own transfer rolls back atomically
  const pBalBefore = (await dispatchApi(store, 'GET', '/api/state', {}, {}, pTok)).data.user.balancePaise;
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/parent/transfer', {}, { childId: 'USR0002', amount: '200', note: 'Rollback test', pin: '1234' }, pTok),
    /rolled back/i
  );
  assert.equal((await dispatchApi(store, 'GET', '/api/state', {}, {}, pTok)).data.user.balancePaise, pBalBefore);

  // 8. Peer lookup masks non-family last name, keeps same-family full name
  const lookupOther = await dispatchApi(store, 'GET', '/api/student/lookup', { mobile: '9888822222' }, {}, sTok);
  assert.equal(lookupOther.data.found, true);
  assert.equal(lookupOther.data.name, 'Riya P.');
  const lookupSibling = await dispatchApi(store, 'GET', '/api/student/lookup', { mobile: '9123456781' }, {}, sTok);
  assert.equal(lookupSibling.data.name, 'Diya Sharma');

  // 9. Safe /api/demo/reset preserves real Family B while resetting Demo Family A!
  const resetRes = await dispatchApi(store, 'POST', '/api/demo/reset', {}, {}, null);
  assert.equal(resetRes.data.ok, true);
  assert.equal(resetRes.data.scopedToDemo, true);
  const famBStillAlive = await dispatchApi(store, 'GET', '/api/state', {}, {}, pBTok);
  assert.equal(famBStillAlive.data.user.name, 'Meera Patel');
  assert.equal(famBStillAlive.data.children.length, 1);

  // 10. Session revocation on PIN change (old device session invalidated, new rotated session works)
  const dev2 = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9888811111', pin: '4826' }, null);
  const oldTok = dev2.newSessionToken;
  const chg = await dispatchApi(store, 'POST', '/api/auth/change-pin', {}, { oldPin: '4826', newPin: '7391' }, pBTok);
  assert.ok(chg.newSessionToken && chg.newSessionToken !== pBTok);
  await assert.rejects(() => dispatchApi(store, 'GET', '/api/state', {}, {}, oldTok), /sign in/i);
  await assert.rejects(() => dispatchApi(store, 'GET', '/api/state', {}, {}, pBTok), /sign in/i);
  const rotatedTok = chg.newSessionToken;
  assert.equal((await dispatchApi(store, 'GET', '/api/state', {}, {}, rotatedTok)).data.user.name, 'Meera Patel');

  // 11. MAX_WALLET_BALANCE enforced on allowance payout, request approval, peer transfer, and limits
  const cBObj = store.users[childBId];
  cBObj.balancePaise = LIMITS.MAX_WALLET_BALANCE - 500; // ₹1,99,995.00
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/parent/limits', {}, { childId: childBId, caps: { FOOD: '300000' } }, rotatedTok),
    /cannot exceed/i
  );
  cBObj.monthlyAllowancePaise = 1000;
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/parent/allowances/pay', {}, { pin: '7391' }, rotatedTok),
    /cannot exceed/i
  );
  const sAarav2 = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9123456780', pin: '1357' }, null);
  const sTok2 = sAarav2.newSessionToken;
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/student/pay', {}, { category: 'MISC', method: 'MOBILE', payee: '9888822222', amountRupeesStr: '100', pin: '1357' }, sTok2),
    /cannot exceed/i
  );
  cBObj.balancePaise = 50000;

  // 12. 3-PIN lockout revokes sessions AND blocks incoming peer wallet transfers to locked account
  const diyaLogin = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9123456781', pin: '2468' }, null);
  const diyaTok = diyaLogin.newSessionToken;
  let locked = false;
  for (let i = 0; i < 3; i++) {
    try { await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9123456781', pin: '4321' }, null); }
    catch (e) { if (e.locked) locked = true; }
  }
  assert.equal(locked, true);
  await assert.rejects(() => dispatchApi(store, 'GET', '/api/state', {}, {}, diyaTok), /sign in/i);
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/student/pay', {}, { category: 'MISC', method: 'MOBILE', payee: '9123456781', amountRupeesStr: '50', pin: '1357' }, sTok2),
    /locked/i
  );

  // 13. Custom category cap (10 max) enforced
  for (let i = 1; i <= 9; i++) {
    await dispatchApi(store, 'POST', '/api/student/custom-categories', {}, { name: `Tag${i}` }, sTok2);
  }
  await assert.rejects(
    () => dispatchApi(store, 'POST', '/api/student/custom-categories', {}, { name: 'OverflowTag' }, sTok2),
    /Maximum of 10/i
  );

  // 14. Remove child revokes child sessions
  const childBLogin = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9888822222', pin: '5917' }, null);
  await dispatchApi(store, 'POST', '/api/parent/remove-child', {}, { childId: childBId, pin: '7391' }, rotatedTok);
  await assert.rejects(() => dispatchApi(store, 'GET', '/api/state', {}, {}, childBLogin.newSessionToken), /sign in/i);

  // 15. Monthly report + history + health
  const pLogin2 = await dispatchApi(store, 'POST', '/api/auth/login', {}, { mobile: '9876543210', pin: '1234' }, null);
  const rep = await dispatchApi(store, 'GET', '/api/reports/monthly', { studentId: 'USR0002' }, {}, pLogin2.newSessionToken);
  assert.ok(rep.data.totalSpent > 0);
  const hist = await dispatchApi(store, 'GET', '/api/history', { query: 'Canteen' }, {}, sTok2);
  assert.ok(hist.data.transactions.length >= 1);
  const health = await dispatchApi(store, 'GET', '/api/health', {}, {}, null);
  assert.equal(health.data.status, 'UP');

  console.log('SECURITY_AND_ENGINE_TESTS: 15/15 PASS');
} finally {
  if (fs.existsSync(tmpFile)) fs.unlinkSync(tmpFile);
}
