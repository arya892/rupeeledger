/* Wallets & Gift Cards module for RupeeLedger Web/PWA Companion
 * Strictly separate from SBI bank / Mother's Savings / My Savings / Available to Spend.
 * Matches WalletCalculator.kt & Warm Minimal + Sage Green (#F5F0E7 / #E4E9D9 / #68735C / #292B22).
 */

const WALLET_PLATFORMS = ['Amazon', 'Amazon Pay', 'Zomato', 'Myntra', 'Flipkart', 'BookMyShow'];
const WALLET_TYPES = [
  { id: 'CASH_WALLET', label: 'Cash Wallet', monetary: true },
  { id: 'STORE_CREDIT', label: 'Store Credit', monetary: true },
  { id: 'GIFT_BALANCE', label: 'Gift Balance', monetary: true },
  { id: 'PROMOTIONAL_CREDIT', label: 'Promotional Credit', monetary: true },
  { id: 'REWARD_POINTS', label: 'Reward Points (unknown ₹)', monetary: false },
  { id: 'PENDING_REWARD', label: 'Pending Reward', monetary: false }
];
const WALLET_CHART_COLORS = ['#68735c', '#4c6b4e', '#9a8b6b', '#a35647', '#7e8a70', '#b5a992'];

let walletTab = 'overview';
let selectedDonutId = null;
let walletExpiryFilter = 'ALL';
let walletHistoryQuery = '';
let walletAnalyticsRange = 'MONTHLY';

function ensureWalletState() {
  if (!Array.isArray(state.digitalWallets)) state.digitalWallets = [];
  if (!Array.isArray(state.giftCards)) state.giftCards = [];
  if (!Array.isArray(state.walletTransactions)) state.walletTransactions = [];
}

function todayEpochDay() {
  const d = new Date();
  return Math.floor(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 86400000);
}

function isMonetaryWallet(w) {
  const t = WALLET_TYPES.find((x) => x.id === w.walletType);
  return t ? t.monetary : true;
}

function effectiveCardStatus(card, todayDay = todayEpochDay()) {
  if ((card.remainingValuePaise || 0) <= 0) return 'FULLY_REDEEMED';
  if (card.status === 'EXPIRED') return 'EXPIRED';
  if (card.expiryEpochDay != null && card.expiryEpochDay < todayDay) return 'EXPIRED';
  return card.remainingValuePaise < card.originalValuePaise ? 'PARTIALLY_REDEEMED' : 'ACTIVE';
}

function isCardExpiringSoon(card, todayDay = todayEpochDay()) {
  const st = effectiveCardStatus(card, todayDay);
  if (st === 'EXPIRED' || st === 'FULLY_REDEEMED' || card.expiryEpochDay == null) return false;
  return card.expiryEpochDay >= todayDay && card.expiryEpochDay <= todayDay + 14;
}

function fmtEpochDay(day) {
  if (day == null) return '';
  return new Date(day * 86400000).toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric', timeZone: 'UTC' });
}

function calculateWalletSnapshot() {
  ensureWalletState();
  const todayDay = todayEpochDay();
  const activeWallets = state.digitalWallets.filter((w) => w.isActive !== false);
  const eligibleWallets = activeWallets.filter((w) => isMonetaryWallet(w) && (w.currentBalancePaise || 0) > 0);
  const totalCashWallet = eligibleWallets.reduce((s, w) => s + w.currentBalancePaise, 0);

  const cardsWithSt = state.giftCards.map((c) => ({ card: c, st: effectiveCardStatus(c, todayDay) }));
  const eligibleCards = cardsWithSt.filter(({ card, st }) =>
    !card.includedInWalletId && (st === 'ACTIVE' || st === 'PARTIALLY_REDEEMED') && card.remainingValuePaise > 0
  ).map((x) => x.card);
  const totalGiftCards = eligibleCards.reduce((s, c) => s + c.remainingValuePaise, 0);
  const totalEligible = totalCashWallet + totalGiftCards;

  const segments = [];
  if (totalEligible > 0) {
    eligibleWallets.forEach((w) => {
      segments.push({
        id: `w_${w.id}`,
        label: w.name === w.platform ? w.platform : `${w.name} (${w.platform})`,
        value: w.currentBalancePaise,
        pct: (w.currentBalancePaise / totalEligible) * 100
      });
    });
    const byPlat = {};
    eligibleCards.forEach((c) => {
      const p = c.platform.trim();
      byPlat[p] = byPlat[p] || { count: 0, sum: 0 };
      byPlat[p].count++;
      byPlat[p].sum += c.remainingValuePaise;
    });
    Object.entries(byPlat).forEach(([p, info]) => {
      segments.push({
        id: `gc_${p.toLowerCase()}`,
        label: info.count === 1 ? `${p} Gift Card` : `${p} Cards (${info.count})`,
        value: info.sum,
        pct: (info.sum / totalEligible) * 100
      });
    });
    segments.sort((a, b) => b.value - a.value);
  }

  return {
    totalEligible, totalCashWallet, totalGiftCards,
    activeWalletCount: activeWallets.length,
    activeCardCount: cardsWithSt.filter((x) => x.st === 'ACTIVE' || x.st === 'PARTIALLY_REDEEMED').length,
    expiringSoonCount: cardsWithSt.filter((x) => isCardExpiringSoon(x.card, todayDay)).length,
    expiredCount: cardsWithSt.filter((x) => x.st === 'EXPIRED').length,
    totalAdded: state.walletTransactions.filter((t) => ['BALANCE_ADDED', 'GIFT_CARD_RECEIVED', 'VOUCHER_RECEIVED'].includes(t.type)).reduce((s, t) => s + t.amountPaise, 0),
    totalRedeemed: state.walletTransactions.filter((t) => ['AMOUNT_REDEEMED', 'PARTIAL_REDEMPTION'].includes(t.type)).reduce((s, t) => s + t.amountPaise, 0),
    unknownPoints: activeWallets.filter((w) => !isMonetaryWallet(w)).reduce((s, w) => s + (w.rewardPointsCount || 0), 0),
    segments
  };
}

function renderInteractiveWalletDonut(snap) {
  if (!snap.segments.length || snap.totalEligible <= 0) {
    return `<div style="text-align:center;padding:18px 0">
      <svg width="160" height="160" viewBox="0 0 120 120">
        <circle cx="60" cy="60" r="46" fill="none" stroke="var(--surface-var)" stroke-width="16"/>
        <text x="60" y="56" text-anchor="middle" font-size="8.5" fill="var(--muted)">Eligible Value</text>
        <text x="60" y="70" text-anchor="middle" font-size="11.5" font-weight="600" fill="var(--text)">₹0.00</text>
      </svg>
      <div class="hint" style="margin-top:6px">No eligible wallet or gift-card balances yet.</div>
    </div>`;
  }
  const sel = snap.segments.find((s) => s.id === selectedDonutId) || null;
  const r = 45, c = 2 * Math.PI * r;
  let offset = 0;
  const arcs = snap.segments.map((s, i) => {
    const len = (s.value / snap.totalEligible) * c;
    const isSel = sel && sel.id === s.id;
    const color = WALLET_CHART_COLORS[i % WALLET_CHART_COLORS.length];
    const op = (!sel || isSel) ? 1 : 0.32;
    const sw = isSel ? 20 : 16;
    const seg = `<circle cx="60" cy="60" r="${r}" fill="none" stroke="${color}" stroke-opacity="${op}" stroke-width="${sw}"
      stroke-dasharray="${Math.max(1, len - (snap.segments.length > 1 ? 1.2 : 0)).toFixed(2)} ${c.toFixed(2)}"
      stroke-dashoffset="${(-offset).toFixed(2)}" transform="rotate(-90 60 60)"
      style="cursor:pointer;transition:stroke-width .2s,stroke-opacity .2s" data-donut-id="${esc(s.id)}"/>`;
    offset += len;
    return seg;
  }).join('');

  const center = sel
    ? `<text x="60" y="50" text-anchor="middle" font-size="7" fill="var(--muted)">${esc(sel.label.slice(0, 18))}</text>
       <text x="60" y="64" text-anchor="middle" font-size="11" font-weight="700" fill="var(--text)">${esc(formatInr(sel.value))}</text>
       <text x="60" y="76" text-anchor="middle" font-size="8.5" font-weight="600" fill="var(--primary)">${sel.pct.toFixed(1)}%</text>`
    : `<text x="60" y="53" text-anchor="middle" font-size="7.5" fill="var(--muted)">Eligible Value</text>
       <text x="60" y="67" text-anchor="middle" font-size="11.5" font-weight="700" fill="var(--text)">${esc(formatInr(snap.totalEligible))}</text>
       <text x="60" y="78" text-anchor="middle" font-size="6.8" fill="var(--muted)">Tap slice to inspect</text>`;

  const legend = snap.segments.map((s, i) => {
    const isSel = sel && sel.id === s.id;
    const color = WALLET_CHART_COLORS[i % WALLET_CHART_COLORS.length];
    return `<div class="legend-item" data-donut-id="${esc(s.id)}" style="cursor:pointer;padding:7px 10px;border-radius:11px;background:${isSel ? 'var(--sage-soft)' : 'transparent'}">
      <span class="legend-dot" style="background:${color}"></span>
      <span class="nm" style="font-weight:${isSel ? 600 : 400}">${esc(s.label)}</span>
      <span class="vl">${formatInr(s.value)} · ${s.pct.toFixed(1)}%</span>
    </div>`;
  }).join('');

  return `<div style="display:flex;flex-direction:column;align-items:center;gap:14px">
    <svg width="206" height="206" viewBox="0 0 120 120" data-donut-clear="1">${arcs}${center}</svg>
    <div class="donut-legend" style="width:100%">${legend}</div>
  </div>`;
}

function renderWalletsPage() {
  const ws = calculateWalletSnapshot();
  const tabs = [['overview', 'Overview'], ['cards', 'Gift Cards'], ['history', 'History'], ['analytics', 'Analytics']];

  let body = '';
  if (walletTab === 'overview') {
    body = `
      <div class="card">
        <div class="card-title">Wallet &amp; Gift Card Distribution</div>
        <div class="card-sub" style="margin-bottom:10px">Proportional to eligible active balances only</div>
        ${renderInteractiveWalletDonut(ws)}
      </div>
      <div class="section-head"><h2>Your Digital Wallets</h2><button class="btn-link" id="w-add-btn">+ Add Wallet</button></div>
      ${state.digitalWallets.length === 0 ? `<div class="card"><div class="empty"><div class="e-ico">👛</div><div class="e-title">No wallets added yet</div><div class="e-sub">Track Amazon Pay, Zomato, Myntra, Flipkart, BookMyShow, or any custom platform.</div></div><button class="btn btn-primary btn-full" id="w-add-btn2">Add Your First Wallet</button></div>`
        : state.digitalWallets.map((w) => `<div class="card">
          <div class="card-head">
            <div>
              <div class="card-title">${esc(w.name)}</div>
              <div class="card-sub">${esc(w.platform)} · ${esc(w.balanceSourceStatus || 'Manually entered')}</div>
            </div>
            <div style="text-align:right">
              <div class="amount-md">${isMonetaryWallet(w) ? formatInr(w.currentBalancePaise, true) : `${w.rewardPointsCount || 0} pts`}</div>
              <div class="hint">${w.isActive === false ? 'Inactive' : 'Active'}</div>
            </div>
          </div>
          <div class="btn-row" style="margin-top:12px">
            <button class="btn btn-outline" style="flex:1" data-w-upd="${w.id}">Update Balance</button>
            ${isMonetaryWallet(w) && w.currentBalancePaise > 0 && state.bankAccounts.length ? `<button class="btn btn-outline" data-w-trf="${w.id}">To Bank</button>` : ''}
            <button class="btn-link c-expense" data-w-del="${w.id}">Delete</button>
          </div>
        </div>`).join('')}`;
  } else if (walletTab === 'cards') {
    const todayDay = todayEpochDay();
    const list = state.giftCards.filter((c) => {
      const st = effectiveCardStatus(c, todayDay);
      if (walletExpiryFilter === 'ALL') return true;
      if (walletExpiryFilter === 'EXPIRING_SOON') return isCardExpiringSoon(c, todayDay);
      return st === walletExpiryFilter;
    });
    body = `
      <div class="chips">${[['ALL', 'All'], ['EXPIRING_SOON', 'Expiring Soon'], ['ACTIVE', 'Active'], ['PARTIALLY_REDEEMED', 'Partially Redeemed'], ['EXPIRED', 'Expired'], ['FULLY_REDEEMED', 'Fully Redeemed']]
        .map(([id, lbl]) => `<button class="chip ${walletExpiryFilter === id ? 'active' : ''}" data-wf="${id}">${lbl}</button>`).join('')}</div>
      <div class="section-head"><h2>Gift Cards &amp; Vouchers</h2><button class="btn-link" id="gc-add-btn">+ Add Card</button></div>
      ${list.length === 0 ? `<div class="card"><div class="empty"><div class="e-ico">🎁</div><div class="e-title">No gift cards or vouchers</div><div class="e-sub">Add multiple gift cards per platform and track partial redemptions &amp; expiry dates.</div></div></div>`
        : list.map((c) => {
          const st = effectiveCardStatus(c, todayDay);
          const soon = isCardExpiringSoon(c, todayDay);
          const pct = c.originalValuePaise > 0 ? Math.min(100, (c.remainingValuePaise / c.originalValuePaise) * 100) : 0;
          return `<div class="card" style="${st === 'EXPIRED' || st === 'FULLY_REDEEMED' ? 'opacity:.72' : ''}">
            <div class="card-head">
              <div><div class="card-title">${esc(c.voucherName)}</div><div class="card-sub">${esc(c.platform)}${c.expiryEpochDay != null ? ` · Exp ${fmtEpochDay(c.expiryEpochDay)}` : ''}</div></div>
              <span class="pill ${st === 'EXPIRED' ? 'pill-red' : soon ? 'pill-amber' : st === 'FULLY_REDEEMED' ? 'pill-neutral' : 'pill-green'}">${soon ? 'Expiring Soon' : st.replaceAll('_', ' ')}</span>
            </div>
            <div class="row-kv" style="margin-top:8px"><span class="k">Remaining: <strong>${formatInr(c.remainingValuePaise)}</strong></span><span class="v">of ${formatInr(c.originalValuePaise)}</span></div>
            <div class="progress-track" style="margin-top:6px"><div class="progress-fill" style="width:${pct.toFixed(1)}%;background:${st === 'EXPIRED' ? 'var(--expense)' : 'var(--primary)'}"></div></div>
            <div class="btn-row" style="margin-top:10px">
              ${(st === 'ACTIVE' || st === 'PARTIALLY_REDEEMED') ? `<button class="btn btn-outline" data-gc-red="${c.id}">Redeem</button><button class="btn-link" data-gc-exp="${c.id}">Mark Expired</button>` : ''}
              <button class="btn-link c-expense" style="margin-left:auto" data-gc-del="${c.id}">Delete</button>
            </div>
          </div>`;
        }).join('')}`;
  } else if (walletTab === 'history') {
    const q = walletHistoryQuery.trim().toLowerCase();
    const list = [...state.walletTransactions].sort((a, b) => b.timestamp - a.timestamp)
      .filter((t) => !q || [t.description, t.platform, t.notes].some((s) => (s || '').toLowerCase().includes(q)));
    body = `
      <div class="field"><input id="wt-q" placeholder="Search wallet activity..." value="${esc(walletHistoryQuery)}"></div>
      <div class="card">${list.length === 0 ? `<div class="empty"><div class="e-ico">🧾</div><div class="e-title">No wallet transactions yet</div></div>`
        : list.map((t) => `<div class="tx-row">
          <div class="tx-body">
            <div class="tx-title">${esc(t.description)}</div>
            <div class="tx-meta">${esc(t.platform)} · ${esc(t.type.replaceAll('_', ' '))} · ${fmtDate(t.timestamp)} · Rem ${formatInr(t.remainingBalancePaise)}</div>
          </div>
          <span class="tx-amt ${t.isInflow ? 'c-income' : 'c-expense'}">${t.isInflow ? '+' : '-'}${formatInr(t.amountPaise)}</span>
          <button class="btn-link c-expense" data-wt-del="${t.id}">🗑</button>
        </div>`).join('')}</div>`;
  } else if (walletTab === 'analytics') {
    const sorted = [...state.walletTransactions].sort((a, b) => a.timestamp - b.timestamp);
    const now = Date.now();
    const cutoff = walletAnalyticsRange === 'WEEKLY' ? now - 6 * 86400000 : walletAnalyticsRange === 'MONTHLY' ? now - 29 * 86400000 : walletAnalyticsRange === 'YEARLY' ? now - 364 * 86400000 : 0;
    let run = 0; const byDay = {};
    sorted.forEach((t) => {
      run = Math.max(0, run + (t.isInflow ? t.amountPaise : -t.amountPaise));
      if (!cutoff || t.timestamp >= cutoff) byDay[dayKey(t.timestamp)] = run;
    });
    const linePts = Object.entries(byDay).map(([k, v]) => ({ label: k.slice(5), value: v }));
    const mMap = {};
    state.walletTransactions.filter((t) => ['AMOUNT_REDEEMED', 'PARTIAL_REDEMPTION'].includes(t.type)).forEach((t) => {
      const d = new Date(t.timestamp); const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
      mMap[key] = (mMap[key] || 0) + t.amountPaise;
    });
    const barPts = Object.entries(mMap).sort().map(([k, v]) => ({ label: k, value: v }));
    body = `
      <div class="card">
        <div class="card-title" style="margin-bottom:8px">Summary Statistics</div>
        <div class="row-kv"><span class="k">Total Added</span><span class="v">${formatInr(ws.totalAdded)}</span></div>
        <div class="row-kv"><span class="k">Total Redeemed</span><span class="v">${formatInr(ws.totalRedeemed)}</span></div>
        <div class="row-kv"><span class="k">Eligible Value</span><span class="v">${formatInr(ws.totalEligible)}</span></div>
        <div class="row-kv"><span class="k">Active Wallets / Cards</span><span class="v">${ws.activeWalletCount} / ${ws.activeCardCount}</span></div>
        <div class="row-kv"><span class="k">Upcoming Expirations</span><span class="v">${ws.expiringSoonCount}</span></div>
      </div>
      <div class="card">
        <div class="card-title" style="margin-bottom:8px">Wallet Value Over Time</div>
        <div class="chips" style="margin-bottom:10px">${['WEEKLY', 'MONTHLY', 'YEARLY', 'ALL'].map((r) => `<button class="chip ${walletAnalyticsRange === r ? 'active' : ''}" data-war="${r}">${r[0] + r.slice(1).toLowerCase()}</button>`).join('')}</div>
        ${renderLineChart(linePts, '#68735c')}
      </div>
      <div class="card"><div class="card-title" style="margin-bottom:8px">Monthly Redemptions</div>${renderBarChart(barPts, '#a35647', 'wallet_redemptions')}</div>
      <div class="card"><div class="card-title" style="margin-bottom:10px">Current Distribution</div>${renderInteractiveWalletDonut(ws)}</div>`;
  }

  return `<div class="stack">
    <div class="topbar">
      <div><h1>Wallets &amp; Gift Cards</h1><p>Separate from SBI bank &amp; savings</p></div>
      <button class="btn btn-primary" id="w-top-add">${walletTab === 'cards' ? '+ Card' : '+ Wallet'}</button>
    </div>
    <div class="card savings">
      <div class="card-head"><span class="eyebrow">Total Tracked Wallet Value</span><span class="pill pill-neutral">Off-Bank</span></div>
      <div class="amount-hero">${formatInr(ws.totalEligible, true)}</div>
      <div class="card-sub">Wallets ${formatInr(ws.totalCashWallet)} · Gift cards ${formatInr(ws.totalGiftCards)}</div>
      <div class="stats-row">
        <div class="stat"><div class="lbl">Active Wallets</div><div class="val">${ws.activeWalletCount}</div></div>
        <div class="stat"><div class="lbl">Active Cards</div><div class="val">${ws.activeCardCount}</div></div>
        <div class="stat"><div class="lbl">Redeemed</div><div class="val">${formatInr(ws.totalRedeemed)}</div></div>
        <div class="stat"><div class="lbl">Expiring Soon</div><div class="val ${ws.expiringSoonCount ? 'c-expense' : ''}">${ws.expiringSoonCount}</div></div>
      </div>
      ${ws.unknownPoints ? `<div class="hint" style="margin-top:8px">Plus ${ws.unknownPoints} reward pts (unknown ₹ value — excluded from total)</div>` : ''}
      ${state.digitalWallets.length === 0 && state.giftCards.length === 0
        ? `<div class="btn-row" style="margin-top:12px"><button class="btn btn-outline btn-full" id="w-load-demo">Load Sample Preview Data (Optional)</button></div>`
        : state._hasWalletDemo ? `<div class="btn-row" style="margin-top:12px"><button class="btn btn-outline btn-full c-expense" id="w-clear-demo">Remove Sample Preview Data</button></div>` : ''}
    </div>
    <div class="chips">${tabs.map(([id, lbl]) => `<button class="chip ${walletTab === id ? 'active' : ''}" data-wtab="${id}">${lbl}</button>`).join('')}</div>
    ${body}
  </div>`;
}

function bindWalletHandlers() {
  ensureWalletState();
  const on = (id, fn) => { const el = document.getElementById(id); if (el) el.addEventListener('click', fn); };
  document.querySelectorAll('[data-wtab]').forEach((b) => b.onclick = () => { walletTab = b.dataset.wtab; render(); });
  document.querySelectorAll('[data-wf]').forEach((b) => b.onclick = () => { walletExpiryFilter = b.dataset.wf; render(); });
  document.querySelectorAll('[data-war]').forEach((b) => b.onclick = () => { walletAnalyticsRange = b.dataset.war; render(); });
  document.querySelectorAll('[data-donut-id]').forEach((el) => el.addEventListener('click', (e) => {
    e.stopPropagation();
    const id = el.dataset.donutId;
    selectedDonutId = selectedDonutId === id ? null : id;
    render();
  }));
  const qEl = document.getElementById('wt-q');
  if (qEl) qEl.addEventListener('input', (e) => { walletHistoryQuery = e.target.value; render(); document.getElementById('wt-q')?.focus(); });

  const openAddWallet = () => {
    openModal(`<h3>Add Digital Wallet</h3>
      <div class="field"><label>Wallet Name</label><input id="wf-name" placeholder="e.g. Amazon Pay Wallet"></div>
      <div class="field"><label>Platform</label><input id="wf-plat" value="Amazon Pay" list="plat-list"><datalist id="plat-list">${WALLET_PLATFORMS.map((p) => `<option value="${p}">`).join('')}</datalist></div>
      <div class="field"><label>Type</label><select id="wf-type">${WALLET_TYPES.map((t) => `<option value="${t.id}">${t.label}</option>`).join('')}</select></div>
      <div class="field"><label id="wf-bl">Current Balance (₹)</label><input id="wf-bal" inputmode="decimal" placeholder="0.00"></div>
      <div id="wf-err" class="err"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="wf-save">Save</button></div>`);
    document.getElementById('wf-type').onchange = (e) => {
      const m = WALLET_TYPES.find((x) => x.id === e.target.value)?.monetary;
      document.getElementById('wf-bl').textContent = m ? 'Current Balance (₹)' : 'Reward Points Count';
    };
    document.getElementById('wf-save').onclick = () => {
      const name = document.getElementById('wf-name').value.trim();
      const plat = document.getElementById('wf-plat').value.trim();
      const wt = document.getElementById('wf-type').value;
      const mon = WALLET_TYPES.find((x) => x.id === wt)?.monetary;
      if (!name || !plat) { document.getElementById('wf-err').textContent = 'Enter name and platform.'; return; }
      const raw = document.getElementById('wf-bal').value.trim();
      if (mon) {
        const p = raw ? parseRupeesToPaise(raw) : 0;
        if (p === null || p < 0) { document.getElementById('wf-err').textContent = 'Enter a valid non-negative balance.'; return; }
        const id = genId();
        state.digitalWallets.push({ id, name, platform: plat, walletType: wt, currentBalancePaise: p, rewardPointsCount: 0, isActive: true, balanceSourceStatus: 'Manually entered', dateAdded: Date.now(), lastUpdated: Date.now() });
        if (p > 0) state.walletTransactions.push({ id: genId(), description: `Initial balance for ${name}`, amountPaise: p, platform: plat, walletId: id, timestamp: Date.now(), type: 'BALANCE_ADDED', remainingBalancePaise: p, isInflow: true });
      } else {
        const pts = Math.max(0, Math.floor(Number(raw) || 0));
        state.digitalWallets.push({ id: genId(), name, platform: plat, walletType: wt, currentBalancePaise: 0, rewardPointsCount: pts, isActive: true, balanceSourceStatus: 'Manually entered', dateAdded: Date.now(), lastUpdated: Date.now() });
      }
      saveState(); closeModal(); toast('Wallet added'); render();
    };
  };

  const openAddCard = () => {
    openModal(`<h3>Add Gift Card / Voucher</h3>
      <div class="field"><label>Platform</label><input id="gc-plat" value="Amazon" list="plat-list2"><datalist id="plat-list2">${WALLET_PLATFORMS.map((p) => `<option value="${p}">`).join('')}</datalist></div>
      <div class="field"><label>Voucher / Card Name</label><input id="gc-name" placeholder="e.g. Birthday Gift Card"></div>
      <div class="field"><label>Original Value (₹)</label><input id="gc-val" inputmode="decimal" placeholder="500"></div>
      <div class="field"><label>Expiry Date (optional)</label><input id="gc-exp" type="date"></div>
      <div id="gc-err" class="err"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="gc-save">Save</button></div>`);
    document.getElementById('gc-save').onclick = () => {
      const plat = document.getElementById('gc-plat').value.trim();
      const name = document.getElementById('gc-name').value.trim();
      const val = parseRupeesToPaise(document.getElementById('gc-val').value);
      if (!plat || !name || !val || val <= 0) { document.getElementById('gc-err').textContent = 'Enter valid platform, name, and positive value.'; return; }
      const expRaw = document.getElementById('gc-exp').value;
      const expDay = expRaw ? Math.floor(Date.parse(expRaw + 'T00:00:00Z') / 86400000) : null;
      const id = genId();
      state.giftCards.push({ id, platform: plat, voucherName: name, originalValuePaise: val, remainingValuePaise: val, dateReceived: Date.now(), expiryEpochDay: expDay, status: 'ACTIVE' });
      state.walletTransactions.push({ id: genId(), description: `${name} received`, amountPaise: val, platform: plat, giftCardId: id, timestamp: Date.now(), type: 'GIFT_CARD_RECEIVED', remainingBalancePaise: val, isInflow: true });
      saveState(); closeModal(); toast('Gift card added'); render();
    };
  };

  on('w-add-btn', openAddWallet); on('w-add-btn2', openAddWallet);
  on('gc-add-btn', openAddCard);
  on('w-top-add', () => { if (walletTab === 'cards') openAddCard(); else openAddWallet(); });
  on('w-load-demo', () => {
    const now = Date.now();
    const today = todayEpochDay();
    const w1 = genId(), w2 = genId(), w3 = genId(), w4 = genId();
    state.digitalWallets.push(
      { id: w1, name: 'Amazon Pay', platform: 'Amazon Pay', walletType: 'CASH_WALLET', currentBalancePaise: 65000, rewardPointsCount: 0, isActive: true, balanceSourceStatus: 'Manually entered', dateAdded: now - 40 * 86400000, lastUpdated: now },
      { id: w2, name: 'Zomato Credits', platform: 'Zomato', walletType: 'STORE_CREDIT', currentBalancePaise: 24000, rewardPointsCount: 0, isActive: true, balanceSourceStatus: 'Manually entered', dateAdded: now - 25 * 86400000, lastUpdated: now },
      { id: w3, name: 'Myntra Credit', platform: 'Myntra', walletType: 'STORE_CREDIT', currentBalancePaise: 35000, rewardPointsCount: 0, isActive: true, balanceSourceStatus: 'Unverified', dateAdded: now - 18 * 86400000, lastUpdated: now },
      { id: w4, name: 'SuperCoins', platform: 'Flipkart', walletType: 'REWARD_POINTS', currentBalancePaise: 0, rewardPointsCount: 185, isActive: true, balanceSourceStatus: 'Manually entered', dateAdded: now - 12 * 86400000, lastUpdated: now }
    );
    const c1 = genId(), c2 = genId(), c3 = genId();
    state.giftCards.push(
      { id: c1, platform: 'Flipkart', voucherName: 'Festival Gift Card', originalValuePaise: 50000, remainingValuePaise: 40000, dateReceived: now - 20 * 86400000, expiryEpochDay: today + 9, status: 'PARTIALLY_REDEEMED' },
      { id: c2, platform: 'BookMyShow', voucherName: 'Movie Voucher', originalValuePaise: 30000, remainingValuePaise: 30000, dateReceived: now - 10 * 86400000, expiryEpochDay: today + 60, status: 'ACTIVE' },
      { id: c3, platform: 'Amazon', voucherName: 'Old Promo Voucher', originalValuePaise: 15000, remainingValuePaise: 15000, dateReceived: now - 90 * 86400000, expiryEpochDay: today - 5, status: 'EXPIRED' }
    );
    state.walletTransactions.push(
      { id: genId(), description: 'Amazon Pay Top-up', amountPaise: 65000, platform: 'Amazon Pay', walletId: w1, timestamp: now - 35 * 86400000, type: 'BALANCE_ADDED', remainingBalancePaise: 65000, isInflow: true },
      { id: genId(), description: 'Zomato Credits added', amountPaise: 36000, platform: 'Zomato', walletId: w2, timestamp: now - 24 * 86400000, type: 'BALANCE_ADDED', remainingBalancePaise: 36000, isInflow: true },
      { id: genId(), description: 'Zomato Order Redemption', amountPaise: 12000, platform: 'Zomato', walletId: w2, timestamp: now - 19 * 86400000, type: 'AMOUNT_REDEEMED', remainingBalancePaise: 24000, isInflow: false },
      { id: genId(), description: 'Festival Gift Card received', amountPaise: 50000, platform: 'Flipkart', giftCardId: c1, timestamp: now - 20 * 86400000, type: 'GIFT_CARD_RECEIVED', remainingBalancePaise: 50000, isInflow: true },
      { id: genId(), description: 'Partial redemption (Flipkart)', amountPaise: 10000, platform: 'Flipkart', giftCardId: c1, timestamp: now - 7 * 86400000, type: 'PARTIAL_REDEMPTION', remainingBalancePaise: 40000, isInflow: false },
      { id: genId(), description: 'Myntra Credit added', amountPaise: 35000, platform: 'Myntra', walletId: w3, timestamp: now - 14 * 86400000, type: 'BALANCE_ADDED', remainingBalancePaise: 35000, isInflow: true },
      { id: genId(), description: 'Movie Voucher received', amountPaise: 30000, platform: 'BookMyShow', giftCardId: c2, timestamp: now - 10 * 86400000, type: 'VOUCHER_RECEIVED', remainingBalancePaise: 30000, isInflow: true }
    );
    state._hasWalletDemo = true;
    saveState(); toast('Sample wallet & gift card data loaded (removable)'); render();
  });
  on('w-clear-demo', () => {
    state.digitalWallets = []; state.giftCards = []; state.walletTransactions = [];
    delete state._hasWalletDemo;
    selectedDonutId = null;
    saveState(); toast('Sample data removed'); render();
  });

  document.querySelectorAll('[data-w-upd]').forEach((b) => b.onclick = () => {
    const w = state.digitalWallets.find((x) => String(x.id) === b.dataset.wUpd); if (!w) return;
    openModal(`<h3>Update ${esc(w.name)}</h3>
      <div class="field"><label>${isMonetaryWallet(w) ? 'Latest Balance (₹)' : 'Latest Points'}</label><input id="ub-v" inputmode="decimal" value="${isMonetaryWallet(w) ? toPlainRupees(w.currentBalancePaise) : w.rewardPointsCount}"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="ub-go">Save</button></div>`);
    document.getElementById('ub-go').onclick = () => {
      if (isMonetaryWallet(w)) {
        const p = parseRupeesToPaise(document.getElementById('ub-v').value);
        if (p === null || p < 0) return;
        const delta = p - w.currentBalancePaise;
        w.currentBalancePaise = p; w.lastUpdated = Date.now();
        if (delta !== 0) state.walletTransactions.push({ id: genId(), description: delta > 0 ? `Balance added (${w.name})` : `Balance adjustment (${w.name})`, amountPaise: Math.abs(delta), platform: w.platform, walletId: w.id, timestamp: Date.now(), type: delta > 0 ? 'BALANCE_ADDED' : 'BALANCE_ADJUSTMENT', remainingBalancePaise: p, isInflow: delta > 0 });
      } else {
        w.rewardPointsCount = Math.max(0, Math.floor(Number(document.getElementById('ub-v').value) || 0));
      }
      saveState(); closeModal(); toast('Balance updated'); render();
    };
  });

  document.querySelectorAll('[data-w-trf]').forEach((b) => b.onclick = () => {
    const w = state.digitalWallets.find((x) => String(x.id) === b.dataset.wTrf); if (!w) return;
    openModal(`<h3>Transfer ${esc(w.name)} to Bank</h3>
      <p class="hint" style="margin-bottom:10px">Recorded as an internal transfer (not new income twice).</p>
      <div class="field"><label>Amount (₹)</label><input id="wt-a" inputmode="decimal" value="${toPlainRupees(w.currentBalancePaise)}"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="wt-g">Transfer</button></div>`);
    document.getElementById('wt-g').onclick = () => {
      const p = parseRupeesToPaise(document.getElementById('wt-a').value);
      if (!p || p <= 0 || p > w.currentBalancePaise) return;
      w.currentBalancePaise -= p; w.lastUpdated = Date.now();
      state.transactions.push({ id: genId(), title: `Transfer from ${w.name}`, amountPaise: p, timestamp: Date.now(), type: 'PLATFORM_TO_BANK_WITHDRAWAL', category: 'Wallet Transfer', sourceOrMerchant: w.platform, accountId: state.bankAccounts[0]?.id || null, toBucket: 'UNALLOCATED', detectionMethod: 'MANUAL' });
      state.walletTransactions.push({ id: genId(), description: `Transferred to bank (${w.name})`, amountPaise: p, platform: w.platform, walletId: w.id, timestamp: Date.now(), type: 'TRANSFER_TO_BANK', remainingBalancePaise: w.currentBalancePaise, isInflow: false });
      saveState(); closeModal(); toast('Transferred to bank'); render();
    };
  });

  document.querySelectorAll('[data-w-del]').forEach((b) => b.onclick = () => {
    const id = Number(b.dataset.wDel);
    if (!confirm('Delete this wallet and its history?')) return;
    state.walletTransactions = state.walletTransactions.filter((t) => t.walletId !== id);
    state.digitalWallets = state.digitalWallets.filter((w) => w.id !== id);
    saveState(); render();
  });

  document.querySelectorAll('[data-gc-red]').forEach((b) => b.onclick = () => {
    const c = state.giftCards.find((x) => String(x.id) === b.dataset.gcRed); if (!c) return;
    openModal(`<h3>Redeem ${esc(c.voucherName)}</h3>
      <p class="hint" style="margin-bottom:10px">Remaining: ${formatInr(c.remainingValuePaise)} (partial redemption supported).</p>
      <div class="field"><label>Amount to Redeem (₹)</label><input id="gr-a" inputmode="decimal" value="${toPlainRupees(c.remainingValuePaise)}"></div>
      <div class="modal-actions"><button class="btn btn-outline" onclick="closeModal()">Cancel</button><button class="btn btn-primary" id="gr-g">Redeem</button></div>`);
    document.getElementById('gr-g').onclick = () => {
      const p = parseRupeesToPaise(document.getElementById('gr-a').value);
      if (!p || p <= 0 || p > c.remainingValuePaise) return;
      c.remainingValuePaise -= p;
      c.status = c.remainingValuePaise === 0 ? 'FULLY_REDEEMED' : 'PARTIALLY_REDEEMED';
      state.walletTransactions.push({ id: genId(), description: `Redeemed from ${c.voucherName}`, amountPaise: p, platform: c.platform, giftCardId: c.id, timestamp: Date.now(), type: c.remainingValuePaise === 0 ? 'AMOUNT_REDEEMED' : 'PARTIAL_REDEMPTION', remainingBalancePaise: c.remainingValuePaise, isInflow: false });
      saveState(); closeModal(); toast('Redemption recorded'); render();
    };
  });

  document.querySelectorAll('[data-gc-exp]').forEach((b) => b.onclick = () => {
    const c = state.giftCards.find((x) => String(x.id) === b.dataset.gcExp); if (!c) return;
    c.status = 'EXPIRED';
    state.walletTransactions.push({ id: genId(), description: `${c.voucherName} expired`, amountPaise: c.remainingValuePaise, platform: c.platform, giftCardId: c.id, timestamp: Date.now(), type: 'EXPIRY', remainingBalancePaise: 0, isInflow: false });
    saveState(); render();
  });

  document.querySelectorAll('[data-gc-del]').forEach((b) => b.onclick = () => {
    const id = Number(b.dataset.gcDel);
    if (!confirm('Delete this gift card?')) return;
    state.walletTransactions = state.walletTransactions.filter((t) => t.giftCardId !== id);
    state.giftCards = state.giftCards.filter((c) => c.id !== id);
    saveState(); render();
  });

  document.querySelectorAll('[data-wt-del]').forEach((b) => b.onclick = () => {
    const id = Number(b.dataset.wtDel);
    if (!confirm('Delete this record?')) return;
    state.walletTransactions = state.walletTransactions.filter((t) => t.id !== id);
    saveState(); render();
  });
}
