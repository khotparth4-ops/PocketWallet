/**
 * PocketWallet3 Unified Frontend Client (window.PWClient)
 *
 * Automatically connects to the real Core Java backend (src/web/WebServer.java at /api/*)
 * when served over HTTP, and seamlessly falls back to a 100%-faithful in-browser
 * PocketWallet3 rules engine + DemoDataLoader when opened directly from disk (file://).
 */
(function (global) {
  'use strict';

  const LIMITS = {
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
    MAX_JARS_PER_STUDENT: 4
  };

  const CATEGORIES = ['TRAVEL', 'FOOD', 'MISC'];
  const PAY_METHODS = [
    { key: 'MERCHANT', label: 'Shop or person' },
    { key: 'MOBILE', label: 'Mobile number' },
    { key: 'UPI', label: 'UPI ID' },
    { key: 'BANK', label: 'Bank account + IFSC' }
  ];

  // ---------- Pure formatting & security helpers ----------

  function escapeHtml(str) {
    if (str === null || str === undefined) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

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

  function formatDate(iso) {
    if (!iso) return '';
    const d = new Date(iso);
    if (isNaN(d.getTime())) return String(iso);
    const dd = String(d.getDate()).padStart(2, '0');
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const yyyy = d.getFullYear();
    const hh = String(d.getHours()).padStart(2, '0');
    const mi = String(d.getMinutes()).padStart(2, '0');
    return `${dd}-${mm}-${yyyy} ${hh}:${mi}`;
  }

  function formatShortDate(iso) {
    if (!iso) return '';
    const d = new Date(iso);
    if (isNaN(d.getTime())) return String(iso);
    const months = ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'];
    const dd = String(d.getDate()).padStart(2, '0');
    const hh = String(d.getHours()).padStart(2, '0');
    const mi = String(d.getMinutes()).padStart(2, '0');
    return `${dd} ${months[d.getMonth()]} ${d.getFullYear()}, ${hh}:${mi}`;
  }

  function yearMonthOf(date) {
    const d = date instanceof Date ? date : new Date(date);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  }

  function currentYearMonth() {
    return yearMonthOf(new Date());
  }

  function prevYearMonth(ym) {
    const [y, m] = (ym || currentYearMonth()).split('-').map(Number);
    const d = new Date(y, m - 2, 1);
    return yearMonthOf(d);
  }

  function receiptCodeOf(txn) {
    const d = new Date(txn.timestamp);
    const ymd = `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`;
    return `PW-${ymd}-${txn.txnId}`;
  }

  function triggerDownload(filename, content, mimeType) {
    const blob = new Blob([content], { type: mimeType || 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    setTimeout(() => {
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    }, 100);
  }

  // ---------- Exact Mirror of Validator & MoneyUtil ----------

  function toPaise(text) {
    let t = text === null || text === undefined ? '' : String(text).trim();
    if (t.startsWith('-')) throw new Error('Amount cannot be negative.');
    if (/^[0-9]{1,3}(,[0-9]{2,3})*,[0-9]{3}(\.[0-9]*)?$/.test(t)) {
      t = t.replace(/,/g, '');
    }
    if (/^[0-9]{10,}/.test(t)) throw new Error('Amount is too large.');
    if (!/^[0-9]{1,9}(\.[0-9]{1,2})?$/.test(t)) {
      throw new Error('Enter a number like 250, 1,000 or 250.50 (at most 2 decimal places).');
    }
    const parts = t.split('.');
    const rupees = parseInt(parts[0], 10);
    let paise = 0;
    if (parts.length === 2) {
      paise = parseInt(parts[1].length === 1 ? parts[1] + '0' : parts[1], 10);
    }
    return rupees * 100 + paise;
  }

  function validateName(name) {
    const clean = String(name || '').trim().replace(/ +/g, ' ');
    if (clean.length < LIMITS.MIN_NAME_LENGTH || clean.length > LIMITS.MAX_NAME_LENGTH) {
      throw new Error(`Name must be ${LIMITS.MIN_NAME_LENGTH}-${LIMITS.MAX_NAME_LENGTH} characters long.`);
    }
    if (!/^[A-Za-z ]+$/.test(clean)) throw new Error('Name can contain only letters and spaces.');
    return clean;
  }

  function validateMobile(mobile) {
    const clean = String(mobile || '').trim();
    if (!/^[6-9][0-9]{9}$/.test(clean)) throw new Error('Mobile must be 10 digits starting with 6, 7, 8 or 9.');
    return clean;
  }

  function validatePin(pin) {
    const s = String(pin ?? '');
    if (!/^[0-9]{4}$/.test(s)) throw new Error('PIN must be exactly 4 digits.');
    if (/^(\d)\1{3}$/.test(s)) throw new Error('PIN cannot be one digit repeated (like 1111). Choose a harder PIN.');
    return s;
  }

  function validateText(text, fieldName) {
    const clean = String(text || '').trim();
    if (!clean || clean.length > LIMITS.MAX_TEXT_LENGTH) {
      throw new Error(`${fieldName} must be 1-${LIMITS.MAX_TEXT_LENGTH} characters.`);
    }
    if (/[\x00-\x1F\x7F]/.test(clean)) throw new Error(`${fieldName} cannot contain control characters.`);
    return clean;
  }

  function validateNote(note) {
    const clean = String(note || '').trim();
    if (!clean) return null;
    if (clean.length > LIMITS.MAX_NOTE_LENGTH) throw new Error(`A note can be at most ${LIMITS.MAX_NOTE_LENGTH} characters.`);
    if (/[\x00-\x1F\x7F]/.test(clean)) throw new Error('A note cannot contain control characters.');
    return clean;
  }

  function validateUpi(upi) {
    const clean = String(upi || '').trim().toLowerCase();
    if (!/^[a-z0-9._-]{2,30}@[a-z]{2,15}$/.test(clean)) {
      throw new Error('UPI ID must look like name@bank, e.g. canteen@okaxis.');
    }
    return clean;
  }

  function validateAccount(acct) {
    const clean = String(acct || '').trim();
    if (!/^[0-9]{9,18}$/.test(clean)) throw new Error('Account number must be 9 to 18 digits.');
    return clean;
  }

  function validateIfsc(ifsc) {
    const clean = String(ifsc || '').trim().toUpperCase();
    if (!/^[A-Z]{4}0[A-Z0-9]{6}$/.test(clean)) {
      throw new Error('IFSC must be 11 characters like SBIN0001234 (5th character is 0).');
    }
    return clean;
  }

  function checkAmount(paise, maxPaise) {
    if (paise < LIMITS.MIN_AMOUNT) throw new Error(`Amount must be at least ${formatMoney(LIMITS.MIN_AMOUNT)}.`);
    if (paise > maxPaise) throw new Error(`Amount is above the limit of ${formatMoney(maxPaise)} per transaction.`);
  }

  function checkCapOrThreshold(paise) {
    if (paise < 0 || paise > LIMITS.MAX_WALLET_BALANCE) {
      throw new Error(`Value must be between ${formatMoney(0)} and ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
    }
  }

  // ---------- Exact In-Browser PocketWallet3 Local Engine (Fallback) ----------

  const STORAGE_KEY = 'pocketwallet3_local_store_v1';

  class LocalEngine {
    constructor() {
      this.currentUserId = null;
      this.rollbackDemo = false;
      this.store = this.load() || this.createDemoStore();
      this.save();
    }

    load() {
      try {
        const raw = localStorage.getItem(STORAGE_KEY);
        return raw ? JSON.parse(raw) : null;
      } catch (e) {
        return null;
      }
    }

    save() {
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(this.store));
      } catch (e) {}
    }

    nextId(prefix) {
      const n = (this.store.counters[prefix] || 0) + 1;
      this.store.counters[prefix] = n;
      return `${prefix}${String(n).padStart(4, '0')}`;
    }

    createDemoStore() {
      const st = {
        counters: {},
        users: {},
        mobileIndex: {},
        removedUserNames: {},
        ledger: [],
        requests: [],
        customCategoriesByFamily: {},
        customCategoryByTxnId: {},
        savingsGoalsByStudent: {}
      };
      this.store = st;
      this.rollbackDemo = false;
      this.currentUserId = null;

      const now = new Date();
      const prev = new Date(now.getFullYear(), now.getMonth() - 1, Math.min(now.getDate(), 25), 11, 30);
      const prevYM = yearMonthOf(prev);

      const parent = this._createUser('PARENT', 'Mr Sharma', '9876543210', '1234', null);
      const aarav = this._createUser('STUDENT', 'Aarav Sharma', '9123456780', '1357', parent.userId);
      const diya = this._createUser('STUDENT', 'Diya Sharma', '9123456781', '2468', parent.userId);
      parent.childIds.push(aarav.userId, diya.userId);

      // Caps & thresholds & monthly allowances (matching DemoDataLoader.java)
      aarav.caps = { TRAVEL: 200000, FOOD: 300000, MISC: 100000 };
      aarav.lowBalanceThreshold = 100000;
      aarav.monthlyAllowancePaise = 300000;
      aarav.lastAllowancePaidMonth = prevYM;

      diya.caps = { TRAVEL: 150000, FOOD: 250000 }; // MISC intentionally unset!
      diya.lowBalanceThreshold = 100000;
      diya.monthlyAllowancePaise = 200000;
      diya.lastAllowancePaidMonth = prevYM;

      // Current month transactions (TXN0001..TXN0011)
      this._addMoneyInternal(parent, 3000000);
      this._transferInternal(parent, aarav, 800000, 'December pocket money', 'TRANSFER_TO_CHILD', null);
      this._notify(aarav.userId, 'MONEY_RECEIVED', `Received ${formatMoney(800000)} from ${parent.name} (December pocket money).`);
      this._transferInternal(parent, diya, 200000, 'December pocket money', 'TRANSFER_TO_CHILD', null);
      this._notify(diya.userId, 'MONEY_RECEIVED', `Received ${formatMoney(200000)} from ${parent.name} (December pocket money).`);

      this._spendInternal(aarav, 'FOOD', 'College canteen', 45000);
      this._spendInternal(aarav, 'TRAVEL', 'Metro card recharge', 12000);
      this._spendInternal(aarav, 'FOOD', 'Pizza with friends', 200000);
      this._spendInternal(aarav, 'MISC', 'Stationery shop', 30000);
      try { this._spendInternal(aarav, 'FOOD', 'Cafe', 80000); } catch (e) {}

      this._spendInternal(diya, 'TRAVEL', 'Auto rickshaw', 20000);
      this._spendInternal(diya, 'FOOD', 'College canteen', 35000);
      this._spendInternal(diya, 'MISC', 'Books', 50000);

      // Previous month back-dated (TXN0012..TXN0019)
      const d2 = new Date(prev.getTime() - 2 * 86400000);
      const d1 = new Date(prev.getTime() - 1 * 86400000);
      const back = [
        ['ADD_MONEY', 'BANK', parent.userId, 400000, null, 'SUCCESS', 'Added from bank (simulated)', d2],
        ['TRANSFER_TO_CHILD', parent.userId, aarav.userId, 250000, null, 'SUCCESS', 'Last month allowance', d2],
        ['TRANSFER_TO_CHILD', parent.userId, diya.userId, 150000, null, 'SUCCESS', 'Last month allowance', d2],
        ['SPEND', aarav.userId, 'Metro monthly pass', 120000, 'TRAVEL', 'SUCCESS', 'Paid to Metro monthly pass', d1],
        ['SPEND', aarav.userId, 'College canteen', 90000, 'FOOD', 'SUCCESS', 'Paid to College canteen', prev],
        ['SPEND', aarav.userId, 'Lab record book', 40000, 'MISC', 'SUCCESS', 'Paid to Lab record book', prev],
        ['SPEND', diya.userId, 'Bus pass', 80000, 'TRAVEL', 'SUCCESS', 'Paid to Bus pass', d1],
        ['SPEND', diya.userId, 'Campus Cafe', 70000, 'FOOD', 'SUCCESS', 'Paid to Campus Cafe', prev]
      ];
      for (const [type, from, to, amt, cat, status, note, ts] of back) {
        st.ledger.push({
          txnId: this.nextId('TXN'), type, fromUserId: from, toUserId: to,
          amountPaise: amt, category: cat, status, note, timestamp: ts.toISOString()
        });
      }

      // Pending request REQ0001
      const req = {
        requestId: this.nextId('REQ'),
        studentId: aarav.userId,
        parentId: parent.userId,
        amountPaise: 50000,
        category: 'FOOD',
        reason: 'Extra canteen money for exam week',
        createdAt: new Date().toISOString(),
        status: 'PENDING',
        resolvedAt: null,
        parentRemark: null,
        capRaised: false
      };
      st.requests.push(req);
      this._notify(parent.userId, 'REQUEST_RECEIVED',
        `${aarav.name} requested ${formatMoney(50000)} for FOOD: "Extra canteen money for exam week" (${req.requestId}).`);

      return st;
    }

    _createUser(role, name, mobile, pin, parentId) {
      const userId = this.nextId('USR');
      const walletId = this.nextId('WAL');
      const u = {
        userId, role, name, mobile, pin, walletId,
        balancePaise: 0, failedAttempts: 0, locked: false, lockedAt: null,
        inbox: [], privateNotes: {},
        ...(role === 'PARENT' ? { childIds: [] } : {
          parentId, caps: {}, capIncreases: {}, lowBalanceThreshold: 0,
          lowBalanceAlertSent: false, alertsSent: [], monthlyAllowancePaise: 0, lastAllowancePaidMonth: null
        })
      };
      this.store.users[userId] = u;
      this.store.mobileIndex[mobile] = userId;
      return u;
    }

    _notify(userId, type, message) {
      const u = this.store.users[userId];
      if (!u) return;
      u.inbox.push({
        id: this.nextId('NTF'), recipientId: userId, type, message,
        timestamp: new Date().toISOString(), read: false
      });
    }

    _displayName(userId) {
      if (userId === 'BANK') return 'Linked Bank';
      const u = this.store.users[userId];
      if (u) return u.name;
      if (this.store.removedUserNames[userId]) return `${this.store.removedUserNames[userId]} (removed)`;
      return userId;
    }

    _familyKey(user) {
      return user.role === 'STUDENT' ? user.parentId : user.userId;
    }

    _verifyPin(user, pin, notifyLock) {
      const wasLocked = user.locked;
      if (user.locked && user.role === 'PARENT' && user.lockedAt) {
        const diffMin = (Date.now() - new Date(user.lockedAt).getTime()) / 60000;
        if (diffMin >= LIMITS.PARENT_AUTO_UNLOCK_MINUTES) {
          user.locked = false; user.lockedAt = null; user.failedAttempts = 0;
        }
      }
      const hint = user.role === 'PARENT'
        ? `It unlocks automatically ${LIMITS.PARENT_AUTO_UNLOCK_MINUTES} minutes after locking.`
        : 'Ask your parent to unlock it.';
      if (user.locked) throw new Error(`Account is locked after too many wrong PINs. ${hint}`);
      if (String(pin) === user.pin) {
        user.failedAttempts = 0;
        return;
      }
      user.failedAttempts += 1;
      if (user.failedAttempts >= LIMITS.MAX_PIN_ATTEMPTS) {
        user.locked = true;
        user.lockedAt = new Date().toISOString();
        if (notifyLock && !wasLocked) {
          this._notify(user.userId, 'ACCOUNT_LOCKED', `Your account was locked after ${LIMITS.MAX_PIN_ATTEMPTS} wrong PIN attempts.`);
          if (user.role === 'STUDENT') {
            this._notify(user.parentId, 'ACCOUNT_LOCKED', `${user.name}'s account was locked after ${LIMITS.MAX_PIN_ATTEMPTS} wrong PIN attempts.`);
          }
        }
        this.save();
        throw new Error(`Wrong PIN ${LIMITS.MAX_PIN_ATTEMPTS} times. Account is now locked. ${hint}`);
      }
      this.save();
      const left = LIMITS.MAX_PIN_ATTEMPTS - user.failedAttempts;
      throw new Error(`Wrong PIN. ${left} attempt(s) left before the account locks.`);
    }

    _effectiveCap(student, cat, ym) {
      const base = student.caps[cat];
      if (base === undefined || base === null) return null;
      const inc = student.capIncreases[`${cat}-${ym}`] || 0;
      return base + inc;
    }

    _getSpent(studentId, cat, ym) {
      return this.store.ledger
        .filter(t => t.status === 'SUCCESS' && (t.type === 'SPEND' || t.type === 'WALLET_TRANSFER')
          && t.fromUserId === studentId && t.category === cat && yearMonthOf(t.timestamp) === ym)
        .reduce((s, t) => s + t.amountPaise, 0);
    }

    _addMoneyInternal(parent, paise) {
      let status = 'FAILED';
      let note = '';
      try {
        checkAmount(paise, LIMITS.MAX_ADD_MONEY_PER_TXN);
        if (paise > LIMITS.MAX_WALLET_BALANCE - parent.balancePaise) {
          throw new Error(`This would take the wallet above the maximum balance of ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
        }
        parent.balancePaise += paise;
        status = 'SUCCESS';
        note = 'Added from bank (simulated)';
      } catch (e) {
        note = e.message;
        const txn = { txnId: this.nextId('TXN'), type: 'ADD_MONEY', fromUserId: 'BANK', toUserId: parent.userId, amountPaise: paise, category: null, status, note, timestamp: new Date().toISOString() };
        this.store.ledger.push(txn);
        this.save();
        throw e;
      }
      const txn = { txnId: this.nextId('TXN'), type: 'ADD_MONEY', fromUserId: 'BANK', toUserId: parent.userId, amountPaise: paise, category: null, status, note, timestamp: new Date().toISOString() };
      this.store.ledger.push(txn);
      return txn;
    }

    _transferInternal(parent, child, paise, noteText, type, category) {
      let status = 'FAILED';
      let finalNote = noteText;
      let debited = false;
      try {
        checkAmount(paise, LIMITS.MAX_TRANSFER_TO_CHILD_PER_TXN);
        if (paise > parent.balancePaise) throw new Error(`Insufficient balance. Available: ${formatMoney(parent.balancePaise)}.`);
        parent.balancePaise -= paise;
        debited = true;
        if (this.rollbackDemo) throw new Error('Simulated credit failure (viva rollback demo).');
        if (paise > LIMITS.MAX_WALLET_BALANCE - child.balancePaise) {
          throw new Error(`This would take ${child.name}'s wallet above ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
        }
        child.balancePaise += paise;
        if (child.lowBalanceThreshold > 0 && child.balancePaise >= child.lowBalanceThreshold) {
          child.lowBalanceAlertSent = false;
        }
        status = 'SUCCESS';
      } catch (e) {
        if (debited) {
          parent.balancePaise += paise;
          status = 'ROLLED_BACK';
          finalNote = `Rolled back: ${e.message}`;
        } else {
          finalNote = e.message;
        }
        const txn = { txnId: this.nextId('TXN'), type, fromUserId: parent.userId, toUserId: child.userId, amountPaise: paise, category, status, note: finalNote, timestamp: new Date().toISOString() };
        this.store.ledger.push(txn);
        this.save();
        throw new Error(debited ? `Transfer failed and rolled back safely: ${e.message}` : e.message);
      }
      const txn = { txnId: this.nextId('TXN'), type, fromUserId: parent.userId, toUserId: child.userId, amountPaise: paise, category, status, note: finalNote, timestamp: new Date().toISOString() };
      this.store.ledger.push(txn);
      return txn;
    }

    _checkPostSpendAlerts(student, cat) {
      if (student.lowBalanceThreshold > 0 && student.balancePaise < student.lowBalanceThreshold && !student.lowBalanceAlertSent) {
        student.lowBalanceAlertSent = true;
        this._notify(student.parentId, 'LOW_BALANCE',
          `${student.name}'s balance is ${formatMoney(student.balancePaise)} (below alert level ${formatMoney(student.lowBalanceThreshold)}).`);
      }
      const ym = currentYearMonth();
      const cap = this._effectiveCap(student, cat, ym);
      if (cap !== null && cap > 0) {
        const spent = this._getSpent(student.userId, cat, ym);
        const pct = Math.floor((spent * 100) / cap);
        const k100 = `${cat}-${ym}-100`;
        const k80 = `${cat}-${ym}-80`;
        if (pct >= 100 && !student.alertsSent.includes(k100)) {
          student.alertsSent.push(k100);
          if (!student.alertsSent.includes(k80)) student.alertsSent.push(k80);
          this._notify(student.parentId, 'CATEGORY_LIMIT_REACHED',
            `${student.name} reached 100% of ${cat} monthly cap (${formatMoney(spent)} of ${formatMoney(cap)}).`);
        } else if (pct >= LIMITS.NEAR_LIMIT_PERCENT && !student.alertsSent.includes(k80)) {
          student.alertsSent.push(k80);
          this._notify(student.parentId, 'CATEGORY_NEAR_LIMIT',
            `${student.name} used ${pct}% of ${cat} monthly cap (${formatMoney(spent)} of ${formatMoney(cap)}).`);
        }
      }
    }

    _spendInternal(student, cat, merchantName, paise) {
      let status = 'FAILED';
      let note = '';
      try {
        const cleanMerchant = validateText(merchantName, 'Merchant');
        checkAmount(paise, LIMITS.MAX_SPEND_PER_TXN);
        if (paise > student.balancePaise) throw new Error(`Insufficient balance. Available: ${formatMoney(student.balancePaise)}.`);
        const ym = currentYearMonth();
        const cap = this._effectiveCap(student, cat, ym);
        if (cap !== null) {
          const spent = this._getSpent(student.userId, cat, ym);
          if (spent + paise > cap) {
            const left = Math.max(0, cap - spent);
            this._notify(student.parentId, 'SPEND_BLOCKED',
              `${student.name} tried to spend ${formatMoney(paise)} on ${cat} at ${cleanMerchant} (only ${formatMoney(left)} left).`);
            throw new Error(`Blocked: this crosses your ${cat} limit for this month. Remaining allowance: ${formatMoney(left)}.`);
          }
        }
        student.balancePaise -= paise;
        status = 'SUCCESS';
        note = `Paid to ${cleanMerchant}`;
        const txn = { txnId: this.nextId('TXN'), type: 'SPEND', fromUserId: student.userId, toUserId: cleanMerchant, amountPaise: paise, category: cat, status, note, timestamp: new Date().toISOString() };
        this.store.ledger.push(txn);
        this._checkPostSpendAlerts(student, cat);
        return txn;
      } catch (e) {
        const txn = { txnId: this.nextId('TXN'), type: 'SPEND', fromUserId: student.userId, toUserId: String(merchantName || '').trim() || 'Unknown', amountPaise: paise, category: cat, status: 'FAILED', note: e.message, timestamp: new Date().toISOString() };
        this.store.ledger.push(txn);
        this.save();
        throw e;
      }
    }

    _involves(t, userId) {
      return t.fromUserId === userId || (t.type !== 'SPEND' && t.toUserId === userId);
    }

    _isVisibleTo(viewer, t) {
      if (this._involves(t, viewer.userId)) return true;
      if (viewer.role === 'PARENT') {
        return viewer.childIds.some(cid => this._involves(t, cid));
      }
      return false;
    }

    _txnDto(t, viewer) {
      const customCat = this.store.customCategoryByTxnId[t.txnId] || null;
      const catLabel = customCat || (t.category ? t.category.charAt(0) + t.category.slice(1).toLowerCase() : null);
      const fromName = this._displayName(t.fromUserId);
      const toName = t.type === 'SPEND' ? t.toUserId : this._displayName(t.toUserId);
      const incoming = viewer && (t.toUserId === viewer.userId && t.type !== 'SPEND');
      return {
        ...t,
        receiptCode: receiptCodeOf(t),
        fromName,
        toName,
        categoryLabel: catLabel,
        customCategory: customCat,
        typeLabel: formatType(t.type, catLabel),
        direction: incoming ? 'IN' : 'OUT',
        myNote: viewer ? (viewer.privateNotes[t.txnId] || null) : null
      };
    }

    _monthlyReport(student, ym) {
      const cats = {};
      let totalSpent = 0;
      let totalLeftInLimits = 0;
      let topCat = null;
      let topAmt = 0;
      for (const c of CATEGORIES) {
        const spent = this._getSpent(student.userId, c, ym);
        const cap = this._effectiveCap(student, c, ym);
        const baseCap = student.caps[c] !== undefined ? student.caps[c] : null;
        const capIncrease = student.capIncreases[`${c}-${ym}`] || 0;
        const remaining = cap === null ? null : Math.max(0, cap - spent);
        const percentUsed = cap === null ? null : (cap === 0 ? 100 : Math.floor((spent * 100) / cap));
        const notesLeft = cap === null ? null : (cap === 0 ? 0 : Math.min(10, Math.floor((remaining * 10 + cap - 1) / cap)));
        cats[c] = { category: c, spent, cap, baseCap, capIncrease, remaining, percentUsed, notesLeft };
        totalSpent += spent;
        if (remaining !== null) totalLeftInLimits += remaining;
        if (spent > topAmt) { topAmt = spent; topCat = c; }
      }
      const totalReceived = this.store.ledger
        .filter(t => t.status === 'SUCCESS' && (t.type === 'TRANSFER_TO_CHILD' || t.type === 'REQUEST_PAYOUT' || t.type === 'WALLET_TRANSFER')
          && t.toUserId === student.userId && yearMonthOf(t.timestamp) === ym)
        .reduce((s, t) => s + t.amountPaise, 0);
      const failedSpends = this.store.ledger
        .filter(t => t.status === 'FAILED' && (t.type === 'SPEND' || t.type === 'WALLET_TRANSFER')
          && t.fromUserId === student.userId && yearMonthOf(t.timestamp) === ym).length;

      const firstName = student.name.split(' ')[0];
      const isCur = ym === currentYearMonth();
      const [y, m] = ym.split('-').map(Number);
      const monthName = new Date(y, m - 1, 1).toLocaleString('en-US', { month: 'long', year: 'numeric' });
      let headline;
      if (totalSpent === 0) {
        headline = isCur ? `${firstName} has not spent anything this month` : `${firstName} did not spend anything in ${monthName}`;
      } else {
        headline = isCur
          ? `${firstName} has spent ${formatMoney(totalSpent)} this month, mostly on ${topCat.toLowerCase()}`
          : `${firstName} spent ${formatMoney(totalSpent)} in ${monthName}, mostly on ${topCat.toLowerCase()}`;
      }
      return { studentId: student.userId, studentName: student.name, yearMonth: ym, headline, totalSpent, totalReceived, failedSpends, totalLeftInLimits, categories: cats };
    }

    _receiptText(t, viewer) {
      if (!this._isVisibleTo(viewer, t)) throw new Error('You do not have permission to view this receipt.');
      const dto = this._txnDto(t, viewer);
      const lines = [
        '========================================',
        '          POCKET WALLET RECEIPT         ',
        '   (Simulation only - no real money)    ',
        '========================================',
        `Receipt No : ${dto.receiptCode}`,
        `Date       : ${formatShortDate(t.timestamp)}`,
        `Type       : ${dto.typeLabel}`,
        `From       : ${t.fromUserId === 'BANK' ? 'Bank (simulated)' : dto.fromName}`,
        `To         : ${dto.toName}`,
        ...(dto.categoryLabel ? [`Category   : ${dto.categoryLabel}`] : []),
        `Amount     : ${formatMoney(t.amountPaise)}`,
        `Status     : ${t.status}`,
        ...(t.note ? [`Details    : ${t.note}`] : []),
        ...(dto.myNote ? [`Your note  : ${dto.myNote}`] : []),
        '========================================'
      ];
      return lines.join('\n');
    }

    _userDto(u) {
      const base = {
        userId: u.userId, role: u.role, name: u.name, mobile: u.mobile,
        walletId: u.walletId, balancePaise: u.balancePaise, locked: u.locked,
        failedAttempts: u.failedAttempts
      };
      if (u.role === 'STUDENT') {
        const jars = this.store.savingsGoalsByStudent[u.userId] || [];
        const totalSaved = Math.min(jars.reduce((s, j) => s + j.savedPaise, 0), u.balancePaise);
        const ym = currentYearMonth();
        const allowanceDue = u.monthlyAllowancePaise > 0 && u.lastAllowancePaidMonth !== ym;
        const unsetCaps = CATEGORIES.filter(c => u.caps[c] === undefined || u.caps[c] === null);
        return {
          ...base,
          parentId: u.parentId,
          caps: { TRAVEL: u.caps.TRAVEL ?? null, FOOD: u.caps.FOOD ?? null, MISC: u.caps.MISC ?? null },
          effectiveCaps: {
            TRAVEL: this._effectiveCap(u, 'TRAVEL', ym),
            FOOD: this._effectiveCap(u, 'FOOD', ym),
            MISC: this._effectiveCap(u, 'MISC', ym)
          },
          capIncreases: {
            TRAVEL: u.capIncreases[`TRAVEL-${ym}`] || 0,
            FOOD: u.capIncreases[`FOOD-${ym}`] || 0,
            MISC: u.capIncreases[`MISC-${ym}`] || 0
          },
          unsetCaps,
          lowBalanceThreshold: u.lowBalanceThreshold,
          monthlyAllowancePaise: u.monthlyAllowancePaise,
          lastAllowancePaidMonth: u.lastAllowancePaidMonth,
          allowanceDue,
          totalSavedInJars: totalSaved,
          freeBalancePaise: Math.max(0, u.balancePaise - totalSaved)
        };
      }
      return { ...base, childIds: [...u.childIds] };
    }

    _requestDto(r, viewer) {
      const payout = r.status === 'APPROVED'
        ? this.store.ledger.find(t => t.type === 'REQUEST_PAYOUT' && t.status === 'SUCCESS' && t.note && t.note.includes(r.requestId))
        : null;
      return {
        ...r,
        studentName: this._displayName(r.studentId),
        payoutTxnId: payout ? payout.txnId : null,
        payoutReceiptCode: payout ? receiptCodeOf(payout) : null
      };
    }

    _state() {
      const user = this.store.users[this.currentUserId];
      if (!user) return null;
      const ym = currentYearMonth();
      const notifs = [...user.inbox].reverse();
      const unreadCount = notifs.filter(n => !n.read).length;
      const customCategories = [...(this.store.customCategoriesByFamily[this._familyKey(user)] || [])];

      const visibleTxns = this.store.ledger
        .filter(t => this._isVisibleTo(user, t))
        .slice()
        .sort((a, b) => (b.timestamp.localeCompare(a.timestamp) || b.txnId.localeCompare(a.txnId)));
      const recentActivity = visibleTxns.slice(0, LIMITS.RECENT_ACTIVITY_SIZE).map(t => this._txnDto(t, user));

      if (user.role === 'PARENT') {
        const children = user.childIds.map(id => this.store.users[id]).filter(Boolean).map(c => this._userDto(c));
        const currentMonthReports = {};
        for (const cid of user.childIds) {
          const c = this.store.users[cid];
          if (c) currentMonthReports[cid] = this._monthlyReport(c, ym);
        }
        const pendingRequests = this.store.requests
          .filter(r => r.parentId === user.userId && r.status === 'PENDING')
          .map(r => this._requestDto(r, user));
        const resolvedRequests = this.store.requests
          .filter(r => r.parentId === user.userId && r.status !== 'PENDING')
          .slice()
          .sort((a, b) => (b.resolvedAt || '').localeCompare(a.resolvedAt || ''))
          .map(r => this._requestDto(r, user));
        const dueAllowances = children.filter(c => c.allowanceDue);
        return {
          mode: 'local',
          user: this._userDto(user),
          limits: LIMITS,
          rollbackDemo: this.rollbackDemo,
          children,
          dueAllowanceCount: dueAllowances.length,
          dueAllowanceTotalPaise: dueAllowances.reduce((s, c) => s + c.monthlyAllowancePaise, 0),
          pendingRequests,
          resolvedRequests,
          myRequests: [],
          notifications: notifs,
          unreadCount,
          recentActivity,
          customCategories,
          savingsJars: [],
          totalSavedInJars: 0,
          currentMonthReports
        };
      } else {
        const jars = (this.store.savingsGoalsByStudent[user.userId] || []).map(j => ({
          ...j,
          percentComplete: j.targetPaise <= 0 ? 100 : Math.min(100, Math.round((j.savedPaise * 100) / j.targetPaise)),
          complete: j.targetPaise > 0 && j.savedPaise >= j.targetPaise
        }));
        const totalSaved = Math.min(jars.reduce((s, j) => s + j.savedPaise, 0), user.balancePaise);
        const myRequests = this.store.requests
          .filter(r => r.studentId === user.userId)
          .slice().reverse()
          .map(r => this._requestDto(r, user));
        const parent = this.store.users[user.parentId];
        return {
          mode: 'local',
          user: this._userDto(user),
          parentName: parent ? parent.name : 'Parent',
          limits: LIMITS,
          rollbackDemo: false,
          children: [],
          pendingRequests: [],
          resolvedRequests: [],
          myRequests,
          notifications: notifs,
          unreadCount,
          recentActivity,
          customCategories,
          savingsJars: jars,
          totalSavedInJars: totalSaved,
          currentMonthReports: { [user.userId]: this._monthlyReport(user, ym) }
        };
      }
    }

    _requireUser(role) {
      const u = this.store.users[this.currentUserId];
      if (!u) throw new Error('Please sign in first.');
      if (role && u.role !== role) throw new Error('Unauthorized action.');
      return u;
    }

    // --- Public Local API mirroring Server API ---

    init() {
      const hasDemo = Boolean(this.store.mobileIndex['9876543210']);
      const st = this.currentUserId ? this._state() : null;
      return { mode: 'local', hasDemo, user: st ? st.user : null, state: st };
    }

    login(mobile, pin) {
      const clean = String(mobile || '').trim();
      const uid = this.store.mobileIndex[clean];
      if (!uid) throw new Error('No account found with that mobile number.');
      const u = this.store.users[uid];
      this._verifyPin(u, pin, true);
      this.currentUserId = u.userId;
      this.save();
      const state = this._state();
      return { user: state.user, state };
    }

    registerParent(name, mobile, pin) {
      const cn = validateName(name);
      const cm = validateMobile(mobile);
      const cp = validatePin(pin);
      if (this.store.mobileIndex[cm]) throw new Error('An account with this mobile number already exists.');
      const p = this._createUser('PARENT', cn, cm, cp, null);
      this.currentUserId = p.userId;
      this.save();
      const state = this._state();
      return { user: state.user, state };
    }

    logout() {
      this.rollbackDemo = false;
      this.currentUserId = null;
      return { ok: true };
    }

    resetDemo() {
      this.store = this.createDemoStore();
      this.save();
      return { ok: true };
    }

    getState() { return this._state(); }

    addMoney(amountStr, pin) {
      const p = this._requireUser('PARENT');
      this._verifyPin(p, pin, true);
      const paise = toPaise(amountStr);
      const txn = this._addMoneyInternal(p, paise);
      this.save();
      return { txn: this._txnDto(txn, p), state: this._state() };
    }

    addChild(name, mobile, pin) {
      const p = this._requireUser('PARENT');
      if (p.childIds.length >= LIMITS.MAX_CHILDREN_PER_PARENT) {
        throw new Error(`A parent can have at most ${LIMITS.MAX_CHILDREN_PER_PARENT} children.`);
      }
      const cn = validateName(name);
      const cm = validateMobile(mobile);
      const cp = validatePin(pin);
      if (this.store.mobileIndex[cm]) throw new Error('An account with this mobile number already exists.');
      const c = this._createUser('STUDENT', cn, cm, cp, p.userId);
      p.childIds.push(c.userId);
      this.save();
      return { child: this._userDto(c), state: this._state() };
    }

    renameChild(childId, newName, pin) {
      const p = this._requireUser('PARENT');
      this._verifyPin(p, pin, true);
      if (!p.childIds.includes(childId)) throw new Error('Child not found in your family.');
      const c = this.store.users[childId];
      const cn = validateName(newName);
      if (cn === c.name) throw new Error('New name must be different from the current name.');
      const old = c.name;
      c.name = cn;
      this._notify(c.userId, 'ACCOUNT_UPDATED', `Your parent renamed your account from ${old} to ${cn}.`);
      this.save();
      return { state: this._state() };
    }

    removeChild(childId, pin) {
      const p = this._requireUser('PARENT');
      this._verifyPin(p, pin, true);
      if (!p.childIds.includes(childId)) throw new Error('Child not found in your family.');
      const c = this.store.users[childId];
      const bal = c.balancePaise;
      if (bal > 0) {
        if (bal > LIMITS.MAX_WALLET_BALANCE - p.balancePaise) {
          throw new Error(`Cannot remove ${c.name}: returning ${formatMoney(bal)} would exceed your wallet limit.`);
        }
        c.balancePaise = 0;
        p.balancePaise += bal;
        this.store.ledger.push({
          txnId: this.nextId('TXN'), type: 'CHILD_REMOVED', fromUserId: c.userId, toUserId: p.userId,
          amountPaise: bal, category: null, status: 'SUCCESS', note: `Balance returned on removing ${c.name}`, timestamp: new Date().toISOString()
        });
      }
      for (const r of this.store.requests) {
        if (r.studentId === c.userId && r.status === 'PENDING') {
          r.status = 'REJECTED';
          r.parentRemark = "Closed: the student's account was removed";
          r.resolvedAt = new Date().toISOString();
        }
      }
      p.childIds = p.childIds.filter(id => id !== c.userId);
      this.store.removedUserNames[c.userId] = c.name;
      delete this.store.mobileIndex[c.mobile];
      delete this.store.users[c.userId];
      this._notify(p.userId, 'ACCOUNT_UPDATED', `Removed ${c.name}'s account. Returned ${formatMoney(bal)} to your wallet.`);
      this.save();
      return { returnedPaise: bal, state: this._state() };
    }

    unlockChild(childId) {
      const p = this._requireUser('PARENT');
      if (!p.childIds.includes(childId)) throw new Error('Child not found in your family.');
      const c = this.store.users[childId];
      if (!c.locked) throw new Error(`${c.name}'s account is not locked.`);
      c.locked = false; c.lockedAt = null; c.failedAttempts = 0;
      this._notify(c.userId, 'ACCOUNT_UPDATED', 'Your parent unlocked your account. You can sign in again.');
      this.save();
      return { state: this._state() };
    }

    transferToChild(childId, amountStr, note, pin) {
      const p = this._requireUser('PARENT');
      this._verifyPin(p, pin, true);
      if (!p.childIds.includes(childId)) throw new Error('Child not found in your family.');
      const c = this.store.users[childId];
      const paise = toPaise(amountStr);
      const cleanNote = (note && String(note).trim()) ? validateText(note, 'Note') : 'Pocket money';
      const txn = this._transferInternal(p, c, paise, cleanNote, 'TRANSFER_TO_CHILD', null);
      this._notify(c.userId, 'MONEY_RECEIVED', `Received ${formatMoney(paise)} from ${p.name} (${cleanNote}).`);
      this.save();
      return { txn: this._txnDto(txn, p), state: this._state() };
    }

    saveLimits(childId, payload) {
      const p = this._requireUser('PARENT');
      if (!p.childIds.includes(childId)) throw new Error('Child not found in your family.');
      const c = this.store.users[childId];
      if (payload.caps) {
        for (const cat of CATEGORIES) {
          if (!(cat in payload.caps)) continue;
          const v = payload.caps[cat];
          if (v === null || v === undefined || String(v).trim() === '') {
            delete c.caps[cat];
          } else {
            const paise = toPaise(v);
            checkCapOrThreshold(paise);
            c.caps[cat] = paise;
          }
        }
      }
      if (payload.lowBalance !== undefined) {
        const s = String(payload.lowBalance).trim();
        const paise = s === '' ? 0 : toPaise(s);
        checkCapOrThreshold(paise);
        c.lowBalanceThreshold = paise;
        c.lowBalanceAlertSent = false;
      }
      if (payload.monthlyAllowance !== undefined) {
        const s = String(payload.monthlyAllowance).trim();
        const paise = s === '' ? 0 : toPaise(s);
        if (paise > 0) checkAmount(paise, LIMITS.MAX_TRANSFER_TO_CHILD_PER_TXN);
        c.monthlyAllowancePaise = paise;
      }
      this.save();
      return { state: this._state() };
    }

    payDueAllowances(pin) {
      const p = this._requireUser('PARENT');
      this._verifyPin(p, pin, true);
      const ym = currentYearMonth();
      let paidCount = 0;
      for (const cid of p.childIds) {
        const c = this.store.users[cid];
        if (!c || c.monthlyAllowancePaise <= 0 || c.lastAllowancePaidMonth === ym) continue;
        this._transferInternal(p, c, c.monthlyAllowancePaise, `Monthly allowance (${ym})`, 'TRANSFER_TO_CHILD', null);
        this._notify(c.userId, 'MONEY_RECEIVED', `Received monthly allowance of ${formatMoney(c.monthlyAllowancePaise)} from ${p.name}.`);
        c.lastAllowancePaidMonth = ym;
        paidCount++;
      }
      this.save();
      return { paidCount, state: this._state() };
    }

    toggleRollbackDemo(enabled) {
      this._requireUser('PARENT');
      this.rollbackDemo = Boolean(enabled);
      return { rollbackDemo: this.rollbackDemo, state: this._state() };
    }

    createRequest(amountStr, category, reason) {
      const s = this._requireUser('STUDENT');
      const paise = toPaise(amountStr);
      checkAmount(paise, LIMITS.MAX_TRANSFER_TO_CHILD_PER_TXN);
      const cleanReason = validateText(reason, 'Reason');
      if (!CATEGORIES.includes(category)) throw new Error('Choose a valid category.');
      const req = {
        requestId: this.nextId('REQ'), studentId: s.userId, parentId: s.parentId,
        amountPaise: paise, category, reason: cleanReason,
        createdAt: new Date().toISOString(), status: 'PENDING', resolvedAt: null, parentRemark: null, capRaised: false
      };
      this.store.requests.push(req);
      this._notify(s.parentId, 'REQUEST_RECEIVED', `${s.name} requested ${formatMoney(paise)} for ${category}: "${cleanReason}" (${req.requestId}).`);
      this.save();
      return { request: this._requestDto(req, s), state: this._state() };
    }

    approveRequest(requestId, remark, raiseCap, pin) {
      const p = this._requireUser('PARENT');
      this._verifyPin(p, pin, true);
      const r = this.store.requests.find(x => x.requestId === String(requestId || '').trim().toUpperCase());
      if (!r) throw new Error('Money request not found.');
      if (r.parentId !== p.userId) throw new Error('Unauthorized request.');
      if (r.status !== 'PENDING') throw new Error(`Request ${r.requestId} is already ${r.status}.`);
      const cleanRemark = (remark && String(remark).trim()) ? validateText(remark, 'Remark') : null;
      const c = this.store.users[r.studentId];
      if (!c) throw new Error('Student account no longer exists.');
      const txn = this._transferInternal(p, c, r.amountPaise, `Request ${r.requestId}`, 'REQUEST_PAYOUT', r.category);
      r.status = 'APPROVED';
      r.parentRemark = cleanRemark;
      r.resolvedAt = new Date().toISOString();
      let capRaised = false;
      if (raiseCap && c.caps[r.category] !== undefined && c.caps[r.category] !== null) {
        const ym = yearMonthOf(r.resolvedAt);
        const key = `${r.category}-${ym}`;
        c.capIncreases[key] = (c.capIncreases[key] || 0) + r.amountPaise;
        r.capRaised = true;
        capRaised = true;
      }
      this._notify(c.userId, 'REQUEST_APPROVED',
        `Your request ${r.requestId} for ${formatMoney(r.amountPaise)} (${r.category}) was approved${cleanRemark ? `: "${cleanRemark}"` : '.'}${capRaised ? ' Monthly cap also raised.' : ''}`);
      this.save();
      return { txn: this._txnDto(txn, p), capRaised, state: this._state() };
    }

    rejectRequest(requestId, remark) {
      const p = this._requireUser('PARENT');
      const r = this.store.requests.find(x => x.requestId === String(requestId || '').trim().toUpperCase());
      if (!r) throw new Error('Money request not found.');
      if (r.parentId !== p.userId) throw new Error('Unauthorized request.');
      if (r.status !== 'PENDING') throw new Error(`Request ${r.requestId} is already ${r.status}.`);
      const cleanRemark = validateText(remark, 'Rejection reason');
      r.status = 'REJECTED';
      r.parentRemark = cleanRemark;
      r.resolvedAt = new Date().toISOString();
      this._notify(r.studentId, 'REQUEST_REJECTED',
        `Your request ${r.requestId} for ${formatMoney(r.amountPaise)} was declined: "${cleanRemark}".`);
      this.save();
      return { state: this._state() };
    }

    lookupMobile(mobile) {
      const u = this._requireUser();
      const clean = String(mobile || '').trim();
      const uid = this.store.mobileIndex[clean];
      if (!uid) return { found: false, isSelf: false, name: null };
      const target = this.store.users[uid];
      return { found: true, isSelf: target.userId === u.userId, name: target.name };
    }

    pay({ category, customCategory, method, payee, ifsc, amountRupeesStr, pin }) {
      const s = this._requireUser('STUDENT');
      const cat = CATEGORIES.includes(category) ? category : 'MISC';
      const paise = toPaise(amountRupeesStr);
      let label = '';
      let targetUser = null;
      if (method === 'MOBILE') {
        const cm = validateMobile(payee);
        const uid = this.store.mobileIndex[cm];
        if (uid) {
          if (uid === s.userId) throw new Error('You cannot pay your own mobile number.');
          targetUser = this.store.users[uid];
        } else {
          label = `Mobile ${cm}`;
        }
      } else if (method === 'UPI') {
        label = `UPI ${validateUpi(payee)}`;
      } else if (method === 'BANK') {
        const acct = validateAccount(payee);
        const code = validateIfsc(ifsc);
        label = `Bank XXXX${acct.slice(-4)} ${code}`;
      } else {
        label = validateText(payee, 'Merchant');
      }

      this._verifyPin(s, pin, true);

      let txn;
      if (targetUser) {
        // Atomic WALLET_TRANSFER
        let debited = false;
        try {
          checkAmount(paise, LIMITS.MAX_SPEND_PER_TXN);
          if (paise > s.balancePaise) throw new Error(`Insufficient balance. Available: ${formatMoney(s.balancePaise)}.`);
          const ym = currentYearMonth();
          const cap = this._effectiveCap(s, cat, ym);
          if (cap !== null) {
            const spent = this._getSpent(s.userId, cat, ym);
            if (spent + paise > cap) {
              const left = Math.max(0, cap - spent);
              this._notify(s.parentId, 'SPEND_BLOCKED',
                `${s.name} tried to send ${formatMoney(paise)} on ${cat} to ${targetUser.name} (only ${formatMoney(left)} left).`);
              throw new Error(`Blocked: this crosses your ${cat} limit for this month. Remaining allowance: ${formatMoney(left)}.`);
            }
          }
          s.balancePaise -= paise;
          debited = true;
          if (paise > LIMITS.MAX_WALLET_BALANCE - targetUser.balancePaise) {
            throw new Error(`Recipient wallet would exceed ${formatMoney(LIMITS.MAX_WALLET_BALANCE)}.`);
          }
          targetUser.balancePaise += paise;
          if (targetUser.role === 'STUDENT' && targetUser.lowBalanceThreshold > 0 && targetUser.balancePaise >= targetUser.lowBalanceThreshold) {
            targetUser.lowBalanceAlertSent = false;
          }
          txn = {
            txnId: this.nextId('TXN'), type: 'WALLET_TRANSFER', fromUserId: s.userId, toUserId: targetUser.userId,
            amountPaise: paise, category: cat, status: 'SUCCESS', note: `Wallet transfer to ${targetUser.name}`, timestamp: new Date().toISOString()
          };
          this.store.ledger.push(txn);
          this._notify(targetUser.userId, 'MONEY_RECEIVED', `Received ${formatMoney(paise)} from ${s.name}.`);
          this._checkPostSpendAlerts(s, cat);
        } catch (e) {
          if (debited) s.balancePaise += paise;
          this.store.ledger.push({
            txnId: this.nextId('TXN'), type: 'WALLET_TRANSFER', fromUserId: s.userId, toUserId: targetUser.userId,
            amountPaise: paise, category: cat, status: debited ? 'ROLLED_BACK' : 'FAILED', note: e.message, timestamp: new Date().toISOString()
          });
          this.save();
          throw e;
        }
      } else {
        txn = this._spendInternal(s, cat, label, paise);
      }

      if (customCategory && String(customCategory).trim()) {
        this.store.customCategoryByTxnId[txn.txnId] = String(customCategory).trim();
      }
      this.save();
      return { txn: this._txnDto(txn, s), state: this._state() };
    }

    addCustomCategory(rawName) {
      const u = this._requireUser();
      const clean = String(rawName || '').trim().replace(/ +/g, ' ');
      if (clean.length < 2 || clean.length > 20 || !/^[A-Za-z0-9 &\-]+$/.test(clean)) {
        throw new Error('Category name must be 2-20 letters, digits, spaces, & or -.');
      }
      if (CATEGORIES.some(c => c.toLowerCase() === clean.toLowerCase())) {
        throw new Error('That is already a built-in category.');
      }
      const fk = this._familyKey(u);
      const list = this.store.customCategoriesByFamily[fk] || (this.store.customCategoriesByFamily[fk] = []);
      const existing = list.find(x => x.toLowerCase() === clean.toLowerCase());
      if (existing) return { name: existing, state: this._state() };
      const formatted = clean.charAt(0).toUpperCase() + clean.slice(1);
      list.push(formatted);
      this.save();
      return { name: formatted, state: this._state() };
    }

    createJar(rawTitle, targetStr, colorKey) {
      const s = this._requireUser('STUDENT');
      const list = this.store.savingsGoalsByStudent[s.userId] || (this.store.savingsGoalsByStudent[s.userId] = []);
      if (list.length >= LIMITS.MAX_JARS_PER_STUDENT) throw new Error(`You can have at most ${LIMITS.MAX_JARS_PER_STUDENT} savings jars.`);
      const title = String(rawTitle || '').trim().replace(/ +/g, ' ');
      if (title.length < 2 || title.length > 24) throw new Error('Jar name must be 2-24 characters.');
      const targetPaise = toPaise(targetStr);
      if (targetPaise < LIMITS.MIN_AMOUNT) throw new Error('Jar target must be at least ₹1.00.');
      const jar = { goalId: this.nextId('JAR'), title, targetPaise, savedPaise: 0, colorKey: colorKey || 'travel' };
      list.push(jar);
      this.save();
      return { jar, state: this._state() };
    }

    adjustJar(goalId, deltaStr) {
      const s = this._requireUser('STUDENT');
      const list = this.store.savingsGoalsByStudent[s.userId] || [];
      const jar = list.find(j => j.goalId === goalId);
      if (!jar) throw new Error('Savings jar not found.');
      const raw = String(deltaStr || '').trim();
      const neg = raw.startsWith('-');
      const mag = toPaise(neg ? raw.slice(1) : raw);
      const delta = neg ? -mag : mag;
      if (delta === 0) return { actualDeltaPaise: 0, state: this._state() };
      let actual = 0;
      if (delta > 0) {
        const totalSaved = Math.min(list.reduce((sum, j) => sum + j.savedPaise, 0), s.balancePaise);
        const free = Math.max(0, s.balancePaise - totalSaved);
        if (free <= 0) throw new Error('No free wallet balance left to set aside.');
        const room = Math.max(0, jar.targetPaise - jar.savedPaise);
        if (room <= 0) throw new Error('This savings jar is already 100% full.');
        actual = Math.min(delta, Math.min(free, room));
        jar.savedPaise += actual;
      } else {
        actual = -Math.min(-delta, jar.savedPaise);
        jar.savedPaise = Math.max(0, jar.savedPaise + actual);
      }
      this.save();
      return { actualDeltaPaise: actual, state: this._state() };
    }

    removeJar(goalId) {
      const s = this._requireUser('STUDENT');
      const list = this.store.savingsGoalsByStudent[s.userId] || [];
      this.store.savingsGoalsByStudent[s.userId] = list.filter(j => j.goalId !== goalId);
      this.save();
      return { state: this._state() };
    }

    getMonthlyReport(studentId, ym) {
      const u = this._requireUser();
      const targetId = u.role === 'STUDENT' ? u.userId : studentId;
      if (u.role === 'PARENT' && !u.childIds.includes(targetId)) throw new Error('Child not found.');
      const c = this.store.users[targetId];
      if (!c) throw new Error('Student not found.');
      return this._monthlyReport(c, ym || currentYearMonth());
    }

    getHistory({ accountId, type, category, status, fromDate, toDate, query } = {}) {
      const u = this._requireUser();
      let targetUser = u;
      if (u.role === 'PARENT' && accountId && accountId !== u.userId) {
        if (!u.childIds.includes(accountId)) throw new Error('Unauthorized account filter.');
        targetUser = this.store.users[accountId];
      }
      const q = String(query || '').trim().toLowerCase();
      const list = this.store.ledger
        .filter(t => this._involves(t, targetUser.userId))
        .filter(t => !type || t.type === type)
        .filter(t => !category || t.category === category)
        .filter(t => !status || t.status === status)
        .filter(t => !fromDate || t.timestamp.slice(0, 10) >= fromDate)
        .filter(t => !toDate || t.timestamp.slice(0, 10) <= toDate)
        .map(t => this._txnDto(t, u))
        .filter(dto => {
          if (!q) return true;
          return dto.txnId.toLowerCase().includes(q)
            || dto.receiptCode.toLowerCase().includes(q)
            || dto.fromName.toLowerCase().includes(q)
            || dto.toName.toLowerCase().includes(q)
            || (dto.note || '').toLowerCase().includes(q)
            || (dto.categoryLabel || '').toLowerCase().includes(q);
        })
        .sort((a, b) => (b.timestamp.localeCompare(a.timestamp) || b.txnId.localeCompare(a.txnId)));
      return { transactions: list };
    }

    exportHistoryCsv(filters) {
      const { transactions } = this.getHistory(filters);
      const esc = v => {
        let s = String(v ?? '');
        if (/^[=+\-@\t\r]/.test(s)) s = "'" + s;
        return `"${s.replace(/"/g, '""')}"`;
      };
      const rows = ['Txn ID,Receipt No,Date,Type,From,To/Merchant,Category,Amount,Status,Details'];
      for (const t of transactions) {
        rows.push([
          t.txnId, t.receiptCode, formatDate(t.timestamp), t.type,
          t.fromName, t.toName, t.categoryLabel || '', formatMoney(t.amountPaise), t.status, t.note || ''
        ].map(esc).join(','));
      }
      triggerDownload('pocketwallet-history.csv', rows.join('\n'), 'text/csv;charset=utf-8');
      return { count: transactions.length };
    }

    findReceipt(code) {
      const u = this._requireUser();
      const clean = String(code || '').trim().toUpperCase();
      if (!clean) throw new Error('Enter a receipt code like PW-20261212-TXN0001.');
      const txn = this.store.ledger.find(t => receiptCodeOf(t).toUpperCase() === clean && this._isVisibleTo(u, t));
      if (!txn) throw new Error(`No receipt ${clean} in your records.`);
      return { txn: this._txnDto(txn, u), receiptText: this._receiptText(txn, u), myNote: u.privateNotes[txn.txnId] || null };
    }

    getReceipt(txnId) {
      const u = this._requireUser();
      const txn = this.store.ledger.find(t => t.txnId === txnId);
      if (!txn || !this._isVisibleTo(u, txn)) throw new Error('Receipt not found.');
      return { txn: this._txnDto(txn, u), receiptText: this._receiptText(txn, u), myNote: u.privateNotes[txn.txnId] || null };
    }

    downloadReceiptTxt(txnId) {
      const { txn, receiptText } = this.getReceipt(txnId);
      triggerDownload(`receipt-${txn.receiptCode}.txt`, receiptText, 'text/plain;charset=utf-8');
      return { filename: `receipt-${txn.receiptCode}.txt` };
    }

    setPrivateNote(txnId, noteText) {
      const u = this._requireUser();
      const txn = this.store.ledger.find(t => t.txnId === txnId);
      if (!txn) throw new Error('Transaction not found.');
      if (!this._isVisibleTo(u, txn)) throw new Error('Unauthorized.');
      const clean = validateNote(noteText);
      if (clean === null) delete u.privateNotes[txnId];
      else u.privateNotes[txnId] = clean;
      this.save();
      return { myNote: clean, receiptText: this._receiptText(txn, u), state: this._state() };
    }

    markAllRead() {
      const u = this._requireUser();
      for (const n of u.inbox) n.read = true;
      this.save();
      return { state: this._state() };
    }

    changePin(oldPin, newPin) {
      const u = this._requireUser();
      this._verifyPin(u, oldPin, true);
      const cp = validatePin(newPin);
      if (cp === u.pin) throw new Error('New PIN must be different from the old PIN.');
      u.pin = cp;
      this.save();
      return { state: this._state() };
    }
  }

  // ---------- Unified Transport (Real Java HTTP Server + Automatic Local Fallback) ----------

  let useServer = false;
  let local = null;

  async function api(method, path, body) {
    const headers = { 'X-Requested-With': 'PocketWallet' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    const res = await fetch(path, {
      method,
      credentials: 'same-origin',
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) {
      const err = new Error(data.error || `Request failed (${res.status})`);
      if (data.locked) err.locked = true;
      throw err;
    }
    return data;
  }

  function getLocal() {
    if (!local) local = new LocalEngine();
    return local;
  }

  const PWClient = {
    LIMITS,
    CATEGORIES,
    PAY_METHODS,
    escapeHtml,
    formatMoney,
    formatType,
    formatDate,
    formatShortDate,
    currentYearMonth,
    prevYearMonth,

    async init() {
      if (location.protocol === 'http:' || location.protocol === 'https:') {
        try {
          const data = await api('GET', '/api/init');
          useServer = true;
          return { ...data, mode: 'server' };
        } catch (e) {
          useServer = false;
        }
      }
      return getLocal().init();
    },

    async login(mobile, pin) {
      return useServer ? api('POST', '/api/auth/login', { mobile, pin }) : getLocal().login(mobile, pin);
    },
    async registerParent(name, mobile, pin) {
      return useServer ? api('POST', '/api/auth/register', { name, mobile, pin }) : getLocal().registerParent(name, mobile, pin);
    },
    async logout() {
      return useServer ? api('POST', '/api/auth/logout', {}) : getLocal().logout();
    },
    async resetDemo() {
      return useServer ? api('POST', '/api/demo/reset', {}) : getLocal().resetDemo();
    },
    async getState() {
      return useServer ? api('GET', '/api/state') : getLocal().getState();
    },
    async addMoney(amountRupeesStr, pin) {
      return useServer ? api('POST', '/api/parent/add-money', { amount: amountRupeesStr, pin }) : getLocal().addMoney(amountRupeesStr, pin);
    },
    async addChild(name, mobile, initialPin) {
      return useServer ? api('POST', '/api/parent/add-child', { name, mobile, pin: initialPin }) : getLocal().addChild(name, mobile, initialPin);
    },
    async renameChild(childId, newName, parentPin) {
      return useServer ? api('POST', '/api/parent/rename-child', { childId, newName, pin: parentPin }) : getLocal().renameChild(childId, newName, parentPin);
    },
    async removeChild(childId, parentPin) {
      return useServer ? api('POST', '/api/parent/remove-child', { childId, pin: parentPin }) : getLocal().removeChild(childId, parentPin);
    },
    async unlockChild(childId) {
      return useServer ? api('POST', '/api/parent/unlock-child', { childId }) : getLocal().unlockChild(childId);
    },
    async transferToChild(childId, amountRupeesStr, note, pin) {
      return useServer ? api('POST', '/api/parent/transfer', { childId, amount: amountRupeesStr, note, pin }) : getLocal().transferToChild(childId, amountRupeesStr, note, pin);
    },
    async saveLimits(childId, payload) {
      return useServer ? api('POST', '/api/parent/limits', { childId, ...payload }) : getLocal().saveLimits(childId, payload);
    },
    async payDueAllowances(pin) {
      return useServer ? api('POST', '/api/parent/allowances/pay', { pin }) : getLocal().payDueAllowances(pin);
    },
    async toggleRollbackDemo(enabled) {
      return useServer ? api('POST', '/api/parent/rollback-demo', { enabled }) : getLocal().toggleRollbackDemo(enabled);
    },
    async createRequest(amountRupeesStr, category, reason) {
      return useServer ? api('POST', '/api/requests/create', { amount: amountRupeesStr, category, reason }) : getLocal().createRequest(amountRupeesStr, category, reason);
    },
    async approveRequest(requestId, remark, raiseCap, pin) {
      return useServer ? api('POST', '/api/requests/approve', { requestId, remark, raiseCap, pin }) : getLocal().approveRequest(requestId, remark, raiseCap, pin);
    },
    async rejectRequest(requestId, remark) {
      return useServer ? api('POST', '/api/requests/reject', { requestId, remark }) : getLocal().rejectRequest(requestId, remark);
    },
    async lookupMobile(mobile) {
      return useServer ? api('GET', `/api/student/lookup?mobile=${encodeURIComponent(mobile || '')}`) : getLocal().lookupMobile(mobile);
    },
    async pay(payload) {
      return useServer ? api('POST', '/api/student/pay', payload) : getLocal().pay(payload);
    },
    async addCustomCategory(name) {
      return useServer ? api('POST', '/api/student/custom-categories', { name }) : getLocal().addCustomCategory(name);
    },
    async createJar(title, targetRupeesStr, colorKey) {
      return useServer ? api('POST', '/api/student/jars/create', { title, target: targetRupeesStr, colorKey }) : getLocal().createJar(title, targetRupeesStr, colorKey);
    },
    async adjustJar(goalId, deltaRupeesStr) {
      return useServer ? api('POST', '/api/student/jars/adjust', { goalId, delta: deltaRupeesStr }) : getLocal().adjustJar(goalId, deltaRupeesStr);
    },
    async removeJar(goalId) {
      return useServer ? api('POST', '/api/student/jars/remove', { goalId }) : getLocal().removeJar(goalId);
    },
    async getMonthlyReport(studentId, yearMonth) {
      return useServer
        ? api('GET', `/api/reports/monthly?studentId=${encodeURIComponent(studentId || '')}&month=${encodeURIComponent(yearMonth || '')}`)
        : getLocal().getMonthlyReport(studentId, yearMonth);
    },
    async getHistory(filters = {}) {
      if (!useServer) return getLocal().getHistory(filters);
      const qs = new URLSearchParams();
      for (const [k, v] of Object.entries(filters)) {
        if (v !== undefined && v !== null && v !== '') qs.set(k, v);
      }
      return api('GET', `/api/history?${qs.toString()}`);
    },
    async exportHistoryCsv(filters = {}) {
      if (!useServer) return getLocal().exportHistoryCsv(filters);
      const { transactions } = await this.getHistory(filters);
      const esc = v => {
        let s = String(v ?? '');
        if (/^[=+\-@\t\r]/.test(s)) s = "'" + s;
        return `"${s.replace(/"/g, '""')}"`;
      };
      const rows = ['Txn ID,Receipt No,Date,Type,From,To/Merchant,Category,Amount,Status,Details'];
      for (const t of transactions) {
        rows.push([
          t.txnId, t.receiptCode, formatDate(t.timestamp), t.type,
          t.fromName, t.toName, t.categoryLabel || '', formatMoney(t.amountPaise), t.status, t.note || ''
        ].map(esc).join(','));
      }
      triggerDownload('pocketwallet-history.csv', rows.join('\n'), 'text/csv;charset=utf-8');
      return { count: transactions.length };
    },
    async findReceipt(code) {
      return useServer ? api('GET', `/api/receipts/find?code=${encodeURIComponent(code || '')}`) : getLocal().findReceipt(code);
    },
    async getReceipt(txnId) {
      return useServer ? api('GET', `/api/receipts/get?txnId=${encodeURIComponent(txnId || '')}`) : getLocal().getReceipt(txnId);
    },
    async downloadReceiptTxt(txnId) {
      const { txn, receiptText } = await this.getReceipt(txnId);
      triggerDownload(`receipt-${txn.receiptCode}.txt`, receiptText, 'text/plain;charset=utf-8');
      return { filename: `receipt-${txn.receiptCode}.txt` };
    },
    async setPrivateNote(txnId, noteText) {
      return useServer ? api('POST', '/api/notes/set', { txnId, note: noteText }) : getLocal().setPrivateNote(txnId, noteText);
    },
    async markAllRead() {
      return useServer ? api('POST', '/api/notifications/mark-read', {}) : getLocal().markAllRead();
    },
    async changePin(oldPin, newPin) {
      return useServer ? api('POST', '/api/auth/change-pin', { oldPin, newPin }) : getLocal().changePin(oldPin, newPin);
    }
  };

  global.PWClient = PWClient;
})(window);
