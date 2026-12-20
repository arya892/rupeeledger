/* RupeeLedger Web/PWA Companion
 * Uses exact integer paise math matching FinanceCalculator.kt and
 * exports/imports the exact same BackupPayload JSON schema as BackupManager.kt.
 * Zero fictional data; everything persists locally in localStorage.
 */

const STORAGE_KEY = 'rupeeledger_state_v1';
const BUCKETS = [
  { id: 'MOTHERS_SAVINGS', label: () => state.prefs.mothersLabel, protected: true },
  { id: 'MY_SAVINGS', label: () => state.prefs.mySavingsLabel, protected: true },
  { id: 'AVAILABLE_TO_SPEND', label: () => 'Available to Spend', protected: false },
  { id: 'UNALLOCATED', label: () => 'Unallocated Bank Funds', protected: false }
];
const INCOME_CATS = ['From Mother', 'Earnings', 'Gift', 'Refund', 'Bank Interest', 'General Income'];
const EXPENSE_CATS = ['Food & Dining', 'Groceries', 'Transport', 'Recharge & Bills', 'Shopping', 'Education', 'Health', 'General Expense'];

function defaultState() {
  return {
    prefs: {
      onboardingCompleted: false,
      profileName: '',
      theme: 'light',
      mothersLabel: "Mother's Savings",
      mySavingsLabel: 'My Savings'
    },
    nextId: 1,
    bankAccounts: [],
    transactions: [],
    microSources: [],
    microEntries: [],
    savingsGoals: [],
    allocationRules: []
  };
}

let state = loadState();
let route = 'home';
let txFilter = { q: '', type: 'ALL', range: 'ALL' };
let analyticsTab = 'overview';

function loadState() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return defaultState();
    const parsed = JSON.parse(raw);
    const mergedPrefs = { ...defaultState().prefs, ...(parsed.prefs || {}) };
    // Ensure the requested Warm Cream light theme shows unless user explicitly chose dark.
    if (!mergedPrefs.themeExplicit && mergedPrefs.theme === 'system') {
      mergedPrefs.theme = 'light';
    }
    return { ...defaultState(), ...parsed, prefs: mergedPrefs };
  } catch {
    return defaultState();
  }
}

function saveState() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
}

function genId() {
  return state.nextId++;
}

/* ---------- Currency (exact integer paise) ---------- */
function formatInr(paise, showDecimalsWhenZero = false, showPlus = false) {
  const p = Math.round(Number(paise) || 0);
  const neg = p < 0;
  const absP = Math.abs(p);
  const rupees = Math.floor(absP / 100);
  const rem = absP % 100;
  const rStr = formatIndianGrouping(rupees);
  const dec = (rem !== 0 || showDecimalsWhenZero) ? '.' + String(rem).padStart(2, '0') : '';
  const prefix = neg ? '-₹' : (showPlus && p > 0 ? '+₹' : '₹');
  return `${prefix}${rStr}${dec}`;
}

function formatIndianGrouping(n) {
  const s = String(n);
  if (s.length <= 3) return s;
  const last3 = s.slice(-3);
  const rest = s.slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',');
  return `${rest},${last3}`;
}

function parseRupeesToPaise(raw) {
  const clean = String(raw || '')
    .replace(/₹|Rs\.?|INR|,|\s/gi, '');
  if (!clean || !/^-?\d+(\.\d{0,2})?$/.test(clean)) return null;
  const neg = clean.startsWith('-');
  const [rPart, pPart = ''] = clean.replace('-', '').split('.');
  const paise = Number(rPart) * 100 + Number((pPart + '00').slice(0, 2));
  return neg ? -paise : paise;
}

function toPlainRupees(paise) {
  if (!paise) return '';
  const neg = paise < 0;
  const absP = Math.abs(paise);
  const r = Math.floor(absP / 100);
  const rem = absP % 100;
  return (neg ? '-' : '') + (rem === 0 ? String(r) : `${r}.${String(rem).padStart(2, '0')}`);
}

function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

function fmtDateTime(ms) {
  return new Date(ms).toLocaleString('en-IN', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
}
function fmtDate(ms) {
  return new Date(ms).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
}
function dayKey(ms) {
  const d = new Date(ms);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
function bucketName(id) {
  const b = BUCKETS.find((x) => x.id === id);
  return b ? b.label() : id;
}

/* ---------- Theme ---------- */
function applyTheme() {
  const t = state.prefs.theme || 'system';
  const dark = t === 'dark' || (t === 'system' && window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches);
  document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
}
window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
  if (state.prefs.theme === 'system') applyTheme();
});

/* ---------- Toast ---------- */
let toastTimer = null;
function toast(msg) {
  const root = document.getElementById('toast-root');
  root.innerHTML = `<div class="toast">${esc(msg)}</div>`;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { root.innerHTML = ''; }, 2800);
}

/* ---------- Exact Ledger Engine ---------- */
function calculateSnapshot() {
  const accMap = {};
  let totalOpening = 0;
  for (const a of state.bankAccounts) {
    accMap[a.id] = { account: a, credits: 0, debits: 0 };
    totalOpening += (a.openingBalancePaise || 0);
  }
  const buckets = {
    MOTHERS_SAVINGS: { inP: 0, outP: 0 },
    MY_SAVINGS: { inP: 0, outP: 0 },
    AVAILABLE_TO_SPEND: { inP: 0, outP: 0 },
    UNALLOCATED: { inP: totalOpening >= 0 ? totalOpening : 0, outP: totalOpening < 0 ? -totalOpening : 0 }
  };

  let totalGained = 0;
  let totalSpent = 0;
  const withdrawnBySource = {};

  const applyInflow = (tx, amount) => {
    if (Array.isArray(tx.splits) && tx.splits.length > 0) {
      let allocated = 0;
      for (const s of tx.splits) {
        const applied = Math.min(Math.max(0, s.amountPaise || 0), Math.max(0, amount - allocated));
        if (applied > 0 && buckets[s.bucket]) {
          buckets[s.bucket].inP += applied;
          allocated += applied;
        }
      }
      const rem = amount - allocated;
      if (rem > 0) buckets.UNALLOCATED.inP += rem;
    } else {
      const dest = tx.toBucket && buckets[tx.toBucket] ? tx.toBucket : 'UNALLOCATED';
      buckets[dest].inP += amount;
    }
  };

  const sorted = [...state.transactions].sort((a, b) => a.timestamp - b.timestamp);
  for (const tx of sorted) {
    const amt = Number(tx.amountPaise) || 0;
    if (amt <= 0) continue;
    if (tx.type === 'INCOME') {
      totalGained += amt;
      if (tx.accountId && accMap[tx.accountId]) accMap[tx.accountId].credits += amt;
      applyInflow(tx, amt);
    } else if (tx.type === 'EXPENSE') {
      totalSpent += amt;
      if (tx.accountId && accMap[tx.accountId]) accMap[tx.accountId].debits += amt;
      const src = tx.fromBucket && buckets[tx.fromBucket] ? tx.fromBucket : 'AVAILABLE_TO_SPEND';
      buckets[src].outP += amt;
    } else if (tx.type === 'INTERNAL_TRANSFER' || tx.type === 'SAVINGS_CONTRIBUTION' || tx.type === 'SAVINGS_WITHDRAWAL') {
      if (tx.accountId && tx.targetAccountId && tx.accountId !== tx.targetAccountId) {
        if (accMap[tx.accountId]) accMap[tx.accountId].debits += amt;
        if (accMap[tx.targetAccountId]) accMap[tx.targetAccountId].credits += amt;
      }
      if (tx.fromBucket && tx.toBucket && tx.fromBucket !== tx.toBucket && buckets[tx.fromBucket] && buckets[tx.toBucket]) {
        buckets[tx.fromBucket].outP += amt;
        buckets[tx.toBucket].inP += amt;
      }
    } else if (tx.type === 'PLATFORM_TO_BANK_WITHDRAWAL') {
      if (tx.accountId && accMap[tx.accountId]) accMap[tx.accountId].credits += amt;
      if (tx.microSourceId) withdrawnBySource[tx.microSourceId] = (withdrawnBySource[tx.microSourceId] || 0) + amt;
      applyInflow(tx, amt);
    } else if (tx.type === 'RECONCILIATION_ADJUSTMENT') {
      if (tx.isCredit) {
        if (tx.accountId && accMap[tx.accountId]) accMap[tx.accountId].credits += amt;
        const d = tx.toBucket && buckets[tx.toBucket] ? tx.toBucket : 'UNALLOCATED';
        buckets[d].inP += amt;
      } else {
        if (tx.accountId && accMap[tx.accountId]) accMap[tx.accountId].debits += amt;
        const s = tx.fromBucket && buckets[tx.fromBucket] ? tx.fromBucket : 'UNALLOCATED';
        buckets[s].outP += amt;
      }
    }
  }

  const bankBalances = Object.values(accMap).map((x) => ({
    account: x.account,
    credits: x.credits,
    debits: x.debits,
    balance: (x.account.openingBalancePaise || 0) + x.credits - x.debits
  }));
  const totalBank = bankBalances.reduce((s, b) => s + b.balance, 0);

  const bSum = (id) => ({
    id, inP: buckets[id].inP, outP: buckets[id].outP, balance: buckets[id].inP - buckets[id].outP
  });
  const mothers = bSum('MOTHERS_SAVINGS');
  const mySav = bSum('MY_SAVINGS');
  const spend = bSum('AVAILABLE_TO_SPEND');
  const unalloc = bSum('UNALLOCATED');
  const diff = totalBank - (mothers.balance + mySav.balance + spend.balance + unalloc.balance);

  // Micro-earnings (completely off-bank!)
  const now = new Date();
  const todayStr = dayKey(now.getTime());
  const weekStart = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 6).getTime();
  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1).getTime();
  let todayCash = 0, weekCash = 0, monthCash = 0;

  const srcSummaries = state.microSources.map((src) => {
    let rec = 0, pend = 0, redCash = 0, pts = 0, gc = 0;
    for (const e of state.microEntries.filter((x) => x.sourceId === src.id)) {
      if (e.kind === 'CASH') {
        if (e.status === 'PENDING') pend += (e.amountPaise || 0);
        else {
          rec += (e.amountPaise || 0);
          if (dayKey(e.timestamp) === todayStr) todayCash += (e.amountPaise || 0);
          if (e.timestamp >= weekStart) weekCash += (e.amountPaise || 0);
          if (e.timestamp >= monthStart) monthCash += (e.amountPaise || 0);
          if (e.status === 'REDEEMED') {
            redCash += (e.amountPaise || 0);
            gc += (e.redeemedAsGiftCardValuePaise || e.amountPaise || 0);
          }
        }
      } else if (e.kind === 'REWARD_POINTS') {
        if (e.status !== 'PENDING') pts += (e.points || 0);
        if (e.status === 'REDEEMED') gc += (e.redeemedAsGiftCardValuePaise || 0);
      } else if (e.kind === 'GIFT_CARD') {
        if (e.status !== 'PENDING') gc += (e.redeemedAsGiftCardValuePaise || e.amountPaise || 0);
      }
    }
    const withdrawn = withdrawnBySource[src.id] || 0;
    return {
      source: src,
      lifetimeCash: rec, receivedCash: rec, pendingCash: pend,
      withdrawn, wallet: rec - redCash - withdrawn, points: pts, giftCard: gc
    };
  });

  const goals = state.savingsGoals.map((g) => {
    const saved = Math.max(0, g.linkedBucket === 'MOTHERS_SAVINGS' ? mothers.balance : mySav.balance);
    const pct = g.targetAmountPaise > 0 ? Math.min(1, saved / g.targetAmountPaise) : 0;
    return { goal: g, saved, remaining: Math.max(0, g.targetAmountPaise - saved), pct };
  });

  return {
    totalBank, totalOpening, totalGained, totalSpent,
    netChange: totalGained - totalSpent,
    totalSavings: mothers.balance + mySav.balance,
    mothers, mySav, spend, unalloc,
    bankBalances, goals,
    isReconciled: diff === 0, diff,
    micro: {
      lifetime: srcSummaries.reduce((s, x) => s + x.lifetimeCash, 0),
      received: srcSummaries.reduce((s, x) => s + x.receivedCash, 0),
      pending: srcSummaries.reduce((s, x) => s + x.pendingCash, 0),
      wallet: srcSummaries.reduce((s, x) => s + x.wallet, 0),
      withdrawn: srcSummaries.reduce((s, x) => s + x.withdrawn, 0),
      points: srcSummaries.reduce((s, x) => s + x.points, 0),
      giftCard: srcSummaries.reduce((s, x) => s + x.giftCard, 0),
      todayCash, weekCash, monthCash,
      sources: srcSummaries
    }
  };
}

function findMatchingRule(text) {
  const norm = (text || '').toLowerCase();
  if (!norm) return null;
  return state.allocationRules.find((r) =>
    r.isEnabled && (r.sourceKeyword || '').split(',').map((k) => k.trim().toLowerCase()).filter(Boolean).some((k) => norm.includes(k))
  ) || null;
}

function computeRuleSplits(amountPaise, rule) {
  let rem = amountPaise;
  const out = {};
  for (const s of rule.splits || []) {
    if (rem <= 0) break;
    const want = s.mode === 'FIXED_AMOUNT' ? Math.max(0, s.value) : Math.floor((amountPaise * Math.min(100, Math.max(0, s.value))) / 100);
    const take = Math.min(rem, want);
    if (take > 0) { out[s.bucket] = (out[s.bucket] || 0) + take; rem -= take; }
  }
  return Object.entries(out).map(([bucket, amountPaise]) => ({ bucket, amountPaise }));
}

/* ---------- SVG Charts ---------- */
function renderLineChart(points, color) {
  if (!points.length) return `<div class="empty"><div class="e-sub">No data recorded yet</div></div>`;
  const W = 520, H = 140, pad = 12;
  const vals = points.map((p) => Math.max(0, p.value));
  const min = Math.min(...vals);
  const max = Math.max(...vals, min + 100);
  const range = max - min;
  const coords = points.map((p, i) => {
    const x = points.length === 1 ? W / 2 : (i / (points.length - 1)) * W;
    const y = pad + (H - pad * 2) * (1 - (Math.max(0, p.value) - min) / range);
    return [x, y];
  });
  const lineD = coords.map((c, i) => `${i ? 'L' : 'M'}${c[0].toFixed(1)},${c[1].toFixed(1)}`).join(' ');
  const areaD = `${lineD} L${coords[coords.length - 1][0].toFixed(1)},${H - pad} L${coords[0][0].toFixed(1)},${H - pad} Z`;
  const last = coords[coords.length - 1];
  return `
    <div class="row-kv" style="font-size:11.5px;padding-bottom:6px">
      <span class="k">Peak: ${formatInr(Math.max(...vals))}</span>
      <span class="v" style="color:${color}">Latest: ${formatInr(vals[vals.length - 1])}</span>
    </div>
    <div class="chart-wrap">
      <svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" style="height:145px">
        <line x1="0" y1="${pad}" x2="${W}" y2="${pad}" stroke="var(--outline)" stroke-width="1"/>
        <line x1="0" y1="${H / 2}" x2="${W}" y2="${H / 2}" stroke="var(--outline)" stroke-width="1"/>
        <line x1="0" y1="${H - pad}" x2="${W}" y2="${H - pad}" stroke="var(--outline)" stroke-width="1"/>
        <path d="${areaD}" fill="${color}" fill-opacity="0.16"/>
        <path d="${lineD}" fill="none" stroke="${color}" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"/>
        <circle cx="${last[0]}" cy="${last[1]}" r="4" fill="${color}"/>
      </svg>
      <div style="display:flex;justify-content:space-between;font-size:11px;color:var(--muted);margin-top:4px">
        <span>${esc(points[0].label)}</span>
        <span>${esc(points[Math.floor(points.length / 2)].label)}</span>
        <span>${esc(points[points.length - 1].label)}</span>
      </div>
    </div>`;
}

let selectedBars = {};

function renderBarChart(bars, color, chartId = 'default') {
  const max = Math.max(...bars.map((b) => b.value), 0);
  if (!bars.length || max <= 0) return `<div class="empty"><div class="e-sub">No activity in this period yet — bars come alive as you add entries!</div></div>`;
  const selIdx = selectedBars[chartId] ?? null;
  const peakVal = max;
  const totalVal = bars.reduce((s, b) => s + b.value, 0);
  const sel = selIdx !== null && bars[selIdx] ? bars[selIdx] : null;
  const isPeak = sel && sel.value === peakVal && peakVal > 0;
  const calloutHtml = sel
    ? `<div class="bar-callout active">
        <span><strong>${esc(sel.label)}</strong> · ${formatInr(sel.value)} <span class="hint">(${totalVal > 0 ? Math.round((sel.value / totalVal) * 100) : 0}%)</span></span>
        ${isPeak ? `<span class="bar-peak-tag">Peak</span>` : `<span class="hint">Tap to reset</span>`}
      </div>`
    : `<div class="bar-callout">
        <span class="hint">Tap any bar to inspect exact amount</span>
        <span style="font-weight:600;color:var(--text)">Total ${formatInr(totalVal)}</span>
      </div>`;

  const cols = bars.map((b, i) => {
    const pct = Math.max(b.value > 0 ? 6 : 0, (b.value / max) * 100);
    const isSel = selIdx === i;
    const isDim = selIdx !== null && !isSel;
    const delay = (i * 28).toFixed(0);
    const showLbl = bars.length <= 8 || i % Math.ceil(bars.length / 7) === 0 || i === bars.length - 1 || isSel;
    return `<div class="bar-col ${isSel ? 'selected' : ''} ${isDim ? 'dimmed' : ''}" data-bar-chart="${esc(chartId)}" data-bar-idx="${i}" title="${esc(b.label)}: ${formatInr(b.value)}">
      <div class="bar-track">
        <div class="bar-fill" style="height:${pct.toFixed(1)}%;background:${color};animation-delay:${delay}ms"></div>
      </div>
      <span class="bar-lbl">${showLbl ? esc(b.label) : '&nbsp;'}</span>
    </div>`;
  }).join('');
  return `<div class="chart-wrap">${calloutHtml}<div class="bar-stage">${cols}</div></div>`;
}

function renderDonut(slices, centerLabel, centerValue) {
  const active = slices.filter((s) => s.value > 0);
  const total = active.reduce((s, x) => s + x.value, 0);
  if (!total) return `<div class="empty"><div class="e-sub">No breakdown data yet</div></div>`;
  const r = 46, c = 2 * Math.PI * r;
  let offset = 0;
  const arcs = active.map((s) => {
    const len = (s.value / total) * c;
    const seg = `<circle cx="60" cy="60" r="${r}" fill="none" stroke="${s.color}" stroke-width="16" stroke-dasharray="${len.toFixed(2)} ${c.toFixed(2)}" stroke-dashoffset="${(-offset).toFixed(2)}" transform="rotate(-90 60 60)"/>`;
    offset += len;
    return seg;
  }).join('');
  const legend = active.sort((a, b) => b.value - a.value).slice(0, 6).map((s) => {
    const pct = Math.round((s.value / total) * 100);
    return `<div class="legend-item">
      <span class="legend-dot" style="background:${s.color}"></span>
      <span class="nm">${esc(s.label)}</span>
      <span class="vl">${formatInr(s.value)} (${pct}%)</span>
    </div>`;
  }).join('');
  return `<div class="donut-layout">
    <svg width="124" height="124" viewBox="0 0 120 120" style="flex-shrink:0">
      ${arcs}
      <text x="60" y="55" text-anchor="middle" font-size="10" fill="var(--muted)">${esc(centerLabel)}</text>
      <text x="60" y="71" text-anchor="middle" font-size="12" font-weight="700" fill="var(--text)">${esc(centerValue)}</text>
    </svg>
    <div class="donut-legend">${legend}</div>
  </div>`;
}

function buildDailySeries(days, deltaFn) {
  const now = new Date();
  const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - (days - 1));
  const startKey = dayKey(start.getTime());
  let running = 0;
  const map = {};
  for (const tx of state.transactions) {
    const d = deltaFn(tx);
    if (!d) continue;
    const k = dayKey(tx.timestamp);
    if (k < startKey) running += d;
    else map[k] = (map[k] || 0) + d;
  }
  const out = [];
  for (let i = 0; i < days; i++) {
    const dt = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i);
    const k = dayKey(dt.getTime());
    running += (map[k] || 0);
    out.push({ label: dt.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }), value: running });
  }
  return out;
}

/* ---------- Modal Helper ---------- */
function openModal(html) {
  const root = document.getElementById('modal-root');
  root.innerHTML = `<div class="modal-backdrop" id="mb"><div class="modal">${html}</div></div>`;
  document.getElementById('mb').addEventListener('click', (e) => { if (e.target.id === 'mb') closeModal(); });
}
function closeModal() {
  document.getElementById('modal-root').innerHTML = '';
}

/* ---------- Render ---------- */
function render() {
  applyTheme();
  const root = document.getElementById('root');
  if (!state.prefs.onboardingCompleted) {
    root.innerHTML = renderOnboarding();
    bindOnboarding();
    return;
  }
  const snap = calculateSnapshot();
  const navItems = [
    { id: 'home', ico: '🏠', label: 'Home' },
    { id: 'transactions', ico: '🧾', label: 'Transactions' },
    { id: 'micro', ico: '🪙', label: 'Micro-Earnings' },
    { id: 'wallets', ico: '👛', label: 'Wallets & Cards' },
    { id: 'analytics', ico: '📊', label: 'Analytics' },
    { id: 'reconcile', ico: '⚖️', label: 'Reconcile' },
    { id: 'settings', ico: '⚙️', label: 'Settings' }
  ];
  const mobileItems = [navItems[0], navItems[1], navItems[3], navItems[4], navItems[6]];

  let pageHtml = '';
  if (route === 'home') pageHtml = renderHome(snap);
  else if (route === 'transactions') pageHtml = renderTransactions(snap);
  else if (route === 'micro') pageHtml = renderMicro(snap);
  else if (route === 'wallets') pageHtml = renderWalletsPage();
  else if (route === 'analytics') pageHtml = renderAnalytics(snap);
  else if (route === 'reconcile') pageHtml = renderReconcile(snap);
  else if (route === 'goals') pageHtml = renderGoals(snap);
  else if (route === 'rules') pageHtml = renderRules();
  else if (route === 'settings') pageHtml = renderSettings(snap);

  root.innerHTML = `
    <div class="app-shell">
      <aside class="sidebar">
        <div class="brand">
          <div class="brand-icon">₹</div>
          <div>
            <div class="brand-name">RupeeLedger</div>
            <div class="brand-sub">Offline Personal Finance</div>
          </div>
        </div>
        ${navItems.map((n) => `<button class="nav-btn ${route === n.id ? 'active' : ''}" data-nav="${n.id}"><span>${n.ico}</span><span>${n.label}</span></button>`).join('')}
        <div class="nav-spacer"></div>
        <a class="nav-btn" href="../app/build/outputs/apk/debug/app-debug.apk" download style="text-decoration:none"><span>📱</span><span>Android APK</span></a>
      </aside>
      <main class="main">${pageHtml}</main>
      <nav class="bottom-nav">
        ${mobileItems.map((n) => `<button class="${route === n.id ? 'active' : ''}" data-nav="${n.id}"><span class="ico">${n.ico}</span><span>${n.label}</span></button>`).join('')}
      </nav>
    </div>`;

  root.querySelectorAll('[data-nav]').forEach((el) => {
    el.addEventListener('click', () => { route = el.dataset.nav; render(); window.scrollTo(0, 0); });
  });
  bindPageHandlers(snap);
}

/* ---------- Onboarding ---------- */
function renderOnboarding() {
  return `
  <div class="onboarding">
    <div style="display:flex;align-items:center;gap:12px">
      <div class="brand-icon" style="width:48px;height:48px;font-size:26px">₹</div>
      <div>
        <h1 style="font-size:24px;font-weight:800">Welcome to RupeeLedger</h1>
        <p class="card-sub">Works on both laptop &amp; phone • 100% offline &amp; private</p>
      </div>
    </div>
    <p class="hint" style="font-size:13.5px">No fake balances or assumed monthly income. Start with your real current bank balance.</p>
    <div class="card">
      <div class="card-title" style="margin-bottom:10px">1. Primary Bank Account</div>
      <div class="field"><label>Your Name (optional)</label><input id="ob-name" placeholder="e.g. Arya"></div>
      <div class="grid-2">
        <div class="field"><label>Bank Name</label><input id="ob-bank" value="SBI"></div>
        <div class="field"><label>Last 4 digits</label><input id="ob-suffix" maxlength="4" placeholder="1234"></div>
      </div>
      <div class="field"><label>Actual Current Bank Balance (₹)</label><input id="ob-bal" inputmode="decimal" placeholder="0.00"></div>
      <p class="hint">Do not include survey rewards, pending earnings, or gift cards here.</p>
    </div>
    <div class="card">
      <div class="card-title" style="margin-bottom:6px">2. Optional Starting Allocations</div>
      <p class="hint" style="margin-bottom:10px">Split your bank balance now, or leave blank and allocate anytime later.</p>
      <div class="field"><label>Mother's Savings (₹, protected)</label><input id="ob-m" inputmode="decimal" placeholder="0"></div>
      <div class="field"><label>My Savings (₹, protected)</label><input id="ob-my" inputmode="decimal" placeholder="0"></div>
      <div class="field"><label>Available to Spend (₹)</label><input id="ob-sp" inputmode="decimal" placeholder="0"></div>
      <div class="row-kv"><span class="k">Unallocated Bank Funds:</span><span class="v c-primary" id="ob-rem">₹0</span></div>
    </div>
    <div id="ob-err" class="err"></div>
    <button class="btn btn-primary btn-full" style="padding:13px" id="ob-go">Start Tracking</button>
    <div class="info-box">💡 Tip: Automatic SBI/UPI notification detection works only in the native Android APK. This web/PWA version uses manual entry &amp; reconciliation, and shares compatible JSON backups with the Android app.</div>
  </div>`;
}

function bindOnboarding() {
  const upd = () => {
    const bal = parseRupeesToPaise(document.getElementById('ob-bal').value) || 0;
    const m = parseRupeesToPaise(document.getElementById('ob-m').value) || 0;
    const my = parseRupeesToPaise(document.getElementById('ob-my').value) || 0;
    const sp = parseRupeesToPaise(document.getElementById('ob-sp').value) || 0;
    const rem = bal - (m + my + sp);
    const el = document.getElementById('ob-rem');
    el.textContent = formatInr(rem);
    el.className = 'v ' + (rem < 0 ? 'c-expense' : 'c-primary');
  };
  ['ob-bal', 'ob-m', 'ob-my', 'ob-sp'].forEach((id) => document.getElementById(id).addEventListener('input', upd));
  document.getElementById('ob-go').addEventListener('click', () => {
    const errEl = document.getElementById('ob-err');
    const balRaw = document.getElementById('ob-bal').value.trim();
    const bal = balRaw ? (parseRupeesToPaise(balRaw)) : 0;
    if (bal === null || bal < 0) { errEl.textContent = 'Enter a valid non-negative opening bank balance.'; return; }
    const m = parseRupeesToPaise(document.getElementById('ob-m').value) || 0;
    const my = parseRupeesToPaise(document.getElementById('ob-my').value) || 0;
    const sp = parseRupeesToPaise(document.getElementById('ob-sp').value) || 0;
    if (m + my + sp > bal) { errEl.textContent = 'Allocations exceed your opening bank balance.'; return; }
    const accId = genId();
    state.bankAccounts.push({
      id: accId,
      name: document.getElementById('ob-bank').value.trim() || 'SBI',
      institution: 'State Bank of India',
      accountSuffix: document.getElementById('ob-suffix').value.replace(/\D/g, '').slice(0, 4),
      openingBalancePaise: bal,
      isPrimary: true,
      createdAt: Date.now()
    });
    const now = Date.now();
    if (m > 0) state.transactions.push({ id: genId(), title: "Initial Mother's Savings allocation", amountPaise: m, timestamp: now, type: 'SAVINGS_CONTRIBUTION', category: 'Savings Allocation', sourceOrMerchant: 'Opening Allocation', accountId: accId, fromBucket: 'UNALLOCATED', toBucket: 'MOTHERS_SAVINGS', detectionMethod: 'MANUAL' });
    if (my > 0) state.transactions.push({ id: genId(), title: 'Initial My Savings allocation', amountPaise: my, timestamp: now + 1, type: 'SAVINGS_CONTRIBUTION', category: 'Savings Allocation', sourceOrMerchant: 'Opening Allocation', accountId: accId, fromBucket: 'UNALLOCATED', toBucket: 'MY_SAVINGS', detectionMethod: 'MANUAL' });
    if (sp > 0) state.transactions.push({ id: genId(), title: 'Initial Available to Spend allocation', amountPaise: sp, timestamp: now + 2, type: 'INTERNAL_TRANSFER', category: 'Spending Allocation', sourceOrMerchant: 'Opening Allocation', accountId: accId, fromBucket: 'UNALLOCATED', toBucket: 'AVAILABLE_TO_SPEND', detectionMethod: 'MANUAL' });
    state.prefs.profileName = document.getElementById('ob-name').value.trim();
    state.prefs.onboardingCompleted = true;
    saveState();
    toast('Setup complete!');
    render();
  });
}

/* ---------- Live minimal SVG mascots (Warm Minimal + Sage Green) ---------- */
const MASCOTS = {
  greeter: `<svg width="46" height="46" viewBox="0 0 48 48" class="buddy-bob buddy-blink" aria-hidden="true">
    <path d="M24 12c0-5 5-8 9-7-1 5-4 8-9 7Z" fill="#68735c"/>
    <path d="M24 14c-1-4-5-6-8-5 1 4 4 6 8 5Z" fill="#9aa68d"/>
    <rect x="9" y="14" width="30" height="26" rx="13" fill="#e4e9d9" stroke="#68735c" stroke-width="1.8"/>
    <ellipse class="eye" cx="18.5" cy="25.5" rx="2" ry="2.2" fill="#292b22"/>
    <ellipse class="eye" cx="29.5" cy="25.5" rx="2" ry="2.2" fill="#292b22"/>
    <circle cx="14.5" cy="29" r="2.2" fill="#d68d7d" opacity=".45"/>
    <circle cx="33.5" cy="29" r="2.2" fill="#d68d7d" opacity=".45"/>
    <path d="M20 30.5c1.5 2 6.5 2 8 0" fill="none" stroke="#292b22" stroke-width="1.8" stroke-linecap="round"/>
  </svg>`,
  mother: `<svg width="40" height="40" viewBox="0 0 44 44" class="buddy-sway buddy-blink" aria-hidden="true">
    <circle cx="22" cy="23" r="15" fill="#fcfbf7" stroke="#5d5748" stroke-width="1.6"/>
    <path d="M22 10c1-4 5-6 8-4-1 4-4 6-8 4Z" fill="#9a8b6b"/>
    <ellipse class="eye" cx="17" cy="22" rx="1.7" ry="1.9" fill="#292b22"/>
    <ellipse class="eye" cx="27" cy="22" rx="1.7" ry="1.9" fill="#292b22"/>
    <path d="M18.5 27c1.6 1.8 5.4 1.8 7 0" fill="none" stroke="#5d5748" stroke-width="1.6" stroke-linecap="round"/>
  </svg>`,
  savings: `<svg width="40" height="40" viewBox="0 0 44 44" class="buddy-bob buddy-blink" aria-hidden="true">
    <ellipse cx="22" cy="24" rx="15" ry="13" fill="#fcfbf7" stroke="#68735c" stroke-width="1.6"/>
    <path d="M13 14c-2-3 1-5 4-2M31 14c2-3-1-5-4-2" fill="#e4e9d9" stroke="#68735c" stroke-width="1.5" stroke-linejoin="round"/>
    <ellipse cx="22" cy="26" rx="4.5" ry="3.2" fill="#e4e9d9" stroke="#68735c" stroke-width="1.3"/>
    <circle cx="20.6" cy="26" r=".8" fill="#68735c"/><circle cx="23.4" cy="26" r=".8" fill="#68735c"/>
    <ellipse class="eye" cx="16.5" cy="20.5" rx="1.6" ry="1.8" fill="#292b22"/>
    <ellipse class="eye" cx="27.5" cy="20.5" rx="1.6" ry="1.8" fill="#292b22"/>
  </svg>`,
  walletPal: (happy) => `<svg width="40" height="40" viewBox="0 0 44 44" class="buddy-float buddy-blink" aria-hidden="true">
    <rect x="6" y="11" width="32" height="23" rx="8" fill="#ede6d8" stroke="#68735c" stroke-width="1.6"/>
    <rect x="27" y="19" width="11" height="7" rx="3.5" fill="#e4e9d9" stroke="#68735c" stroke-width="1.4"/>
    <circle cx="31" cy="22.5" r="1.1" fill="#68735c"/>
    <ellipse class="eye" cx="14.5" cy="20" rx="1.6" ry="1.8" fill="#292b22"/>
    <ellipse class="eye" cx="22.5" cy="20" rx="1.6" ry="1.8" fill="#292b22"/>
    <path d="${happy ? 'M15 26c1.5 2 5.5 2 7 0' : 'M15 27.5c1.5-1.5 5.5-1.5 7 0'}" fill="none" stroke="${happy ? '#4c6b4e' : '#a35647'}" stroke-width="1.6" stroke-linecap="round"/>
  </svg>`,
  sprout: `<svg width="36" height="36" viewBox="0 0 40 40" class="buddy-sway" aria-hidden="true">
    <rect x="8" y="24" width="24" height="10" rx="5" fill="#ede6d8" stroke="#68735c" stroke-width="1.4"/>
    <path d="M20 24V14" stroke="#4c6b4e" stroke-width="2" stroke-linecap="round"/>
    <path d="M20 16c-5-6-10-4-9 1 4 3 8 2 9-1Z" fill="#e4e9d9" stroke="#4c6b4e" stroke-width="1.4"/>
    <path d="M20 14c4-6 10-5 9 1-4 3-7 2-9-1Z" fill="#68735c" opacity=".88"/>
  </svg>`,
  gift: `<svg width="36" height="36" viewBox="0 0 40 40" class="buddy-bob buddy-blink" aria-hidden="true">
    <rect x="8" y="16" width="24" height="17" rx="5" fill="#fcfbf7" stroke="#5d5748" stroke-width="1.5"/>
    <rect x="6" y="12" width="28" height="6" rx="3" fill="#e4e9d9" stroke="#5d5748" stroke-width="1.5"/>
    <line x1="20" y1="12" x2="20" y2="33" stroke="#a35647" stroke-width="1.6" opacity=".7"/>
    <path d="M20 12c-3-6-8-4-6 0M20 12c3-6 8-4 6 0" fill="none" stroke="#a35647" stroke-width="1.5" stroke-linecap="round"/>
    <ellipse class="eye" cx="14.5" cy="24" rx="1.3" ry="1.5" fill="#292b22"/>
    <ellipse class="eye" cx="25.5" cy="24" rx="1.3" ry="1.5" fill="#292b22"/>
  </svg>`
};

let activeCardTips = {};
let greeterMsgIdx = 0;
function greeterLine(snap) {
  const pool = [
    snap.isReconciled ? 'Every rupee is balanced!' : 'Tap Reconcile to double-check!',
    snap.totalSavings > 0 ? `Saved ${formatInr(snap.totalSavings)} safely!` : 'Tap any card to say hi!',
    snap.spend.balance < 0 ? 'Careful — spending passed budget.' : 'Looking calm & organized today!',
    'Small coins grow big over time.'
  ];
  return pool[greeterMsgIdx % pool.length];
}

function spawnSparkle(el, text = '✦') {
  if (!el) return;
  const r = el.getBoundingClientRect();
  const s = document.createElement('span');
  s.className = 'sparkle-burst';
  s.textContent = text;
  s.style.left = `${r.left + r.width / 2}px`;
  s.style.top = `${r.top + 12}px`;
  document.body.appendChild(s);
  setTimeout(() => s.remove(), 760);
}

/* ---------- Minimal monoline icons for Home ---------- */
const HOME_ICONS = {
  leaf: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round"><path d="M11 20A7 7 0 0 1 9.8 6.1C15.5 5 17 4.48 19 2c1 2 2 4.18 2 8 0 5.5-4.78 10-10 10Z"/><path d="M2 21c0-3 1.85-5.36 5.08-6C9.5 14.52 12 13 13 12"/></svg>`,
  shield: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" style="width:13px;height:13px;stroke-width:1.8"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>`,
  jar: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round"><path d="M19 5c-1.5 0-2.8 1.4-3 2-3.5-1.5-11-.3-11 5 0 1.8 0 3 2 4.5V20h4v-2h3v2h4v-4c1-.5 1.7-1 2-2h2v-4h-2c0-1-.5-1.5-1-2V5Z"/><path d="M2 9v1c0 1.1.9 2 2 2h1"/></svg>`,
  wallet: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round"><path d="M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1"/><path d="M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4"/></svg>`,
  sprout: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round"><path d="M7 20h10"/><path d="M10 20c5.5-2.5.8-6.4 3-10"/><path d="M9.5 9.4c1.1.8 1.8 2.2 2.3 3.7-2 .4-3.5.4-4.8-.3-1.2-.6-2.3-1.9-3-4.2 2.8-.5 4.4 0 5.5.8z"/><path d="M14.1 6a7 7 0 0 0-1.1 4c1.9-.1 3.3-.6 4.3-1.4 1-1 1.6-2.3 1.7-4.6-2.7.1-4 1-4.9 2z"/></svg>`,
  inArrow: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="width:13px;height:13px"><path d="M17 7 7 17"/><path d="M17 17H7V7"/></svg>`,
  outArrow: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="width:13px;height:13px"><path d="M7 17 17 7"/><path d="M7 7h10v10"/></svg>`
};

/* ---------- Home Dashboard (Warm Minimal Sage Green — A -> B -> C -> D -> E -> F) ---------- */
function renderHome(snap) {
  const bank = state.bankAccounts.find((a) => a.isPrimary) || state.bankAccounts[0];
  const recent = [...state.transactions].sort((a, b) => b.timestamp - a.timestamp).slice(0, 8);
  const spendPct = snap.spend.inP > 0 ? Math.min(100, (snap.spend.outP / snap.spend.inP) * 100) : 0;
  const mGoal = snap.goals.find((g) => g.goal.linkedBucket === 'MOTHERS_SAVINGS');
  const myGoal = snap.goals.find((g) => g.goal.linkedBucket === 'MY_SAVINGS');

  return `
  <div class="stack">
    <div class="topbar" style="align-items:flex-start">
      <div style="flex:1;min-width:0">
        <h1>${state.prefs.profileName ? `Hello, ${esc(state.prefs.profileName)}` : 'RupeeLedger'}</h1>
        <p>${bank ? `${esc(bank.name)}${bank.accountSuffix ? '  •• ' + esc(bank.accountSuffix) : ''}  ·  Personal Ledger` : 'Calm Personal Finance'}</p>
        <div class="speech-bubble" id="greeter-bubble">${esc(greeterLine(snap))}</div>
      </div>
      <div style="display:flex;flex-direction:column;align-items:flex-end;gap:8px">
        <span class="pill ${snap.isReconciled ? 'pill-green' : 'pill-amber'}" style="cursor:pointer" data-nav="reconcile">
          <span class="mini-dot-row"><span class="status-dot ${snap.isReconciled ? '' : 'warn'}"></span>${snap.isReconciled ? 'Balanced' : 'Check'}</span>
        </span>
        <span class="buddy" id="greeter-buddy" title="Tap me!">${MASCOTS.greeter}</span>
      </div>
    </div>

    <!-- A. Total Account Balance -->
    <div class="card hero" data-card-fun="hero" data-tip="Actual bank balance = Opening + Credits − Debits">
      <div class="card-head">
        <span class="eyebrow">Total Account Balance</span>
        <button class="btn-link" data-nav="reconcile">Reconcile</button>
      </div>
      <div class="amount-hero">${formatInr(snap.totalBank, true)}</div>
      <p class="card-sub">Actual tracked bank funds  ·  Excludes rewards &amp; pending earnings</p>
      ${activeCardTips.hero ? `<div class="card-tip-pill">${esc(activeCardTips.hero)}</div>` : ''}
      <div class="sub-strip" id="act-alloc-unalloc">
        <span style="color:var(--muted)">Unallocated bank funds</span>
        <span style="font-weight:600;display:inline-flex;align-items:center;gap:6px">${formatInr(snap.unalloc.balance)} <span class="c-primary">⇄</span></span>
      </div>
      <div class="btn-row">
        <button class="btn btn-primary" style="flex:1" id="act-add-inc">+ Income</button>
        <button class="btn btn-outline" style="flex:1" id="act-add-exp"><span class="c-expense">↗</span> Expense</button>
      </div>
    </div>

    <!-- B. Total Gained & Total Spent -->
    <div class="grid-2">
      <div class="card gained" data-card-fun="gained" data-tip="${snap.totalGained > 0 ? `Net change: ${formatInr(snap.netChange, false, true)}` : 'Add income to watch this grow!'}">
        <div style="display:flex;align-items:center;gap:8px">
          <span class="badge-dot" style="background:color-mix(in srgb, var(--income) 14%, transparent);color:var(--income)">${HOME_ICONS.inArrow}</span>
          <span class="card-sub" style="font-weight:500">Total Gained</span>
        </div>
        <div class="amount-lg c-income" style="margin-top:14px">${formatInr(snap.totalGained)}</div>
        <div class="hint" style="margin-top:3px">Actual bank inflows</div>
        ${activeCardTips.gained ? `<div class="card-tip-pill">${esc(activeCardTips.gained)}</div>` : ''}
      </div>
      <div class="card spent" data-card-fun="spent" data-tip="${snap.totalGained > 0 ? `${Math.round((snap.totalSpent / snap.totalGained) * 100)}% of gained spent` : 'Tap Expense to record spending'}">
        <div style="display:flex;align-items:center;gap:8px">
          <span class="badge-dot" style="background:color-mix(in srgb, var(--expense) 13%, transparent);color:var(--expense)">${HOME_ICONS.outArrow}</span>
          <span class="card-sub" style="font-weight:500">Total Spent</span>
        </div>
        <div class="amount-lg c-expense" style="margin-top:14px">${formatInr(snap.totalSpent)}</div>
        <div class="hint" style="margin-top:3px">Actual expenses</div>
        ${activeCardTips.spent ? `<div class="card-tip-pill">${esc(activeCardTips.spent)}</div>` : ''}
      </div>
    </div>

    <!-- C. Mother's Savings (Soft Beige Protected Card) -->
    <div class="card mother" data-card-fun="mother" data-tip="Safely protected — never auto-spent!">
      <div class="card-head">
        <div class="card-title-group">
          <span class="buddy" data-hop="1">${MASCOTS.mother}</span>
          <div>
            <div style="display:flex;align-items:center;gap:6px"><span class="card-title">${esc(state.prefs.mothersLabel)}</span><span class="c-mother" style="display:inline-flex">${HOME_ICONS.shield}</span></div>
            <div class="card-sub">Protected savings  ·  Separate &amp; never pocket money</div>
          </div>
        </div>
        <button class="btn-link" style="color:var(--mother)" id="act-add-mother">+ Add</button>
      </div>
      <div class="amount-lg" style="margin-top:18px">${formatInr(snap.mothers.balance)}</div>
      <div class="stats-row">
        <div class="stat"><div class="lbl">Contributions</div><div class="val c-income">${formatInr(snap.mothers.inP)}</div></div>
        <div class="stat" style="text-align:right"><div class="lbl">Withdrawals</div><div class="val">${formatInr(snap.mothers.outP)}</div></div>
      </div>
      ${activeCardTips.mother ? `<div class="card-tip-pill">${esc(activeCardTips.mother)}</div>` : ''}
      ${mGoal ? `<hr class="divider"><div style="cursor:pointer" data-nav="goals"><div class="row-kv" style="font-size:12px"><span class="k">Goal  ·  ${esc(mGoal.goal.name)}</span><span class="v c-mother">${Math.round(mGoal.pct * 100)}%</span></div><div class="progress-track" data-prog-tip="${Math.round(mGoal.pct * 100)}% saved · ${formatInr(mGoal.remaining)} to go" style="margin-top:5px;background:color-mix(in srgb, var(--surface) 65%, transparent)"><div class="progress-fill" style="width:${(mGoal.pct * 100).toFixed(1)}%;background:var(--mother)"></div></div></div>` : ''}
    </div>

    <!-- D. My Savings (Pale Sage Green Protected Card) -->
    <div class="card savings" data-card-fun="savings" data-tip="Your independent savings stash is growing!">
      <div class="card-head">
        <div class="card-title-group">
          <span class="buddy" data-hop="1">${MASCOTS.savings}</span>
          <div>
            <div style="display:flex;align-items:center;gap:6px"><span class="card-title">${esc(state.prefs.mySavingsLabel)}</span><span class="c-primary" style="display:inline-flex">${HOME_ICONS.shield}</span></div>
            <div class="card-sub">Personal earnings  ·  Independent savings</div>
          </div>
        </div>
        <button class="btn-link" id="act-add-mysav">+ Add</button>
      </div>
      <div class="amount-lg" style="margin-top:18px">${formatInr(snap.mySav.balance)}</div>
      <div class="stats-row">
        <div class="stat"><div class="lbl">Contributions</div><div class="val c-income">${formatInr(snap.mySav.inP)}</div></div>
        <div class="stat" style="text-align:right"><div class="lbl">Withdrawals</div><div class="val">${formatInr(snap.mySav.outP)}</div></div>
      </div>
      ${activeCardTips.savings ? `<div class="card-tip-pill">${esc(activeCardTips.savings)}</div>` : ''}
      ${myGoal ? `<hr class="divider"><div style="cursor:pointer" data-nav="goals"><div class="row-kv" style="font-size:12px"><span class="k">Goal  ·  ${esc(myGoal.goal.name)}</span><span class="v c-primary">${Math.round(myGoal.pct * 100)}%</span></div><div class="progress-track" data-prog-tip="${Math.round(myGoal.pct * 100)}% saved · ${formatInr(myGoal.remaining)} to go" style="margin-top:5px;background:color-mix(in srgb, var(--surface) 65%, transparent)"><div class="progress-fill" style="width:${(myGoal.pct * 100).toFixed(1)}%;background:var(--primary)"></div></div></div>` : ''}
    </div>

    <!-- E. Available to Spend (Warm Ivory + Muted Olive, No Blue) -->
    <div class="card spending" data-card-fun="spend" data-tip="${snap.spend.balance < 0 ? 'Over budget — savings stay untouched!' : `${Math.round(100 - spendPct)}% of allocation still safe to spend!`}">
      <div class="card-head">
        <div class="card-title-group">
          <span class="buddy" data-hop="1">${MASCOTS.walletPal(snap.spend.balance >= 0)}</span>
          <div>
            <div class="card-title">Available to Spend</div>
            <div class="card-sub">Everyday spending allocation</div>
          </div>
        </div>
        <button class="btn-link" style="color:var(--blue)" id="act-add-spend">+ Allocate</button>
      </div>
      <div class="amount-lg ${snap.spend.balance < 0 ? 'c-expense' : 'c-blue'}" style="margin-top:16px">${formatInr(snap.spend.balance)}</div>
      <div class="progress-track" data-prog-tip="${Math.round(spendPct)}% used · ${formatInr(snap.spend.balance)} left"><div class="progress-fill" style="width:${spendPct.toFixed(1)}%;background:${snap.spend.balance < 0 ? 'var(--expense)' : 'var(--blue)'}"></div></div>
      ${activeCardTips.spend ? `<div class="card-tip-pill">${esc(activeCardTips.spend)}</div>` : ''}
      <div class="stats-row">
        <div class="stat"><div class="lbl">Allocated</div><div class="val">${formatInr(snap.spend.inP)}</div></div>
        <div class="stat" style="text-align:center"><div class="lbl">Spent</div><div class="val c-expense">${formatInr(snap.spend.outP)}</div></div>
        <div class="stat" style="text-align:right"><div class="lbl">Remaining</div><div class="val ${snap.spend.balance < 0 ? 'c-expense' : 'c-blue'}">${formatInr(snap.spend.balance)}</div></div>
      </div>
      ${snap.spend.balance < 0 ? `<div class="warn-box">Spending exceeded allocation. Protected savings were never touched automatically.</div>` : ''}
    </div>

    <!-- Micro-Earnings Shortcut (Minimal Linen Strip, Off-Bank) -->
    <div class="card linen clickable" data-nav="micro">
      <div class="card-head">
        <div class="card-title-group">
          <span class="buddy">${MASCOTS.sprout}</span>
          <div>
            <div style="display:flex;align-items:center;gap:8px"><span class="card-title">Micro-Earnings</span><span class="pill pill-neutral">Off-Bank</span></div>
            <div class="card-sub">Wallet ${formatInr(snap.micro.wallet)}  ·  Pending ${formatInr(snap.micro.pending)}  ·  Lifetime ${formatInr(snap.micro.lifetime)}</div>
          </div>
        </div>
        <span style="color:var(--muted);font-size:18px">›</span>
      </div>
    </div>

    <!-- Wallets & Gift Cards Shortcut (Soft Beige Strip, Off-Bank) -->
    <div class="card mother clickable" style="padding:16px 18px;border-radius:20px" data-nav="wallets">
      <div class="card-head">
        <div class="card-title-group">
          <span class="buddy">${MASCOTS.gift}</span>
          <div>
            <div style="display:flex;align-items:center;gap:8px"><span class="card-title">Wallets &amp; Gift Cards</span><span class="pill pill-neutral">Off-Bank</span></div>
            <div class="card-sub">${(() => { const ws = calculateWalletSnapshot(); return `Total ${formatInr(ws.totalEligible)}  ·  ${ws.activeWalletCount} wallet(s)  ·  ${ws.activeCardCount} card(s)${ws.expiringSoonCount ? `  ·  ${ws.expiringSoonCount} expiring` : ''}`; })()}</div>
          </div>
        </div>
        <span style="color:var(--muted);font-size:18px">›</span>
      </div>
    </div>

    <!-- F. Recent Transactions -->
    <div class="section-head">
      <h2>Recent Transactions</h2>
      <button class="btn-link" data-nav="transactions">See all</button>
    </div>
    <div class="card" style="padding:14px 18px">
      ${recent.length === 0 ? `<div class="empty"><div class="e-ico" style="color:var(--muted)">—</div><div class="e-title">No transactions yet</div><div class="e-sub">Tap Income or Expense above to record your first real entry.</div></div>`
        : recent.map(txRowHtml).join('')}
    </div>
  </div>`;
}

function txRowHtml(tx) {
  const isInc = tx.type === 'INCOME' || (tx.type === 'RECONCILIATION_ADJUSTMENT' && tx.isCredit);
  const isExp = tx.type === 'EXPENSE' || (tx.type === 'RECONCILIATION_ADJUSTMENT' && !tx.isCredit);
  const isPlat = tx.type === 'PLATFORM_TO_BANK_WITHDRAWAL';
  const cls = isInc ? 'c-income' : isExp ? 'c-expense' : 'c-neutral';
  const ico = tx.type === 'INCOME' ? '↓' : tx.type === 'EXPENSE' ? '↑' : isPlat ? '🎁' : '⇄';
  const amt = isInc ? formatInr(tx.amountPaise, false, true) : isExp ? '-' + formatInr(tx.amountPaise) : isPlat ? '→ ' + formatInr(tx.amountPaise) : formatInr(tx.amountPaise);
  const hint = (tx.fromBucket && tx.toBucket) ? `${bucketName(tx.fromBucket)} → ${bucketName(tx.toBucket)}`
    : tx.splits?.length ? `Split (${tx.splits.length} buckets)`
    : tx.type === 'INCOME' ? bucketName(tx.toBucket || 'UNALLOCATED')
    : tx.type === 'EXPENSE' ? bucketName(tx.fromBucket || 'AVAILABLE_TO_SPEND')
    : tx.type.replaceAll('_', ' ');
  return `<div class="tx-row" data-tx="${tx.id}">
    <div class="tx-ico" style="background:color-mix(in srgb, currentColor 12%, transparent)" >
      <span class="${cls}">${ico}</span>
    </div>
    <div class="tx-body">
      <div class="tx-title">${esc(tx.title)}</div>
      <div class="tx-meta">${esc(tx.category)} • ${fmtDateTime(tx.timestamp)} • ${esc(hint)}</div>
    </div>
    <div class="tx-amt ${cls}">${amt}</div>
  </div>`;
}

/* ---------- Transactions Screen ---------- */
function renderTransactions() {
  const now = new Date();
  const todayStr = dayKey(now.getTime());
  const weekStart = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 6).getTime();
  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1).getTime();

  const filtered = [...state.transactions]
    .sort((a, b) => b.timestamp - a.timestamp)
    .filter((tx) => {
      const q = txFilter.q.trim().toLowerCase();
      if (q && ![tx.title, tx.category, tx.sourceOrMerchant, tx.notes, tx.referenceId].some((s) => (s || '').toLowerCase().includes(q))) return false;
      if (txFilter.type !== 'ALL' && tx.type !== txFilter.type) return false;
      if (txFilter.range === 'DAILY' && dayKey(tx.timestamp) !== todayStr) return false;
      if (txFilter.range === 'WEEKLY' && tx.timestamp < weekStart) return false;
      if (txFilter.range === 'MONTHLY' && tx.timestamp < monthStart) return false;
      return true;
    });

  return `<div class="stack">
    <div class="topbar">
      <div><h1>Transactions</h1><p>${filtered.length} recorded entr${filtered.length === 1 ? 'y' : 'ies'}</p></div>
      <div style="display:flex;gap:8px">
        <button class="btn btn-outline" id="act-transfer">⇄ Transfer</button>
        <button class="btn btn-primary" id="act-add-exp">+ Add</button>
      </div>
    </div>
    <div class="field"><input id="tx-q" placeholder="Search name, source, category, ref..." value="${esc(txFilter.q)}"></div>
    <div class="chips">
      ${['ALL', 'DAILY', 'WEEKLY', 'MONTHLY'].map((r) => `<button class="chip ${txFilter.range === r ? 'active' : ''}" data-range="${r}">${r === 'ALL' ? 'All Time' : r[0] + r.slice(1).toLowerCase()}</button>`).join('')}
    </div>
    <div class="chips">
      ${['ALL', 'INCOME', 'EXPENSE', 'SAVINGS_CONTRIBUTION', 'SAVINGS_WITHDRAWAL', 'INTERNAL_TRANSFER', 'PLATFORM_TO_BANK_WITHDRAWAL', 'RECONCILIATION_ADJUSTMENT']
        .map((t) => `<button class="chip ${txFilter.type === t ? 'active' : ''}" data-type="${t}">${t === 'ALL' ? 'All Types' : t.replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase())}</button>`).join('')}
    </div>
    <div class="card">
      ${filtered.length === 0 ? `<div class="empty"><div class="e-ico">🧾</div><div class="e-title">No matching transactions</div><div class="e-sub">Adjust filters or add a transaction.</div></div>`
        : filtered.map(txRowHtml).join('')}
    </div>
  </div>`;
}

/* ---------- Micro-Earnings Screen ---------- */
function renderMicro(snap) {
  const m = snap.micro;
  const now = new Date();
  const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 29);
  const startKey = dayKey(start.getTime());
  let running = 0; const dMap = {};
  for (const e of state.microEntries) {
    if (e.kind === 'CASH' && e.status !== 'PENDING') {
      const k = dayKey(e.timestamp);
      if (k < startKey) running += (e.amountPaise || 0);
      else dMap[k] = (dMap[k] || 0) + (e.amountPaise || 0);
    }
  }
  const pts = [];
  for (let i = 0; i < 30; i++) {
    const dt = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i);
    running += (dMap[dayKey(dt.getTime())] || 0);
    pts.push({ label: dt.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }), value: running });
  }
  const colors = ['#68735c', '#4c6b4e', '#9a8b6b', '#a35647'];
  const srcMap = Object.fromEntries(state.microSources.map((s) => [s.id, s]));

  return `<div class="stack">
    <div class="topbar">
      <div><h1>Micro-Earnings</h1><p>Separate off-bank tracker (₹5, ₹10, ₹20, points, gift cards)</p></div>
      <div style="display:flex;gap:8px">
        <button class="btn btn-outline" id="act-add-src">+ Source</button>
        <button class="btn btn-primary" id="act-add-me">+ Log</button>
      </div>
    </div>
    <div class="card">
      <div class="card-head"><span class="card-sub">Lifetime Micro-Earnings</span><span class="pill pill-blue">Not in bank</span></div>
      <div class="amount-hero c-income">${formatInr(m.lifetime)}</div>
      <div class="stats-row">
        <div class="stat"><div class="lbl">Received</div><div class="val">${formatInr(m.received)}</div></div>
        <div class="stat"><div class="lbl">Pending</div><div class="val c-amber">${formatInr(m.pending)}</div></div>
        <div class="stat"><div class="lbl">In Wallets</div><div class="val">${formatInr(m.wallet)}</div></div>
      </div>
      <hr class="divider">
      <div class="stats-row">
        <div class="stat"><div class="lbl">Reward Points</div><div class="val">${m.points} pts</div></div>
        <div class="stat"><div class="lbl">Gift Cards</div><div class="val">${formatInr(m.giftCard)}</div></div>
        <div class="stat"><div class="lbl">To Bank</div><div class="val">${formatInr(m.withdrawn)}</div></div>
      </div>
    </div>
    <div class="grid-3">
      <div class="card"><div class="card-sub">Today</div><div class="amount-md" style="margin-top:4px">${formatInr(m.todayCash)}</div></div>
      <div class="card"><div class="card-sub">7 Days</div><div class="amount-md" style="margin-top:4px">${formatInr(m.weekCash)}</div></div>
      <div class="card"><div class="card-sub">This Month</div><div class="amount-md" style="margin-top:4px">${formatInr(m.monthCash)}</div></div>
    </div>
    <div class="card"><div class="card-title" style="margin-bottom:8px">Cumulative Accumulation (30 Days)</div>${renderLineChart(pts, '#4c6b4e')}</div>
    <div class="card"><div class="card-title" style="margin-bottom:10px">Breakdown by Platform</div>${renderDonut(m.sources.map((s, i) => ({ label: s.source.name, value: s.lifetimeCash, color: colors[i % colors.length] })), 'Lifetime', formatInr(m.lifetime))}</div>
    <div class="section-head"><h2>Platforms &amp; Sources</h2><button class="btn-link" id="act-add-src2">+ Add</button></div>
    ${m.sources.length === 0 ? `<div class="card"><div class="empty"><div class="e-ico">🪙</div><div class="e-title">No earning sources added</div><div class="e-sub">Add survey apps, cashback wallets, or reward platforms.</div></div></div>`
      : m.sources.map((s) => `<div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">${esc(s.source.name)}</div>
            <div class="card-sub">Wallet: ${formatInr(s.wallet)} • Pending: ${formatInr(s.pendingCash)}${s.points ? ` • ${s.points} pts` : ''}${s.giftCard ? ` • Gift cards: ${formatInr(s.giftCard)}` : ''}</div>
          </div>
          <button class="btn-link c-expense" data-del-src="${s.source.id}">Remove</button>
        </div>
        ${s.wallet > 0 ? `<div class="btn-row"><button class="btn btn-outline btn-full" data-withdraw-src="${s.source.id}">🏦 Withdraw to Bank (Transfer)</button></div>` : ''}
      </div>`).join('')}
    <div class="section-head"><h2>Recent Entries</h2></div>
    <div class="card">
      ${state.microEntries.length === 0 ? `<div class="empty"><div class="e-ico">🎁</div><div class="e-title">No micro-earnings logged yet</div><div class="e-sub">Log even ₹5 or ₹10 irregular earnings — you can create the source in the same step.</div><div style="margin-top:12px"><button class="btn btn-primary" id="act-add-me2">+ Log First Micro-Earning</button></div></div>`
        : [...state.microEntries].sort((a, b) => b.timestamp - a.timestamp).map((e) => `
          <div class="tx-row">
            <div class="tx-body">
              <div class="tx-title">${esc(e.title)}</div>
              <div class="tx-meta">${esc(srcMap[e.sourceId]?.name || 'Source')} • ${e.status} • ${fmtDate(e.timestamp)}</div>
            </div>
            <div style="display:flex;align-items:center;gap:6px">
              <span class="tx-amt ${e.status === 'PENDING' ? 'c-amber' : 'c-income'}">${e.kind === 'REWARD_POINTS' ? `${e.points} pts` : formatInr(e.amountPaise)}</span>
              ${e.status === 'PENDING' ? `<button class="btn-link" data-mark-rec="${e.id}">✓</button>` : ''}
              ${e.kind === 'CASH' && e.status === 'RECEIVED' ? `<button class="btn-link c-blue" data-redeem-gc="${e.id}" title="Redeem as gift card">🎁</button>` : ''}
              <button class="btn-link c-expense" data-del-me="${e.id}">🗑</button>
            </div>
          </div>`).join('')}
    </div>
  </div>`;
}

/* ---------- Analytics ---------- */
function renderAnalytics(snap) {
  const bankSeries = buildDailySeries(30, (tx) => tx.type === 'INCOME' || tx.type === 'PLATFORM_TO_BANK_WITHDRAWAL' ? tx.amountPaise : tx.type === 'EXPENSE' ? -tx.amountPaise : tx.type === 'RECONCILIATION_ADJUSTMENT' ? (tx.isCredit ? tx.amountPaise : -tx.amountPaise) : 0);
  const offset = snap.totalOpening;
  const bankSeriesAdj = bankSeries.map((p) => ({ ...p, value: p.value + offset }));
  const bucketSeries = (bId) => buildDailySeries(30, (tx) => {
    const a = tx.amountPaise || 0;
    if (tx.type === 'INCOME' || tx.type === 'PLATFORM_TO_BANK_WITHDRAWAL') {
      if (tx.splits?.length) {
        let al = 0, got = 0;
        for (const s of tx.splits) {
          const t = Math.min(s.amountPaise || 0, Math.max(0, a - al));
          if (s.bucket === bId) got += t; al += t;
        }
        return bId === 'UNALLOCATED' ? got + (a - al) : got;
      }
      return (tx.toBucket || 'UNALLOCATED') === bId ? a : 0;
    }
    if (tx.type === 'EXPENSE') return (tx.fromBucket || 'AVAILABLE_TO_SPEND') === bId ? -a : 0;
    if (['INTERNAL_TRANSFER', 'SAVINGS_CONTRIBUTION', 'SAVINGS_WITHDRAWAL'].includes(tx.type)) {
      return (tx.toBucket === bId ? a : 0) - (tx.fromBucket === bId ? a : 0);
    }
    return 0;
  });

  const makeBars = (items) => {
    const now = new Date(); const start = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 13);
    const map = {};
    for (const [ts, amt] of items) map[dayKey(ts)] = (map[dayKey(ts)] || 0) + amt;
    const out = [];
    for (let i = 0; i < 14; i++) {
      const dt = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i);
      out.push({ label: `${dt.getDate()}/${dt.getMonth() + 1}`, value: map[dayKey(dt.getTime())] || 0 });
    }
    return out;
  };
  const palette = ['#68735c', '#4c6b4e', '#9a8b6b', '#a35647', '#7e8a70', '#b5a992'];

  let body = '';
  if (analyticsTab === 'overview') {
    body = `
      <div class="card">
        <div class="card-title" style="margin-bottom:8px">Overall Financial Snapshot</div>
        <div class="row-kv"><span class="k">Actual Bank Balance</span><span class="v c-primary">${formatInr(snap.totalBank)}</span></div>
        <div class="row-kv"><span class="k">Total Income (Bank)</span><span class="v c-income">${formatInr(snap.totalGained)}</span></div>
        <div class="row-kv"><span class="k">Total Expenses</span><span class="v c-expense">${formatInr(snap.totalSpent)}</span></div>
        <div class="row-kv"><span class="k">Net Financial Change</span><span class="v">${formatInr(snap.netChange, false, true)}</span></div>
        <hr class="divider">
        <div class="row-kv"><span class="k">${esc(state.prefs.mothersLabel)}</span><span class="v">${formatInr(snap.mothers.balance)}</span></div>
        <div class="row-kv"><span class="k">${esc(state.prefs.mySavingsLabel)}</span><span class="v">${formatInr(snap.mySav.balance)}</span></div>
        <div class="row-kv"><span class="k">Total Savings</span><span class="v c-income">${formatInr(snap.totalSavings)}</span></div>
        <div class="row-kv"><span class="k">Available to Spend</span><span class="v c-blue">${formatInr(snap.spend.balance)}</span></div>
        <div class="row-kv"><span class="k">Unallocated Bank Funds</span><span class="v">${formatInr(snap.unalloc.balance)}</span></div>
        <hr class="divider">
        <div class="row-kv"><span class="k">Off-Bank Platform Wallets</span><span class="v">${formatInr(snap.micro.wallet)}</span></div>
        <div class="row-kv"><span class="k">Pending Micro-Rewards</span><span class="v c-amber">${formatInr(snap.micro.pending)}</span></div>
      </div>
      <div class="card"><div class="card-title" style="margin-bottom:8px">Bank Balance Trend (30 Days)</div>${renderLineChart(bankSeriesAdj, '#68735c')}</div>
      <div class="card"><div class="card-title" style="margin-bottom:10px">Where Your Bank Money Sits</div>${renderDonut([
        { label: state.prefs.mothersLabel, value: Math.max(0, snap.mothers.balance), color: '#9a8b6b' },
        { label: state.prefs.mySavingsLabel, value: Math.max(0, snap.mySav.balance), color: '#4c6b4e' },
        { label: 'Available to Spend', value: Math.max(0, snap.spend.balance), color: '#68735c' },
        { label: 'Unallocated', value: Math.max(0, snap.unalloc.balance), color: '#b5a992' }
      ], 'Bank', formatInr(snap.totalBank))}</div>`;
  } else if (analyticsTab === 'income') {
    const inc = state.transactions.filter((t) => t.type === 'INCOME');
    const byS = {};
    inc.forEach((t) => { const k = t.sourceOrMerchant || t.category; byS[k] = (byS[k] || 0) + t.amountPaise; });
    body = `<div class="card"><div class="card-sub">Total Income</div><div class="amount-lg c-income" style="margin:4px 0 12px">${formatInr(snap.totalGained)}</div>${renderBarChart(makeBars(inc.map((t) => [t.timestamp, t.amountPaise])), '#4c6b4e', 'inc_bars')}</div>
      <div class="card"><div class="card-title" style="margin-bottom:10px">Income by Source</div>${renderDonut(Object.entries(byS).map(([k, v], i) => ({ label: k, value: v, color: palette[i % palette.length] })), 'Income', formatInr(snap.totalGained))}</div>`;
  } else if (analyticsTab === 'expenses') {
    const exp = state.transactions.filter((t) => t.type === 'EXPENSE');
    const byC = {};
    exp.forEach((t) => { byC[t.category] = (byC[t.category] || 0) + t.amountPaise; });
    body = `<div class="card"><div class="card-sub">Total Expenses</div><div class="amount-lg c-expense" style="margin:4px 0 12px">${formatInr(snap.totalSpent)}</div>${renderBarChart(makeBars(exp.map((t) => [t.timestamp, t.amountPaise])), '#a35647', 'exp_bars')}</div>
      <div class="card"><div class="card-title" style="margin-bottom:10px">Spending by Category</div>${renderDonut(Object.entries(byC).map(([k, v], i) => ({ label: k, value: v, color: palette[i % palette.length] })), 'Spent', formatInr(snap.totalSpent))}</div>`;
  } else if (analyticsTab === 'savings') {
    body = `<div class="card"><div class="card-title" style="margin-bottom:8px">${esc(state.prefs.mothersLabel)} Growth (30 Days)</div>${renderLineChart(bucketSeries('MOTHERS_SAVINGS'), '#9a8b6b')}</div>
      <div class="card"><div class="card-title" style="margin-bottom:8px">${esc(state.prefs.mySavingsLabel)} Growth (30 Days)</div>${renderLineChart(bucketSeries('MY_SAVINGS'), '#68735c')}</div>`;
  } else if (analyticsTab === 'micro') {
    const bars = makeBars(state.microEntries.filter((e) => e.kind === 'CASH' && e.status !== 'PENDING').map((e) => [e.timestamp, e.amountPaise]));
    body = `<div class="card"><div class="card-title" style="margin-bottom:6px">Micro-Earnings Activity (14 Days)</div><div class="card-sub" style="margin-bottom:10px">Received: ${formatInr(snap.micro.received)} • Pending: ${formatInr(snap.micro.pending)}</div>${renderBarChart(bars, '#4c6b4e', 'micro_bars')}</div>
      <div class="card"><div class="card-title" style="margin-bottom:10px">Platform Breakdown</div>${renderDonut(snap.micro.sources.map((s, i) => ({ label: s.source.name, value: s.lifetimeCash, color: palette[i % palette.length] })), 'Lifetime', formatInr(snap.micro.lifetime))}</div>`;
  }

  return `<div class="stack">
    <div class="topbar"><div><h1>Analytics</h1><p>Strictly from your actual recorded history (no fake projections)</p></div></div>
    <div class="chips">
      ${['overview', 'income', 'expenses', 'savings', 'micro'].map((t) => `<button class="chip ${analyticsTab === t ? 'active' : ''}" data-atab="${t}">${t === 'micro' ? 'Micro-Earnings' : t[0].toUpperCase() + t.slice(1)}</button>`).join('')}
    </div>
    ${body}
  </div>`;
}

/* ---------- Reconciliation ---------- */
function renderReconcile(snap) {
  const b = snap.bankBalances[0];
  const sum = snap.mothers.balance + snap.mySav.balance + snap.spend.balance + snap.unalloc.balance;
  return `<div class="stack">
    <div class="topbar"><div><h1>Bank Reconciliation</h1><p>See exactly where every rupee is recorded</p></div></div>
    <div class="card">
      <div class="card-title" style="margin-bottom:8px">${snap.isReconciled ? '✅ Every rupee is accounted for' : '⚠️ Ledger mismatch'}</div>
      <div class="row-kv"><span class="k">${esc(state.prefs.mothersLabel)}</span><span class="v">${formatInr(snap.mothers.balance, true)}</span></div>
      <div class="row-kv"><span class="k">${esc(state.prefs.mySavingsLabel)}</span><span class="v">${formatInr(snap.mySav.balance, true)}</span></div>
      <div class="row-kv"><span class="k">Available to Spend</span><span class="v">${formatInr(snap.spend.balance, true)}</span></div>
      <div class="row-kv"><span class="k">Unallocated Bank Funds</span><span class="v">${formatInr(snap.unalloc.balance, true)}</span></div>
      <hr class="divider">
      <div class="row-kv"><span class="k"><strong>Sum of Allocations</strong></span><span class="v">${formatInr(sum, true)}</span></div>
      <div class="row-kv"><span class="k"><strong>Actual Tracked Bank Funds</strong></span><span class="v c-primary">${formatInr(snap.totalBank, true)}</span></div>
      <hr class="divider">
      <div class="card-sub" style="margin-bottom:6px">Off-Bank Funds (kept separate from bank balance)</div>
      <div class="row-kv"><span class="k">Platform Wallets</span><span class="v">${formatInr(snap.micro.wallet, true)}</span></div>
      <div class="row-kv"><span class="k">Pending Rewards</span><span class="v c-amber">${formatInr(snap.micro.pending, true)}</span></div>
      <div class="row-kv"><span class="k">Gift Cards Redeemed</span><span class="v">${formatInr(snap.micro.giftCard, true)}</span></div>
      <div class="row-kv"><span class="k">Reward Points</span><span class="v">${snap.micro.points} pts</span></div>
    </div>
    ${b ? `<div class="card">
      <div class="card-title" style="margin-bottom:6px">Verify Against Real ${esc(b.account.name)} Balance</div>
      <p class="card-sub" style="margin-bottom:10px">Recorded: <strong>${formatInr(b.balance, true)}</strong>. Enter your real bank app balance below.</p>
      <div class="field"><label>Actual ${esc(b.account.name)} Balance (₹)</label><input id="rec-amt" inputmode="decimal" placeholder="0.00"></div>
      <div class="field"><label>Note (optional)</label><input id="rec-note" placeholder="e.g. Monthly check"></div>
      <div id="rec-diff" class="hint" style="margin-bottom:8px"></div>
      <button class="btn btn-primary btn-full" id="rec-go">Reconcile with Explicit Adjustment</button>
    </div>` : ''}
  </div>`;
}

/* ---------- Goals ---------- */
function renderGoals(snap) {
  return `<div class="stack">
    <div class="topbar">
      <div><h1>Savings Goals</h1><p>Optional targets linked to your protected savings</p></div>
      <button class="btn btn-primary" id="act-add-goal">+ Goal</button>
    </div>
    ${snap.goals.length === 0 ? `<div class="card"><div class="empty"><div class="e-ico">🎯</div><div class="e-title">No goals yet</div><div class="e-sub">Goals track progress against real savings without creating money.</div></div></div>`
      : snap.goals.map((gp) => `<div class="card">
        <div class="card-head">
          <div><div class="card-title">${esc(gp.goal.name)}</div><div class="card-sub">Linked to ${esc(bucketName(gp.goal.linkedBucket))}</div></div>
          <button class="btn-link c-expense" data-del-goal="${gp.goal.id}">Delete</button>
        </div>
        <div class="progress-track"><div class="progress-fill" style="width:${(gp.pct * 100).toFixed(1)}%;background:var(--primary)"></div></div>
        <div class="row-kv" style="margin-top:6px"><span class="k">Saved: ${formatInr(gp.saved)}</span><span class="v">${Math.round(gp.pct * 100)}% • ${formatInr(gp.remaining)} left</span></div>
      </div>`).join('')}
  </div>`;
}

/* ---------- Allocation Rules ---------- */
function renderRules() {
  return `<div class="stack">
    <div class="topbar">
      <div><h1>Allocation Rules</h1><p>Optional source-based rules for incoming money</p></div>
      <button class="btn btn-primary" id="act-add-rule">+ Rule</button>
    </div>
    ${state.allocationRules.length === 0 ? `<div class="card"><div class="empty"><div class="e-ico">🎛️</div><div class="e-title">No rules yet</div><div class="e-sub">Create optional rules (e.g., "mother" → 100% Mother's Savings).</div></div></div>`
      : state.allocationRules.map((r) => `<div class="card">
        <div class="card-head">
          <div>
            <div class="card-title">${esc(r.name)}</div>
            <div class="card-sub">Keywords: ${esc(r.sourceKeyword)} • ${r.splits.map((s) => `${s.mode === 'PERCENTAGE' ? s.value + '%' : formatInr(s.value)} → ${bucketName(s.bucket)}`).join(', ')}</div>
          </div>
          <button class="btn-link c-expense" data-del-rule="${r.id}">Delete</button>
        </div>
      </div>`).join('')}
  </div>`;
}

/* ---------- Settings ---------- */
function renderSettings() {
  return `<div class="stack">
    <div class="topbar"><div><h1>Settings</h1><p>Preferences, backup/restore &amp; Android APK</p></div></div>
    <div class="card">
      <div class="card-title" style="margin-bottom:8px">Finance Tools</div>
      <div style="display:flex;flex-wrap:wrap;gap:8px">
        <button class="btn btn-outline" data-nav="reconcile">⚖️ Bank Reconciliation</button>
        <button class="btn btn-outline" data-nav="goals">🎯 Savings Goals</button>
        <button class="btn btn-outline" data-nav="rules">🎛️ Allocation Rules</button>
        <button class="btn btn-outline" data-nav="micro">🪙 Micro-Earnings</button>
        <button class="btn btn-outline" data-nav="wallets">👛 Wallets &amp; Gift Cards</button>
      </div>
    </div>
    <div class="card">
      <div class="card-title" style="margin-bottom:8px">Theme</div>
      <div class="chips">
        ${['system', 'light', 'dark'].map((t) => `<button class="chip ${state.prefs.theme === t ? 'active' : ''}" data-theme-set="${t}">${t[0].toUpperCase() + t.slice(1)}</button>`).join('')}
      </div>
    </div>
    <div class="card">
      <div class="card-title" style="margin-bottom:6px">Android App (Automatic Detection)</div>
      <p class="card-sub" style="margin-bottom:10px">Web browsers cannot run Android's <code>NotificationListenerService</code>. Install the native Android APK on your phone for automatic SBI/UPI alert detection &amp; fingerprint lock.</p>
      <a class="btn btn-primary" href="../app/build/outputs/apk/debug/app-debug.apk" download style="text-decoration:none">📱 Download Android APK (17.8 MB)</a>
    </div>
    <div class="card">
      <div class="card-title" style="margin-bottom:6px">Backup, Restore &amp; Sync Between Laptop &amp; Phone</div>
      <p class="card-sub" style="margin-bottom:10px">Uses the exact same JSON format as the Android app so you can export from one device and restore on the other.</p>
      <div style="display:flex;flex-wrap:wrap;gap:8px">
        <button class="btn btn-outline" id="exp-csv">Export CSV</button>
        <button class="btn btn-outline" id="exp-json">Create JSON Backup</button>
        <label class="btn btn-outline" style="cursor:pointer">Restore JSON Backup<input type="file" id="imp-json" accept="application/json,.json" hidden></label>
      </div>
    </div>
    <div class="card">
      <div class="card-title" style="margin-bottom:6px">Bank Accounts</div>
      ${state.bankAccounts.map((a) => `<div class="row-kv"><span class="k">${esc(a.name)}${a.accountSuffix ? ' ••' + esc(a.accountSuffix) : ''}</span><span class="v">Opening: ${formatInr(a.openingBalancePaise)}</span></div>`).join('')}
    </div>
  </div>`;
}

/* ---------- Modal Dialogs ---------- */
function openTxModal(defaultType = 'EXPENSE', existing = null) {
  const type = existing ? existing.type : defaultType;
  const cats = type === 'INCOME' ? INCOME_CATS : EXPENSE_CATS;
  openModal(`
    <h3>${existing ? 'Edit Transaction' : 'Add Transaction'}</h3>
    ${!existing ? `<div class="chips" style="margin-bottom:10px">
      <button class="chip ${type === 'EXPENSE' ? 'active' : ''}" id="mt-exp">Expense</button>
      <button class="chip ${type === 'INCOME' ? 'active' : ''}" id="mt-inc">Income</button>
    </div>` : ''}
    <div class="field"><label>Amount (₹)</label><input id="mt-amt" inputmode="decimal" value="${existing ? toPlainRupees(existing.amountPaise) : ''}" placeholder="0.00"></div>
    <div class="field"><label>${type === 'INCOME' ? 'Description / Sender' : 'Description / Merchant'}</label><input id="mt-title" value="${esc(existing?.title || '')}"></div>
    <div class="field"><label>Source / Sender (optional)</label><input id="mt-src" value="${esc(existing?.sourceOrMerchant || '')}"></div>
    <div class="field"><label>Category</label><select id="mt-cat">${cats.map((c) => `<option ${existing?.category === c ? 'selected' : ''}>${c}</option>`).join('')}</select></div>
    ${type === 'INCOME'
      ? `<div class="field"><label>Allocate To</label><select id="mt-to">${BUCKETS.map((b) => `<option value="${b.id}" ${(existing?.toBucket || 'UNALLOCATED') === b.id ? 'selected' : ''}>${esc(b.label())}</option>`).join('')}</select></div>`
      : `<div class="field"><label>Deduct From (savings are protected)</label><select id="mt-from">
          <option value="AVAILABLE_TO_SPEND" selected>Available to Spend</option>
          <option value="UNALLOCATED">Unallocated Bank Funds</option>
        </select></div>`}
    <div class="field"><label>Notes (optional)</label><input id="mt-notes" value="${esc(existing?.notes || '')}"></div>
    <div id="mt-err" class="err"></div>
    <div class="modal-actions">
      <button class="btn btn-outline" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" id="mt-save">${existing ? 'Update' : 'Save'}</button>
    </div>`);

  if (!existing) {
    document.getElementById('mt-exp').onclick = () => openTxModal('EXPENSE');
    document.getElementById('mt-inc').onclick = () => openTxModal('INCOME');
  }
  document.getElementById('mt-save').onclick = () => {
    const amt = parseRupeesToPaise(document.getElementById('mt-amt').value);
    const title = document.getElementById('mt-title').value.trim();
    if (!amt || amt <= 0) { document.getElementById('mt-err').textContent = 'Enter a valid positive amount.'; return; }
    if (!title) { document.getElementById('mt-err').textContent = 'Enter a short description.'; return; }
    const src = document.getElementById('mt-src').value.trim();
    const cat = document.getElementById('mt-cat').value;
    const notes = document.getElementById('mt-notes').value.trim();
    const accId = state.bankAccounts[0]?.id || null;
    let splits = [];
    let toBucket = null;
    let fromBucket = null;
    if (type === 'INCOME') {
      const rule = findMatchingRule(`${src} ${title}`);
      if (rule) splits = computeRuleSplits(amt, rule);
      toBucket = splits.length ? null : document.getElementById('mt-to').value;
    } else {
      fromBucket = document.getElementById('mt-from').value;
    }
    if (existing) {
      Object.assign(existing, { title, amountPaise: amt, category: cat, sourceOrMerchant: src, notes, toBucket: type === 'INCOME' ? toBucket : existing.toBucket, fromBucket: type === 'EXPENSE' ? fromBucket : existing.fromBucket, splits: type === 'INCOME' ? splits : existing.splits });
      toast('Transaction updated');
    } else {
      state.transactions.push({ id: genId(), title, amountPaise: amt, timestamp: Date.now(), type, category: cat, sourceOrMerchant: src, accountId: accId, fromBucket, toBucket, splits, isCredit: type === 'INCOME', detectionMethod: 'MANUAL', notes });
      toast(`${type === 'INCOME' ? 'Income' : 'Expense'} recorded`);
    }
    saveState(); closeModal(); render();
  };
}

function openTransferModal(defFrom = 'UNALLOCATED', defTo = 'MY_SAVINGS') {
  const snap = calculateSnapshot();
  const bal = (id) => ({ MOTHERS_SAVINGS: snap.mothers.balance, MY_SAVINGS: snap.mySav.balance, AVAILABLE_TO_SPEND: snap.spend.balance, UNALLOCATED: snap.unalloc.balance }[id] || 0);
  openModal(`
    <h3>Allocate / Transfer Money</h3>
    <p class="hint" style="margin-bottom:10px">Internal transfers never change your bank balance, Total Gained, or Total Spent.</p>
    <div class="field"><label>From</label><select id="tr-from">${BUCKETS.map((b) => `<option value="${b.id}" ${b.id === defFrom ? 'selected' : ''}>${esc(b.label())} (${formatInr(bal(b.id))})</option>`).join('')}</select></div>
    <div class="field"><label>To</label><select id="tr-to">${BUCKETS.map((b) => `<option value="${b.id}" ${b.id === defTo ? 'selected' : ''}>${esc(b.label())}</option>`).join('')}</select></div>
    <div class="field"><label>Amount (₹)</label><input id="tr-amt" inputmode="decimal" placeholder="0.00"></div>
    <div class="field"><label>Note (optional)</label><input id="tr-note"></div>
    <div id="tr-err" class="err"></div>
    <div class="modal-actions">
      <button class="btn btn-outline" onclick="closeModal()">Cancel</button>
      <button class="btn btn-primary" id="tr-go">Transfer</button>
    </div>`);
  document.getElementById('tr-go').onclick = () => {
    const f = document.getElementById('tr-from').value;
    const t = document.getElementById('tr-to').value;
    const amt = parseRupeesToPaise(document.getElementById('tr-amt').value);
    if (f === t) { document.getElementById('tr-err').textContent = 'Choose two different categories.'; return; }
    if (!amt || amt <= 0) { document.getElementById('tr-err').textContent = 'Enter a valid amount.'; return; }
    if (amt > bal(f)) { document.getElementById('tr-err').textContent = `Not enough balance in ${bucketName(f)}.`; return; }
    const fProt = BUCKETS.find((x) => x.id === f)?.protected;
    const tProt = BUCKETS.find((x) => x.id === t)?.protected;
    if (fProt && !tProt && !confirm(`Move ${formatInr(amt)} out of protected savings (${bucketName(f)}) into ${bucketName(t)}?`)) return;
    const type = fProt && !tProt ? 'SAVINGS_WITHDRAWAL' : !fProt && tProt ? 'SAVINGS_CONTRIBUTION' : 'INTERNAL_TRANSFER';
    state.transactions.push({ id: genId(), title: `${bucketName(f)} → ${bucketName(t)}`, amountPaise: amt, timestamp: Date.now(), type, category: type.replaceAll('_', ' '), sourceOrMerchant: `${bucketName(f)} to ${bucketName(t)}`, accountId: state.bankAccounts[0]?.id || null, fromBucket: f, toBucket: t, detectionMethod: 'MANUAL', notes: document.getElementById('tr-note').value.trim() });
    saveState(); closeModal(); toast('Transfer recorded'); render();
  };
}

function openTxDetail(tx) {
  openModal(`
    <h3>${esc(tx.title)}</h3>
    <div class="amount-lg" style="margin-bottom:10px">${formatInr(tx.amountPaise, true)}</div>
    <div class="row-kv"><span class="k">Type</span><span class="v">${esc(tx.type.replaceAll('_', ' '))}</span></div>
    <div class="row-kv"><span class="k">Date</span><span class="v">${fmtDateTime(tx.timestamp)}</span></div>
    <div class="row-kv"><span class="k">Category</span><span class="v">${esc(tx.category)}</span></div>
    ${tx.fromBucket ? `<div class="row-kv"><span class="k">From</span><span class="v">${esc(bucketName(tx.fromBucket))}</span></div>` : ''}
    ${tx.toBucket ? `<div class="row-kv"><span class="k">To</span><span class="v">${esc(bucketName(tx.toBucket))}</span></div>` : ''}
    ${tx.notes ? `<div class="row-kv"><span class="k">Notes</span><span class="v">${esc(tx.notes)}</span></div>` : ''}
    <div class="modal-actions">
      <button class="btn btn-outline" onclick="closeModal()">Close</button>
      ${tx.type === 'INCOME' || tx.type === 'EXPENSE' ? `<button class="btn btn-outline" id="td-edit">Edit</button>` : ''}
      <button class="btn btn-danger" id="td-del">Delete</button>
    </div>`);
  const ed = document.getElementById('td-edit');
  if (ed) ed.onclick = () => openTxModal(tx.type, tx);
  document.getElementById('td-del').onclick = () => {
    if (!confirm(`Delete "${tx.title}"? All balances will recalculate immediately.`)) return;
    state.transactions = state.transactions.filter((x) => x.id !== tx.id);
    saveState(); closeModal(); toast('Transaction deleted'); render();
  };
}

function bindInteractiveBars() {
  document.querySelectorAll('[data-bar-chart]').forEach((col) => {
    col.addEventListener('click', () => {
      const id = col.dataset.barChart;
      const idx = Number(col.dataset.barIdx);
      selectedBars[id] = selectedBars[id] === idx ? null : idx;
      spawnSparkle(col, '✦');
      render();
    });
  });
  document.querySelectorAll('[data-prog-tip]').forEach((bar) => {
    bar.addEventListener('click', (e) => {
      e.stopPropagation();
      spawnSparkle(bar, '●');
      toast(bar.dataset.progTip);
    });
  });
  document.querySelectorAll('[data-hop]').forEach((b) => {
    b.addEventListener('click', (e) => {
      e.stopPropagation();
      const svg = b.querySelector('svg') || b;
      svg.classList.remove('buddy-hop');
      void svg.offsetWidth;
      svg.classList.add('buddy-hop');
      spawnSparkle(b, '✦');
    });
  });
  document.querySelectorAll('[data-card-fun]').forEach((card) => {
    card.addEventListener('click', (e) => {
      if (e.target.closest('button, a, input, select, [data-nav], [data-prog-tip]')) return;
      const key = card.dataset.cardFun;
      const tip = card.dataset.tip;
      if (tip) {
        activeCardTips[key] = activeCardTips[key] ? null : tip;
        render();
        const fresh = document.querySelector(`[data-card-fun="${key}"]`);
        if (fresh) {
          fresh.classList.add('pop-bounce');
          const svg = fresh.querySelector('.buddy svg');
          if (svg) svg.classList.add('buddy-hop');
          spawnSparkle(fresh, '✦');
        }
      }
    });
  });
  const gb = document.getElementById('greeter-buddy');
  if (gb) {
    gb.addEventListener('click', () => {
      greeterMsgIdx++;
      const snap = calculateSnapshot();
      const bub = document.getElementById('greeter-bubble');
      if (bub) bub.textContent = greeterLine(snap);
      const svg = gb.querySelector('svg');
      if (svg) { svg.classList.remove('buddy-hop'); void svg.offsetWidth; svg.classList.add('buddy-hop'); }
      spawnSparkle(gb, '✦');
    });
  }
}

/* ---------- Event Binding ---------- */
function bindPageHandlers(snap) {
  bindInteractiveBars();
  if (route === 'wallets') { bindWalletHandlers(); return; }
  const on = (id, fn) => { const el = document.getElementById(id); if (el) el.addEventListener('click', fn); };
  on('act-add-inc', () => openTxModal('INCOME'));
  on('act-add-exp', () => openTxModal('EXPENSE'));
  on('act-transfer', () => openTransferModal());
  on('act-alloc-unalloc', () => openTransferModal('UNALLOCATED', 'MY_SAVINGS'));
  on('act-add-mother', () => openTransferModal('UNALLOCATED', 'MOTHERS_SAVINGS'));
  on('act-add-mysav', () => openTransferModal('UNALLOCATED', 'MY_SAVINGS'));
  on('act-add-spend', () => openTransferModal('UNALLOCATED', 'AVAILABLE_TO_SPEND'));

  document.querySelectorAll('[data-tx]').forEach((el) => {
    el.addEventListener('click', () => {
      const tx = state.transactions.find((x) => String(x.id) === el.dataset.tx);
      if (tx) openTxDetail(tx);
    });
  });

  // Transactions filters
  const qEl = document.getElementById('tx-q');
  if (qEl) qEl.addEventListener('input', (e) => { txFilter.q = e.target.value; render(); document.getElementById('tx-q').focus(); });
  document.querySelectorAll('[data-range]').forEach((b) => b.onclick = () => { txFilter.range = b.dataset.range; render(); });
  document.querySelectorAll('[data-type]').forEach((b) => b.onclick = () => { txFilter.type = b.dataset.type; render(); });

  // Analytics tabs
  document.querySelectorAll('[data-atab]').forEach((b) => b.onclick = () => { analyticsTab = b.dataset.atab; render(); });

  // Micro-Earnings actions
  const openAddSrc = () => {
    openModal(`<h3>Add Earning Source</h3>
      <div class="field"><label>Platform / Source Name</label><input id="ms-name" placeholder="e.g. Google Opinion Rewards"></div>
      <div class="field"><label>Default Type</label><select id="ms-kind"><option value="CASH">Cash / Wallet</option><option value="REWARD_POINTS">Reward Points</option><option value="GIFT_CARD">Gift Card</option></select></div>
      <div id="ms-err" class="err"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="ms-save">Save</button></div>`);
    document.getElementById('ms-save').onclick = () => {
      const name = document.getElementById('ms-name').value.trim();
      if (!name) { document.getElementById('ms-err').textContent = 'Please enter a platform or source name.'; return; }
      state.microSources.push({ id: genId(), name, description: '', defaultKind: document.getElementById('ms-kind').value, createdAt: Date.now() });
      saveState(); closeModal(); toast('Source added'); render();
    };
  };
  const openAddMicroEntry = () => {
    const hasSources = state.microSources.length > 0;
    const defaultSrcName = hasSources ? state.microSources[0].name : '';
    openModal(`<h3>Log Micro-Earning</h3>
      <p class="hint" style="margin-bottom:10px">Kept strictly separate from your bank balance and savings. You can type a new platform name directly or pick an existing one.</p>
      <div class="field"><label>Source / Platform</label>
        <input id="me-src-name" list="me-src-list" value="${esc(defaultSrcName)}" placeholder="e.g. Google Opinion Rewards, Surveys, Cashback">
        <datalist id="me-src-list">${state.microSources.map((s) => `<option value="${esc(s.name)}">`).join('')}</datalist>
        ${hasSources ? `<div class="chips" style="margin-top:6px">${state.microSources.map((s) => `<button type="button" class="chip" data-me-pick="${esc(s.name)}">${esc(s.name)}</button>`).join('')}</div>` : ''}
      </div>
      <div class="field"><label>Type</label><select id="me-kind"><option value="CASH">Cash / Wallet</option><option value="REWARD_POINTS">Reward Points</option><option value="GIFT_CARD">Gift Card</option></select></div>
      <div class="field"><label id="me-lbl">Amount (₹) — even ₹1, ₹5 or ₹10</label><input id="me-val" type="text" inputmode="decimal" placeholder="10"></div>
      <div class="field"><label>Description (optional)</label><input id="me-title" placeholder="e.g. Short survey, daily bonus"></div>
      <div class="field"><label>Status</label><select id="me-st"><option value="RECEIVED">Received</option><option value="PENDING">Pending</option><option value="REDEEMED">Redeemed</option></select></div>
      <div id="me-err" class="err"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="me-save">Save</button></div>`);
    document.querySelectorAll('[data-me-pick]').forEach((chip) => chip.onclick = () => {
      document.getElementById('me-src-name').value = chip.dataset.mePick;
    });
    document.getElementById('me-kind').onchange = (e) => {
      const lbl = document.getElementById('me-lbl');
      const val = document.getElementById('me-val');
      if (e.target.value === 'REWARD_POINTS') {
        lbl.textContent = 'Reward Points';
        val.placeholder = '50';
      } else {
        lbl.textContent = 'Amount (₹) — even ₹1, ₹5 or ₹10';
        val.placeholder = '10';
      }
    };
    document.getElementById('me-save').onclick = () => {
      const errEl = document.getElementById('me-err');
      errEl.textContent = '';
      const srcName = document.getElementById('me-src-name').value.trim();
      if (!srcName) { errEl.textContent = 'Please enter a source or platform name (e.g. Survey App).'; return; }
      const kind = document.getElementById('me-kind').value;
      const status = document.getElementById('me-st').value;
      const valRaw = document.getElementById('me-val').value.trim();
      const title = document.getElementById('me-title').value.trim() || `${srcName} earning`;

      let points = 0;
      let paise = 0;
      if (kind === 'REWARD_POINTS') {
        points = Math.floor(Number(valRaw) || 0);
        if (points <= 0) { errEl.textContent = 'Please enter a valid positive number of points.'; return; }
      } else {
        paise = parseRupeesToPaise(valRaw);
        if (!paise || paise <= 0) { errEl.textContent = 'Please enter a valid amount greater than ₹0 (e.g. 5 or 10.50).'; return; }
      }

      // Find existing source (case-insensitive) or create it automatically in one step.
      let src = state.microSources.find((s) => s.name.trim().toLowerCase() === srcName.toLowerCase());
      if (!src) {
        src = { id: genId(), name: srcName, description: '', defaultKind: kind, createdAt: Date.now() };
        state.microSources.push(src);
      }

      state.microEntries.push({
        id: genId(),
        sourceId: src.id,
        title,
        amountPaise: paise,
        points,
        kind,
        status,
        timestamp: Date.now(),
        redeemedAsGiftCardValuePaise: (kind === 'GIFT_CARD' || status === 'REDEEMED') ? paise : 0
      });
      saveState(); closeModal(); toast('Micro-earning logged!'); render();
    };
  };
  on('act-add-src', openAddSrc); on('act-add-src2', openAddSrc);
  on('act-add-me', openAddMicroEntry); on('act-add-me2', openAddMicroEntry);

  document.querySelectorAll('[data-del-src]').forEach((b) => b.onclick = () => {
    const id = Number(b.dataset.delSrc);
    if (!confirm('Remove this source and its entries?')) return;
    state.microEntries = state.microEntries.filter((e) => e.sourceId !== id);
    state.microSources = state.microSources.filter((s) => s.id !== id);
    saveState(); render();
  });
  document.querySelectorAll('[data-del-me]').forEach((b) => b.onclick = () => {
    state.microEntries = state.microEntries.filter((e) => String(e.id) !== b.dataset.delMe);
    saveState(); render();
  });
  document.querySelectorAll('[data-mark-rec]').forEach((b) => b.onclick = () => {
    const e = state.microEntries.find((x) => String(x.id) === b.dataset.markRec);
    if (e) { e.status = 'RECEIVED'; saveState(); toast('Marked as received'); render(); }
  });
  document.querySelectorAll('[data-redeem-gc]').forEach((b) => b.onclick = () => {
    const e = state.microEntries.find((x) => String(x.id) === b.dataset.redeemGc);
    if (e && confirm(`Redeem ${formatInr(e.amountPaise)} as a gift card (off-bank)?`)) {
      e.status = 'REDEEMED'; e.redeemedAsGiftCardValuePaise = e.amountPaise;
      saveState(); toast('Redeemed as gift card'); render();
    }
  });
  document.querySelectorAll('[data-withdraw-src]').forEach((b) => b.onclick = () => {
    const s = snap.micro.sources.find((x) => String(x.source.id) === b.dataset.withdrawSrc);
    if (!s) return;
    openModal(`<h3>Withdraw ${esc(s.source.name)} to Bank</h3>
      <p class="hint" style="margin-bottom:10px">Recorded as a TRANSFER (never counted as new income twice). Available wallet: ${formatInr(s.wallet)}</p>
      <div class="field"><label>Amount (₹)</label><input id="wd-amt" inputmode="decimal" value="${toPlainRupees(s.wallet)}"></div>
      <div class="field"><label>Allocate To</label><select id="wd-to">${BUCKETS.map((bk) => `<option value="${bk.id}">${esc(bk.label())}</option>`).join('')}</select></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="wd-go">Transfer to Bank</button></div>`);
    document.getElementById('wd-go').onclick = () => {
      const p = parseRupeesToPaise(document.getElementById('wd-amt').value);
      if (!p || p <= 0 || p > s.wallet) return;
      state.transactions.push({ id: genId(), title: `Withdrawal from ${s.source.name}`, amountPaise: p, timestamp: Date.now(), type: 'PLATFORM_TO_BANK_WITHDRAWAL', category: 'Platform Withdrawal', sourceOrMerchant: s.source.name, accountId: state.bankAccounts[0]?.id || null, toBucket: document.getElementById('wd-to').value, microSourceId: s.source.id, detectionMethod: 'MANUAL', notes: 'Transfer from platform wallet to bank' });
      saveState(); closeModal(); toast('Transferred to bank'); render();
    };
  });

  // Reconciliation
  const recAmt = document.getElementById('rec-amt');
  if (recAmt && snap.bankBalances[0]) {
    const recBal = snap.bankBalances[0].balance;
    recAmt.addEventListener('input', () => {
      const v = parseRupeesToPaise(recAmt.value);
      const d = document.getElementById('rec-diff');
      if (v === null) { d.textContent = ''; return; }
      const diff = v - recBal;
      d.textContent = diff === 0 ? 'Exact match! No discrepancy.' : `Difference: ${formatInr(diff, true, true)}`;
      d.style.color = diff === 0 ? 'var(--income)' : 'var(--expense)';
    });
    on('rec-go', () => {
      const v = parseRupeesToPaise(recAmt.value);
      if (v === null) return;
      const diff = v - recBal;
      if (diff !== 0) {
        if (!confirm(`Add an explicit Reconciliation Adjustment of ${formatInr(diff, true, true)}? Historical transactions will NOT be altered.`)) return;
        state.transactions.push({ id: genId(), title: 'Bank balance reconciliation', amountPaise: Math.abs(diff), timestamp: Date.now(), type: 'RECONCILIATION_ADJUSTMENT', category: 'Reconciliation', sourceOrMerchant: 'Manual Reconciliation', accountId: snap.bankBalances[0].account.id, fromBucket: diff < 0 ? 'UNALLOCATED' : null, toBucket: diff > 0 ? 'UNALLOCATED' : null, isCredit: diff > 0, detectionMethod: 'RECONCILIATION', notes: document.getElementById('rec-note').value.trim() });
      }
      saveState(); toast('Reconciliation saved'); render();
    });
  }

  // Goals
  on('act-add-goal', () => {
    openModal(`<h3>New Savings Goal</h3>
      <div class="field"><label>Goal Name</label><input id="gl-name" placeholder="e.g. Emergency Fund"></div>
      <div class="field"><label>Target Amount (₹)</label><input id="gl-amt" inputmode="decimal"></div>
      <div class="field"><label>Link to</label><select id="gl-bk"><option value="MOTHERS_SAVINGS">${esc(state.prefs.mothersLabel)}</option><option value="MY_SAVINGS">${esc(state.prefs.mySavingsLabel)}</option></select></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="gl-save">Save</button></div>`);
    document.getElementById('gl-save').onclick = () => {
      const name = document.getElementById('gl-name').value.trim();
      const target = parseRupeesToPaise(document.getElementById('gl-amt').value);
      if (!name || !target || target <= 0) return;
      state.savingsGoals.push({ id: genId(), name, linkedBucket: document.getElementById('gl-bk').value, targetAmountPaise: target, createdAt: Date.now() });
      saveState(); closeModal(); render();
    };
  });
  document.querySelectorAll('[data-del-goal]').forEach((b) => b.onclick = () => {
    state.savingsGoals = state.savingsGoals.filter((g) => String(g.id) !== b.dataset.delGoal);
    saveState(); render();
  });

  // Rules
  on('act-add-rule', () => {
    openModal(`<h3>New Allocation Rule</h3>
      <div class="field"><label>Rule Name</label><input id="rl-name" placeholder="e.g. From Mother"></div>
      <div class="field"><label>Keywords (comma-separated)</label><input id="rl-kw" placeholder="mom, mother, amma"></div>
      <div class="field"><label>Allocate To</label><select id="rl-bk"><option value="MOTHERS_SAVINGS">${esc(state.prefs.mothersLabel)}</option><option value="MY_SAVINGS">${esc(state.prefs.mySavingsLabel)}</option><option value="AVAILABLE_TO_SPEND">Available to Spend</option></select></div>
      <div class="field"><label>Percentage (1-100)</label><input id="rl-pct" type="number" value="100"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="rl-save">Save</button></div>`);
    document.getElementById('rl-save').onclick = () => {
      const name = document.getElementById('rl-name').value.trim();
      const kw = document.getElementById('rl-kw').value.trim();
      const pct = Math.min(100, Math.max(1, Number(document.getElementById('rl-pct').value) || 0));
      if (!name || !kw) return;
      state.allocationRules.push({ id: genId(), name, sourceKeyword: kw, splits: [{ bucket: document.getElementById('rl-bk').value, mode: 'PERCENTAGE', value: pct }], isEnabled: true, priority: 0 });
      saveState(); closeModal(); render();
    };
  });
  document.querySelectorAll('[data-del-rule]').forEach((b) => b.onclick = () => {
    state.allocationRules = state.allocationRules.filter((r) => String(r.id) !== b.dataset.delRule);
    saveState(); render();
  });

  // Settings
  document.querySelectorAll('[data-theme-set]').forEach((b) => b.onclick = () => {
    state.prefs.theme = b.dataset.themeSet; state.prefs.themeExplicit = true; saveState(); render();
  });
  on('exp-json', () => {
    const payload = {
      schemaVersion: 2, exportedAt: Date.now(),
      bankAccounts: state.bankAccounts, transactions: state.transactions,
      microSources: state.microSources, microEntries: state.microEntries,
      savingsGoals: state.savingsGoals, allocationRules: state.allocationRules,
      digitalWallets: state.digitalWallets || [],
      giftCards: state.giftCards || [],
      walletTransactions: state.walletTransactions || []
    };
    downloadText('rupeeledger_backup.json', JSON.stringify(payload, null, 2), 'application/json');
    toast('JSON backup downloaded');
  });
  on('exp-csv', () => {
    const lines = ['Date,Title,Type,AmountINR,Category,FromBucket,ToBucket,Notes'];
    for (const t of state.transactions) {
      lines.push([fmtDateTime(t.timestamp), t.title, t.type, toPlainRupees(t.amountPaise) || '0', t.category, t.fromBucket || '', t.toBucket || '', t.notes || '']
        .map((v) => `"${String(v).replaceAll('"', '""')}"`).join(','));
    }
    downloadText('rupeeledger_export.csv', lines.join('\n'), 'text/csv');
    toast('CSV exported');
  });
  const imp = document.getElementById('imp-json');
  if (imp) imp.onchange = (e) => {
    const f = e.target.files?.[0]; if (!f) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const p = JSON.parse(String(reader.result));
        if (!p.schemaVersion) throw new Error('Invalid backup');
        state.bankAccounts = p.bankAccounts || [];
        state.transactions = p.transactions || [];
        state.microSources = p.microSources || [];
        state.microEntries = p.microEntries || [];
        state.savingsGoals = p.savingsGoals || [];
        state.allocationRules = p.allocationRules || [];
        state.digitalWallets = p.digitalWallets || [];
        state.giftCards = p.giftCards || [];
        state.walletTransactions = p.walletTransactions || [];
        state.prefs.onboardingCompleted = true;
        saveState(); toast('Backup restored!'); render();
      } catch (err) { toast('Restore failed: ' + err.message); }
    };
    reader.readAsText(f);
  };
}

function downloadText(filename, content, mime) {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url; a.download = filename; a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/* ---------- Boot ---------- */
// Ensure stale offline caches are always purged immediately so UI updates show on the first refresh.
if ('serviceWorker' in navigator) {
  if (window.caches) {
    caches.keys()
      .then((ks) => Promise.all(ks.filter((k) => k !== 'rupeeledger-web-v10').map((k) => caches.delete(k))))
      .catch(() => {});
  }
  const isLocalHost = ['localhost', '127.0.0.1'].includes(location.hostname) || /^10\.|^192\.168\./.test(location.hostname);
  if (isLocalHost) {
    navigator.serviceWorker.getRegistrations().then((regs) => regs.forEach((r) => r.unregister())).catch(() => {});
  } else {
    navigator.serviceWorker.register('./sw.js?v=10').then((reg) => reg.update()).catch(() => {});
  }
}
render();
