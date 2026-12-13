/* Pocket Wallet - Editorial Native Wallet (Push Stack, Inset Lists, Banknote Craft) */
(function () {
  'use strict';
  const PW = window.PWClient;
  const E = PW.escapeHtml;
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));

  const S = {
    state: null,
    view: 'landing', // 'landing' | 'auth' (when logged out)
    tab: 'wallet',
    stack: [], // Navigation stack: [{ type, title, ... }]
    navDir: 'tab',
    prevBal: {},
    reportChildId: null,
    reportMonth: PW.currentYearMonth(),
    hf: { accountId: '', type: '', category: '', status: '', fromDate: '', toDate: '', query: '' },
    pay: { category: 'FOOD', customCategory: '', method: 'MERCHANT', payee: '', ifsc: '', amount: '' },
    theme: localStorage.getItem('pw_vault_theme') || 'dark'
  };

  const REDUCED_MOTION = () => window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const IS_LITE_PERF = () => {
    const cores = navigator.hardwareConcurrency || 8;
    const mem = navigator.deviceMemory || 8;
    const save = Boolean(navigator.connection && navigator.connection.saveData);
    return cores <= 4 || mem <= 4 || save;
  };

  function animateMoney(el, targetPaise, key) {
    if (!el) return;
    const prev = S.prevBal[key];
    S.prevBal[key] = targetPaise;
    if (REDUCED_MOTION() || prev === targetPaise) { el.textContent = PW.formatMoney(targetPaise); return; }
    const startVal = (prev === undefined) ? Math.round(targetPaise * 0.78) : prev;
    const dur = 400, t0 = performance.now();
    const step = (now) => {
      const p = Math.min(1, (now - t0) / dur);
      const ease = 1 - Math.pow(1 - p, 3);
      el.textContent = PW.formatMoney(Math.round(startVal + (targetPaise - startVal) * ease));
      if (p < 1) requestAnimationFrame(step);
      else el.textContent = PW.formatMoney(targetPaise);
    };
    requestAnimationFrame(step);
  }

  function bindPassTilt(card) {
    if (!card || REDUCED_MOTION() || IS_COARSE() || IS_LITE_PERF()) return;
    let tx = 0, ty = 0, cx = 0, cy = 0, raf = 0, active = false;
    const tick = () => {
      cx += (tx - cx) * 0.16;
      cy += (ty - cy) * 0.16;
      card.style.setProperty('--rx', `${cy.toFixed(2)}deg`);
      card.style.setProperty('--ry', `${cx.toFixed(2)}deg`);
      card.style.setProperty('--px', `${(-cx * 1.4).toFixed(1)}px`);
      card.style.setProperty('--py', `${(cy * 1.4).toFixed(1)}px`);
      card.style.setProperty('--sx', `${(-cx * 2.2).toFixed(1)}px`);
      card.style.setProperty('--sy', `${(20 + cy * 1.6).toFixed(1)}px`);
      if (active || Math.abs(tx - cx) > 0.04 || Math.abs(ty - cy) > 0.04) {
        raf = requestAnimationFrame(tick);
      } else {
        raf = 0;
        card.classList.remove('is-tilting');
      }
    };
    const wake = () => { if (!raf) raf = requestAnimationFrame(tick); };
    card.addEventListener('pointermove', (e) => {
      if (e.pointerType === 'touch') return;
      const r = card.getBoundingClientRect();
      const nx = ((e.clientX - r.left) / r.width - 0.5) * 2;
      const ny = ((e.clientY - r.top) / r.height - 0.5) * 2;
      tx = Math.max(-1, Math.min(1, nx)) * 6.5;
      ty = Math.max(-1, Math.min(1, -ny)) * 5.5;
      active = true;
      card.classList.add('is-tilting');
      card.style.setProperty('--glint', '0.28');
      wake();
    });
    card.addEventListener('pointerleave', () => {
      tx = 0; ty = 0; active = false;
      card.style.setProperty('--glint', '0');
      wake();
    });
  }

  // Consistent 1.75px SF-style icons
  const ICON = {
    wallet: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="5" width="18" height="14" rx="3"/><path d="M16 12h5"/></svg>',
    family: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><circle cx="9" cy="8" r="3"/><path d="M3 19a6 6 0 0 1 12 0"/><circle cx="17" cy="9" r="2.5"/><path d="M15 19a5 5 0 0 1 6-4.5"/></svg>',
    requests: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>',
    pay: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><path d="M12 19V5"/><path d="m5 12 7-7 7 7"/></svg>',
    jars: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><rect x="6" y="7" width="12" height="13" rx="3"/><path d="M9 4h6v3H9z"/></svg>',
    activity: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><path d="M4 6h16M4 12h16M4 18h10"/></svg>',
    settings: '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33h.09A1.65 1.65 0 0 0 10 3.09V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82v.09a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/></svg>'
  };

  // Precision 18px Vault Squircle Tile icons (1.75px stroke weight)
  const VICON = {
    add: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>',
    send: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M7 17 17 7M9 7h8v8"/></svg>',
    report: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 19V9M12 19V5M19 19v-7"/></svg>',
    allowance: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="5" width="18" height="14" rx="3"/><path d="M3 10h18"/></svg>',
    request: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M17 7 7 17M15 17H7V9"/></svg>',
    travel: '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="4" y="6" width="16" height="11" rx="2.5"/><path d="M8 17v2M16 17v2M4 12h16"/></svg>',
    food: '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 4v7a3 3 0 0 0 6 0V4M9 4v16M18 4v16M18 4c-2 2-2 5-2 8h2"/></svg>',
    misc: '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="4" y="4" width="7" height="7" rx="1.5"/><rect x="13" y="4" width="7" height="7" rx="1.5"/><rect x="4" y="13" width="7" height="7" rx="1.5"/><rect x="13" y="13" width="7" height="7" rx="1.5"/></svg>',
    jar: '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="6" y="8" width="12" height="12" rx="3"/><path d="M9 4h6v4H9z"/></svg>'
  };
  const catBadge = k => `<span class="vault-badge ${catCls(k)}">${VICON[catCls(k)]}</span>`;

  function setTheme(t) {
    S.theme = t === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', S.theme);
    localStorage.setItem('pw_vault_theme', S.theme);
    const lbl = S.theme === 'dark' ? 'Light' : 'Dark';
    if ($('#auth-theme')) $('#auth-theme').textContent = lbl;
    if ($('#vl-theme')) $('#vl-theme').textContent = lbl;
    const mc = $('#meta-theme-color');
    if (mc) {
      const bg = getComputedStyle(document.documentElement).getPropertyValue('--bg-grouped').trim();
      if (bg) mc.setAttribute('content', bg);
    }
  }

  let bannerTimer = null;
  function banner(msg) {
    const el = $('#ios-banner');
    el.textContent = msg;
    el.hidden = false;
    clearTimeout(bannerTimer);
    bannerTimer = setTimeout(() => { el.hidden = true; }, 2800);
  }

  async function withBusy(btn, label, fn) {
    if (!btn) return fn();
    const prev = btn.textContent; btn.disabled = true; btn.setAttribute('aria-busy', 'true'); btn.textContent = label;
    try { return await fn(); } finally { btn.disabled = false; btn.removeAttribute('aria-busy'); btn.textContent = prev; }
  }

  const catCls = c => c === 'TRAVEL' ? 'travel' : c === 'FOOD' ? 'food' : 'misc';
  const catLabel = c => c === 'TRAVEL' ? 'Travel' : c === 'FOOD' ? 'Food' : c === 'MISC' ? 'Misc' : c;
  function statusLabel(s) {
    const map = { SUCCESS: 'Completed', FAILED: 'Blocked', ROLLED_BACK: 'Rolled Back', PENDING: 'Pending', APPROVED: 'Approved', REJECTED: 'Declined' };
    return map[s] || s;
  }
  function notifLabel(t) {
    return String(t || '').toLowerCase().replace(/_/g, ' ').replace(/\b\w/g, ch => ch.toUpperCase());
  }
  function statusTag(s) {
    if (s === 'SUCCESS' || s === 'APPROVED') return '';
    if (s === 'ROLLED_BACK') return '<span class="ios-tag orange">Rolled Back</span>';
    if (s === 'PENDING') return '<span class="ios-tag orange">Pending</span>';
    return `<span class="ios-tag red">${E(statusLabel(s))}</span>`;
  }

  function meterSegments(cat, row) {
    if (row.cap === null) return `<div class="ios-caption">${PW.formatMoney(row.spent)} spent · Uncapped</div>`;
    const left = row.notesLeft ?? 0;
    const c = catCls(cat);
    const segs = Array.from({ length: 10 }, (_, i) => `<span class="ios-meter-seg ${i < left ? c : ''}" style="--i:${i}"></span>`).join('');
    return `<div class="ios-meter" role="img" aria-label="${cat} ${left} of 10 notes remaining">${segs}</div>`;
  }

  // Subtle engraved banknote guilloche linework + specular edge rim (pure SVG strokes, zero gradients)
  const PASS_ART = `<svg class="pw-pass-art" viewBox="0 0 360 180" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
    <g fill="none" stroke="currentColor" stroke-width="0.9">
      <circle cx="310" cy="36" r="78"/><circle cx="310" cy="36" r="58"/><circle cx="310" cy="36" r="38"/>
      <path d="M-10 155 Q 90 115 180 148 T 370 132"/>
      <path d="M-10 168 Q 90 128 180 161 T 370 145"/>
      <rect x="12" y="12" width="336" height="156" rx="12" stroke-dasharray="3 4"/>
    </g>
  </svg><svg class="pw-pass-rim" viewBox="0 0 360 180" preserveAspectRatio="none" aria-hidden="true">
    <rect x="2" y="2" width="356" height="176" rx="16" fill="none" stroke="currentColor" stroke-width="1.5"/>
  </svg>`;

  function barChartSvg(cats) {
    const keys = ['TRAVEL', 'FOOD', 'MISC'];
    const labels = { TRAVEL: 'Travel', FOOD: 'Food', MISC: 'Misc' };
    const maxVal = Math.max(100, ...keys.map(k => Math.max(cats[k].spent || 0, cats[k].cap || 0)));
    return `<div class="ios-chart-card"><div class="pw-bars">${keys.map((k, idx) => {
      const r = cats[k];
      const hasCap = r.cap !== null && r.cap > 0;
      const pct = hasCap ? Math.min(100, Math.round((r.spent / r.cap) * 100)) : Math.min(100, Math.round((r.spent / maxVal) * 100));
      const over = hasCap && r.spent > r.cap;
      const cls = over ? 'over' : catCls(k);
      const rightTxt = hasCap ? `${PW.formatMoney(r.spent)} of ${PW.formatMoney(r.cap)} (${pct}%)` : `${PW.formatMoney(r.spent)} · Uncapped`;
      return `<div class="pw-bar-row">
        <div class="pw-bar-head"><strong>${labels[k]}</strong><span class="ios-footnote num">${rightTxt}</span></div>
        <div class="pw-bar-track" role="img" aria-label="${labels[k]} ${rightTxt}"><div class="pw-bar-fill ${cls}" style="--i:${idx};width:${r.spent > 0 ? Math.max(4, pct) : 0}%"></div></div>
      </div>`;
    }).join('')}</div></div>`;
  }

  function donutSvg(cats, total) {
    const items = [
      { l: 'Travel', v: cats.TRAVEL.spent, col: 'var(--teal)' },
      { l: 'Food', v: cats.FOOD.spent, col: 'var(--orange)' },
      { l: 'Misc', v: cats.MISC.spent, col: 'var(--indigo)' }
    ];
    const r = 52, circ = 2 * Math.PI * r; let off = 0, segs = '';
    if (total > 0) for (const it of items) {
      const len = (it.v / total) * circ;
      if (len > 0) { segs += `<circle class="pw-donut-seg" cx="66" cy="66" r="${r}" fill="none" stroke="${it.col}" stroke-width="14" stroke-dasharray="${len.toFixed(2)} ${(circ - len).toFixed(2)}" stroke-dashoffset="${(-off).toFixed(2)}" transform="rotate(-90 66 66)"/>`; off += len; }
    }
    return `<div class="ios-chart-card"><div class="ios-donut-row">
      <svg viewBox="0 0 132 132" width="132" height="132" role="img" aria-label="Category spending chart">
        <circle cx="66" cy="66" r="${r}" fill="none" stroke="var(--bg-secondary)" stroke-width="14"/>${segs}
        <text x="66" y="62" text-anchor="middle" fill="var(--label-3)" font-size="11">Spent</text>
        <text x="66" y="79" text-anchor="middle" fill="var(--label)" font-size="13" font-weight="700">${PW.formatMoney(total)}</text>
      </svg>
      <div class="ios-legend">${items.map(it => `<div class="ios-legend-item"><span><span class="ios-swatch" style="background:${it.col}"></span>${it.l}</span><strong class="num">${PW.formatMoney(it.v)}</strong></div>`).join('')}</div>
    </div></div>`;
  }

  // ---------- Native iOS Sheets & Destructive Action Sheet (with Focus Trap & Return) ----------

  let sheetReturnFocus = null;
  let actionReturnFocus = null;
  let sheetInputFocused = false;
  const IS_COARSE = () => window.matchMedia && window.matchMedia('(pointer: coarse)').matches;

  function syncViewportHeight() {
    const vv = window.visualViewport;
    const h = vv ? vv.height : window.innerHeight;
    const top = vv ? vv.offsetTop : 0;
    document.documentElement.style.setProperty('--vvh', `${Math.round(h)}px`);
    document.documentElement.style.setProperty('--vv-top', `${Math.round(top)}px`);
    const vvShrank = Boolean(vv && window.innerHeight - vv.height > 120);
    const kbOpen = vvShrank || (IS_COARSE() && sheetInputFocused);
    document.body.classList.toggle('kb-open', kbOpen);
    const sbg = $('#sheet-bg');
    if (sbg) sbg.classList.toggle('kb-open', kbOpen);
  }

  function syncBodyLock() {
    const anyOpen = !$('#sheet-bg').hidden || !$('#action-bg').hidden;
    document.body.classList.toggle('sheet-open', anyOpen);
  }

  function trapFocus(container, e) {
    if (e.key !== 'Tab') return;
    const nodes = $$('button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])', container)
      .filter(el => el.offsetParent !== null);
    if (!nodes.length) return;
    const first = nodes[0], last = nodes[nodes.length - 1];
    if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
    else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
  }

  function openSheet(title, rightHtml, bodyHtml, onBind) {
    sheetReturnFocus = document.activeElement;
    sheetInputFocused = false;
    $('#sheet-title').textContent = title;
    $('#sheet-right').innerHTML = rightHtml || '';
    const body = $('#sheet-body');
    body.innerHTML = bodyHtml;
    const sbg = $('#sheet-bg');
    const hasInput = Boolean(body.querySelector('input, select, textarea'));
    sbg.classList.toggle('has-input', hasInput);
    syncViewportHeight();
    sbg.hidden = false;
    syncBodyLock();
    if (onBind) onBind(body, $('#sheet-right'));
    // On touch phones (incl. Android/WhatsApp WebView), keep sheet top-anchored above any soft keyboard
    if (IS_COARSE()) {
      const card = $('#sheet-card');
      card.setAttribute('tabindex', '-1');
      card.focus({ preventScroll: true });
      $$('input, select, textarea', body).forEach(inp => {
        inp.addEventListener('focus', () => {
          sheetInputFocused = true;
          syncViewportHeight();
          setTimeout(() => { syncViewportHeight(); inp.scrollIntoView({ block: 'center', behavior: 'smooth' }); }, 120);
        });
        inp.addEventListener('blur', () => {
          setTimeout(() => {
            const ae = document.activeElement;
            sheetInputFocused = Boolean(ae && body.contains(ae) && /^(INPUT|SELECT|TEXTAREA)$/.test(ae.tagName));
            syncViewportHeight();
          }, 160);
        });
      });
    } else {
      const f = body.querySelector('input, select') || $('#sheet-cancel');
      if (f) f.focus();
    }
  }
  function closeSheet() {
    sheetInputFocused = false;
    const sbg = $('#sheet-bg');
    sbg.hidden = true;
    sbg.classList.remove('has-input', 'kb-open');
    $('#sheet-body').innerHTML = ''; $('#sheet-right').innerHTML = '';
    syncViewportHeight();
    syncBodyLock();
    if (sheetReturnFocus && typeof sheetReturnFocus.focus === 'function' && document.contains(sheetReturnFocus)) sheetReturnFocus.focus();
    sheetReturnFocus = null;
  }

  function closeActionSheet() {
    $('#action-bg').hidden = true;
    syncBodyLock();
    if (actionReturnFocus && typeof actionReturnFocus.focus === 'function' && document.contains(actionReturnFocus)) actionReturnFocus.focus();
    actionReturnFocus = null;
  }

  function confirmDestructive(title, msg, actionLabel, onConfirm) {
    actionReturnFocus = document.activeElement;
    $('#action-title').textContent = title;
    $('#action-msg').textContent = msg;
    const btn = $('#action-confirm');
    btn.textContent = actionLabel;
    syncViewportHeight();
    $('#action-bg').hidden = false;
    syncBodyLock();
    $('#action-cancel').focus({ preventScroll: true });
    btn.onclick = () => { closeActionSheet(); onConfirm(); };
  }

  function askPinSheet(title, note, onPin) {
    openSheet(title, '<button type="button" class="ios-text-btn bold" id="sh-go">Confirm</button>', `
      <div class="ios-group-footer">${E(note)}</div>
      <div id="sh-err" class="ios-inline-err" role="alert" hidden></div>
      <form id="sh-pf"><div class="ios-group"><label class="ios-field-row"><span class="ios-field-lbl">PIN</span><input id="sh-pin" type="password" inputmode="numeric" maxlength="4" placeholder="4-digit PIN" required></label></div></form>
    `, (body, right) => {
      const run = async () => {
        const goBtn = $('#sh-go', right);
        await withBusy(goBtn, 'Checking', async () => {
          try { await onPin($('#sh-pin', body).value.trim()); closeSheet(); }
          catch (ex) {
            if (ex.locked) { closeSheet(); S.state = null; banner(ex.message); render(); return; }
            const e = $('#sh-err', body); e.textContent = ex.message; e.hidden = false;
          }
        });
      };
      $('#sh-go', right).onclick = run;
      $('#sh-pf', body).onsubmit = ev => { ev.preventDefault(); run(); };
    });
  }

  async function openReceiptSheet(idOrCode, isCode = false) {
    try {
      const data = isCode ? await PW.findReceipt(idOrCode) : await PW.getReceipt(idOrCode);
      const t = data.txn;
      const tearSvg = `<svg class="pw-paper-tear" viewBox="0 0 320 10" preserveAspectRatio="none" aria-hidden="true"><path d="M0 0 L320 0 L320 2 L312 10 L304 2 L296 10 L288 2 L280 10 L272 2 L264 10 L256 2 L248 10 L240 2 L232 10 L224 2 L216 10 L208 2 L200 10 L192 2 L184 10 L176 2 L168 10 L160 2 L152 10 L144 2 L136 10 L128 2 L120 10 L112 2 L104 10 L96 2 L88 10 L80 2 L72 10 L64 2 L56 10 L48 2 L40 10 L32 2 L24 10 L16 2 L8 10 L0 2 Z" fill="var(--paper-bg)" stroke="var(--paper-rule)" stroke-width="0.6"/></svg>`;
      openSheet('Receipt', '<button type="button" class="ios-text-btn bold" id="rc-dl">Save .txt</button>', `
        <div class="pw-paper-wrap"><div class="pw-paper-slip">
          <div class="pw-paper-head">
            <div class="pw-paper-amt num">${PW.formatMoney(t.amountPaise)}</div>
            <div class="pw-paper-sub">${E(t.typeLabel)} ${statusTag(t.status)}</div>
            <div class="mono" style="margin-top:5px;color:var(--paper-muted);font-size:0.75rem">${E(t.receiptCode)}</div>
          </div>
          <div class="pw-paper-rows">
            <div class="pw-paper-row"><span>Date</span><span class="num">${E(PW.formatShortDate(t.timestamp))}</span></div>
            <div class="pw-paper-row"><span>From</span><strong>${E(t.fromName)}</strong></div>
            <div class="pw-paper-row"><span>To</span><strong>${E(t.toName)}</strong></div>
            ${t.categoryLabel ? `<div class="pw-paper-row"><span>Category</span><span>${E(catLabel(t.categoryLabel))}</span></div>` : ''}
            <div class="pw-paper-row"><span>Status</span><span>${E(statusLabel(t.status))}</span></div>
            ${t.note ? `<div class="pw-paper-row"><span>Details</span><span>${E(t.note)}</span></div>` : ''}
          </div>
          <div class="pw-paper-foot">Simulation only. No real money involved.</div>
        </div>
        ${tearSvg}</div>
        <div class="ios-group-header">Private Note</div>
        <div class="ios-group">
          <label class="ios-field-row"><span class="ios-field-lbl">Note</span><input id="rc-note" maxlength="100" value="${E(data.myNote || '')}" placeholder="Visible only to you"></label>
        </div>
        <div class="ios-action-row" style="margin-top:12px">
          <button type="button" class="ios-pill-cta primary" id="rc-save">Save Note</button>
          <button type="button" class="ios-pill-cta" id="rc-clr">Clear Note</button>
        </div>
      `, (body, right) => {
        $('#rc-dl', right).onclick = async () => { await PW.downloadReceiptTxt(t.txnId); banner('Receipt .txt saved'); };
        $('#rc-save', body).onclick = async () => { try { S.state = (await PW.setPrivateNote(t.txnId, $('#rc-note', body).value)).state; banner('Private note saved'); renderApp(); } catch (ex) { banner(ex.message); } };
        $('#rc-clr', body).onclick = async () => { try { S.state = (await PW.setPrivateNote(t.txnId, '')).state; $('#rc-note', body).value = ''; banner('Note cleared'); renderApp(); } catch (ex) { banner(ex.message); } };
      });
    } catch (ex) { banner(ex.message); }
  }

  // ---------- Navigation Stack & Tab Bar ----------

  function pushScreen(scr) { S.navDir = 'push'; S.stack.push(scr); renderApp(); }
  function popScreen() { S.navDir = 'pop'; S.stack.pop(); renderApp(); }

  function tabsForRole() {
    const st = S.state;
    if (st.user.role === 'PARENT') {
      return [
        { id: 'wallet', label: 'Wallet', icon: ICON.wallet },
        { id: 'family', label: 'Family', icon: ICON.family },
        { id: 'requests', label: 'Requests', icon: ICON.requests, badge: st.pendingRequests.length },
        { id: 'activity', label: 'Activity', icon: ICON.activity },
        { id: 'settings', label: 'Settings', icon: ICON.settings, badge: st.unreadCount }
      ];
    }
    return [
      { id: 'wallet', label: 'Wallet', icon: ICON.wallet },
      { id: 'pay', label: 'Pay', icon: ICON.pay },
      { id: 'jars', label: 'Jars', icon: ICON.jars, badge: st.savingsJars.length },
      { id: 'activity', label: 'Activity', icon: ICON.activity },
      { id: 'settings', label: 'Settings', icon: ICON.settings, badge: st.unreadCount }
    ];
  }

  function renderApp() {
    const st = S.state, u = st.user, isP = u.role === 'PARENT';
    const tabs = tabsForRole();
    if (!tabs.some(t => t.id === S.tab)) { S.tab = 'wallet'; S.stack = []; }
    if (isP && (!S.reportChildId || !st.children.some(c => c.userId === S.reportChildId))) {
      S.reportChildId = st.children[0]?.userId || null;
    }

    // Tab bar
    $('#ios-tabbar').innerHTML = `<div class="ios-tabbar-inner">${tabs.map(t => `
      <button type="button" class="ios-tab-btn ${S.tab === t.id ? 'active' : ''}" data-tab="${t.id}" aria-label="${E(t.label)}" ${S.tab === t.id ? 'aria-current="page"' : ''}>
        ${t.icon}<span>${E(t.label)}</span>${t.badge > 0 ? `<span class="ios-tab-badge">${t.badge}</span>` : ''}
      </button>`).join('')}</div>`;
    $$('#ios-tabbar .ios-tab-btn').forEach(b => b.onclick = () => { S.navDir = 'tab'; S.tab = b.dataset.tab; S.stack = []; renderApp(); });

    const top = S.stack[S.stack.length - 1] || null;
    const navLeft = $('#nav-left'), navInline = $('#nav-inline-title'), navRight = $('#nav-right'), largeWrap = $('#nav-large-wrap'), largeTitle = $('#nav-large-title');
    navLeft.innerHTML = ''; navInline.textContent = ''; navRight.innerHTML = '';

    if (top) {
      navLeft.innerHTML = '<button type="button" class="ios-text-btn" id="nav-back">‹ Back</button>';
      $('#nav-back').onclick = popScreen;
      navInline.textContent = top.title;
      largeWrap.hidden = true;
    } else {
      const curTab = tabs.find(t => t.id === S.tab);
      largeTitle.textContent = curTab ? curTab.label : 'Wallet';
      largeWrap.hidden = false;
      navRight.innerHTML = `<button type="button" class="ios-text-btn" id="nav-find" aria-label="Find receipt">Receipt</button><button type="button" class="ios-text-btn" id="nav-alerts" aria-label="Alerts">Alerts${st.unreadCount ? ` (${st.unreadCount})` : ''}</button>`;
      $('#nav-find').onclick = openFindReceiptSheet;
      $('#nav-alerts').onclick = () => pushScreen({ type: 'inbox', title: 'Alerts' });
    }

    const main = $('#ios-content');
    main.classList.remove('pw-anim-tab', 'pw-anim-push', 'pw-anim-pop');
    void main.offsetWidth;
    main.classList.add(S.navDir === 'push' ? 'pw-anim-push' : S.navDir === 'pop' ? 'pw-anim-pop' : 'pw-anim-tab');
    S.navDir = 'tab';
    if (top) {
      if (top.type === 'child') return renderChildDetail(main, top.childId);
      if (top.type === 'report') return renderReportScreen(main, top.studentId);
      if (top.type === 'inbox') return renderInboxScreen(main);
      if (top.type === 'requests-student') return renderStudentRequestsScreen(main);
      if (top.type === 'pin') return renderChangePinScreen(main);
    }

    if (S.tab === 'wallet') return isP ? renderParentWallet(main) : renderStudentWallet(main);
    if (S.tab === 'family' && isP) return renderParentFamilyTab(main);
    if (S.tab === 'requests' && isP) return renderParentRequestsTab(main);
    if (S.tab === 'pay' && !isP) return renderStudentPayTab(main);
    if (S.tab === 'jars' && !isP) return renderStudentJarsTab(main);
    if (S.tab === 'activity') return renderActivityTab(main);
    if (S.tab === 'settings') return renderSettingsTab(main);
  }

  function openFindReceiptSheet() {
    openSheet('Find Receipt', '<button type="button" class="ios-text-btn bold" id="fr-go">Find</button>', `
      <form id="fr-f"><div class="ios-group"><label class="ios-field-row"><span class="ios-field-lbl">Code</span><input id="fr-c" class="mono" placeholder="PW-20261212-TXN0001" required></label></div></form>
      <div class="ios-group-footer">Enter any receipt code from your wallet or your children's wallets.</div>
    `, (body, right) => {
      const go = () => { const v = $('#fr-c', body).value.trim(); if (v) { closeSheet(); openReceiptSheet(v, true); } };
      $('#fr-go', right).onclick = go;
      $('#fr-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
  }

  function txnRowsHtml(rows) {
    return `<div class="ios-group">${rows.map(t => {
      const party = t.direction === 'IN' ? (t.fromName || t.typeLabel) : (t.toName || t.typeLabel);
      return `
      <button type="button" class="ios-row-btn" data-txn="${E(t.txnId)}">
        <span class="ios-row-main">
          <strong>${E(party)}${t.myNote ? ' · Note' : ''}</strong>
          <span class="ios-row-sub">${E(t.typeLabel)}${t.categoryLabel ? ` · ${E(catLabel(t.categoryLabel))}` : ''} · ${E(PW.formatDate(t.timestamp))}</span>
        </span>
        <span class="ios-row-trailing">
          <span>
            <strong class="num" style="display:block;color:${t.status !== 'SUCCESS' ? 'var(--label-3)' : t.direction === 'IN' ? 'var(--green)' : 'var(--label)'}">${t.status === 'SUCCESS' ? (t.direction === 'IN' ? '+' : '−') : ''}${PW.formatMoney(t.amountPaise)}</strong>
            ${statusTag(t.status)}
          </span>
          <span class="ios-chev" aria-hidden="true">›</span>
        </span>
      </button>`;
    }).join('')}</div>`;
  }

  // ---------- PARENT SCREENS ----------

  function renderParentWallet(main) {
    const st = S.state, u = st.user;
    const kidsHold = st.children.reduce((s, c) => s + c.balancePaise, 0);
    main.innerHTML = `
      <div class="pw-split">
        <div class="pw-sticky-col">
          <div class="pw-pass-stage">
            <div class="pw-pass-flipper" id="pw-pass-flip">
              <section class="ios-pass" id="pw-pass-card">
                ${PASS_ART}
                <div class="ios-pass-top"><span class="ios-pass-brand">POCKETWALLET · PARENT</span><button type="button" class="pw-flip-pill" data-flip="pw-pass-flip" aria-label="Flip wallet card for details">Details</button></div>
                <div>
                  <div class="ios-pass-bal num" id="pw-pass-bal">${PW.formatMoney(u.balancePaise)}</div>
                  <div class="ios-pass-meta"><span>${E(u.name)}</span><span>Children hold ${PW.formatMoney(kidsHold)}</span></div>
                </div>
              </section>
              <section class="ios-pass ios-pass-back" aria-label="Parent wallet details">
                ${PASS_ART}
                <div class="ios-pass-top"><span class="ios-pass-brand">WALLET DETAILS</span><button type="button" class="pw-flip-pill" data-flip="pw-pass-flip" aria-label="Flip back to balance">Balance</button></div>
                <div>
                  <div class="mono" style="font-size:1.05rem;font-weight:700;color:var(--pass-ink)">${E(u.walletId)}</div>
                  <div class="ios-pass-meta" style="margin-top:10px"><span>Mobile ${E(u.mobile)}</span><span>${st.children.length} linked child(ren)</span></div>
                </div>
              </section>
            </div>
          </div>

          <div class="vault-tray vault-action-tray">
            <div class="vault-action-grid">
              <button type="button" class="vault-action-tile primary" style="--i:0" id="pw-am"><span class="vault-action-icon">${VICON.add}</span><span>Add Money</span></button>
              <button type="button" class="vault-action-tile" style="--i:1" id="pw-sn"><span class="vault-action-icon">${VICON.send}</span><span>Send Money</span></button>
              ${st.children.length ? `<button type="button" class="vault-action-tile" style="--i:2" id="pw-rp"><span class="vault-action-icon">${VICON.report}</span><span>Reports</span></button>` : ''}
              ${st.dueAllowanceCount > 0 ? `<button type="button" class="vault-action-tile" style="--i:3" id="pw-al"><span class="vault-action-icon">${VICON.allowance}</span><span>Pay ${st.dueAllowanceCount} Due</span></button>` : ''}
            </div>
          </div>

          ${st.rollbackDemo ? `<div class="ios-group" style="margin-top:14px"><div class="ios-row"><span class="ios-row-main"><strong>Rollback Test Active</strong><span class="ios-row-sub">Next child transfer will fail and return funds</span></span><button type="button" class="ios-text-btn" id="pw-rboff">Turn Off</button></div></div>` : ''}
        </div>

        <div>
          ${st.pendingRequests.length ? `<div class="ios-group-header flush">Pending Requests</div><div class="ios-group">${st.pendingRequests.map(r => `
            <button type="button" class="ios-row-btn" data-req="${E(r.requestId)}">
              <span class="ios-row-main"><strong>${E(r.studentName)} · ${E(catLabel(r.category))}</strong><span class="ios-row-sub">${E(r.reason)}</span></span>
              <span class="ios-row-trailing"><strong class="num">${PW.formatMoney(r.amountPaise)}</strong><span class="ios-chev">›</span></span>
            </button>`).join('')}</div>` : ''}

          <div class="ios-group-header ${st.pendingRequests.length ? '' : 'flush'}">Family Wallets</div>
          ${st.children.length === 0 ? `<div class="ios-empty"><h3>No Child Wallets</h3><p>Add a child to send pocket money and set monthly limits.</p><button type="button" class="ios-primary-btn" id="pw-ac0">Add Child</button></div>` : `
          <div class="ios-group">${st.children.map(c => `
            <button type="button" class="ios-row-btn" data-child="${E(c.userId)}">
              <span class="ios-row-main">
                <strong>${E(c.name)} ${c.locked ? '<span class="ios-tag red">Locked</span>' : ''} ${c.unsetCaps.length ? `<span class="ios-tag orange">No ${E(c.unsetCaps.map(catLabel).join('/'))} cap</span>` : ''}</strong>
                <span class="ios-row-sub mono">${E(c.mobile)}</span>
              </span>
              <span class="ios-row-trailing"><strong class="num">${PW.formatMoney(c.balancePaise)}</strong><span class="ios-chev">›</span></span>
            </button>`).join('')}</div>`}

          <div class="ios-group-header">Latest Transactions</div>
          ${st.recentActivity.length ? txnRowsHtml(st.recentActivity.slice(0, 5)) : '<div class="ios-empty"><p>No transactions yet.</p></div>'}
        </div>
      </div>
    `;

    bindPassTilt($('#pw-pass-card', main));
    animateMoney($('#pw-pass-bal', main), u.balancePaise, u.userId);
    $$('[data-flip]', main).forEach(b => b.onclick = () => { const fl = $(`#${b.dataset.flip}`, main); if (fl) fl.classList.toggle('is-flipped'); });
    $('#pw-am').onclick = openAddMoneySheet;
    $('#pw-sn').onclick = () => st.children.length ? openSendSheet(st.children[0].userId) : openAddChildSheet();
    if ($('#pw-rp')) $('#pw-rp').onclick = () => { const c = st.children.find(x => x.userId === S.reportChildId) || st.children[0]; if (c) pushScreen({ type: 'report', studentId: c.userId, title: 'Monthly Report' }); };
    if ($('#pw-al')) $('#pw-al').onclick = () => askPinSheet('Pay Allowances', `Send ${PW.formatMoney(st.dueAllowanceTotalPaise)} to ${st.dueAllowanceCount} child(ren).`, async pin => { const r = await PW.payDueAllowances(pin); S.state = r.state; banner(`Paid ${r.paidCount} allowance(s)`); renderApp(); });
    if ($('#pw-rboff')) $('#pw-rboff').onclick = async () => { S.state = (await PW.toggleRollbackDemo(false)).state; banner('Rollback test off'); renderApp(); };
    if ($('#pw-ac0')) $('#pw-ac0').onclick = openAddChildSheet;
    $$('[data-req]', main).forEach(b => b.onclick = () => openRequestDecisionSheet(b.dataset.req));
    $$('[data-child]', main).forEach(b => b.onclick = () => { const c = st.children.find(x => x.userId === b.dataset.child); pushScreen({ type: 'child', childId: c.userId, title: c.name }); });
    $$('[data-txn]', main).forEach(b => b.onclick = () => openReceiptSheet(b.dataset.txn));
  }

  function renderParentFamilyTab(main) {
    const st = S.state;
    main.innerHTML = `
      <div class="ios-group-header">Children (${st.children.length} of ${st.limits.MAX_CHILDREN_PER_PARENT})</div>
      ${st.children.length ? `<div class="ios-group">${st.children.map(c => {
        const rep = st.currentMonthReports[c.userId];
        return `<button type="button" class="ios-row-btn" data-child="${E(c.userId)}">
          <span class="ios-row-main">
            <strong>${E(c.name)} ${c.locked ? '<span class="ios-tag red">Locked</span>' : ''}</strong>
            <span class="ios-row-sub">Spent ${PW.formatMoney(rep?.totalSpent || 0)} this month${c.unsetCaps.length ? ` · Uncapped: ${E(c.unsetCaps.join(', '))}` : ''}</span>
          </span>
          <span class="ios-row-trailing"><strong class="num">${PW.formatMoney(c.balancePaise)}</strong><span class="ios-chev">›</span></span>
        </button>`;
      }).join('')}</div>` : '<div class="ios-empty"><h3>No Children Yet</h3><p>Create up to 5 linked student wallets.</p></div>'}
      ${st.children.length < st.limits.MAX_CHILDREN_PER_PARENT ? '<button type="button" class="ios-primary-btn" id="fam-add">Add Child Account</button>' : '<div class="ios-group-footer">Maximum of 5 children reached.</div>'}
    `;
    if ($('#fam-add')) $('#fam-add').onclick = openAddChildSheet;
    $$('[data-child]', main).forEach(b => b.onclick = () => { const c = st.children.find(x => x.userId === b.dataset.child); pushScreen({ type: 'child', childId: c.userId, title: c.name }); });
  }

  function renderChildDetail(main, childId) {
    const st = S.state, c = st.children.find(x => x.userId === childId);
    if (!c) { popScreen(); return; }
    const rep = st.currentMonthReports[c.userId];
    const toRs = p => (p === null || p === undefined) ? '' : (p % 100 === 0 ? String(p / 100) : (p / 100).toFixed(2));
    main.innerHTML = `
      <div class="ios-group">
        <div class="ios-row"><span class="ios-row-sub">Balance</span><strong class="num" style="font-size:1.25rem">${PW.formatMoney(c.balancePaise)}</strong></div>
        <div class="ios-row"><span class="ios-row-sub">Mobile</span><span class="mono">${E(c.mobile)}</span></div>
        <div class="ios-row"><span class="ios-row-sub">Status</span><span>${c.locked ? '<span class="ios-tag red">Locked</span>' : 'Active'}</span></div>
      </div>

      <div class="ios-action-row">
        <button type="button" class="ios-pill-cta primary" id="cd-send">Send Money</button>
        <button type="button" class="ios-pill-cta" id="cd-rep">Monthly Report</button>
        ${c.locked ? '<button type="button" class="ios-pill-cta" id="cd-unlock">Unlock</button>' : ''}
      </div>

      <div class="ios-group-header">This Month's Usage</div>
      <div class="ios-group">${['TRAVEL', 'FOOD', 'MISC'].map(k => {
        const r = rep.categories[k];
        return `<div class="ios-row ios-row-col">
          <div class="ios-row-head"><span class="ios-row-title-pair">${catBadge(k)}<strong>${E(catLabel(k))}</strong></span><span class="ios-footnote num">${r.cap === null ? `${PW.formatMoney(r.spent)} · Uncapped` : `${PW.formatMoney(r.remaining)} left of ${PW.formatMoney(r.cap)}`}</span></div>
          ${meterSegments(k, r)}
        </div>`;
      }).join('')}</div>

      <div class="ios-group-header">Monthly Limits &amp; Allowance</div>
      <div id="cd-err" class="ios-inline-err" role="alert" hidden></div>
      <form id="cd-lim">
        <div class="ios-group">
          ${['TRAVEL', 'FOOD', 'MISC'].map(k => `<div class="ios-field-row"><label class="ios-field-lbl" for="cc-${k}">${E(catLabel(k))}</label><input id="cc-${k}" inputmode="decimal" value="${E(toRs(c.caps[k]))}" placeholder="Uncapped"><button type="button" class="ios-text-btn ios-clear-btn" data-unc="${k}" aria-label="Clear ${E(catLabel(k))} cap">Clear</button></div>`).join('')}
          <label class="ios-field-row"><span class="ios-field-lbl">Low Alert</span><input id="cc-lb" inputmode="decimal" value="${E(toRs(c.lowBalanceThreshold))}" placeholder="0 = off"></label>
          <label class="ios-field-row"><span class="ios-field-lbl">Allowance</span><input id="cc-al" inputmode="decimal" value="${E(toRs(c.monthlyAllowancePaise))}" placeholder="0 = off"></label>
        </div>
        <button type="submit" class="ios-primary-btn" id="cd-save">Save Limits</button>
      </form>

      <div class="ios-group-header">Account Management</div>
      <div class="ios-group">
        <button type="button" class="ios-row-btn" id="cd-ren"><span class="ios-row-main"><strong>Rename Child</strong></span><span class="ios-chev">›</span></button>
        <button type="button" class="ios-row-btn" id="cd-rem"><span class="ios-row-main"><strong style="color:var(--red)">Remove Child Account</strong></span><span class="ios-chev">›</span></button>
      </div>
    `;

    $('#cd-send').onclick = () => openSendSheet(c.userId);
    $('#cd-rep').onclick = () => pushScreen({ type: 'report', studentId: c.userId, title: `${c.name}'s Report` });
    if ($('#cd-unlock')) $('#cd-unlock').onclick = async () => { S.state = (await PW.unlockChild(c.userId)).state; banner(`${c.name} unlocked`); renderApp(); };
    $$('[data-unc]', main).forEach(b => b.onclick = () => { $(`#cc-${b.dataset.unc}`).value = ''; });
    $('#cd-lim').onsubmit = async ev => {
      ev.preventDefault(); $('#cd-err').hidden = true;
      await withBusy($('#cd-save'), 'Saving', async () => {
        try {
          const caps = {}; for (const k of ['TRAVEL', 'FOOD', 'MISC']) { const v = $(`#cc-${k}`).value.trim(); caps[k] = v === '' ? null : v; }
          S.state = (await PW.saveLimits(c.userId, { caps, lowBalance: $('#cc-lb').value, monthlyAllowance: $('#cc-al').value })).state;
          banner('Limits updated'); renderApp();
        } catch (ex) { $('#cd-err').textContent = ex.message; $('#cd-err').hidden = false; }
      });
    };
    $('#cd-ren').onclick = () => openRenameSheet(c);
    $('#cd-rem').onclick = () => confirmDestructive(
      `Remove ${c.name}?`,
      `Returns ${PW.formatMoney(c.balancePaise)} to your wallet, closes pending requests, and keeps ledger history as "${c.name} (removed)".`,
      'Remove Account',
      () => askPinSheet('Confirm Removal', `Enter Parent PIN to remove ${c.name}.`, async pin => {
        const r = await PW.removeChild(c.userId, pin);
        S.state = r.state; S.stack = []; banner(`Removed (${PW.formatMoney(r.returnedPaise)} returned)`); renderApp();
      })
    );
  }

  function renderParentRequestsTab(main) {
    const st = S.state;
    main.innerHTML = `
      <div class="ios-group-header">Pending (${st.pendingRequests.length})</div>
      ${st.pendingRequests.length ? `<div class="ios-group">${st.pendingRequests.map(r => `
        <button type="button" class="ios-row-btn" data-req="${E(r.requestId)}">
          <span class="ios-row-main"><strong>${E(r.studentName)} · ${E(catLabel(r.category))}</strong><span class="ios-row-sub">${E(r.reason)}</span></span>
          <span class="ios-row-trailing"><strong class="num">${PW.formatMoney(r.amountPaise)}</strong><span class="ios-chev">›</span></span>
        </button>`).join('')}</div>` : '<div class="ios-empty"><h3>No Pending Requests</h3><p>Requests from your children appear here.</p></div>'}
      <div class="ios-group-header">Resolved (${st.resolvedRequests.length})</div>
      ${st.resolvedRequests.length ? `<div class="ios-group">${st.resolvedRequests.map(r => `
        <button type="button" class="ios-row-btn" ${r.payoutTxnId ? `data-txn="${E(r.payoutTxnId)}"` : 'disabled'}>
          <span class="ios-row-main"><strong>${E(r.studentName)} · ${E(statusLabel(r.status))}${r.capRaised ? ' · Cap Raised' : ''}</strong><span class="ios-row-sub">${E(r.reason)}${r.parentRemark ? ` · "${E(r.parentRemark)}"` : ''}</span></span>
          <span class="ios-row-trailing"><strong class="num">${PW.formatMoney(r.amountPaise)}</strong>${r.payoutTxnId ? '<span class="ios-chev">›</span>' : ''}</span>
        </button>`).join('')}</div>` : '<div class="ios-empty"><p>No resolved requests yet.</p></div>'}
    `;
    $$('[data-req]', main).forEach(b => b.onclick = () => openRequestDecisionSheet(b.dataset.req));
    $$('[data-txn]', main).forEach(b => b.onclick = () => openReceiptSheet(b.dataset.txn));
  }

  function openAddMoneySheet() {
    openSheet('Add Money', '<button type="button" class="ios-text-btn bold" id="am-go">Add</button>', `
      <div id="am-e" class="ios-inline-err" hidden></div>
      <form id="am-f"><div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Amount ₹</span><input id="am-v" inputmode="decimal" placeholder="5000" required></label>
        <div class="ios-chips">${[1000, 2500, 5000, 10000].map(v => `<button type="button" class="ios-chip" data-q="${v}">+₹${v.toLocaleString('en-US')}</button>`).join('')}</div>
        <label class="ios-field-row"><span class="ios-field-lbl">Parent PIN</span><input id="am-p" type="password" inputmode="numeric" maxlength="4" placeholder="4 digits" required></label>
      </div></form>
      <div class="ios-group-footer">Simulated bank transfer. Maximum ₹50,000 per top-up.</div>
    `, (body, right) => {
      $$('[data-q]', body).forEach(b => b.onclick = () => { $('#am-v', body).value = b.dataset.q; });
      const go = async () => {
        await withBusy($('#am-go', right), 'Adding', async () => {
          try { const r = await PW.addMoney($('#am-v', body).value, $('#am-p', body).value); S.state = r.state; closeSheet(); banner('Money added'); renderApp(); openReceiptSheet(r.txn.txnId); }
          catch (ex) { if (ex.locked) { closeSheet(); S.state = null; banner(ex.message); render(); return; } const e = $('#am-e', body); e.textContent = ex.message; e.hidden = false; }
        });
      };
      $('#am-go', right).onclick = go; $('#am-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
  }

  function openSendSheet(defaultChildId) {
    const st = S.state;
    openSheet('Send Money', '<button type="button" class="ios-text-btn bold" id="sn-go">Send</button>', `
      <div id="sn-e" class="ios-inline-err" hidden></div>
      <form id="sn-f"><div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Child</span><select id="sn-c">${st.children.map(c => `<option value="${E(c.userId)}" ${c.userId === defaultChildId ? 'selected' : ''}>${E(c.name)} (${PW.formatMoney(c.balancePaise)})</option>`).join('')}</select></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Amount ₹</span><input id="sn-a" inputmode="decimal" placeholder="1000" required></label>
        <div class="ios-chips">${[500, 1000, 2000, 5000].map(v => `<button type="button" class="ios-chip" data-q="${v}">₹${v}</button>`).join('')}</div>
        <label class="ios-field-row"><span class="ios-field-lbl">Note</span><input id="sn-n" maxlength="50" placeholder="Pocket money"></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Parent PIN</span><input id="sn-p" type="password" inputmode="numeric" maxlength="4" placeholder="4 digits" required></label>
      </div></form>
      <div class="ios-group-footer">Your balance: ${PW.formatMoney(st.user.balancePaise)}. Max ₹15,000 per transfer.</div>
    `, (body, right) => {
      $$('[data-q]', body).forEach(b => b.onclick = () => { $('#sn-a', body).value = b.dataset.q; });
      const go = async () => {
        await withBusy($('#sn-go', right), 'Sending', async () => {
          try { const r = await PW.transferToChild($('#sn-c', body).value, $('#sn-a', body).value, $('#sn-n', body).value, $('#sn-p', body).value); S.state = r.state; closeSheet(); banner('Pocket money sent'); renderApp(); openReceiptSheet(r.txn.txnId); }
          catch (ex) { if (ex.locked) { closeSheet(); S.state = null; banner(ex.message); render(); return; } const e = $('#sn-e', body); e.textContent = ex.message; e.hidden = false; }
        });
      };
      $('#sn-go', right).onclick = go; $('#sn-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
  }

  function openAddChildSheet() {
    openSheet('Add Child', '<button type="button" class="ios-text-btn bold" id="ac-go">Create</button>', `
      <div id="ac-e" class="ios-inline-err" hidden></div>
      <form id="ac-f"><div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Name</span><input id="ac-n" maxlength="40" placeholder="Full name" required></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Mobile</span><input id="ac-m" type="tel" inputmode="numeric" maxlength="10" placeholder="10 digits" required></label>
        <label class="ios-field-row"><span class="ios-field-lbl">PIN</span><input id="ac-p" type="password" inputmode="numeric" maxlength="4" placeholder="4 digits" required></label>
      </div></form>
    `, (body, right) => {
      const go = async () => {
        await withBusy($('#ac-go', right), 'Saving', async () => {
          try { const r = await PW.addChild($('#ac-n', body).value, $('#ac-m', body).value, $('#ac-p', body).value); S.state = r.state; closeSheet(); banner(`Added ${r.child.name}`); renderApp(); }
          catch (ex) { const e = $('#ac-e', body); e.textContent = ex.message; e.hidden = false; }
        });
      };
      $('#ac-go', right).onclick = go; $('#ac-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
  }

  function openRenameSheet(c) {
    openSheet('Rename Child', '<button type="button" class="ios-text-btn bold" id="rn-go">Save</button>', `
      <div id="rn-e" class="ios-inline-err" hidden></div>
      <form id="rn-f"><div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Name</span><input id="rn-n" maxlength="40" value="${E(c.name)}" required></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Parent PIN</span><input id="rn-p" type="password" inputmode="numeric" maxlength="4" placeholder="4 digits" required></label>
      </div></form>
    `, (body, right) => {
      const go = async () => {
        try { S.state = (await PW.renameChild(c.userId, $('#rn-n', body).value, $('#rn-p', body).value)).state; closeSheet(); S.stack[S.stack.length - 1].title = $('#rn-n', body).value.trim(); banner('Renamed'); renderApp(); }
        catch (ex) { if (ex.locked) { closeSheet(); S.state = null; banner(ex.message); render(); return; } const e = $('#rn-e', body); e.textContent = ex.message; e.hidden = false; }
      };
      $('#rn-go', right).onclick = go; $('#rn-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
  }

  function openRequestDecisionSheet(reqId) {
    const r = S.state.pendingRequests.find(x => x.requestId === reqId); if (!r) return;
    const c = S.state.children.find(x => x.userId === r.studentId); const hasCap = c && c.caps[r.category] !== null;
    openSheet(`Request ${r.requestId}`, '', `
      <div style="text-align:center;padding:6px 0 14px">
        <div class="ios-large-title num">${PW.formatMoney(r.amountPaise)}</div>
        <div class="ios-subhead">${E(r.studentName)} · ${E(r.category)}</div>
        <div class="ios-footnote" style="margin-top:4px">"${E(r.reason)}"</div>
      </div>
      <div id="rq-e" class="ios-inline-err" hidden></div>
      <div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Remark</span><input id="rq-rem" maxlength="50" placeholder="Optional for approve, required to decline"></label>
        ${hasCap ? `<label class="ios-row"><span class="ios-row-main"><strong>Raise ${E(r.category)} cap</strong><span class="ios-row-sub">+${PW.formatMoney(r.amountPaise)} for this month only</span></span><input type="checkbox" class="ios-switch" id="rq-rc"></label>` : ''}
        <label class="ios-field-row"><span class="ios-field-lbl">Parent PIN</span><input id="rq-pin" type="password" inputmode="numeric" maxlength="4" placeholder="Required to approve"></label>
      </div>
      <button type="button" class="ios-primary-btn" id="rq-app">Approve &amp; Send ${PW.formatMoney(r.amountPaise)}</button>
      <button type="button" class="ios-secondary-btn" id="rq-rej" style="margin-top:10px;color:var(--red)">Decline Request</button>
    `, (body) => {
      $('#rq-app', body).onclick = async () => {
        await withBusy($('#rq-app', body), 'Approving', async () => {
          try { const res = await PW.approveRequest(reqId, $('#rq-rem', body).value, Boolean($('#rq-rc', body)?.checked), $('#rq-pin', body).value); S.state = res.state; closeSheet(); banner('Request approved'); renderApp(); openReceiptSheet(res.txn.txnId); }
          catch (ex) { if (ex.locked) { closeSheet(); S.state = null; banner(ex.message); render(); return; } const e = $('#rq-e', body); e.textContent = ex.message; e.hidden = false; }
        });
      };
      $('#rq-rej', body).onclick = async () => {
        await withBusy($('#rq-rej', body), 'Declining', async () => {
          try { S.state = (await PW.rejectRequest(reqId, $('#rq-rem', body).value)).state; closeSheet(); banner('Request declined'); renderApp(); }
          catch (ex) { const e = $('#rq-e', body); e.textContent = ex.message; e.hidden = false; }
        });
      };
    });
  }

  // ---------- STUDENT SCREENS ----------

  function renderStudentWallet(main) {
    const st = S.state, u = st.user, rep = st.currentMonthReports[u.userId];
    main.innerHTML = `
      <div class="pw-split">
        <div class="pw-sticky-col">
          <div class="pw-pass-stage">
            <div class="pw-pass-flipper" id="sw-pass-flip">
              <section class="ios-pass" id="sw-pass-card">
                ${PASS_ART}
                <div class="ios-pass-top"><span class="ios-pass-brand">POCKETWALLET · STUDENT</span><button type="button" class="pw-flip-pill" data-flip="sw-pass-flip" aria-label="Flip wallet card for details">Details</button></div>
                <div>
                  <div class="ios-pass-bal num" id="sw-pass-bal">${PW.formatMoney(u.balancePaise)}</div>
                  <div class="ios-pass-meta"><span>Free ${PW.formatMoney(u.freeBalancePaise)}</span><span>In Jars ${PW.formatMoney(st.totalSavedInJars)}</span></div>
                </div>
              </section>
              <section class="ios-pass ios-pass-back" aria-label="Student wallet details">
                ${PASS_ART}
                <div class="ios-pass-top"><span class="ios-pass-brand">WALLET DETAILS</span><button type="button" class="pw-flip-pill" data-flip="sw-pass-flip" aria-label="Flip back to balance">Balance</button></div>
                <div>
                  <div class="mono" style="font-size:1.05rem;font-weight:700;color:var(--pass-ink)">${E(u.walletId)}</div>
                  <div class="ios-pass-meta" style="margin-top:10px"><span>Parent: ${E(st.parentName || 'Linked')}</span><span>Mobile ${E(u.mobile)}</span></div>
                </div>
              </section>
            </div>
          </div>

          <div class="vault-tray vault-action-tray">
            <div class="vault-action-grid">
              <button type="button" class="vault-action-tile primary" style="--i:0" id="sw-pay"><span class="vault-action-icon">${VICON.send}</span><span>Pay</span></button>
              <button type="button" class="vault-action-tile" style="--i:1" id="sw-ask"><span class="vault-action-icon">${VICON.request}</span><span>Request</span></button>
              <button type="button" class="vault-action-tile" style="--i:2" id="sw-rep"><span class="vault-action-icon">${VICON.report}</span><span>Report</span></button>
              <button type="button" class="vault-action-tile" style="--i:3" id="sw-jrs"><span class="vault-action-icon">${VICON.jar}</span><span>Jars</span></button>
            </div>
          </div>
        </div>

        <div>
          <div class="ios-group-header flush">Monthly Limits</div>
          <div class="ios-group">${['TRAVEL', 'FOOD', 'MISC'].map(k => {
            const r = rep.categories[k];
            return `<button type="button" class="ios-row-btn ios-row-col" data-pcat="${k}">
              <div class="ios-row-head"><span class="ios-row-title-pair">${catBadge(k)}<strong>${E(catLabel(k))}</strong></span><span class="ios-footnote num">${r.cap === null ? `${PW.formatMoney(r.spent)} · Uncapped` : `${PW.formatMoney(r.remaining)} of ${PW.formatMoney(r.cap)}`} <span class="ios-chev">›</span></span></div>
              ${meterSegments(k, r)}
            </button>`;
          }).join('')}</div>
          ${st.customCategories.length ? `<div class="ios-chips" style="padding:10px 0 0">${st.customCategories.map(cc => `<button type="button" class="ios-chip" data-pcc="${E(cc)}">${E(cc)}</button>`).join('')}</div>` : ''}

          <div class="ios-group-header">Latest Transactions</div>
          ${st.recentActivity.length ? txnRowsHtml(st.recentActivity.slice(0, 5)) : '<div class="ios-empty"><p>No transactions yet.</p></div>'}
        </div>
      </div>
    `;
    bindPassTilt($('#sw-pass-card', main));
    animateMoney($('#sw-pass-bal', main), u.balancePaise, u.userId);
    $$('[data-flip]', main).forEach(b => b.onclick = () => { const fl = $(`#${b.dataset.flip}`, main); if (fl) fl.classList.toggle('is-flipped'); });
    $('#sw-pay').onclick = () => { S.tab = 'pay'; renderApp(); };
    $('#sw-ask').onclick = () => pushScreen({ type: 'requests-student', title: 'Request Money' });
    $('#sw-rep').onclick = () => pushScreen({ type: 'report', studentId: u.userId, title: 'Monthly Report' });
    if ($('#sw-jrs')) $('#sw-jrs').onclick = () => { S.tab = 'jars'; renderApp(); };
    $$('[data-pcat]', main).forEach(b => b.onclick = () => { S.pay.category = b.dataset.pcat; S.pay.customCategory = ''; S.tab = 'pay'; renderApp(); });
    $$('[data-pcc]', main).forEach(b => b.onclick = () => { S.pay.category = 'MISC'; S.pay.customCategory = b.dataset.pcc; S.tab = 'pay'; renderApp(); });
    $$('[data-txn]', main).forEach(b => b.onclick = () => openReceiptSheet(b.dataset.txn));
  }

  function renderStudentPayTab(main) {
    const st = S.state, u = st.user, p = S.pay, rep = st.currentMonthReports[u.userId];
    const row = rep.categories[p.category];
    main.innerHTML = `
      <div class="ios-seg" role="tablist" aria-label="Payment method">${PW.PAY_METHODS.map(m => `<button type="button" role="tab" aria-selected="${p.method === m.key}" class="ios-seg-item ${p.method === m.key ? 'active' : ''}" data-m="${m.key}">${E(m.key === 'MERCHANT' ? 'Shop' : m.key === 'MOBILE' ? 'Mobile' : m.key === 'UPI' ? 'UPI' : 'Bank')}</button>`).join('')}</div>

      <div class="ios-group-header">Category</div>
      <div class="ios-group"><div class="ios-chips">
        ${['TRAVEL', 'FOOD', 'MISC'].map(k => `<button type="button" class="ios-chip ${p.category === k && !p.customCategory ? 'active' : ''}" data-c="${k}">${E(catLabel(k))}</button>`).join('')}
        ${st.customCategories.map(cc => `<button type="button" class="ios-chip ${p.customCategory === cc ? 'active' : ''}" data-cc="${E(cc)}">${E(cc)}</button>`).join('')}
        <button type="button" class="ios-chip" id="sp-ncc">+ New Tag</button>
      </div></div>

      <div class="ios-group-header">Payment Details</div>
      <div id="sp-err" class="ios-inline-err" role="alert" hidden></div>
      <form id="sp-f" novalidate>
        <div class="ios-group">
          <label class="ios-field-row"><span class="ios-field-lbl">${p.method === 'UPI' ? 'UPI ID' : p.method === 'MOBILE' ? 'Mobile' : p.method === 'BANK' ? 'Account' : 'Payee'}</span>
            <input id="sp-py" value="${E(p.payee)}" placeholder="${p.method === 'UPI' ? 'canteen@okaxis' : p.method === 'MOBILE' ? '10-digit mobile' : p.method === 'BANK' ? '9 to 18 digits' : 'Shop or person'}" required></label>
          ${p.method === 'BANK' ? `<label class="ios-field-row"><span class="ios-field-lbl">IFSC</span><input id="sp-if" class="mono" maxlength="11" value="${E(p.ifsc)}" placeholder="SBIN0001234" required></label>` : ''}
          <label class="ios-field-row"><span class="ios-field-lbl">Amount ₹</span><input id="sp-am" inputmode="decimal" value="${E(p.amount)}" placeholder="250" required></label>
          <div class="ios-chips">${[50, 100, 250, 500, 1000].map(v => `<button type="button" class="ios-chip" data-q="${v}">₹${v}</button>`).join('')}</div>
        </div>
        <div id="sp-hint" class="ios-group-footer"></div>
        <div class="ios-group" style="margin-top:10px">
          <div class="ios-row"><span class="ios-row-sub">${E(catLabel(p.category))} Limit</span><span class="num" id="sp-cap">${row.cap === null ? 'Uncapped' : `${PW.formatMoney(row.remaining)} left`}</span></div>
          <div class="ios-row"><span class="ios-row-sub">Balance After</span><strong class="num" id="sp-bal">${PW.formatMoney(u.balancePaise)}</strong></div>
        </div>
        <button type="submit" class="ios-primary-btn" id="sp-submit">Pay Now</button>
      </form>
    `;

    $$('[data-m]', main).forEach(b => b.onclick = () => { p.method = b.dataset.m; renderApp(); });
    $$('[data-c]', main).forEach(b => b.onclick = () => { p.category = b.dataset.c; p.customCategory = ''; renderApp(); });
    $$('[data-cc]', main).forEach(b => b.onclick = () => { p.category = 'MISC'; p.customCategory = b.dataset.cc; renderApp(); });
    $$('[data-q]', main).forEach(b => b.onclick = () => { p.amount = b.dataset.q; $('#sp-am').value = b.dataset.q; upd(); });
    $('#sp-ncc').onclick = () => openSheet('New Custom Tag', '<button type="button" class="ios-text-btn bold" id="cc-go">Add</button>', `<form id="cc-f"><div id="cc-e" class="ios-inline-err" hidden></div><div class="ios-group"><label class="ios-field-row"><span class="ios-field-lbl">Tag</span><input id="cc-v" maxlength="20" placeholder="Books or Labs" required></label></div><div class="ios-group-footer">Custom tags count toward your MISC monthly cap.</div></form>`, (body, right) => {
      const go = async () => { try { const r = await PW.addCustomCategory($('#cc-v', body).value); S.state = r.state; p.category = 'MISC'; p.customCategory = r.name; closeSheet(); banner(`Added ${r.name}`); renderApp(); } catch (ex) { const e = $('#cc-e', body); e.textContent = ex.message; e.hidden = false; } };
      $('#cc-go', right).onclick = go; $('#cc-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
    $('#sp-py').oninput = async () => {
      p.payee = $('#sp-py').value;
      if (p.method === 'MOBILE' && /^[6-9][0-9]{9}$/.test(p.payee.trim())) {
        const lk = await PW.lookupMobile(p.payee.trim());
        $('#sp-hint').textContent = lk.isSelf ? 'You cannot pay your own number.' : lk.found ? `Pocket Wallet member: ${lk.name} (instant wallet transfer)` : 'External mobile payment';
      } else $('#sp-hint').textContent = '';
    };
    if ($('#sp-if')) $('#sp-if').oninput = () => { p.ifsc = $('#sp-if').value; };
    $('#sp-am').oninput = () => { p.amount = $('#sp-am').value; upd(); };
    function upd() {
      const n = parseFloat(String(p.amount || '').replace(/,/g, '')); const pa = (!isNaN(n) && n > 0) ? Math.round(n * 100) : 0;
      const rem = u.balancePaise - pa;
      const balEl = $('#sp-bal'); balEl.textContent = rem < 0 ? 'Insufficient balance' : PW.formatMoney(rem); balEl.style.color = rem < 0 ? 'var(--red)' : '';
      const capEl = $('#sp-cap');
      if (row.cap !== null) {
        const over = row.spent + pa > row.cap;
        capEl.textContent = over ? `Exceeds cap (left: ${PW.formatMoney(row.remaining)})` : `${PW.formatMoney(row.remaining - pa)} left after`;
        capEl.style.color = over ? 'var(--red)' : '';
      }
    }
    upd();
    $('#sp-f').onsubmit = ev => {
      ev.preventDefault();
      const errEl = $('#sp-err');
      errEl.hidden = true;
      const showErr = m => { errEl.textContent = m; errEl.hidden = false; };
      if (!String(p.payee || '').trim()) return showErr('Enter a payee before continuing.');
      if (p.method === 'BANK' && !String(p.ifsc || '').trim()) return showErr('Enter an 11-character IFSC code.');
      const n = parseFloat(String(p.amount || '').replace(/,/g, ''));
      if (isNaN(n) || n <= 0) return showErr('Enter a valid amount greater than ₹0.');
      const pa = Math.round(n * 100);
      if (pa > u.balancePaise) return showErr(`Insufficient balance. You have ${PW.formatMoney(u.balancePaise)} available.`);
      if (row.cap !== null && row.spent + pa > row.cap) return showErr(`Exceeds your ${catLabel(p.category)} cap (${PW.formatMoney(row.remaining)} remaining).`);
      askPinSheet('Authorize Payment', `Pay ₹${p.amount} in ${p.customCategory || catLabel(p.category)}.`, async pin => {
        try {
          const r = await PW.pay({ category: p.category, customCategory: p.customCategory, method: p.method, payee: p.payee, ifsc: p.ifsc, amountRupeesStr: p.amount, pin });
          S.state = r.state; p.payee = ''; p.ifsc = ''; p.amount = ''; banner('Payment sent'); S.tab = 'wallet'; renderApp(); openReceiptSheet(r.txn.txnId);
        } catch (ex) { S.state = await PW.getState().catch(() => S.state); renderApp(); throw ex; }
      });
    };
  }

  function renderStudentJarsTab(main) {
    const st = S.state, u = st.user;
    main.innerHTML = `
      <div class="ios-stats-grid">
        <div class="ios-stat-tile"><div class="ios-caption">Wallet</div><div class="ios-stat-val num">${PW.formatMoney(u.balancePaise)}</div></div>
        <div class="ios-stat-tile"><div class="ios-caption">In Jars</div><div class="ios-stat-val num">${PW.formatMoney(st.totalSavedInJars)}</div></div>
        <div class="ios-stat-tile"><div class="ios-caption">Free</div><div class="ios-stat-val num">${PW.formatMoney(u.freeBalancePaise)}</div></div>
      </div>
      <div class="ios-group-header">Savings Jars (${st.savingsJars.length} of 4)</div>
      ${st.savingsJars.length === 0 ? `<div class="ios-empty"><h3>No Savings Jars</h3><p>Set aside money for a goal while keeping it in your wallet.</p><button type="button" class="ios-primary-btn" id="jr-add0">New Savings Jar</button></div>` : `
      <div class="ios-group">${st.savingsJars.map(j => {
        const jc = catCls(j.colorKey === 'food' ? 'FOOD' : j.colorKey === 'misc' ? 'MISC' : 'TRAVEL');
        return `<button type="button" class="ios-row-btn ios-row-col" data-jar="${E(j.goalId)}">
          <div class="ios-row-head"><span class="ios-row-title-pair"><span class="vault-badge ${jc}">${VICON.jar}</span><strong>${E(j.title)}</strong></span><span class="ios-footnote num">${PW.formatMoney(j.savedPaise)} / ${PW.formatMoney(j.targetPaise)} (${j.percentComplete}%) ›</span></div>
          <div class="ios-meter"><span class="ios-meter-seg ${jc}" style="flex:${Math.max(1, j.percentComplete)}"></span><span class="ios-meter-seg" style="flex:${Math.max(0, 100 - j.percentComplete)}"></span></div>
        </button>`;
      }).join('')}</div>
      ${st.savingsJars.length < 4 ? '<button type="button" class="ios-primary-btn" id="jr-add">New Savings Jar</button>' : ''}`}
    `;
    const openNew = () => openSheet('New Savings Jar', '<button type="button" class="ios-text-btn bold" id="nj-go">Create</button>', `<div id="nj-e" class="ios-inline-err" hidden></div><form id="nj-f"><div class="ios-group"><label class="ios-field-row"><span class="ios-field-lbl">Title</span><input id="nj-t" maxlength="24" placeholder="Headphones" required></label><label class="ios-field-row"><span class="ios-field-lbl">Target ₹</span><input id="nj-a" inputmode="decimal" placeholder="2500" required></label></div></form>`, (body, right) => {
      const go = async () => {
        await withBusy($('#nj-go', right), 'Saving', async () => {
          try { S.state = (await PW.createJar($('#nj-t', body).value, $('#nj-a', body).value, 'travel')).state; closeSheet(); banner('Jar created'); renderApp(); }
          catch (ex) { const e = $('#nj-e', body); e.textContent = ex.message; e.hidden = false; }
        });
      };
      $('#nj-go', right).onclick = go; $('#nj-f', body).onsubmit = ev => { ev.preventDefault(); go(); };
    });
    if ($('#jr-add')) $('#jr-add').onclick = openNew;
    if ($('#jr-add0')) $('#jr-add0').onclick = openNew;
    $$('[data-jar]', main).forEach(b => b.onclick = () => {
      const j = st.savingsJars.find(x => x.goalId === b.dataset.jar); if (!j) return;
      openSheet(j.title, '', `
        <div style="text-align:center;padding:6px 0 14px"><div class="ios-large-title num">${PW.formatMoney(j.savedPaise)}</div><div class="ios-subhead">of ${PW.formatMoney(j.targetPaise)} (${j.percentComplete}%)</div></div>
        <div id="ja-e" class="ios-inline-err" hidden></div>
        <div class="ios-group"><label class="ios-field-row"><span class="ios-field-lbl">Amount ₹</span><input id="ja-v" inputmode="decimal" placeholder="500"></label></div>
        <div class="ios-action-row" style="margin-top:12px"><button type="button" class="ios-pill-cta primary" id="ja-add">Set Aside</button><button type="button" class="ios-pill-cta" id="ja-sub">Withdraw</button></div>
        <button type="button" class="ios-secondary-btn" id="ja-del" style="margin-top:14px;color:var(--red)">Delete Jar</button>
      `, (body) => {
        $('#ja-add', body).onclick = async () => { await withBusy($('#ja-add', body), 'Saving', async () => { try { const r = await PW.adjustJar(j.goalId, $('#ja-v', body).value); S.state = r.state; closeSheet(); banner(`Set aside ${PW.formatMoney(r.actualDeltaPaise)}`); renderApp(); } catch (ex) { const e = $('#ja-e', body); e.textContent = ex.message; e.hidden = false; } }); };
        $('#ja-sub', body).onclick = async () => { await withBusy($('#ja-sub', body), 'Moving', async () => { try { const r = await PW.adjustJar(j.goalId, '-' + $('#ja-v', body).value); S.state = r.state; closeSheet(); banner(`Withdrew ${PW.formatMoney(-r.actualDeltaPaise)}`); renderApp(); } catch (ex) { const e = $('#ja-e', body); e.textContent = ex.message; e.hidden = false; } }); };
        $('#ja-del', body).onclick = () => { closeSheet(); confirmDestructive(`Delete "${j.title}"?`, 'Money stays free in your wallet.', 'Delete Jar', async () => { S.state = (await PW.removeJar(j.goalId)).state; banner('Jar deleted'); renderApp(); }); };
      });
    });
  }

  function renderStudentRequestsScreen(main) {
    const st = S.state;
    main.innerHTML = `
      <div class="ios-group-header">Ask ${E(st.parentName || 'Parent')}</div>
      <div id="sr-e" class="ios-inline-err" hidden></div>
      <form id="sr-f"><div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Category</span><select id="sr-c"><option>FOOD</option><option>TRAVEL</option><option>MISC</option></select></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Amount ₹</span><input id="sr-a" inputmode="decimal" placeholder="500" required></label>
        <div class="ios-chips">${[200, 500, 1000, 2000].map(v => `<button type="button" class="ios-chip" data-q="${v}">₹${v}</button>`).join('')}</div>
        <label class="ios-field-row"><span class="ios-field-lbl">Reason</span><input id="sr-r" maxlength="50" placeholder="Exam week canteen" required></label>
      </div><button type="submit" class="ios-primary-btn">Send Request</button></form>
      <div class="ios-group-header">My Requests (${st.myRequests.length})</div>
      ${st.myRequests.length ? `<div class="ios-group">${st.myRequests.map(r => `<button type="button" class="ios-row-btn" ${r.payoutTxnId ? `data-txn="${E(r.payoutTxnId)}"` : 'disabled'}><span class="ios-row-main"><strong>${E(r.category)} · ${E(r.status)}</strong><span class="ios-row-sub">${E(r.reason)}${r.parentRemark ? ` · "${E(r.parentRemark)}"` : ''}</span></span><span class="ios-row-trailing"><strong class="num">${PW.formatMoney(r.amountPaise)}</strong>${r.payoutTxnId ? '<span class="ios-chev">›</span>' : ''}</span></button>`).join('')}</div>` : '<div class="ios-empty"><p>No requests yet.</p></div>'}
    `;
    $$('[data-q]', main).forEach(b => b.onclick = () => { $('#sr-a').value = b.dataset.q; });
    $('#sr-f').onsubmit = async ev => { ev.preventDefault(); $('#sr-e').hidden = true; await withBusy($('#sr-f button[type="submit"]', main), 'Sending', async () => { try { S.state = (await PW.createRequest($('#sr-a').value, $('#sr-c').value, $('#sr-r').value)).state; banner('Request sent'); renderApp(); } catch (ex) { $('#sr-e').textContent = ex.message; $('#sr-e').hidden = false; } }); };
    $$('[data-txn]', main).forEach(b => b.onclick = () => openReceiptSheet(b.dataset.txn));
  }

  // ---------- SHARED SCREENS (Activity, Report, Inbox, Settings, PIN) ----------

  async function renderActivityTab(main) {
    const st = S.state, isP = st.user.role === 'PARENT', f = S.hf;
    main.innerHTML = `
      <div class="ios-search-wrap">
        <input id="act-q" class="ios-search-box" type="search" value="${E(f.query)}" placeholder="Search merchant, note, receipt" aria-label="Search transactions">
        <button type="button" class="ios-text-btn" id="act-flt">Filter</button>
        <button type="button" class="ios-text-btn" id="act-csv">CSV</button>
      </div>
      <div id="act-filter-bar"></div>
      <div id="act-list"></div>
    `;

    const clr = () => {
      S.hf = { accountId: '', type: '', category: '', status: '', fromDate: '', toDate: '', query: '' };
      $('#act-q', main).value = '';
      loadList();
    };

    async function loadList() {
      const cur = S.hf;
      const { transactions } = await PW.getHistory(cur);
      const hasFilter = Boolean(cur.accountId || cur.type || cur.category || cur.status || cur.fromDate || cur.toDate || cur.query);
      const bar = $('#act-filter-bar', main), list = $('#act-list', main);
      if (!bar || !list) return;
      bar.innerHTML = hasFilter ? `<div class="ios-chips" style="padding:0 0 10px"><button type="button" class="ios-chip active" id="act-clr">Clear Filters ×</button></div>` : '';
      list.innerHTML = transactions.length
        ? txnRowsHtml(transactions)
        : `<div class="ios-empty"><h3>No Transactions</h3><p>${hasFilter ? 'No entries match your active filters.' : 'Your transaction history appears here.'}</p>${hasFilter ? '<button type="button" class="ios-primary-btn" id="act-clr2">Reset Filters</button>' : ''}</div>`;
      if ($('#act-clr', bar)) $('#act-clr', bar).onclick = clr;
      if ($('#act-clr2', list)) $('#act-clr2', list).onclick = clr;
      $$('[data-txn]', list).forEach(b => b.onclick = () => openReceiptSheet(b.dataset.txn));
    }

    let qTimer;
    $('#act-q', main).oninput = e => { clearTimeout(qTimer); qTimer = setTimeout(() => { S.hf.query = e.target.value.trim(); loadList(); }, 180); };
    $('#act-csv', main).onclick = async () => { const r = await PW.exportHistoryCsv(S.hf); banner(`Exported ${r.count} rows`); };
    $('#act-flt', main).onclick = () => {
      const cur = S.hf;
      openSheet('Filter Activity', '<button type="button" class="ios-text-btn bold" id="fl-go">Apply</button>', `
      <div class="ios-group">
        ${isP ? `<label class="ios-field-row"><span class="ios-field-lbl">Account</span><select id="fl-a"><option value="">My Wallet</option>${st.children.map(c => `<option value="${E(c.userId)}" ${cur.accountId === c.userId ? 'selected' : ''}>${E(c.name)}</option>`).join('')}</select></label>` : ''}
        <label class="ios-field-row"><span class="ios-field-lbl">Type</span><select id="fl-t"><option value="">All</option>${['ADD_MONEY', 'TRANSFER_TO_CHILD', 'SPEND', 'REQUEST_PAYOUT', 'WALLET_TRANSFER', 'CHILD_REMOVED'].map(x => `<option value="${x}" ${cur.type === x ? 'selected' : ''}>${E(PW.formatType(x))}</option>`).join('')}</select></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Category</span><select id="fl-c"><option value="">All</option>${['TRAVEL', 'FOOD', 'MISC'].map(x => `<option value="${x}" ${cur.category === x ? 'selected' : ''}>${E(catLabel(x))}</option>`).join('')}</select></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Status</span><select id="fl-s"><option value="">All</option>${['SUCCESS', 'FAILED', 'ROLLED_BACK'].map(x => `<option value="${x}" ${cur.status === x ? 'selected' : ''}>${E(statusLabel(x))}</option>`).join('')}</select></label>
        <label class="ios-field-row"><span class="ios-field-lbl">From</span><input id="fl-f" type="date" value="${E(cur.fromDate)}"></label>
        <label class="ios-field-row"><span class="ios-field-lbl">To</span><input id="fl-e" type="date" value="${E(cur.toDate)}"></label>
      </div>
      <button type="button" class="ios-secondary-btn" id="fl-rst" style="margin-top:12px">Reset Filters</button>
    `, (body, right) => {
        $('#fl-go', right).onclick = () => { S.hf.accountId = $('#fl-a', body)?.value || ''; S.hf.type = $('#fl-t', body).value; S.hf.category = $('#fl-c', body).value; S.hf.status = $('#fl-s', body).value; S.hf.fromDate = $('#fl-f', body).value; S.hf.toDate = $('#fl-e', body).value; closeSheet(); loadList(); };
        $('#fl-rst', body).onclick = () => { closeSheet(); clr(); };
      });
    };
    await loadList();
  }

  async function renderReportScreen(main, studentId) {
    const st = S.state, isP = st.user.role === 'PARENT';
    S.reportChildId = studentId;
    const rep = await PW.getMonthlyReport(studentId, S.reportMonth);
    const curM = PW.currentYearMonth(), prevM = PW.prevYearMonth(curM);
    main.innerHTML = `
      ${isP && st.children.length > 1 ? `<div class="ios-seg" role="tablist" aria-label="Child report">${st.children.map(c => `<button type="button" role="tab" aria-selected="${c.userId === studentId}" class="ios-seg-item ${c.userId === studentId ? 'active' : ''}" data-rcid="${E(c.userId)}">${E(c.name)}</button>`).join('')}</div>` : ''}
      <div class="ios-seg" role="tablist" aria-label="Report period">
        <button type="button" role="tab" aria-selected="${S.reportMonth === prevM}" class="ios-seg-item ${S.reportMonth === prevM ? 'active' : ''}" id="rp-prev">Last Month</button>
        <button type="button" role="tab" aria-selected="${S.reportMonth === curM}" class="ios-seg-item ${S.reportMonth === curM ? 'active' : ''}" id="rp-cur">This Month</button>
      </div>
      <h2 class="ios-title2" style="margin:6px 0 12px">${E(rep.headline)}</h2>
      <div class="ios-stats-grid">
        <div class="ios-stat-tile"><div class="ios-caption">Received</div><div class="ios-stat-val num">${PW.formatMoney(rep.totalReceived)}</div></div>
        <div class="ios-stat-tile"><div class="ios-caption">Spent</div><div class="ios-stat-val num">${PW.formatMoney(rep.totalSpent)}</div></div>
        <div class="ios-stat-tile"><div class="ios-caption">Blocked</div><div class="ios-stat-val num">${rep.failedSpends}</div></div>
      </div>
      <div class="pw-split" style="margin-top:8px">
        <div>
          <div class="ios-group-header">Category Share</div>
          ${donutSvg(rep.categories, rep.totalSpent)}
        </div>
        <div>
          <div class="ios-group-header">Spent vs. Monthly Cap</div>
          ${barChartSvg(rep.categories)}
        </div>
      </div>
      <div class="ios-group-header">10-Note Rupee Limits Breakdown</div>
      <div class="ios-group">${['TRAVEL', 'FOOD', 'MISC'].map(k => {
        const r = rep.categories[k];
        return `<div class="ios-row ios-row-col"><div class="ios-row-head"><span class="ios-row-title-pair">${catBadge(k)}<strong>${E(catLabel(k))}</strong></span><span class="ios-footnote num">${PW.formatMoney(r.spent)} / ${r.cap === null ? 'Uncapped' : PW.formatMoney(r.cap)}</span></div>${meterSegments(k, r)}</div>`;
      }).join('')}</div>
    `;
    $$('[data-rcid]', main).forEach(b => b.onclick = () => renderReportScreen(main, b.dataset.rcid));
    $('#rp-prev').onclick = () => { S.reportMonth = prevM; renderReportScreen(main, studentId); };
    $('#rp-cur').onclick = () => { S.reportMonth = curM; renderReportScreen(main, studentId); };
  }

  function renderInboxScreen(main) {
    const st = S.state;
    main.innerHTML = `
      ${st.unreadCount ? '<div style="text-align:right;margin-bottom:8px"><button type="button" class="ios-text-btn" id="in-mr">Mark All Read</button></div>' : ''}
      ${st.notifications.length ? `<div class="ios-group">${st.notifications.map(n => `
        <div class="ios-row">
          <div class="ios-row-main">
            <strong>${E(notifLabel(n.type))}${n.read ? '' : ' <span class="ios-tag orange">New</span>'}</strong>
            <span class="ios-row-sub" style="white-space:normal">${E(n.message)}</span>
            <span class="ios-caption">${E(PW.formatDate(n.timestamp))}</span>
          </div>
        </div>`).join('')}</div>` : '<div class="ios-empty"><h3>No Alerts</h3><p>You are up to date.</p></div>'}
    `;
    if ($('#in-mr')) $('#in-mr').onclick = async () => { S.state = (await PW.markAllRead()).state; banner('All marked read'); renderApp(); };
  }

  function renderSettingsTab(main) {
    const st = S.state, u = st.user, isP = u.role === 'PARENT';
    main.innerHTML = `
      <div class="ios-group">
        <div class="ios-row"><span class="ios-row-main"><strong>${E(u.name)}</strong><span class="ios-row-sub">${E(u.role === 'PARENT' ? 'Parent' : 'Student')} · ${E(u.mobile)} · ${E(u.walletId)}</span></span></div>
      </div>

      <div class="ios-group-header">Appearance &amp; Alerts</div>
      <div class="ios-group">
        <label class="ios-row"><span>Dark Mode</span><input type="checkbox" class="ios-switch" id="st-dark" ${S.theme === 'dark' ? 'checked' : ''}></label>
        <button type="button" class="ios-row-btn" id="st-in"><span class="ios-row-main"><strong>Alerts Inbox</strong></span><span class="ios-row-trailing">${st.unreadCount ? `<span class="ios-tag red">${st.unreadCount}</span>` : ''}<span class="ios-chev">›</span></span></button>
        ${!isP ? `<button type="button" class="ios-row-btn" id="st-rep"><span class="ios-row-main"><strong>Monthly Report</strong></span><span class="ios-chev">›</span></button>
        <button type="button" class="ios-row-btn" id="st-req"><span class="ios-row-main"><strong>Money Requests</strong></span><span class="ios-chev">›</span></button>` : ''}
      </div>

      <div class="ios-group-header">Security</div>
      <div class="ios-group">
        <button type="button" class="ios-row-btn" id="st-pin"><span class="ios-row-main"><strong>Change 4-Digit PIN</strong></span><span class="ios-chev">›</span></button>
        ${isP ? `<label class="ios-row"><span class="ios-row-main"><strong>Rollback Viva Test</strong><span class="ios-row-sub">Fail next child transfer and roll back</span></span><input type="checkbox" class="ios-switch" id="st-rb" ${st.rollbackDemo ? 'checked' : ''}></label>` : ''}
      </div>

      <div class="ios-group-header">Session</div>
      <div class="ios-group">
        <button type="button" class="ios-row-btn" id="st-rst"><span class="ios-row-main"><strong>Reset Demo Data</strong></span><span class="ios-chev">›</span></button>
        <button type="button" class="ios-row-btn" id="st-out"><span class="ios-row-main"><strong style="color:var(--red)">Sign Out</strong></span></button>
      </div>
      <div class="ios-group-footer">${st.storage === 'postgres' ? 'Connected to PocketWallet Cloud Postgres.' : st.storage === 'vercel-blob' ? 'Connected to PocketWallet Cloud Database.' : st.mode === 'server' ? 'Connected to PocketWallet Java backend.' : 'Running in offline local simulation mode.'} Simulation only.</div>
    `;
    $('#st-dark').onchange = e => setTheme(e.target.checked ? 'dark' : 'light');
    $('#st-in').onclick = () => pushScreen({ type: 'inbox', title: 'Alerts' });
    if ($('#st-rep')) $('#st-rep').onclick = () => pushScreen({ type: 'report', studentId: u.userId, title: 'Monthly Report' });
    if ($('#st-req')) $('#st-req').onclick = () => pushScreen({ type: 'requests-student', title: 'Money Requests' });
    $('#st-pin').onclick = () => pushScreen({ type: 'pin', title: 'Change PIN' });
    if ($('#st-rb')) $('#st-rb').onchange = async e => { const r = await PW.toggleRollbackDemo(e.target.checked); S.state = r.state; banner(r.rollbackDemo ? 'Rollback test on' : 'Rollback test off'); renderApp(); };
    $('#st-rst').onclick = () => confirmDestructive('Reset Demo Data?', 'Restores Mr Sharma, Aarav, and Diya to initial demo state.', 'Reset Data', async () => { await PW.resetDemo(); S.state = null; S.stack = []; banner('Demo data reset'); render(); });
    $('#st-out').onclick = async () => { await PW.logout(); S.state = null; S.stack = []; S.view = 'auth'; banner('Signed out'); render(); };
  }

  function renderChangePinScreen(main) {
    main.innerHTML = `
      <div id="cp-e" class="ios-inline-err" hidden></div>
      <form id="cp-f"><div class="ios-group">
        <label class="ios-field-row"><span class="ios-field-lbl">Current</span><input id="cp-o" type="password" inputmode="numeric" maxlength="4" placeholder="4 digits" required></label>
        <label class="ios-field-row"><span class="ios-field-lbl">New PIN</span><input id="cp-n" type="password" inputmode="numeric" maxlength="4" placeholder="4 digits" required></label>
        <label class="ios-field-row"><span class="ios-field-lbl">Confirm</span><input id="cp-c" type="password" inputmode="numeric" maxlength="4" placeholder="Repeat new PIN" required></label>
      </div><button type="submit" class="ios-primary-btn">Update PIN</button></form>
      <div class="ios-group-footer">3 wrong PINs lock your account.</div>
    `;
    $('#cp-f').onsubmit = async ev => {
      ev.preventDefault(); $('#cp-e').hidden = true;
      if ($('#cp-n').value !== $('#cp-c').value) { $('#cp-e').textContent = 'New PIN and confirmation do not match.'; $('#cp-e').hidden = false; return; }
      try { S.state = (await PW.changePin($('#cp-o').value, $('#cp-n').value)).state; banner('PIN updated'); popScreen(); }
      catch (ex) { if (ex.locked) { S.state = null; S.stack = []; banner(ex.message); render(); return; } $('#cp-e').textContent = ex.message; $('#cp-e').hidden = false; }
    };
  }

  // ---------- Auth & Boot ----------

  function switchAuth(which) {
    const isIn = which === 'in';
    $('#tab-in').classList.toggle('active', isIn); $('#tab-reg').classList.toggle('active', !isIn);
    $('#tab-in').setAttribute('aria-selected', String(isIn)); $('#tab-reg').setAttribute('aria-selected', String(!isIn));
    $('#form-in').hidden = !isIn; $('#form-reg').hidden = isIn; $('#auth-err').hidden = true;
  }

  function render() {
    const ok = Boolean(S.state && S.state.user);
    const showLanding = !ok && S.view === 'landing';
    $('#vault-landing').hidden = !showLanding;
    $('#auth-cover').hidden = ok || showLanding;
    $('#ios-app').hidden = !ok;
    if (ok) renderApp();
  }

  function bindLanding() {
    const grid = $('#vl-grid');
    if (!grid) return;
    const lite = IS_LITE_PERF() || IS_COARSE();
    const chassis = $('#vl-chassis');
    const tiles = $$('.vl-tile', grid);
    const idxEl = $('#vl-insp-idx'), tEl = $('#vl-insp-title'), dEl = $('#vl-insp-desc');
    let curIdx = 0, running = true, inView = true, timer = null;

    const select = (i, pulse = true) => {
      curIdx = ((i % tiles.length) + tiles.length) % tiles.length;
      tiles.forEach((t, k) => {
        const on = k === curIdx;
        t.classList.toggle('is-active', on);
        if (!lite) {
          t.classList.remove('is-pulse');
          if (on && pulse) requestAnimationFrame(() => t.classList.add('is-pulse'));
        }
      });
      const c = tiles[curIdx];
      idxEl.textContent = `${String(curIdx + 1).padStart(2, '0')} / 09`;
      tEl.textContent = c.dataset.vt;
      dEl.textContent = c.dataset.vd;
    };
    const startReel = () => {
      clearInterval(timer);
      if (!running || !inView || document.hidden || REDUCED_MOTION()) return;
      timer = setInterval(() => { if (!$('#vault-landing').hidden && !document.hidden && inView) select(curIdx + 1, !lite); }, lite ? 3200 : 2400);
    };

    // Pause reel when off-screen or backgrounded to save battery & CPU on low-end phones
    if ('IntersectionObserver' in window) {
      new IntersectionObserver(entries => {
        inView = entries[0]?.isIntersecting ?? true;
        if (inView) startReel(); else clearInterval(timer);
      }, { threshold: 0.15 }).observe(grid);
    }
    document.addEventListener('visibilitychange', () => {
      if (document.hidden) clearInterval(timer); else startReel();
    });

    tiles.forEach((tile, i) => {
      tile.addEventListener('pointerenter', e => {
        if (e.pointerType === 'touch') return;
        clearInterval(timer); select(i, !lite);
      });
      if (!lite) {
        tile.addEventListener('pointermove', e => {
          if (e.pointerType === 'touch' || REDUCED_MOTION()) return;
          const r = tile.getBoundingClientRect();
          tile.style.setProperty('--ry', `${(((e.clientX - r.left) / r.width - 0.5) * 2 * 14).toFixed(1)}deg`);
          tile.style.setProperty('--rx', `${(-((e.clientY - r.top) / r.height - 0.5) * 2 * 14).toFixed(1)}deg`);
        });
        tile.addEventListener('pointerleave', () => { tile.style.setProperty('--rx', '0deg'); tile.style.setProperty('--ry', '0deg'); startReel(); });
      }
      tile.onclick = () => { clearInterval(timer); select(i, !lite); startReel(); };
    });

    const replay = () => {
      grid.classList.remove('is-entering');
      requestAnimationFrame(() => { grid.classList.add('is-entering'); select(0, !lite); });
    };
    if ($('#vl-replay')) $('#vl-replay').onclick = replay;
    if ($('#vl-replay-hero')) $('#vl-replay-hero').onclick = replay;
    $('#vl-reel').onclick = () => {
      running = !running;
      $('#vl-reel').textContent = running ? 'Pause' : 'Play';
      $('#vl-reel').classList.toggle('active-toggle', !running);
      if (running) startReel(); else clearInterval(timer);
    };
    $('#vl-iso').onclick = () => { const on = chassis.classList.toggle('is-iso'); $('#vl-iso').classList.toggle('active-toggle', on); };

    const enterAuth = () => { clearInterval(timer); S.view = 'auth'; render(); window.scrollTo({ top: 0, behavior: 'instant' }); };
    $('#vl-enter-nav').onclick = enterAuth;
    $('#vl-enter-hero').onclick = enterAuth;
    $('#vl-enter-foot').onclick = enterAuth;
    $('#vl-theme').onclick = () => setTheme(S.theme === 'dark' ? 'light' : 'dark');
    if ($('#auth-back-land')) $('#auth-back-land').onclick = () => { S.view = 'landing'; render(); replay(); startReel(); window.scrollTo({ top: 0, behavior: 'instant' }); };

    // Interactive 3D Vault Card & Live 10-Note Cap Simulator on Landing
    bindPassTilt($('#vl-demo-card'));
    $$('[data-vflip]').forEach(b => b.onclick = () => $('#vl-flipper').classList.toggle('is-flipped'));
    let simBal = 513000, simFood = 55000;
    const renderNotes = (sel, left, cls) => { $(sel).innerHTML = Array.from({ length: 10 }, (_, i) => `<span class="ios-meter-seg ${i < left ? cls : ''}" style="--i:${i}"></span>`).join(''); };
    const syncDemo = () => {
      const left = Math.max(0, 300000 - simFood);
      $('#vl-food-lbl').textContent = `${PW.formatMoney(left)} left of ₹3,000.00`;
      renderNotes('#vl-n-travel', 9, 'travel');
      renderNotes('#vl-n-food', Math.ceil((left / 300000) * 10), 'food');
      renderNotes('#vl-n-misc', 3, 'misc');
    };
    syncDemo();
    $('#vl-sim-spend').onclick = () => {
      if (simBal < 25000 || simFood + 25000 > 300000) return;
      simBal -= 25000; simFood += 25000;
      animateMoney($('#vl-demo-bal'), simBal, 'vl-demo');
      syncDemo();
    };
    $('#vl-sim-topup').onclick = () => { simBal += 100000; animateMoney($('#vl-demo-bal'), simBal, 'vl-demo'); };
    startReel();
  }

  function bindGlobal() {
    if (IS_LITE_PERF()) document.documentElement.setAttribute('data-perf', 'lite');
    setTheme(S.theme);
    bindLanding();
    syncViewportHeight();
    if (window.visualViewport) {
      window.visualViewport.addEventListener('resize', syncViewportHeight);
      window.visualViewport.addEventListener('scroll', syncViewportHeight);
    }
    window.addEventListener('resize', syncViewportHeight);
    const vTiles = $$('.vault-tile');
    const vTag = $('#vault-tagline');
    const selectVTile = t => {
      vTiles.forEach(x => { x.classList.remove('is-featured', 'active'); });
      t.classList.add('active');
      if (vTag && t.dataset.vt) vTag.textContent = `${t.dataset.vt}. Simulation only.`;
    };
    vTiles.forEach(t => {
      t.onclick = () => selectVTile(t);
      t.onmouseenter = () => selectVTile(t);
    });
    $('#auth-theme').onclick = () => setTheme(S.theme === 'dark' ? 'light' : 'dark');
    $('#auth-reset').onclick = () => confirmDestructive('Reset Demo Data?', 'Restores Mr Sharma, Aarav, and Diya to initial demo state.', 'Reset Data', async () => { await PW.resetDemo(); S.state = null; banner('Demo data reset'); render(); });
    $('#tab-in').onclick = () => switchAuth('in');
    $('#tab-reg').onclick = () => switchAuth('reg');
    $('#form-in').onsubmit = async ev => {
      ev.preventDefault(); $('#auth-err').hidden = true;
      await withBusy($('#btn-in'), 'Signing In', async () => {
        try { const r = await PW.login($('#in-mob').value, $('#in-pin').value); S.state = r.state; S.tab = 'wallet'; S.stack = []; $('#in-pin').value = ''; banner(`Signed in as ${r.user.name}`); render(); }
        catch (ex) { $('#auth-err').textContent = ex.message; $('#auth-err').hidden = false; }
      });
    };
    $('#form-reg').onsubmit = async ev => {
      ev.preventDefault(); $('#auth-err').hidden = true;
      await withBusy($('#btn-reg'), 'Creating', async () => {
        try { const r = await PW.registerParent($('#reg-name').value, $('#reg-mob').value, $('#reg-pin').value); S.state = r.state; S.tab = 'wallet'; S.stack = []; banner('Parent account created'); render(); }
        catch (ex) { $('#auth-err').textContent = ex.message; $('#auth-err').hidden = false; }
      });
    };
    $$('[data-dm]').forEach(b => b.onclick = async () => {
      switchAuth('in'); $('#in-mob').value = b.dataset.dm; $('#in-pin').value = b.dataset.dp;
      try { const r = await PW.login(b.dataset.dm, b.dataset.dp); S.state = r.state; S.tab = 'wallet'; S.stack = []; banner(`Signed in as ${r.user.name}`); render(); }
      catch (ex) { $('#auth-err').textContent = ex.message; $('#auth-err').hidden = false; }
    });
    $('#sheet-cancel').onclick = closeSheet;
    $('#sheet-bg').onclick = e => { if (e.target.id === 'sheet-bg') closeSheet(); };
    $('#action-cancel').onclick = closeActionSheet;
    $('#action-bg').onclick = e => { if (e.target.id === 'action-bg') closeActionSheet(); };
    document.addEventListener('keydown', e => {
      if (e.key === 'Escape') {
        if (!$('#action-bg').hidden) closeActionSheet();
        else if (!$('#sheet-bg').hidden) closeSheet();
        return;
      }
      if (!$('#action-bg').hidden) trapFocus($('#action-bg'), e);
      else if (!$('#sheet-bg').hidden) trapFocus($('#sheet-bg'), e);
    });
  }

  async function boot() {
    bindGlobal();
    try { const init = await PW.init(); if (init.state) S.state = init.state; } catch (ex) { banner(ex.message); }
    render();
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();
})();
