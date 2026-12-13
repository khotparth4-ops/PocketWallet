// PocketWallet Server-Side Domain Engine (Hardened: async scrypt, IST timezone, CAS-safe invariants)
import crypto from 'node:crypto';
import { promisify } from 'node:util';
import { getStorageMode } from './db.js';

const scryptAsync = promisify(crypto.scrypt);
const DEMO_IDS = new Set(['USR0001', 'USR0002', 'USR0003']);
const IST_OFFSET_MS = 5.5 * 60 * 60 * 1000;

export const LIMITS = {
  MIN_AMOUNT: 100,
  MAX_ADD_MONEY_PER_TXN: 5000000,
  MAX_WALLET_BALANCE: 20000000,
  MAX_TRANSFER_TO_CHILD_PER_TXN: 1500000,
  MAX_SPEND_PER_TXN: 500000,
  MAX_PIN_ATTEMPTS: 3,
  PIN_LENGTH: 4,
  PARENT_AUTO_UNLOCK_MINUTES: 30,
  NEAR_LIMIT_PERCENT: 80,
  MINI_STATEMENT_SIZE: 5,
  RECENT_ACTIVITY_SIZE: 8,
  MAX_CHILDREN_PER_PARENT: 5,
  MIN_NAME_LENGTH: 2,
  MAX_NAME_LENGTH: 40,
  MAX_TEXT_LENGTH: 50,
  MAX_NOTE_LENGTH: 100,
  MAX_JARS_PER_STUDENT: 4,
  MAX_CUSTOM_CATEGORIES: 10,
  MAX_PENDING_REQUESTS: 15,
  MAX_USERS: 200
};

const CATEGORIES = ['TRAVEL', 'FOOD', 'MISC'];
const SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000;

export class ApiError extends Error {
  constructor(message, status = 400, extra = {}) {
    super(message);
    this.status = status;
    Object.assign(this, extra);
  }
}

// ---------- Crypto (Async salted scrypt PIN hashing + SHA-256 session tokens) ----------

async function hashPin(pin, salt = crypto.randomBytes(16).toString('hex')) {
  const buf = await scryptAsync(String(pin), salt, 32);
  return { salt, hash: buf.toString('hex') };
}

async function verifyPinHash(pin, salt, expectedHash) {
  const actual = await scryptAsync(String(pin), salt, 32);
  const expected = Buffer.from(expectedHash, 'hex');
  return actual.length === expected.length && crypto.timingSafeEqual(actual, expected);
}

export function hashToken(rawToken) {
  return crypto.createHash('sha256').update(String(rawToken)).digest('hex');
}

export function generateSessionToken() {
  return crypto.randomBytes(32).toString('hex');
}

// ---------- Formatting & Validation Helpers ----------

function formatMoney(paise) {
  const n = Number(paise || 0);
  const sign = n < 0 ? '-' : '';
  const abs = Math.abs(Math.round(n));
  const rupees = Math.floor(abs / 100);
  const rem = abs % 100;
  return `${sign}₹${rupees.toLocaleString('en-US')}.${String(rem).padStart(2, '0')}`;
}

function formatType(type, categoryLabel) {
  switch (type) {
    case 'ADD_MONEY': return 'Bank Top-up';
    case 'TRANSFER_TO_CHILD': return 'Pocket Money';
    case 'REQUEST_PAYOUT': return 'Approved Request';
    case 'CHILD_REMOVED': return 'Account Closed Return';
    case 'WALLET_TRANSFER': return 'Wallet Transfer';
    case 'SPEND': return categoryLabel ? `${categoryLabel} Payment` : 'Payment';
    default: return String(type || '');
  }
}

function toIstDate(input) {
  const d = input instanceof Date ? input : new Date(input);
  if (isNaN(d.getTime())) return null;
  return new Date(d.getTime() + IST_OFFSET_MS);
}

function formatShortDate(iso) {
  const d = toIstDate(iso);
  if (!d) return String(iso || '');
  const months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
  return `${String(d.getUTCDate()).padStart(2, '0')} ${months[d.getUTCMonth()]} ${d.getUTCFullYear()}, ${String(d.getUTCHours()).padStart(2, '0')}:${String(d.getUTCMinutes()).padStart(2, '0')}`;
}

function currentYearMonth() {
  const d = toIstDate(Date.now());
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, '0')}`;
}

function yearMonthOf(iso) {
  const d = toIstDate(iso);
  if (!d) return currentYearMonth();
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, '0')}`;
}

function parseRupees(str, allowZero = false) {
  const clean = String(str ?? '').trim().replace(/,/g, '');
  if (!clean || !/^-?\d+(\.\d{1,2})?$/.test(clean)) throw new ApiError('Enter a valid amount (up to 2 decimal places).');
  const val = Math.round(parseFloat(clean) * 100);
  if (!allowZero && val < LIMITS.MIN_AMOUNT) throw new ApiError('Amount must be at least ₹1.00.');
  if (allowZero && val < 0) throw new ApiError('Amount cannot be negative.');
  return val;
}

function validateName(s) {
  const clean = String(s || '').trim().replace(/\s+/g, ' ');
  if (clean.length < LIMITS.MIN_NAME_LENGTH || clean.length > LIMITS.MAX_NAME_LENGTH || !/^[A-Za-z][A-Za-z .'-]*$/.test(clean)) {
    throw new ApiError('Name must be 2 to 40 letters.');
  }
  return clean;
}

function validateMobile(s) {
  const clean = String(s || '').trim();
  if (!/^[6-9][0-9]{9}$/.test(clean)) throw new ApiError('Mobile must be 10 digits starting with 6, 7, 8, or 9.');
  return clean;
}

function validatePinFormat(s, checkWeak = false) {
  const clean = String(s || '').trim();
  if (!/^[0-9]{4}$/.test(clean)) throw new ApiError('PIN must be exactly 4 digits.');
  if (checkWeak) {
    if (/^(\d)\1{3}$/.test(clean)) throw new ApiError('Avoid weak PINs with all identical digits (like 1111).');
    if ('0123456789 9876543210'.includes(clean)) throw new ApiError('Avoid sequential PINs (like 1234 or 4321).');
  }
  return clean;
}

function validateText(s, field, maxLen = LIMITS.MAX_TEXT_LENGTH, optional = false) {
  const clean = String(s || '').trim();
  if (!clean) {
    if (optional) return '';
    throw new ApiError(`${field} cannot be empty.`);
  }
  if (clean.length > maxLen) throw new ApiError(`${field} must be at most ${maxLen} characters.`);
  if (/[\x00-\x1F\x7F]/.test(clean)) throw new ApiError(`${field} cannot contain control characters.`);
  return clean;
}

function receiptCodeOf(t) {
  const d = toIstDate(t.timestamp) || toIstDate(Date.now());
  const ymd = `${d.getUTCFullYear()}${String(d.getUTCMonth() + 1).padStart(2, '0')}${String(d.getUTCDate()).padStart(2, '0')}`;
  return `PW-${ymd}-${t.txnId}`;
}

function assertCreditCapacity(user, paise, label = 'Wallet') {
  if (!Number.isInteger(paise) || paise <= 0) throw new ApiError('Invalid credit amount.');
  if (user.balancePaise + paise > LIMITS.MAX_WALLET_BALANCE) {
    throw new ApiError(`${label} balance cannot exceed ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
  }
}

function maskPeerName(fullName) {
  const parts = String(fullName || '').trim().split(/\s+/).filter(Boolean);
  if (parts.length <= 1) return parts[0] || 'User';
  return `${parts[0]} ${parts[parts.length - 1][0]}.`;
}

function nextId(store, key, prefix, pad) {
  store.counters[key] = (store.counters[key] || 0) + 1;
  return `${prefix}${String(store.counters[key]).padStart(pad, '0')}`;
}

async function makeUser({ userId, name, mobile, role, pin, parentId = null, walletId, balancePaise = 0, caps = {}, lowBalanceThreshold = 0, monthlyAllowancePaise = 0 }) {
  const { salt, hash } = await hashPin(pin);
  return {
    userId, name, mobile, role,
    pinSalt: salt, pinHash: hash,
    failedAttempts: 0, locked: false, lockedUntil: null,
    parentId, walletId, balancePaise,
    caps: { TRAVEL: caps.TRAVEL ?? null, FOOD: caps.FOOD ?? null, MISC: caps.MISC ?? null },
    oneMonthBoost: {},
    customCategories: [],
    lowBalanceThreshold, monthlyAllowancePaise, lastAllowanceMonth: null,
    rollbackDemo: false,
    removed: false,
    inbox: [],
    privateNotes: {}
  };
}

export async function createDemoStore() {
  const now = Date.now();
  const ago = hrs => new Date(now - hrs * 3600000).toISOString();
  const store = {
    version: 1,
    updatedAt: new Date().toISOString(),
    counters: { user: 3, wallet: 3, txn: 7, req: 1, goal: 2, notif: 3 },
    sessions: {},
    users: {},
    ledger: [],
    requests: [],
    goals: []
  };

  const parent = await makeUser({ userId: 'USR0001', name: 'Mr Sharma', mobile: '9876543210', role: 'PARENT', pin: '1234', walletId: 'WAL0001', balancePaise: 2000000 });
  const aarav = await makeUser({
    userId: 'USR0002', name: 'Aarav Sharma', mobile: '9123456780', role: 'STUDENT', pin: '1357',
    parentId: 'USR0001', walletId: 'WAL0002', balancePaise: 513000,
    caps: { TRAVEL: 200000, FOOD: 300000, MISC: 100000 },
    lowBalanceThreshold: 50000, monthlyAllowancePaise: 400000
  });
  const diya = await makeUser({
    userId: 'USR0003', name: 'Diya Sharma', mobile: '9123456781', role: 'STUDENT', pin: '2468',
    parentId: 'USR0001', walletId: 'WAL0003', balancePaise: 95000,
    caps: { TRAVEL: 150000, FOOD: 200000, MISC: null },
    lowBalanceThreshold: 50000, monthlyAllowancePaise: 300000
  });
  aarav.customCategories = ['Books'];
  parent.inbox.push({ notifId: 'NTF0001', type: 'MONEY_REQUEST', message: 'Aarav Sharma requested ₹500.00 for Food (Exam week canteen).', timestamp: ago(3), read: false });
  aarav.inbox.push({ notifId: 'NTF0002', type: 'MONEY_RECEIVED', message: 'Received ₹4,000.00 from Mr Sharma.', timestamp: ago(48), read: false });
  diya.inbox.push({ notifId: 'NTF0003', type: 'MONEY_RECEIVED', message: 'Received ₹2,000.00 from Mr Sharma.', timestamp: ago(40), read: false });

  store.users[parent.userId] = parent;
  store.users[aarav.userId] = aarav;
  store.users[diya.userId] = diya;

  store.ledger = [
    { txnId: 'TXN0001', type: 'ADD_MONEY', fromUserId: null, toUserId: 'USR0001', fromName: 'Bank Account', toName: 'Mr Sharma', amountPaise: 2600000, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note: 'Monthly family budget', timestamp: ago(72) },
    { txnId: 'TXN0002', type: 'TRANSFER_TO_CHILD', fromUserId: 'USR0001', toUserId: 'USR0002', fromName: 'Mr Sharma', toName: 'Aarav Sharma', amountPaise: 400000, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note: 'Monthly allowance', timestamp: ago(48) },
    { txnId: 'TXN0003', type: 'TRANSFER_TO_CHILD', fromUserId: 'USR0001', toUserId: 'USR0003', fromName: 'Mr Sharma', toName: 'Diya Sharma', amountPaise: 200000, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note: 'Pocket money', timestamp: ago(40) },
    { txnId: 'TXN0004', type: 'SPEND', fromUserId: 'USR0002', toUserId: null, fromName: 'Aarav Sharma', toName: 'Metro Card Recharge', amountPaise: 12000, category: 'TRAVEL', customCategory: null, payMethod: 'UPI', status: 'SUCCESS', note: 'College commute', timestamp: ago(28) },
    { txnId: 'TXN0005', type: 'SPEND', fromUserId: 'USR0002', toUserId: null, fromName: 'Aarav Sharma', toName: 'Campus Canteen', amountPaise: 35000, category: 'FOOD', customCategory: null, payMethod: 'MERCHANT', status: 'SUCCESS', note: 'Lunch with friends', timestamp: ago(18) },
    { txnId: 'TXN0006', type: 'SPEND', fromUserId: 'USR0002', toUserId: null, fromName: 'Aarav Sharma', toName: 'Stationery Shop', amountPaise: 30000, category: 'MISC', customCategory: 'Books', payMethod: 'MERCHANT', status: 'SUCCESS', note: 'Lab manual', timestamp: ago(9) },
    { txnId: 'TXN0007', type: 'SPEND', fromUserId: 'USR0003', toUserId: null, fromName: 'Diya Sharma', toName: 'Cafe Coffee', amountPaise: 18000, category: 'FOOD', customCategory: null, payMethod: 'UPI', status: 'SUCCESS', note: 'Study snacks', timestamp: ago(5) }
  ];

  store.requests = [
    { requestId: 'REQ0001', studentId: 'USR0002', parentId: 'USR0001', amountPaise: 50000, category: 'FOOD', reason: 'Exam week canteen', status: 'PENDING', parentRemark: null, capRaised: false, payoutTxnId: null, createdAt: ago(3), resolvedAt: null }
  ];

  store.goals = [
    { goalId: 'JAR0001', studentId: 'USR0002', title: 'Headphones', targetPaise: 250000, savedPaise: 85000, colorKey: 'travel' },
    { goalId: 'JAR0002', studentId: 'USR0002', title: 'College Trip', targetPaise: 400000, savedPaise: 120000, colorKey: 'food' }
  ];

  return store;
}

// ---------- Domain Operations ----------

function notify(store, user, type, message) {
  if (!user) return;
  user.inbox.unshift({ notifId: nextId(store, 'notif', 'NTF', 4), type, message, timestamp: new Date().toISOString(), read: false });
  if (user.inbox.length > 50) user.inbox.length = 50;
}

function findByMobile(store, mobile) {
  return Object.values(store.users).find(u => !u.removed && u.mobile === mobile) || null;
}

function getChildren(store, parentId) {
  return Object.values(store.users).filter(u => !u.removed && u.role === 'STUDENT' && u.parentId === parentId);
}

function totalSavedInJars(store, studentId) {
  return store.goals.filter(g => g.studentId === studentId).reduce((s, g) => s + g.savedPaise, 0);
}

function effectiveCap(student, cat, ym) {
  const base = student.caps[cat];
  if (base === null || base === undefined) return null;
  const boost = (student.oneMonthBoost && student.oneMonthBoost[`${ym}:${cat}`]) || 0;
  return base + boost;
}

function buildMonthlyReport(store, student, ym) {
  const txns = store.ledger.filter(t => yearMonthOf(t.timestamp) === ym);
  let totalReceived = 0, totalSpent = 0, failedSpends = 0;
  const spentByCat = { TRAVEL: 0, FOOD: 0, MISC: 0 };

  for (const t of txns) {
    if (t.toUserId === student.userId && t.status === 'SUCCESS') totalReceived += t.amountPaise;
    if (t.fromUserId === student.userId && (t.type === 'SPEND' || t.type === 'WALLET_TRANSFER')) {
      if (t.status === 'SUCCESS') {
        totalSpent += t.amountPaise;
        if (t.category && spentByCat[t.category] !== undefined) spentByCat[t.category] += t.amountPaise;
      } else if (t.status === 'FAILED') {
        failedSpends++;
      }
    }
  }

  const categories = {};
  let totalLeftInLimits = 0;
  for (const cat of CATEGORIES) {
    const cap = effectiveCap(student, cat, ym);
    const spent = spentByCat[cat];
    const remaining = cap === null ? null : Math.max(0, cap - spent);
    const notesLeft = cap === null ? null : (cap === 0 ? 0 : Math.min(10, Math.max(0, Math.ceil((remaining / cap) * 10))));
    if (remaining !== null) totalLeftInLimits += remaining;
    categories[cat] = { spent, cap, remaining, notesLeft };
  }

  const [y, m] = ym.split('-');
  const mNames = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
  const headline = `${student.name} · ${mNames[Number(m) - 1]} ${y}`;
  return { studentId: student.userId, month: ym, headline, totalReceived, totalSpent, failedSpends, totalLeftInLimits, categories };
}

function isVisibleTo(store, user, txn) {
  if (txn.fromUserId === user.userId || txn.toUserId === user.userId) return true;
  if (user.role === 'PARENT') {
    const kidIds = new Set(Object.values(store.users).filter(u => u.parentId === user.userId).map(u => u.userId));
    return kidIds.has(txn.fromUserId) || kidIds.has(txn.toUserId);
  }
  return false;
}

function txnDto(txn, viewer) {
  const catLabel = txn.customCategory || txn.category || null;
  const direction = txn.toUserId === viewer.userId ? 'IN' : 'OUT';
  return {
    txnId: txn.txnId,
    receiptCode: receiptCodeOf(txn),
    type: txn.type,
    typeLabel: formatType(txn.type, catLabel),
    fromUserId: txn.fromUserId,
    toUserId: txn.toUserId,
    fromName: txn.fromName,
    toName: txn.toName,
    amountPaise: txn.amountPaise,
    category: txn.category,
    categoryLabel: catLabel,
    status: txn.status,
    note: txn.note,
    timestamp: txn.timestamp,
    direction,
    myNote: (viewer.privateNotes && viewer.privateNotes[txn.txnId]) || null
  };
}

function receiptTextOf(txn, viewer) {
  const dto = txnDto(txn, viewer);
  return [
    '========================================',
    '          POCKETWALLET RECEIPT          ',
    '========================================',
    `Receipt No : ${dto.receiptCode}`,
    `Txn ID     : ${dto.txnId}`,
    `Date       : ${formatShortDate(dto.timestamp)}`,
    `Type       : ${dto.typeLabel}`,
    `From       : ${dto.fromName}`,
    `To         : ${dto.toName}`,
    dto.categoryLabel ? `Category   : ${dto.categoryLabel}` : null,
    `Amount     : ${formatMoney(dto.amountPaise)}`,
    `Status     : ${dto.status}`,
    dto.note ? `Details    : ${dto.note}` : null,
    dto.myNote ? `My Note    : ${dto.myNote}` : null,
    '----------------------------------------',
    'Simulation only. No real money involved.',
    '========================================'
  ].filter(Boolean).join('\n');
}

function revokeUserSessions(store, userId, keepTokenHash = null) {
  if (!store.sessions) return;
  for (const [hash, sess] of Object.entries(store.sessions)) {
    if (sess.userId === userId && hash !== keepTokenHash) {
      delete store.sessions[hash];
    }
  }
}

async function verifyUserPin(store, user, rawPin) {
  if (user.locked) {
    if (user.role === 'PARENT' && user.lockedUntil && Date.now() >= new Date(user.lockedUntil).getTime()) {
      user.locked = false;
      user.failedAttempts = 0;
      user.lockedUntil = null;
    } else {
      const msg = user.role === 'PARENT'
        ? 'Account locked after 3 wrong PINs. Wait 30 minutes or reset demo.'
        : 'Account locked after 3 wrong PINs. Ask your parent to unlock it.';
      throw new ApiError(msg, 400, { locked: true });
    }
  }
  const clean = validatePinFormat(rawPin, false);
  if (!(await verifyPinHash(clean, user.pinSalt, user.pinHash))) {
    user.failedAttempts = (user.failedAttempts || 0) + 1;
    if (user.failedAttempts >= LIMITS.MAX_PIN_ATTEMPTS) {
      user.locked = true;
      if (user.role === 'PARENT') user.lockedUntil = new Date(Date.now() + LIMITS.PARENT_AUTO_UNLOCK_MINUTES * 60000).toISOString();
      revokeUserSessions(store, user.userId);
      throw new ApiError('3 wrong PIN attempts. Account is now locked.', 400, { locked: true });
    }
    const left = LIMITS.MAX_PIN_ATTEMPTS - user.failedAttempts;
    throw new ApiError(`Wrong PIN. ${left} attempt(s) left before lock.`);
  }
  user.failedAttempts = 0;
}

function buildState(store, user) {
  const ym = currentYearMonth();
  const isParent = user.role === 'PARENT';
  const children = isParent ? getChildren(store, user.userId) : [];
  const savedJars = isParent ? 0 : totalSavedInJars(store, user.userId);
  const currentMonthReports = {};

  if (isParent) {
    for (const c of children) currentMonthReports[c.userId] = buildMonthlyReport(store, c, ym);
  } else {
    currentMonthReports[user.userId] = buildMonthlyReport(store, user, ym);
  }

  const dueKids = children.filter(c => c.monthlyAllowancePaise > 0 && c.lastAllowanceMonth !== ym);
  const recentActivity = store.ledger
    .filter(t => isVisibleTo(store, user, t))
    .slice().sort((a, b) => new Date(b.timestamp) - new Date(a.timestamp))
    .slice(0, LIMITS.RECENT_ACTIVITY_SIZE)
    .map(t => txnDto(t, user));

  const parentObj = !isParent && user.parentId ? store.users[user.parentId] : null;
  const pendingRequests = isParent
    ? store.requests.filter(r => r.parentId === user.userId && r.status === 'PENDING').map(r => ({ ...r, studentName: store.users[r.studentId]?.name || 'Student' }))
    : [];
  const resolvedRequests = isParent
    ? store.requests.filter(r => r.parentId === user.userId && r.status !== 'PENDING').map(r => ({ ...r, studentName: store.users[r.studentId]?.name || 'Student' }))
    : [];
  const myRequests = !isParent
    ? store.requests.filter(r => r.studentId === user.userId).slice().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
    : [];
  const savingsJars = !isParent
    ? store.goals.filter(g => g.studentId === user.userId).map(g => ({ ...g, percentComplete: Math.min(100, Math.round((g.savedPaise / Math.max(1, g.targetPaise)) * 100)) }))
    : [];

  return {
    mode: 'server',
    storage: getStorageMode(),
    limits: LIMITS,
    rollbackDemo: isParent ? Boolean(user.rollbackDemo) : false,
    user: {
      userId: user.userId,
      name: user.name,
      mobile: user.mobile,
      role: user.role,
      walletId: user.walletId,
      balancePaise: user.balancePaise,
      freeBalancePaise: Math.max(0, user.balancePaise - savedJars)
    },
    parentName: parentObj ? parentObj.name : null,
    children: children.map(c => ({
      userId: c.userId,
      name: c.name,
      mobile: c.mobile,
      walletId: c.walletId,
      balancePaise: c.balancePaise,
      locked: c.locked,
      caps: { ...c.caps },
      unsetCaps: CATEGORIES.filter(k => c.caps[k] === null || c.caps[k] === undefined),
      lowBalanceThreshold: c.lowBalanceThreshold,
      monthlyAllowancePaise: c.monthlyAllowancePaise,
      lastAllowanceMonth: c.lastAllowanceMonth
    })),
    dueAllowanceCount: dueKids.length,
    dueAllowanceTotalPaise: dueKids.reduce((s, c) => s + c.monthlyAllowancePaise, 0),
    currentMonthReports,
    pendingRequests,
    resolvedRequests,
    myRequests,
    savingsJars,
    totalSavedInJars: savedJars,
    customCategories: user.customCategories || [],
    recentActivity,
    notifications: user.inbox || [],
    unreadCount: (user.inbox || []).filter(n => !n.read).length
  };
}

function getSessionUser(store, sessionToken) {
  if (!sessionToken) return null;
  const hash = hashToken(sessionToken);
  const sess = store.sessions && store.sessions[hash];
  if (!sess) return null;
  if (Date.now() > sess.expiresAt) {
    delete store.sessions[hash];
    return null;
  }
  const u = store.users[sess.userId];
  if (!u || u.removed || u.locked) return null;
  return u;
}

function createSession(store, userId) {
  if (!store.sessions) store.sessions = {};
  // Prune expired sessions occasionally
  const now = Date.now();
  for (const [k, v] of Object.entries(store.sessions)) {
    if (now > v.expiresAt) delete store.sessions[k];
  }
  const raw = generateSessionToken();
  store.sessions[hashToken(raw)] = { userId, expiresAt: now + SESSION_TTL_MS };
  return raw;
}

function requireUser(store, sessionToken, role = null) {
  const u = getSessionUser(store, sessionToken);
  if (!u) throw new ApiError('Please sign in first.', 401);
  if (role && u.role !== role) throw new ApiError('Unauthorized for this role.', 403);
  return u;
}

// ---------- Unified API Dispatcher (All 32 Endpoints) ----------

export async function dispatchApi(store, method, path, query, body, sessionToken) {
  let mutated = false;
  let newSessionToken = null;
  let clearSession = false;

  const done = (data) => ({ data, mutated, newSessionToken, clearSession });

  switch (path) {
    case '/api/health':
      return done({ ok: true, status: 'UP', mode: 'server', storage: getStorageMode(), version: store.version || 1 });

    case '/api/init': {
      const u = getSessionUser(store, sessionToken);
      const st = u ? buildState(store, u) : null;
      return done({
        mode: 'server',
        storage: getStorageMode(),
        hasDemo: Boolean(findByMobile(store, '9876543210')),
        user: st ? st.user : null,
        state: st
      });
    }

    case '/api/state': {
      const u = requireUser(store, sessionToken);
      return done(buildState(store, u));
    }

    case '/api/auth/login': {
      const mob = validateMobile(body.mobile);
      const u = findByMobile(store, mob);
      if (!u) throw new ApiError('Invalid mobile number or PIN.');
      try {
        await verifyUserPin(store, u, body.pin);
      } catch (ex) {
        mutated = true;
        throw Object.assign(ex, { _mutated: true });
      }
      newSessionToken = createSession(store, u.userId);
      mutated = true;
      const st = buildState(store, u);
      return done({ user: st.user, state: st });
    }

    case '/api/auth/register': {
      const activeUsers = Object.values(store.users).filter(u => !u.removed).length;
      if (activeUsers >= LIMITS.MAX_USERS) throw new ApiError('Demo server user limit reached. Please contact admin.', 503);
      const name = validateName(body.name);
      const mobile = validateMobile(body.mobile);
      const pin = validatePinFormat(body.pin, true);
      if (findByMobile(store, mobile)) throw new ApiError('That mobile number is already registered.');
      const userId = nextId(store, 'user', 'USR', 4);
      const walletId = nextId(store, 'wallet', 'WAL', 4);
      const p = await makeUser({ userId, name, mobile, role: 'PARENT', pin, walletId });
      store.users[userId] = p;
      newSessionToken = createSession(store, userId);
      mutated = true;
      const st = buildState(store, p);
      return done({ user: st.user, state: st });
    }

    case '/api/auth/logout': {
      if (sessionToken && store.sessions) {
        delete store.sessions[hashToken(sessionToken)];
        mutated = true;
      }
      clearSession = true;
      return done({ ok: true });
    }

    case '/api/auth/change-pin': {
      const u = requireUser(store, sessionToken);
      try { await verifyUserPin(store, u, body.oldPin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const newPin = validatePinFormat(body.newPin, true);
      if (await verifyPinHash(newPin, u.pinSalt, u.pinHash)) throw new ApiError('New PIN must be different from your current PIN.');
      const { salt, hash } = await hashPin(newPin);
      u.pinSalt = salt; u.pinHash = hash;
      // Revoke all previous sessions across other devices and rotate current session
      revokeUserSessions(store, u.userId);
      newSessionToken = createSession(store, u.userId);
      mutated = true;
      return done({ state: buildState(store, u) });
    }

    case '/api/demo/reset': {
      // Safe demo reset: restores ONLY built-in demo accounts (USR0001..USR0003) and
      // preserves any real registered families so anonymous callers cannot wipe custom users.
      const fresh = await createDemoStore();
      const hasCustomUsers = Object.keys(store.users || {}).some(id => !DEMO_IDS.has(id));
      if (!hasCustomUsers) {
        const curVersion = store.version || 1;
        Object.keys(store).forEach(k => delete store[k]);
        Object.assign(store, fresh, { version: curVersion });
        clearSession = true;
      } else {
        // Restore demo users (USR0001..USR0003) and demo records only
        for (const id of DEMO_IDS) {
          store.users[id] = fresh.users[id];
          revokeUserSessions(store, id);
        }
        // Remove any children added specifically under demo parent USR0001
        for (const [id, u] of Object.entries(store.users)) {
          if (!DEMO_IDS.has(id) && u.parentId === 'USR0001') {
            revokeUserSessions(store, id);
            delete store.users[id];
          }
        }
        const isDemoTxn = (t) => (t.fromUserId && DEMO_IDS.has(t.fromUserId)) || (t.toUserId && DEMO_IDS.has(t.toUserId));
        store.ledger = [...fresh.ledger, ...store.ledger.filter(t => !isDemoTxn(t))];
        store.requests = [...fresh.requests, ...store.requests.filter(r => !DEMO_IDS.has(r.studentId) && !DEMO_IDS.has(r.parentId))];
        store.goals = [...fresh.goals, ...store.goals.filter(g => !DEMO_IDS.has(g.studentId))];
        const caller = getSessionUser(store, sessionToken);
        if (!caller || DEMO_IDS.has(caller.userId)) clearSession = true;
      }
      mutated = true;
      return done({ ok: true, scopedToDemo: hasCustomUsers });
    }

    // ---------- PARENT ENDPOINTS ----------
    case '/api/parent/add-money': {
      const p = requireUser(store, sessionToken, 'PARENT');
      try { await verifyUserPin(store, p, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const paise = parseRupees(body.amount);
      if (paise > LIMITS.MAX_ADD_MONEY_PER_TXN) throw new ApiError('Maximum ₹50,000.00 per top-up.');
      assertCreditCapacity(p, paise, 'Wallet');
      p.balancePaise += paise;
      const txn = { txnId: nextId(store, 'txn', 'TXN', 4), type: 'ADD_MONEY', fromUserId: null, toUserId: p.userId, fromName: 'Bank Account', toName: p.name, amountPaise: paise, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note: 'Bank top-up', timestamp: new Date().toISOString() };
      store.ledger.push(txn);
      mutated = true;
      return done({ txn: txnDto(txn, p), state: buildState(store, p) });
    }

    case '/api/parent/add-child': {
      const p = requireUser(store, sessionToken, 'PARENT');
      if (getChildren(store, p.userId).length >= LIMITS.MAX_CHILDREN_PER_PARENT) throw new ApiError('Maximum of 5 child accounts reached.');
      const activeUsers = Object.values(store.users).filter(u => !u.removed).length;
      if (activeUsers >= LIMITS.MAX_USERS) throw new ApiError('Demo server user limit reached.', 503);
      const name = validateName(body.name);
      const mobile = validateMobile(body.mobile);
      const pin = validatePinFormat(body.pin, true);
      if (findByMobile(store, mobile)) throw new ApiError('Mobile number already in use.');
      const userId = nextId(store, 'user', 'USR', 4);
      const walletId = nextId(store, 'wallet', 'WAL', 4);
      const child = await makeUser({ userId, name, mobile, role: 'STUDENT', pin, parentId: p.userId, walletId });
      store.users[userId] = child;
      mutated = true;
      return done({ child: { userId, name, mobile, walletId }, state: buildState(store, p) });
    }

    case '/api/parent/rename-child': {
      const p = requireUser(store, sessionToken, 'PARENT');
      try { await verifyUserPin(store, p, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const c = store.users[body.childId];
      if (!c || c.removed || c.parentId !== p.userId) throw new ApiError('Child not found.');
      c.name = validateName(body.newName);
      mutated = true;
      return done({ state: buildState(store, p) });
    }

    case '/api/parent/remove-child': {
      const p = requireUser(store, sessionToken, 'PARENT');
      try { await verifyUserPin(store, p, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const c = store.users[body.childId];
      if (!c || c.removed || c.parentId !== p.userId) throw new ApiError('Child not found.');
      const returnedPaise = c.balancePaise;
      if (returnedPaise > 0) {
        assertCreditCapacity(p, returnedPaise, 'Parent wallet');
        p.balancePaise += returnedPaise;
        c.balancePaise = 0;
        store.ledger.push({ txnId: nextId(store, 'txn', 'TXN', 4), type: 'CHILD_REMOVED', fromUserId: c.userId, toUserId: p.userId, fromName: `${c.name} (removed)`, toName: p.name, amountPaise: returnedPaise, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note: 'Account closed balance return', timestamp: new Date().toISOString() });
      }
      c.removed = true;
      c.name = `${c.name} (removed)`;
      revokeUserSessions(store, c.userId);
      for (const r of store.requests) {
        if (r.studentId === c.userId && r.status === 'PENDING') { r.status = 'REJECTED'; r.parentRemark = 'Account removed'; r.resolvedAt = new Date().toISOString(); }
      }
      store.goals = store.goals.filter(g => g.studentId !== c.userId);
      mutated = true;
      return done({ returnedPaise, state: buildState(store, p) });
    }

    case '/api/parent/unlock-child': {
      const p = requireUser(store, sessionToken, 'PARENT');
      const c = store.users[body.childId];
      if (!c || c.removed || c.parentId !== p.userId) throw new ApiError('Child not found.');
      c.locked = false; c.failedAttempts = 0; c.lockedUntil = null;
      notify(store, c, 'ACCOUNT_UNLOCKED', `${p.name} unlocked your wallet.`);
      mutated = true;
      return done({ state: buildState(store, p) });
    }

    case '/api/parent/transfer': {
      const p = requireUser(store, sessionToken, 'PARENT');
      try { await verifyUserPin(store, p, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const c = store.users[body.childId];
      if (!c || c.removed || c.parentId !== p.userId) throw new ApiError('Child not found.');
      const paise = parseRupees(body.amount);
      if (paise > LIMITS.MAX_TRANSFER_TO_CHILD_PER_TXN) throw new ApiError('Maximum ₹15,000.00 per child transfer.');
      if (paise > p.balancePaise) throw new ApiError('Insufficient parent balance.');
      assertCreditCapacity(c, paise, `${c.name}'s wallet`);
      const note = validateText(body.note, 'Note', LIMITS.MAX_TEXT_LENGTH, true) || 'Pocket money';
      if (p.rollbackDemo) {
        p.rollbackDemo = false;
        store.ledger.push({ txnId: nextId(store, 'txn', 'TXN', 4), type: 'TRANSFER_TO_CHILD', fromUserId: p.userId, toUserId: c.userId, fromName: p.name, toName: c.name, amountPaise: paise, category: null, customCategory: null, payMethod: null, status: 'ROLLED_BACK', note: `${note} (simulated credit failure rolled back)`, timestamp: new Date().toISOString() });
        mutated = true;
        throw Object.assign(new ApiError('Simulated credit failure! Transfer rolled back and funds returned.'), { _mutated: true });
      }
      p.balancePaise -= paise;
      c.balancePaise += paise;
      const txn = { txnId: nextId(store, 'txn', 'TXN', 4), type: 'TRANSFER_TO_CHILD', fromUserId: p.userId, toUserId: c.userId, fromName: p.name, toName: c.name, amountPaise: paise, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note, timestamp: new Date().toISOString() };
      store.ledger.push(txn);
      notify(store, c, 'MONEY_RECEIVED', `Received ${formatMoney(paise)} from ${p.name}.`);
      mutated = true;
      return done({ txn: txnDto(txn, p), state: buildState(store, p) });
    }

    case '/api/parent/limits': {
      const p = requireUser(store, sessionToken, 'PARENT');
      const c = store.users[body.childId];
      if (!c || c.removed || c.parentId !== p.userId) throw new ApiError('Child not found.');
      const caps = body.caps || {};
      const nextCaps = { ...c.caps };
      for (const k of CATEGORIES) {
        const raw = caps[k];
        if (raw === null || raw === undefined || String(raw).trim() === '') nextCaps[k] = null;
        else {
          const val = parseRupees(raw, false);
          if (val > LIMITS.MAX_WALLET_BALANCE) throw new ApiError(`${k} cap cannot exceed ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
          nextCaps[k] = val;
        }
      }
      const nextLow = String(body.lowBalance ?? '').trim() === '' ? 0 : parseRupees(body.lowBalance, true);
      const nextAllow = String(body.monthlyAllowance ?? '').trim() === '' ? 0 : parseRupees(body.monthlyAllowance, true);
      if (nextLow > LIMITS.MAX_WALLET_BALANCE) throw new ApiError(`Low-balance threshold cannot exceed ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
      if (nextAllow > LIMITS.MAX_WALLET_BALANCE) throw new ApiError(`Monthly allowance cannot exceed ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
      c.caps = nextCaps;
      c.lowBalanceThreshold = nextLow;
      c.monthlyAllowancePaise = nextAllow;
      mutated = true;
      return done({ state: buildState(store, p) });
    }

    case '/api/parent/allowances/pay': {
      const p = requireUser(store, sessionToken, 'PARENT');
      try { await verifyUserPin(store, p, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const ym = currentYearMonth();
      const due = getChildren(store, p.userId).filter(c => c.monthlyAllowancePaise > 0 && c.lastAllowanceMonth !== ym);
      if (!due.length) throw new ApiError('No monthly allowances are due this month.');
      const total = due.reduce((s, c) => s + c.monthlyAllowancePaise, 0);
      if (total > p.balancePaise) throw new ApiError(`Need ${formatMoney(total)} to pay all due allowances.`);
      // Pre-validate every child's balance ceiling before any mutation (all-or-nothing atomicity)
      for (const c of due) {
        assertCreditCapacity(c, c.monthlyAllowancePaise, `${c.name}'s wallet`);
      }
      for (const c of due) {
        p.balancePaise -= c.monthlyAllowancePaise;
        c.balancePaise += c.monthlyAllowancePaise;
        c.lastAllowanceMonth = ym;
        store.ledger.push({ txnId: nextId(store, 'txn', 'TXN', 4), type: 'TRANSFER_TO_CHILD', fromUserId: p.userId, toUserId: c.userId, fromName: p.name, toName: c.name, amountPaise: c.monthlyAllowancePaise, category: null, customCategory: null, payMethod: null, status: 'SUCCESS', note: `Monthly allowance (${ym})`, timestamp: new Date().toISOString() });
        notify(store, c, 'ALLOWANCE_PAID', `Monthly allowance of ${formatMoney(c.monthlyAllowancePaise)} received.`);
      }
      mutated = true;
      return done({ paidCount: due.length, totalPaise: total, state: buildState(store, p) });
    }

    case '/api/parent/rollback-demo': {
      const p = requireUser(store, sessionToken, 'PARENT');
      p.rollbackDemo = Boolean(body.enabled);
      mutated = true;
      return done({ rollbackDemo: p.rollbackDemo, state: buildState(store, p) });
    }

    // ---------- REQUESTS ----------
    case '/api/requests/create': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      const pendingCount = store.requests.filter(r => r.studentId === s.userId && r.status === 'PENDING').length;
      if (pendingCount >= LIMITS.MAX_PENDING_REQUESTS) throw new ApiError(`Maximum of ${LIMITS.MAX_PENDING_REQUESTS} pending requests reached.`);
      const paise = parseRupees(body.amount);
      if (paise > LIMITS.MAX_TRANSFER_TO_CHILD_PER_TXN) throw new ApiError('Maximum ₹15,000.00 per request.');
      const cat = CATEGORIES.includes(body.category) ? body.category : 'MISC';
      const reason = validateText(body.reason, 'Reason', LIMITS.MAX_TEXT_LENGTH, false);
      const req = { requestId: nextId(store, 'req', 'REQ', 4), studentId: s.userId, parentId: s.parentId, amountPaise: paise, category: cat, reason, status: 'PENDING', parentRemark: null, capRaised: false, payoutTxnId: null, createdAt: new Date().toISOString(), resolvedAt: null };
      store.requests.unshift(req);
      notify(store, store.users[s.parentId], 'MONEY_REQUEST', `${s.name} requested ${formatMoney(paise)} for ${cat} (${reason}).`);
      mutated = true;
      return done({ request: req, state: buildState(store, s) });
    }

    case '/api/requests/approve': {
      const p = requireUser(store, sessionToken, 'PARENT');
      try { await verifyUserPin(store, p, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const req = store.requests.find(r => r.requestId === body.requestId && r.parentId === p.userId);
      if (!req || req.status !== 'PENDING') throw new ApiError('Pending request not found.');
      const c = store.users[req.studentId];
      if (!c || c.removed) throw new ApiError('Student account no longer active.');
      if (req.amountPaise > p.balancePaise) throw new ApiError('Insufficient parent balance.');
      assertCreditCapacity(c, req.amountPaise, `${c.name}'s wallet`);
      const remark = validateText(body.remark, 'Remark', LIMITS.MAX_TEXT_LENGTH, true);
      p.balancePaise -= req.amountPaise;
      c.balancePaise += req.amountPaise;
      if (body.raiseCap && c.caps[req.category] !== null) {
        const key = `${currentYearMonth()}:${req.category}`;
        c.oneMonthBoost[key] = (c.oneMonthBoost[key] || 0) + req.amountPaise;
        req.capRaised = true;
      }
      const txn = { txnId: nextId(store, 'txn', 'TXN', 4), type: 'REQUEST_PAYOUT', fromUserId: p.userId, toUserId: c.userId, fromName: p.name, toName: c.name, amountPaise: req.amountPaise, category: req.category, customCategory: null, payMethod: null, status: 'SUCCESS', note: remark || req.reason, timestamp: new Date().toISOString() };
      store.ledger.push(txn);
      req.status = 'APPROVED'; req.parentRemark = remark || null; req.payoutTxnId = txn.txnId; req.resolvedAt = new Date().toISOString();
      notify(store, c, 'REQUEST_APPROVED', `${p.name} approved ${formatMoney(req.amountPaise)} for ${req.category}.`);
      mutated = true;
      return done({ txn: txnDto(txn, p), state: buildState(store, p) });
    }

    case '/api/requests/reject': {
      const p = requireUser(store, sessionToken, 'PARENT');
      const req = store.requests.find(r => r.requestId === body.requestId && r.parentId === p.userId);
      if (!req || req.status !== 'PENDING') throw new ApiError('Pending request not found.');
      const remark = validateText(body.remark, 'Decline reason', LIMITS.MAX_TEXT_LENGTH, false);
      req.status = 'REJECTED'; req.parentRemark = remark; req.resolvedAt = new Date().toISOString();
      notify(store, store.users[req.studentId], 'REQUEST_REJECTED', `${p.name} declined ${formatMoney(req.amountPaise)}: "${remark}".`);
      mutated = true;
      return done({ state: buildState(store, p) });
    }

    // ---------- STUDENT ENDPOINTS ----------
    case '/api/student/lookup': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      const mob = String(query.mobile || '').trim();
      if (!/^[6-9][0-9]{9}$/.test(mob)) return done({ found: false, isSelf: false, name: null });
      const target = findByMobile(store, mob);
      if (!target) return done({ found: false, isSelf: false, name: null });
      const sameFamily = target.userId === s.parentId || target.parentId === s.parentId || target.userId === s.userId;
      return done({ found: true, isSelf: target.userId === s.userId, name: sameFamily ? target.name : maskPeerName(target.name) });
    }

    case '/api/student/pay': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      try { await verifyUserPin(store, s, body.pin); } catch (ex) { throw Object.assign(ex, { _mutated: true }); }
      const paise = parseRupees(body.amountRupeesStr ?? body.amount);
      if (paise > LIMITS.MAX_SPEND_PER_TXN) throw new ApiError('Maximum ₹5,000.00 per payment.');
      const cat = CATEGORIES.includes(body.category) ? body.category : 'MISC';
      const customCategory = body.customCategory ? validateText(body.customCategory, 'Tag', 20, true) : null;
      const method = body.method || 'MERCHANT';
      const payeeRaw = validateText(body.payee, 'Payee', LIMITS.MAX_TEXT_LENGTH, false);
      if (method === 'UPI' && !/^[\w.\-]{2,}@[a-zA-Z]{2,}$/.test(payeeRaw)) throw new ApiError('Enter a valid UPI ID (e.g. canteen@okaxis).');
      if (method === 'MOBILE') validateMobile(payeeRaw);
      if (method === 'BANK') {
        if (!/^[0-9]{9,18}$/.test(payeeRaw)) throw new ApiError('Bank account must be 9 to 18 digits.');
        if (!/^[A-Z]{4}0[A-Z0-9]{6}$/i.test(String(body.ifsc || '').trim())) throw new ApiError('Enter a valid 11-character IFSC code.');
      }

      const ym = currentYearMonth();
      const rep = buildMonthlyReport(store, s, ym);
      const capRow = rep.categories[cat];
      if (paise > s.balancePaise) {
        store.ledger.push({ txnId: nextId(store, 'txn', 'TXN', 4), type: 'SPEND', fromUserId: s.userId, toUserId: null, fromName: s.name, toName: payeeRaw, amountPaise: paise, category: cat, customCategory, payMethod: method, status: 'FAILED', note: 'Insufficient balance', timestamp: new Date().toISOString() });
        mutated = true;
        throw Object.assign(new ApiError(`Insufficient balance (${formatMoney(s.balancePaise)} available).`), { _mutated: true });
      }
      if (capRow.cap !== null && capRow.spent + paise > capRow.cap) {
        store.ledger.push({ txnId: nextId(store, 'txn', 'TXN', 4), type: 'SPEND', fromUserId: s.userId, toUserId: null, fromName: s.name, toName: payeeRaw, amountPaise: paise, category: cat, customCategory, payMethod: method, status: 'FAILED', note: `${cat} monthly cap exceeded`, timestamp: new Date().toISOString() });
        mutated = true;
        throw Object.assign(new ApiError(`Exceeds ${cat} monthly cap (${formatMoney(capRow.remaining)} remaining).`), { _mutated: true });
      }

      const peer = method === 'MOBILE' ? findByMobile(store, payeeRaw) : null;
      if (peer && peer.userId === s.userId) throw new ApiError('You cannot pay your own number.');
      if (peer && peer.locked) throw new ApiError('Recipient wallet is currently locked.');
      if (peer) assertCreditCapacity(peer, paise, 'Recipient wallet');

      s.balancePaise -= paise;
      let txn;
      if (peer) {
        peer.balancePaise += paise;
        txn = { txnId: nextId(store, 'txn', 'TXN', 4), type: 'WALLET_TRANSFER', fromUserId: s.userId, toUserId: peer.userId, fromName: s.name, toName: peer.name, amountPaise: paise, category: cat, customCategory, payMethod: 'MOBILE', status: 'SUCCESS', note: `Wallet transfer to ${peer.name}`, timestamp: new Date().toISOString() };
        notify(store, peer, 'MONEY_RECEIVED', `Received ${formatMoney(paise)} from ${s.name}.`);
      } else {
        txn = { txnId: nextId(store, 'txn', 'TXN', 4), type: 'SPEND', fromUserId: s.userId, toUserId: null, fromName: s.name, toName: payeeRaw, amountPaise: paise, category: cat, customCategory, payMethod: method, status: 'SUCCESS', note: method === 'BANK' ? `IFSC ${String(body.ifsc).trim().toUpperCase()}` : `${method} payment`, timestamp: new Date().toISOString() };
      }
      store.ledger.push(txn);

      // Trim jars proportionally if balance dipped below total jar savings
      let excess = totalSavedInJars(store, s.userId) - s.balancePaise;
      if (excess > 0) {
        for (const g of store.goals.filter(x => x.studentId === s.userId)) {
          if (excess <= 0) break;
          const take = Math.min(g.savedPaise, excess);
          g.savedPaise -= take; excess -= take;
        }
      }
      if (s.lowBalanceThreshold > 0 && s.balancePaise <= s.lowBalanceThreshold) {
        notify(store, s, 'LOW_BALANCE', `Balance (${formatMoney(s.balancePaise)}) is at or below ${formatMoney(s.lowBalanceThreshold)}.`);
        notify(store, store.users[s.parentId], 'LOW_BALANCE', `${s.name}'s balance is low (${formatMoney(s.balancePaise)}).`);
      }
      mutated = true;
      return done({ txn: txnDto(txn, s), state: buildState(store, s) });
    }

    case '/api/student/custom-categories': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      if ((s.customCategories || []).length >= LIMITS.MAX_CUSTOM_CATEGORIES) {
        throw new ApiError(`Maximum of ${LIMITS.MAX_CUSTOM_CATEGORIES} custom tags reached.`);
      }
      const name = validateText(body.name, 'Tag', 20, false);
      if (s.customCategories.some(x => x.toLowerCase() === name.toLowerCase())) throw new ApiError('Tag already exists.');
      s.customCategories.push(name);
      mutated = true;
      return done({ name, state: buildState(store, s) });
    }

    case '/api/student/jars/create': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      if (store.goals.filter(g => g.studentId === s.userId).length >= LIMITS.MAX_JARS_PER_STUDENT) throw new ApiError('Maximum of 4 savings jars reached.');
      const title = validateText(body.title, 'Jar title', 24, false);
      const targetPaise = parseRupees(body.target);
      const goal = { goalId: nextId(store, 'goal', 'JAR', 4), studentId: s.userId, title, targetPaise, savedPaise: 0, colorKey: body.colorKey || 'travel' };
      store.goals.push(goal);
      mutated = true;
      return done({ goal, state: buildState(store, s) });
    }

    case '/api/student/jars/adjust': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      const g = store.goals.find(x => x.goalId === body.goalId && x.studentId === s.userId);
      if (!g) throw new ApiError('Savings jar not found.');
      const raw = String(body.delta ?? '').trim();
      const neg = raw.startsWith('-');
      const absPaise = parseRupees(neg ? raw.slice(1) : raw);
      let actualDeltaPaise = 0;
      if (neg) {
        if (absPaise > g.savedPaise) throw new ApiError(`Only ${formatMoney(g.savedPaise)} in this jar.`);
        g.savedPaise -= absPaise;
        actualDeltaPaise = -absPaise;
      } else {
        const free = s.balancePaise - totalSavedInJars(store, s.userId);
        if (absPaise > free) throw new ApiError(`Only ${formatMoney(free)} free balance available.`);
        g.savedPaise += absPaise;
        actualDeltaPaise = absPaise;
      }
      mutated = true;
      return done({ actualDeltaPaise, state: buildState(store, s) });
    }

    case '/api/student/jars/remove': {
      const s = requireUser(store, sessionToken, 'STUDENT');
      const before = store.goals.length;
      store.goals = store.goals.filter(x => !(x.goalId === body.goalId && x.studentId === s.userId));
      if (store.goals.length === before) throw new ApiError('Savings jar not found.');
      mutated = true;
      return done({ state: buildState(store, s) });
    }

    // ---------- REPORTS, HISTORY, RECEIPTS, NOTES, NOTIFICATIONS ----------
    case '/api/reports/monthly': {
      const u = requireUser(store, sessionToken);
      const targetId = query.studentId || u.userId;
      const target = store.users[targetId];
      if (!target || target.role !== 'STUDENT') throw new ApiError('Student not found.');
      if (u.role === 'STUDENT' && target.userId !== u.userId) throw new ApiError('Unauthorized.', 403);
      if (u.role === 'PARENT' && target.parentId !== u.userId) throw new ApiError('Unauthorized.', 403);
      const ym = /^\d{4}-\d{2}$/.test(query.month || '') ? query.month : currentYearMonth();
      return done(buildMonthlyReport(store, target, ym));
    }

    case '/api/history': {
      const u = requireUser(store, sessionToken);
      const qStr = String(query.query || '').trim().toLowerCase();
      let list = store.ledger.filter(t => isVisibleTo(store, u, t));
      if (query.accountId) list = list.filter(t => t.fromUserId === query.accountId || t.toUserId === query.accountId);
      else if (u.role === 'PARENT') list = list.filter(t => t.fromUserId === u.userId || t.toUserId === u.userId);
      if (query.type) list = list.filter(t => t.type === query.type);
      if (query.category) list = list.filter(t => t.category === query.category);
      if (query.status) list = list.filter(t => t.status === query.status);
      if (query.fromDate) list = list.filter(t => t.timestamp.slice(0, 10) >= query.fromDate);
      if (query.toDate) list = list.filter(t => t.timestamp.slice(0, 10) <= query.toDate);
      if (qStr) {
        list = list.filter(t => {
          const code = receiptCodeOf(t).toLowerCase();
          const pNote = String((u.privateNotes && u.privateNotes[t.txnId]) || '').toLowerCase();
          return [t.fromName, t.toName, t.note, t.category, t.customCategory, code, pNote].some(v => String(v || '').toLowerCase().includes(qStr));
        });
      }
      list.sort((a, b) => new Date(b.timestamp) - new Date(a.timestamp));
      return done({ transactions: list.map(t => txnDto(t, u)) });
    }

    case '/api/receipts/find': {
      const u = requireUser(store, sessionToken);
      const clean = String(query.code || '').trim().toUpperCase();
      if (!clean) throw new ApiError('Enter a receipt code like PW-20261212-TXN0001.');
      const txn = store.ledger.find(t => receiptCodeOf(t).toUpperCase() === clean && isVisibleTo(store, u, t));
      if (!txn) throw new ApiError(`No receipt ${clean} found in your records.`);
      return done({ txn: txnDto(txn, u), receiptText: receiptTextOf(txn, u), myNote: (u.privateNotes && u.privateNotes[txn.txnId]) || null });
    }

    case '/api/receipts/get': {
      const u = requireUser(store, sessionToken);
      const txn = store.ledger.find(t => t.txnId === query.txnId);
      if (!txn || !isVisibleTo(store, u, txn)) throw new ApiError('Receipt not found.');
      return done({ txn: txnDto(txn, u), receiptText: receiptTextOf(txn, u), myNote: (u.privateNotes && u.privateNotes[txn.txnId]) || null });
    }

    case '/api/notes/set': {
      const u = requireUser(store, sessionToken);
      const txn = store.ledger.find(t => t.txnId === body.txnId);
      if (!txn || !isVisibleTo(store, u, txn)) throw new ApiError('Transaction not found.');
      const clean = validateText(body.note, 'Private note', LIMITS.MAX_NOTE_LENGTH, true);
      if (!u.privateNotes) u.privateNotes = {};
      if (!clean) delete u.privateNotes[txn.txnId];
      else u.privateNotes[txn.txnId] = clean;
      mutated = true;
      return done({ myNote: clean || null, receiptText: receiptTextOf(txn, u), state: buildState(store, u) });
    }

    case '/api/notifications/mark-read': {
      const u = requireUser(store, sessionToken);
      for (const n of (u.inbox || [])) n.read = true;
      mutated = true;
      return done({ state: buildState(store, u) });
    }

    default:
      throw new ApiError(`Unknown API endpoint: ${path}`, 404);
  }
}
