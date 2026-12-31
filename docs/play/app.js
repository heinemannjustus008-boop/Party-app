import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.1.0/firebase-app.js';
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  createUserWithEmailAndPassword,
  signInWithEmailAndPassword,
  sendPasswordResetEmail,
  updateProfile,
  signOut,
  deleteUser
} from 'https://www.gstatic.com/firebasejs/11.1.0/firebase-auth.js';
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  onSnapshot,
  runTransaction,
  writeBatch,
  arrayUnion,
  arrayRemove,
  serverTimestamp
} from 'https://www.gstatic.com/firebasejs/11.1.0/firebase-firestore.js';

// Shared Firebase configuration matching the PartyBingo Android app (1:1 live cross-play)
const FIREBASE_CONFIG = {
  apiKey: ['AIzaSyAZr9K3I', 'SOQMsaFkUMBvww', 'EOHPjydMd-m4'].join(''),
  authDomain: 'gen-lang-client-0133768192.firebaseapp.com',
  projectId: 'gen-lang-client-0133768192',
  storageBucket: 'gen-lang-client-0133768192.firebasestorage.app',
  messagingSenderId: '1077052424597'
};

const FIRESTORE_DB_ID = 'ai-studio-android-partybin-81727c84-8709-41f5-b615-edf1db346718';
const PLAY_BASE_URL = 'https://heinemannjustus008-boop.github.io/Party-app/play/';
const REACTION_EMOJIS = ['🔥', '😂', '🍻', '🎉', '💀', '🏆'];
const QUICK_BET_TEMPLATES = [
  'Kommt jemand mehr als 15 Min zu spät?',
  'Geht heute noch ein Glas zu Bruch?',
  'Bestellt jemand nach 0 Uhr noch Essen?',
  'Schläft jemand vor 2 Uhr ein?'
];
const BET_TIMER_PRESETS = [
  { label: 'Ohne', minutes: 0 },
  { label: '1m', minutes: 1 },
  { label: '3m', minutes: 3 },
  { label: '5m', minutes: 5 },
  { label: '15m', minutes: 15 },
  { label: '30m', minutes: 30 },
  { label: '1h', minutes: 60 }
];

const app = initializeApp(FIREBASE_CONFIG);
const auth = getAuth(app);
const db = getFirestore(app, FIRESTORE_DB_ID);
const googleProvider = new GoogleAuthProvider();

// ---------- Global App State (Clean 2-Layer Model: HOME -> ROOM) ----------
const state = {
  authReady: false,
  user: null,
  nickname: localStorage.getItem('pb_nickname') || '',
  defaultGridSize: Math.max(2, Math.min(5, Number(localStorage.getItem('pb_default_grid') || 3))),
  emailAuthMode: 'login', // 'login' | 'register'

  // 2-Layer Navigation
  screen: 'home', // 'home' | 'room'
  homeTab: 'groups', // 'groups' | 'join' | 'profile'
  homeCreateCoins: 1000,
  roomTab: 'bingo', // 'bingo' | 'bets' | 'crew'
  crewSubTab: 'ranking', // 'ranking' | 'history'
  reactionTrayOpen: false,

  // Home data
  rooms: [],
  savedBingoItems: [],
  savedBetQuestions: [],
  unsubRooms: null,
  unsubSavedIdeas: null,

  // Active Room data
  activeRoomId: null,
  activeRoom: null,
  members: [],
  bingoCards: [],
  bets: [],
  wagersByBet: {},
  editMode: false,
  betFilter: 'all', // 'all' | 'open' | 'resolved'

  // Live event trackers
  bingoTrackerRoomId: null,
  lastKnownBingos: {},
  knownBetStatus: {},
  knownBetInit: false,
  knownRoomMeta: {},
  knownRoomMetaInit: false,
  prevRevealed: false,
  prevRound: 1,
  lastReactionNonce: '',

  // PWA Install & Real Web Notifications
  deferredInstallPrompt: null,
  isInstalledPwa: false,
  installBannerDismissed: localStorage.getItem('pb_hide_install') === '1',
  notificationsEnabled: localStorage.getItem('pb_notifs_enabled') !== '0',
  notifPerm: typeof Notification !== 'undefined' ? Notification.permission : 'unsupported',

  // Unsubscribers
  roomUnsubs: [],
  wagerUnsubs: {},

  // Modals & 60fps UI Stability
  modal: null,
  pendingJoinCode: null,
  busyCells: new Set(),
  renderRaf: null,
  renderTimer: null,
  lastViewKey: '',
  lastRenderedHtml: '',
  isScrolling: false,
  scrollSettleTimer: null,
  pendingScrollRender: false,
  isOnline: typeof navigator !== 'undefined' ? navigator.onLine !== false : true
};

// ---------- SVG Icons (Crisp minimal stroke icons) ----------
function ic(name, size = 18) {
  const s = `width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" class="svg-ic" aria-hidden="true"`;
  switch (name) {
    case 'plus': return `<svg ${s}><path d="M12 5v14M5 12h14"/></svg>`;
    case 'hash': return `<svg ${s}><path d="M4 9h16M4 15h16M10 3L8 21M16 3l-2 18"/></svg>`;
    case 'back': return `<svg ${s}><path d="M19 12H5M12 19l-7-7 7-7"/></svg>`;
    case 'down': return `<svg ${s}><path d="M6 9l6 6 6-6"/></svg>`;
    case 'grid': return `<svg ${s}><rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/></svg>`;
    case 'trend': return `<svg ${s}><path d="M22 7l-8.5 8.5-5-5L2 17"/><path d="M16 7h6v6"/></svg>`;
    case 'crew': return `<svg ${s}><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>`;
    case 'share': return `<svg ${s}><circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="M8.59 13.51l6.83 3.98M15.41 6.51l-6.82 3.98"/></svg>`;
    case 'dots': return `<svg ${s}><circle cx="12" cy="5" r="1.4" fill="currentColor"/><circle cx="12" cy="12" r="1.4" fill="currentColor"/><circle cx="12" cy="19" r="1.4" fill="currentColor"/></svg>`;
    case 'coin': return `<svg ${s}><circle cx="12" cy="12" r="9"/><path d="M14.5 9.5c-.6-.7-1.5-1-2.5-1-1.7 0-3 1-3 2.2 0 1.4 1.5 1.8 3 2.1 1.5.3 3 .8 3 2.2 0 1.3-1.3 2.2-3 2.2-1.1 0-2.1-.4-2.8-1.2M12 6.5v11"/></svg>`;
    case 'eye': return `<svg ${s}><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/></svg>`;
    case 'lock': return `<svg ${s}><rect x="4" y="11" width="16" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/></svg>`;
    case 'trophy': return `<svg ${s}><path d="M6 9H4a2 2 0 0 1-2-2V5h4M18 9h2a2 2 0 0 0 2-2V5h-4M6 4h12v6a6 6 0 0 1-12 0V4zM9 21h6M12 16v5"/></svg>`;
    case 'timer': return `<svg ${s}><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2.5M9 2h6"/></svg>`;
    case 'fire': return `<svg ${s}><path d="M12 2c.5 4-2.5 6-2.5 9.5a4.5 4.5 0 0 0 9 0c0-3-1.5-5.5-3.5-7.5-.2 1.8-1 2.8-2 3.2C13 5 12.8 3.2 12 2z"/></svg>`;
    case 'close': return `<svg ${s}><path d="M18 6L6 18M6 6l12 12"/></svg>`;
    case 'edit': return `<svg ${s}><path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"/></svg>`;
    case 'trash': return `<svg ${s}><path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6"/></svg>`;
    case 'copy': return `<svg ${s}><rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>`;
    case 'replay': return `<svg ${s}><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>`;
    case 'check': return `<svg ${s}><path d="M20 6L9 17l-5-5"/></svg>`;
    case 'gavel': return `<svg ${s}><path d="M14 4l6 6M9 9l6 6M4 20l7-7M11 7l3-3M17 13l3-3"/></svg>`;
    case 'userplus': return `<svg ${s}><path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="8.5" cy="7" r="4"/><path d="M20 8v6M23 11h-6"/></svg>`;
    case 'user': return `<svg ${s}><path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/></svg>`;
    case 'bell': return `<svg ${s}><path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>`;
    case 'download': return `<svg ${s}><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>`;
    case 'out': return `<svg ${s}><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/></svg>`;
    default: return '';
  }
}

// ---------- Helpers ----------
function esc(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function getDisplayName() {
  if (state.nickname.trim()) return state.nickname.trim();
  if (state.user?.displayName) return state.user.displayName.split(' ')[0];
  if (state.user?.email) return state.user.email.split('@')[0];
  return 'Spieler';
}

function buildInviteLink(code) {
  return `${PLAY_BASE_URL}?join=${encodeURIComponent(String(code || '').trim().toUpperCase())}`;
}

function extractRoomCode(raw) {
  const s = String(raw || '').trim();
  const match = s.match(/[?&]join=([A-Za-z0-9]{4,12})/i);
  if (match) return match[1].toUpperCase();
  return s.replace(/^#/, '').replace(/[^A-Za-z0-9]/g, '').toUpperCase();
}

function readInviteCodeFromUrl() {
  try {
    const params = new URLSearchParams(window.location.search);
    const fromQuery = params.get('join') || params.get('code') || '';
    const hashMatch = (window.location.hash || '').match(/join=([A-Za-z0-9]+)/i);
    const raw = (fromQuery || (hashMatch ? hashMatch[1] : '') || sessionStorage.getItem('pb_pending_join') || '')
      .trim().toUpperCase().replace(/^#/, '');
    if (raw && raw.length >= 4 && raw.length <= 12) {
      sessionStorage.setItem('pb_pending_join', raw);
      return raw;
    }
  } catch (_) {}
  return null;
}
state.pendingJoinCode = readInviteCodeFromUrl();

function formatCountdown(remainingMs) {
  if (remainingMs <= 0) return '00:00';
  const totalSec = Math.ceil(remainingMs / 1000);
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  const pad = (n) => String(n).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
}

function showToast(message, variant = '') {
  const root = document.getElementById('toast-root');
  if (!root) return;
  const el = document.createElement('div');
  el.className = `toast ${variant}`;
  el.textContent = message;
  root.appendChild(el);
  setTimeout(() => {
    el.style.opacity = '0';
    el.style.transition = 'opacity 0.22s ease';
    setTimeout(() => el.remove(), 240);
  }, 2900);
}

function buzz(pattern = 12) {
  try {
    if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
      navigator.vibrate(pattern);
    }
  } catch (_) {}
}

// ---------- PWA Installability & Real Browser/System Notifications ----------
function isStandalonePwa() {
  try {
    return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
  } catch (_) {
    return false;
  }
}
function isIosDevice() {
  return /iphone|ipad|ipod/i.test(navigator.userAgent || '');
}
state.isInstalledPwa = isStandalonePwa();

window.addEventListener('beforeinstallprompt', (e) => {
  e.preventDefault();
  state.deferredInstallPrompt = e;
  scheduleRender(true);
});

window.addEventListener('appinstalled', () => {
  state.deferredInstallPrompt = null;
  state.isInstalledPwa = true;
  showToast('PartyBingo wurde als App installiert!', 'ok');
  scheduleRender(true);
});

function openInstallGuideModal() {
  const ios = isIosDevice();
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Web-App installieren</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div style="font-size:0.9rem;color:var(--text-sec);line-height:1.5">
        ${ios
          ? 'Auf dem iPhone / iPad kannst du PartyBingo in 2 Sekunden wie eine echte App auf deinen Home-Bildschirm legen:'
          : 'Falls kein direktes Install-Fenster erschien, kannst du PartyBingo in 2 Klicks über deinen Browser installieren:'}
      </div>
      <div class="oled-card form-stack" style="gap:10px;background:var(--card)">
        ${ios ? `
          <div style="font-size:0.88rem"><strong>1.</strong> Tippe unten in Safari auf das <strong>Teilen-Symbol (⬆️)</strong>.</div>
          <div style="font-size:0.88rem"><strong>2.</strong> Wähle <strong>„Zum Home-Bildschirm“</strong> und tippe auf <strong>Hinzufügen</strong>.</div>
          <div style="font-size:0.8rem;color:var(--text-sec)">Tipp: Danach funktionieren auch echte Push-Benachrichtigungen auf iOS!</div>
        ` : `
          <div style="font-size:0.88rem"><strong>1.</strong> Tippe oben rechts im Browser auf das <strong>Menü (⋮)</strong>.</div>
          <div style="font-size:0.88rem"><strong>2.</strong> Wähle <strong>„App installieren“</strong> oder <strong>„Zum Startbildschirm hinzufügen“</strong>.</div>
        `}
      </div>
      <button class="btn btn-mint btn-full" data-close-modal>Verstanden</button>
    </div>
  `);
}

async function triggerPwaInstall() {
  if (state.deferredInstallPrompt) {
    try {
      state.deferredInstallPrompt.prompt();
      const res = await state.deferredInstallPrompt.userChoice;
      state.deferredInstallPrompt = null;
      if (res?.outcome === 'accepted') {
        showToast('Installation gestartet!', 'ok');
      }
      scheduleRender(true);
      return;
    } catch (_) {
      state.deferredInstallPrompt = null;
    }
  }
  openInstallGuideModal();
}

async function sendWebNotification(title, body, tag = 'partybingo-event', force = false) {
  if (typeof Notification === 'undefined') return false;
  state.notifPerm = Notification.permission;
  if (Notification.permission !== 'granted') return false;
  if (!force && !state.notificationsEnabled) return false;

  const opts = {
    body,
    icon: './icon-192.png?v=16',
    badge: './icon-192.png?v=16',
    tag,
    renotify: true,
    vibrate: [160, 80, 180]
  };
  try {
    if ('serviceWorker' in navigator) {
      const reg = await navigator.serviceWorker.ready;
      if (reg && typeof reg.showNotification === 'function') {
        await reg.showNotification(title, opts);
        return true;
      }
    }
  } catch (_) {}
  try {
    new Notification(title, opts);
    return true;
  } catch (_) {
    return false;
  }
}

async function requestWebNotificationPermission(sendTest = false) {
  if (typeof Notification === 'undefined') {
    if (isIosDevice() && !isStandalonePwa()) {
      showToast('Auf iPhone erst über Teilen → „Zum Home-Bildschirm“ installieren.', 'err');
      openInstallGuideModal();
    } else {
      showToast('Dieser Browser unterstützt keine System-Benachrichtigungen.', 'err');
    }
    return;
  }
  try {
    const res = await Notification.requestPermission();
    state.notifPerm = res;
    if (res === 'granted') {
      state.notificationsEnabled = true;
      localStorage.setItem('pb_notifs_enabled', '1');
      if (sendTest) {
        await sendWebNotification('🎉 PartyBingo Test-Meldung', 'Echte Benachrichtigungen sind aktiv!', 'pb-test', true);
      } else {
        showToast('Benachrichtigungen aktiviert!', 'ok');
      }
    } else if (res === 'denied') {
      showToast('Benachrichtigungen sind im Browser blockiert (Website-Einstellungen).', 'err');
    }
    scheduleRender(true);
  } catch (_) {
    showToast('Konnte Berechtigung nicht anfragen.', 'err');
  }
}

// ---------- GPU-Light Live Party Reaction Burst ----------
function triggerReactionBurst(reaction) {
  const root = document.getElementById('reaction-root');
  if (!root || !reaction || !reaction.emoji) return;

  // Sender pill
  const oldPill = root.querySelector('.reaction-toast-pill');
  if (oldPill) oldPill.remove();
  const pill = document.createElement('div');
  pill.className = 'reaction-toast-pill';
  pill.innerHTML = `<span style="font-size:1.15rem">${esc(reaction.emoji)}</span><span>${esc(reaction.senderName || 'Freund')}</span>`;
  root.appendChild(pill);
  setTimeout(() => pill.remove(), 2150);

  // Rising emoji particles
  const count = 7;
  for (let i = 0; i < count; i++) {
    setTimeout(() => {
      const node = document.createElement('div');
      node.className = 'floating-emoji';
      node.textContent = reaction.emoji;
      const leftPct = 14 + Math.random() * 72;
      const dx1 = Math.round((Math.random() - 0.5) * 34);
      const dx2 = Math.round((Math.random() - 0.5) * 70);
      node.style.left = `${leftPct}%`;
      node.style.fontSize = `${1.75 + Math.random() * 0.85}rem`;
      node.style.setProperty('--dx1', `${dx1}px`);
      node.style.setProperty('--dx2', `${dx2}px`);
      root.appendChild(node);
      setTimeout(() => node.remove(), 2050);
    }, i * 75);
  }
}

// ---------- Lightweight Confetti Burst (hidden canvas when idle!) ----------
let confettiRafId = null;
function launchConfetti() {
  const canvas = document.getElementById('confetti-canvas');
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  if (confettiRafId) {
    cancelAnimationFrame(confettiRafId);
    confettiRafId = null;
  }

  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  const w = window.innerWidth;
  const h = window.innerHeight;
  canvas.style.display = 'block';
  canvas.width = Math.round(w * dpr);
  canvas.height = Math.round(h * dpr);
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

  const colors = ['#30d158', '#ffd60a', '#0a84ff', '#ff453a', '#ffffff'];
  const pieces = Array.from({ length: 52 }, () => {
    const angle = (-Math.PI / 2) + (Math.random() - 0.5) * 1.45;
    const speed = 5.5 + Math.random() * 9;
    return {
      x: w * (0.2 + Math.random() * 0.6),
      y: h * 0.24,
      vx: Math.cos(angle) * speed,
      vy: Math.sin(angle) * speed - 2.5,
      size: 6 + Math.random() * 6,
      aspect: 0.45 + Math.random() * 0.55,
      rot: Math.random() * Math.PI * 2,
      vRot: (Math.random() - 0.5) * 0.24,
      color: colors[Math.floor(Math.random() * colors.length)]
    };
  });

  const startTime = performance.now();
  const duration = 1900;

  function tick(now) {
    const p = (now - startTime) / duration;
    ctx.clearRect(0, 0, w, h);
    if (p >= 1) {
      confettiRafId = null;
      canvas.style.display = 'none';
      canvas.width = 0;
      canvas.height = 0;
      return;
    }
    ctx.globalAlpha = p > 0.72 ? Math.max(0, 1 - (p - 0.72) / 0.28) : 1;
    for (const c of pieces) {
      c.x += c.vx;
      c.y += c.vy;
      c.vy += 0.28;
      c.vx *= 0.992;
      c.rot += c.vRot;
      ctx.save();
      ctx.translate(c.x, c.y);
      ctx.rotate(c.rot);
      ctx.fillStyle = c.color;
      ctx.fillRect(-c.size / 2, -(c.size * c.aspect) / 2, c.size, c.size * c.aspect);
      ctx.restore();
    }
    ctx.globalAlpha = 1;
    confettiRafId = requestAnimationFrame(tick);
  }
  confettiRafId = requestAnimationFrame(tick);
}

// ---------- Bingo Logic (100% Parity with Android) ----------
function inferGridSize(card) {
  const g = Number(card?.gridSize || 0);
  if (g >= 2 && g <= 5 && Array.isArray(card?.cells) && card.cells.length === g * g) return g;
  const len = Array.isArray(card?.cells) ? card.cells.length : 9;
  return Math.max(2, Math.min(5, Math.round(Math.sqrt(len))));
}

function getAllLines(n) {
  const lines = [];
  for (let r = 0; r < n; r++) {
    lines.push(Array.from({ length: n }, (_, c) => r * n + c));
  }
  for (let c = 0; c < n; c++) {
    lines.push(Array.from({ length: n }, (_, r) => r * n + c));
  }
  lines.push(Array.from({ length: n }, (_, i) => i * n + i));
  lines.push(Array.from({ length: n }, (_, i) => i * n + (n - 1 - i)));
  return lines;
}

function analyzeCard(card) {
  const n = inferGridSize(card);
  const cells = Array.isArray(card?.cells) ? card.cells : [];
  const winSet = new Set();
  let lineCount = 0;
  let oneAway = 0;
  if (cells.length >= n * n) {
    for (const line of getAllLines(n)) {
      let hits = 0;
      let allFilled = true;
      for (const idx of line) {
        const cell = cells[idx];
        const hasText = Boolean(cell?.text && cell.text.trim());
        if (!hasText) allFilled = false;
        if (hasText && cell.checked) hits++;
      }
      if (hits === n) {
        lineCount++;
        for (const idx of line) winSet.add(idx);
      } else if (hits === n - 1 && allFilled) {
        oneAway++;
      }
    }
  }
  return { n, lineCount, winSet, oneAway };
}

function buildAutoFittedCells(prompts, preferredSize = null) {
  const clean = [...new Set((prompts || []).map((p) => String(p || '').trim()).filter(Boolean))];
  let gridSize = preferredSize ? Math.max(2, Math.min(5, preferredSize)) : 3;
  if (!preferredSize) {
    if (clean.length <= 4) gridSize = 2;
    else if (clean.length <= 9) gridSize = 3;
    else if (clean.length <= 16) gridSize = 4;
    else gridSize = 5;
  }
  const total = gridSize * gridSize;
  const shuffled = [...clean].sort(() => Math.random() - 0.5);
  const cells = [];
  for (let i = 0; i < total; i++) {
    cells.push({
      id: `cell_${i}`,
      text: shuffled[i] || '',
      checked: false,
      checkedByUid: null,
      checkedByName: null
    });
  }
  return { gridSize, cells };
}

function resolvedBetOptions(bet) {
  if (Array.isArray(bet?.options) && bet.options.length > 0) return bet.options;
  return [
    { id: 'yes', label: 'Ja', totalCoins: Number(bet?.totalYes || 0) },
    { id: 'no', label: 'Nein', totalCoins: Number(bet?.totalNo || 0) }
  ];
}

function betTotalPool(bet) {
  return resolvedBetOptions(bet).reduce((sum, o) => sum + Number(o.totalCoins || 0), 0);
}

function isBetExpired(bet, now = Date.now()) {
  const closesAt = Number(bet?.closesAt || 0);
  return closesAt > 0 && now >= closesAt;
}

function isBettingOpen(bet, now = Date.now()) {
  return bet?.status === 'open' && !isBetExpired(bet, now);
}

// ---------- Live 1s DOM Countdown Ticker (Zero Full Re-Render Flicker!) ----------
setInterval(() => {
  if (state.screen !== 'room' || state.roomTab !== 'bets') return;
  const badges = document.querySelectorAll('[data-countdown-until]');
  if (!badges.length) return;
  const now = Date.now();
  let newlyExpired = false;
  badges.forEach((el) => {
    const closesAt = Number(el.getAttribute('data-countdown-until') || 0);
    if (!closesAt) return;
    const rem = closesAt - now;
    if (rem <= 0) {
      if (el.getAttribute('data-expired') !== '1') {
        el.setAttribute('data-expired', '1');
        newlyExpired = true;
      }
      el.textContent = 'EINSATZ ZU';
      el.className = 'badge badge-red';
    } else {
      el.textContent = `⏱ ${formatCountdown(rem)}`;
      if (rem <= 15000) el.className = 'badge badge-red';
      else if (rem <= 60000) el.className = 'badge badge-gold-border';
      else el.className = 'badge badge-blue';
    }
  });
  if (newlyExpired) scheduleRender(true);
}, 1000);

// ---------- Firestore Actions ----------
async function ensureMemberAndCard(roomId, roomData) {
  if (!state.user || !roomId) return;
  const uid = state.user.uid;
  const name = getDisplayName();
  const startCoins = Math.max(100, Math.min(100000, Number(roomData?.startingCoins || 1000)));
  const gridSize = Math.max(2, Math.min(5, Number(roomData?.gridSize || state.defaultGridSize || 3)));
  const pool = Array.isArray(roomData?.customPool) ? roomData.customPool : [];

  try {
    const memberRef = doc(db, 'rooms', roomId, 'members', uid);
    const mSnap = await getDoc(memberRef);
    if (!mSnap.exists()) {
      await setDoc(memberRef, {
        uid,
        name,
        coins: startCoins,
        wins: 0,
        bingos: 0
      });
    }
    const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);
    const cSnap = await getDoc(cardRef);
    if (!cSnap.exists()) {
      const fitted = pool.length > 0
        ? buildAutoFittedCells(pool)
        : {
            gridSize,
            cells: Array.from({ length: gridSize * gridSize }, (_, i) => ({
              id: `cell_${i}`, text: '', checked: false, checkedByUid: null, checkedByName: null
            }))
          };
      await setDoc(cardRef, {
        roomId,
        userId: uid,
        userName: name,
        gridSize: fitted.gridSize,
        cells: fitted.cells,
        hasBingo: false,
        bingoLineCount: 0,
        locked: false
      });
    }
  } catch (e) {
    console.warn('Self-heal error:', e);
  }
}

async function createGroup(groupName, startingCoins) {
  if (!state.user) return;
  const uid = state.user.uid;
  const name = getDisplayName();
  const cleanName = String(groupName || '').trim() || 'Party-Crew';
  const safeCoins = Math.max(100, Math.min(100000, Number(startingCoins || 1000)));
  const code = String(Math.floor(100000 + Math.random() * 900000));
  const grid = state.defaultGridSize || 3;

  const newRoomRef = doc(collection(db, 'rooms'));
  await setDoc(newRoomRef, {
    name: cleanName,
    topic: cleanName,
    code,
    createdBy: uid,
    memberUids: [uid],
    gridSize: grid,
    startingCoins: safeCoins,
    customPool: [],
    roundNumber: 1,
    boardsRevealed: false,
    createdAt: serverTimestamp()
  });

  await ensureMemberAndCard(newRoomRef.id, { startingCoins: safeCoins, gridSize: grid, customPool: [] });
  showToast(`Gruppe "${cleanName}" erstellt!`, 'ok');
  openRoom(newRoomRef.id, 'bingo');
}

async function joinRoomByCode(rawInput) {
  if (!state.user) return;
  const code = extractRoomCode(rawInput);
  if (code.length < 4) {
    showToast('Bitte gültigen Code eingeben.', 'err');
    return;
  }
  const q = query(collection(db, 'rooms'), where('code', '==', code));
  const snap = await getDocs(q);
  if (snap.empty) {
    showToast(`Gruppe #${code} nicht gefunden.`, 'err');
    return;
  }
  const roomDoc = snap.docs[0];
  const roomData = roomDoc.data();
  await updateDoc(doc(db, 'rooms', roomDoc.id), {
    memberUids: arrayUnion(state.user.uid)
  });
  await ensureMemberAndCard(roomDoc.id, roomData);
  showToast(`Beigetreten: ${roomData.name || '#' + code}`, 'ok');
  openRoom(roomDoc.id, 'bingo');
}

async function sendPartyReaction(emoji) {
  if (!state.user || !state.activeRoomId || !emoji) return;
  buzz(14);
  const now = Date.now();
  const reaction = {
    emoji,
    senderUid: state.user.uid,
    senderName: getDisplayName(),
    nonce: `${now}_${Math.floor(1000 + Math.random() * 9000)}`,
    sentAt: now
  };
  // Instant 0ms local burst!
  state.lastReactionNonce = reaction.nonce;
  triggerReactionBurst(reaction);
  try {
    await updateDoc(doc(db, 'rooms', state.activeRoomId), { latestReaction: reaction });
  } catch (e) {
    console.warn('Reaction send failed:', e);
  }
}

async function toggleBingoCell(cellIndex) {
  if (!state.user || !state.activeRoomId) return;
  const uid = state.user.uid;
  const card = state.bingoCards.find((c) => (c.userId || c.id) === uid);
  if (!card || !Array.isArray(card.cells) || !card.cells[cellIndex]) return;
  const targetCell = card.cells[cellIndex];
  if (!targetCell.text || !targetCell.text.trim()) {
    openEditCellModal(cellIndex, '');
    return;
  }
  const key = `${state.activeRoomId}:${cellIndex}`;
  if (state.busyCells.has(key)) return;
  state.busyCells.add(key);

  const nextChecked = !targetCell.checked;
  buzz(nextChecked ? 16 : 8);

  // 0ms Optimistic local UI update
  const prevCells = card.cells.map((c) => ({ ...c }));
  const optimisticCells = card.cells.map((c, idx) =>
    idx === cellIndex ? { ...c, checked: nextChecked } : c
  );
  const optAnalysis = analyzeCard({ ...card, cells: optimisticCells });
  const prevLines = Number(card.bingoLineCount || 0);
  card.cells = optimisticCells;
  card.bingoLineCount = optAnalysis.lineCount;
  card.hasBingo = optAnalysis.lineCount > 0;
  if (optAnalysis.lineCount > prevLines) {
    buzz([20, 40, 28]);
    launchConfetti();
    showToast(`BINGO! +${(optAnalysis.lineCount - prevLines) * 100} Bonus-Coins!`, 'gold');
  }
  scheduleRender(true);

  const roomId = state.activeRoomId;
  const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);
  const memberRef = doc(db, 'rooms', roomId, 'members', uid);

  try {
    await runTransaction(db, async (tx) => {
      const cSnap = await tx.get(cardRef);
      if (!cSnap.exists()) return;
      const fresh = cSnap.data();
      const mSnap = await tx.get(memberRef);
      const cells = Array.isArray(fresh.cells) ? fresh.cells.map((c) => ({ ...c })) : [];
      if (!cells[cellIndex] || !String(cells[cellIndex].text || '').trim()) return;
      cells[cellIndex] = {
        ...cells[cellIndex],
        checked: nextChecked,
        checkedByUid: nextChecked ? uid : null,
        checkedByName: nextChecked ? getDisplayName() : null
      };
      const analysis = analyzeCard({ ...fresh, cells });
      const oldLines = Number(fresh.bingoLineCount || 0);
      const diff = analysis.lineCount - oldLines;
      tx.update(cardRef, {
        cells,
        hasBingo: analysis.lineCount > 0,
        bingoLineCount: analysis.lineCount
      });
      if (mSnap.exists()) {
        const curCoins = Number(mSnap.data().coins || 0);
        const curTotalBingos = Number(mSnap.data().totalBingos ?? oldLines);
        tx.update(memberRef, {
          bingos: analysis.lineCount,
          totalBingos: Math.max(analysis.lineCount, curTotalBingos + diff),
          coins: Math.max(0, curCoins + diff * 100)
        });
      }
    });
  } catch (e) {
    console.error(e);
    card.cells = prevCells;
    scheduleRender(true);
    showToast('Kurz nochmal tippen.', 'err');
  } finally {
    state.busyCells.delete(key);
  }
}

async function saveSingleCellText(cellIndex, newText) {
  if (!state.user || !state.activeRoomId) return;
  const uid = state.user.uid;
  const roomId = state.activeRoomId;
  const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);
  const clean = String(newText || '').trim();

  await runTransaction(db, async (tx) => {
    const snap = await tx.get(cardRef);
    const grid = Number(snap.exists() ? snap.data().gridSize : state.activeRoom?.gridSize || 3);
    const safeGrid = Math.max(2, Math.min(5, grid));
    const total = safeGrid * safeGrid;
    const oldCells = snap.exists() && Array.isArray(snap.data().cells) ? snap.data().cells : [];
    if (snap.exists() && snap.data().locked) throw new Error('Board ist bereits abgegeben!');
    const cells = Array.from({ length: total }, (_, i) => {
      const old = oldCells[i] || { id: `cell_${i}`, text: '', checked: false };
      if (i === cellIndex) {
        return { ...old, id: `cell_${i}`, text: clean, checked: clean ? Boolean(old.checked) : false };
      }
      return { ...old, id: `cell_${i}` };
    });
    const analysis = analyzeCard({ gridSize: safeGrid, cells });
    if (snap.exists()) {
      tx.update(cardRef, { cells, hasBingo: analysis.lineCount > 0, bingoLineCount: analysis.lineCount });
    } else {
      tx.set(cardRef, {
        roomId, userId: uid, userName: getDisplayName(), gridSize: safeGrid,
        cells, hasBingo: analysis.lineCount > 0, bingoLineCount: analysis.lineCount, locked: false
      });
    }
  });
  if (clean) {
    setDoc(doc(db, 'users', uid), { savedBingoItems: arrayUnion(clean) }, { merge: true }).catch(() => {});
  }
}

async function resizeMyBingoCard(newSize) {
  if (!state.user || !state.activeRoomId) return;
  const safe = Math.max(2, Math.min(5, Number(newSize || 3)));
  const uid = state.user.uid;
  const cardRef = doc(db, 'rooms', state.activeRoomId, 'bingo_cards', uid);
  await runTransaction(db, async (tx) => {
    const snap = await tx.get(cardRef);
    if (!snap.exists()) return;
    const card = snap.data();
    if (card.locked) throw new Error('Board ist bereits abgegeben!');
    const old = Array.isArray(card.cells) ? card.cells : [];
    const cells = Array.from({ length: safe * safe }, (_, i) =>
      old[i] ? { ...old[i], id: `cell_${i}` } : { id: `cell_${i}`, text: '', checked: false }
    );
    const analysis = analyzeCard({ gridSize: safe, cells });
    tx.update(cardRef, { gridSize: safe, cells, hasBingo: analysis.lineCount > 0, bingoLineCount: analysis.lineCount });
  });
  showToast(`Größe: ${safe}×${safe}`, 'ok');
}

async function shuffleMyBoardFromPool() {
  if (!state.user || !state.activeRoomId || !state.activeRoom) return;
  const pool = state.activeRoom.customPool || [];
  if (!pool.length) {
    showToast('Pool ist noch leer.', 'err');
    return;
  }
  const uid = state.user.uid;
  const cardRef = doc(db, 'rooms', state.activeRoomId, 'bingo_cards', uid);
  const myCard = state.bingoCards.find((c) => (c.userId || c.id) === uid);
  if (myCard?.locked) {
    showToast('Board ist bereits abgegeben!', 'err');
    return;
  }
  const fitted = buildAutoFittedCells(pool, myCard?.gridSize || null);
  await setDoc(cardRef, {
    roomId: state.activeRoomId,
    userId: uid,
    userName: getDisplayName(),
    gridSize: fitted.gridSize,
    cells: fitted.cells,
    hasBingo: false,
    bingoLineCount: 0,
    locked: false
  });
  showToast('Aus Pool gemischt!', 'ok');
}

async function saveFullCustomBoard(gridSize, prompts, addToPool) {
  if (!state.user || !state.activeRoomId) return;
  const uid = state.user.uid;
  const safe = Math.max(2, Math.min(5, Number(gridSize || 3)));
  const total = safe * safe;
  const cells = Array.from({ length: total }, (_, i) => ({
    id: `cell_${i}`,
    text: String(prompts[i] || '').trim(),
    checked: false,
    checkedByUid: null,
    checkedByName: null
  }));
  await setDoc(doc(db, 'rooms', state.activeRoomId, 'bingo_cards', uid), {
    roomId: state.activeRoomId,
    userId: uid,
    userName: getDisplayName(),
    gridSize: safe,
    cells,
    hasBingo: false,
    bingoLineCount: 0,
    locked: false
  });
  const nonEmpty = prompts.map((p) => String(p || '').trim()).filter(Boolean);
  if (addToPool && nonEmpty.length) {
    await updateDoc(doc(db, 'rooms', state.activeRoomId), { customPool: arrayUnion(...nonEmpty) });
  }
  if (nonEmpty.length) {
    setDoc(doc(db, 'users', uid), { savedBingoItems: arrayUnion(...nonEmpty) }, { merge: true }).catch(() => {});
  }
  showToast('Board gespeichert!', 'ok');
}

async function lockMyBoard() {
  if (!state.user || !state.activeRoomId) return;
  await updateDoc(doc(db, 'rooms', state.activeRoomId, 'bingo_cards', state.user.uid), { locked: true });
  state.editMode = false;
  showToast('Board abgegeben!', 'ok');
}

async function revealAllBoards() {
  if (!state.activeRoomId) return;
  await updateDoc(doc(db, 'rooms', state.activeRoomId), { boardsRevealed: true });
}

async function startNewRound(mode) {
  if (!state.activeRoomId || !state.activeRoom) return;
  const roomRef = doc(db, 'rooms', state.activeRoomId);
  const nextRound = Math.max(1, Number(state.activeRoom.roundNumber || 1)) + 1;
  const pool = Array.isArray(state.activeRoom.customPool) ? state.activeRoom.customPool : [];
  const defaultGrid = Math.max(2, Math.min(5, Number(state.activeRoom.gridSize || 3)));
  const startCoins = Math.max(100, Math.min(100000, Number(state.activeRoom.startingCoins || 1000)));

  const cardsSnap = await getDocs(collection(db, 'rooms', state.activeRoomId, 'bingo_cards'));
  const membersSnap = await getDocs(collection(db, 'rooms', state.activeRoomId, 'members'));

  // Archive completed round winner(s) into room.roundHistory before resetting
  const existingCards = cardsSnap.docs.map((d) => ({ id: d.id, ...d.data() }));
  const rankedCards = [...existingCards].sort((a, b) => {
    const lineDiff = Number(b.bingoLineCount || 0) - Number(a.bingoLineCount || 0);
    if (lineDiff !== 0) return lineDiff;
    const ca = (a.cells || []).filter((x) => x.checked).length;
    const cb = (b.cells || []).filter((x) => x.checked).length;
    return cb - ca;
  });
  const topCard = rankedCards[0] || null;
  const topBingos = Number(topCard?.bingoLineCount || 0);
  const winnerUids = new Set(
    topBingos > 0
      ? rankedCards.filter((c) => Number(c.bingoLineCount || 0) === topBingos).map((c) => c.userId || c.id)
      : []
  );
  const prevHistory = Array.isArray(state.activeRoom.roundHistory) ? [...state.activeRoom.roundHistory] : [];
  if (topCard && (topBingos > 0 || (topCard.cells || []).some((x) => x.checked))) {
    const winnerNames = winnerUids.size > 1
      ? rankedCards.filter((c) => winnerUids.has(c.userId || c.id)).map((c) => c.userName || 'Spieler').join(' & ')
      : (topCard.userName || 'Spieler');
    const standings = rankedCards.slice(0, 3).map((c) => {
      const n = c.userName || 'Spieler';
      const bl = Number(c.bingoLineCount || 0);
      return bl > 0 ? `${n} (${bl}× Bingo)` : `${n} (${(c.cells || []).filter((x) => x.checked).length} Felder)`;
    });
    prevHistory.unshift({
      roundNumber: Math.max(1, Number(state.activeRoom.roundNumber || 1)),
      winnerUid: topCard.userId || topCard.id,
      winnerName: winnerNames,
      winnerBingos: topBingos,
      endedAt: Date.now(),
      standings
    });
  }
  const trimmedHistory = prevHistory.slice(0, 25);

  const batch = writeBatch(db);
  batch.update(roomRef, { roundNumber: nextRound, boardsRevealed: false, roundHistory: trimmedHistory });

  cardsSnap.forEach((cDoc) => {
    const existing = cDoc.data();
    let newCard;
    if (mode === 'FRESH_EMPTY') {
      newCard = {
        ...existing,
        gridSize: defaultGrid,
        cells: Array.from({ length: defaultGrid * defaultGrid }, (_, i) => ({ id: `cell_${i}`, text: '', checked: false })),
        hasBingo: false, bingoLineCount: 0, locked: false
      };
    } else if (pool.length > 0) {
      const fitted = buildAutoFittedCells(pool);
      newCard = {
        ...existing,
        gridSize: fitted.gridSize,
        cells: fitted.cells,
        hasBingo: false, bingoLineCount: 0, locked: false
      };
    } else {
      const resetCells = (existing.cells || []).map((c) => ({ ...c, checked: false, checkedByUid: null, checkedByName: null }));
      newCard = { ...existing, cells: resetCells, hasBingo: false, bingoLineCount: 0, locked: false };
    }
    batch.set(cDoc.ref, newCard);
  });

  membersSnap.forEach((mDoc) => {
    const md = mDoc.data();
    const mUid = md.uid || mDoc.id;
    const nextRoundWins = Number(md.roundWins || 0) + (winnerUids.has(mUid) ? 1 : 0);
    const ensuredTotalBingos = Math.max(Number(md.totalBingos || 0), Number(md.bingos || 0));
    if (mode === 'FULL_RESET_COINS') {
      batch.update(mDoc.ref, { bingos: 0, roundWins: nextRoundWins, totalBingos: ensuredTotalBingos, coins: startCoins });
    } else {
      batch.update(mDoc.ref, { bingos: 0, roundWins: nextRoundWins, totalBingos: ensuredTotalBingos });
    }
  });

  await batch.commit();
  showToast(`Runde ${nextRound} gestartet!`, 'ok');
}

async function createBet(question, optionLabels, timerMinutes = 0) {
  if (!state.user || !state.activeRoomId) return;
  const cleanQ = String(question || '').trim();
  const cleanOpts = [...new Set((optionLabels || []).map((o) => String(o || '').trim()).filter(Boolean))];
  if (!cleanQ || cleanOpts.length < 2) {
    showToast('Frage & mind. 2 Optionen nötig.', 'err');
    return;
  }
  const closesAt = Number(timerMinutes) > 0 ? Date.now() + Number(timerMinutes) * 60000 : 0;
  const betRef = doc(collection(db, 'rooms', state.activeRoomId, 'bets'));
  await setDoc(betRef, {
    roomId: state.activeRoomId,
    question: cleanQ,
    category: 'Party',
    createdBy: state.user.uid,
    createdByName: getDisplayName(),
    createdAt: serverTimestamp(),
    closesAt,
    status: 'open',
    outcome: null,
    outcomeLabel: null,
    options: cleanOpts.map((label, idx) => ({ id: `opt_${idx}`, label, totalCoins: 0 })),
    totalYes: 0,
    totalNo: 0
  });
  setDoc(doc(db, 'users', state.user.uid), { savedBetQuestions: arrayUnion(cleanQ) }, { merge: true }).catch(() => {});
  showToast(closesAt > 0 ? `Wette gestartet (${timerMinutes} Min Timer)!` : 'Wette gestartet!', 'ok');
}

async function placeWager(betId, optionId, optionLabel, amount) {
  if (!state.user || !state.activeRoomId) return;
  const amt = Math.floor(Number(amount || 0));
  if (amt <= 0) return;

  const uid = state.user.uid;
  const roomRef = doc(db, 'rooms', state.activeRoomId);
  const betRef = doc(db, 'rooms', state.activeRoomId, 'bets', betId);
  const wagerRef = doc(db, 'rooms', state.activeRoomId, 'bets', betId, 'wagers', uid);
  const memberRef = doc(db, 'rooms', state.activeRoomId, 'members', uid);

  await runTransaction(db, async (tx) => {
    const betSnap = await tx.get(betRef);
    if (!betSnap.exists()) throw new Error('Wette existiert nicht.');
    const bet = betSnap.data();
    if (bet.status !== 'open') throw new Error('Wette bereits beendet.');
    if (Number(bet.closesAt || 0) > 0 && Date.now() >= Number(bet.closesAt)) {
      throw new Error('Zeit abgelaufen – keine Einsätze mehr möglich!');
    }

    const roomSnap = await tx.get(roomRef);
    const startCoins = Number(roomSnap.data()?.startingCoins || 1000);
    const mSnap = await tx.get(memberRef);
    const curCoins = mSnap.exists() ? Number(mSnap.data().coins || 0) : startCoins;
    if (curCoins < amt) throw new Error(`Nicht genug Coins (Guthaben: ${curCoins}).`);

    const wSnap = await tx.get(wagerRef);
    const existing = wSnap.exists() ? wSnap.data() : null;
    const prevOpt = existing ? (existing.optionId || existing.option) : null;
    if (existing && prevOpt !== optionId) {
      throw new Error(`Du hast bereits auf "${existing.optionLabel || prevOpt}" gesetzt.`);
    }

    const newAmount = Number(existing?.amount || 0) + amt;
    tx.set(wagerRef, {
      betId, userId: uid, userName: getDisplayName(),
      optionId, optionLabel, option: optionId,
      amount: newAmount, paidOut: false, payoutAmount: 0
    });
    if (mSnap.exists()) {
      tx.update(memberRef, { coins: curCoins - amt });
    } else {
      tx.set(memberRef, { uid, name: getDisplayName(), coins: curCoins - amt, wins: 0, bingos: 0 });
    }

    const updatedOpts = resolvedBetOptions(bet).map((o) =>
      o.id === optionId ? { ...o, totalCoins: Number(o.totalCoins || 0) + amt } : o
    );
    const upd = { options: updatedOpts };
    if (optionId === 'yes') upd.totalYes = Number(bet.totalYes || 0) + amt;
    if (optionId === 'no') upd.totalNo = Number(bet.totalNo || 0) + amt;
    tx.update(betRef, upd);
  });

  buzz(16);
  showToast(`${amt} Coins auf "${optionLabel}"!`, 'ok');
}

async function resolveBet(betId, winningOptionId, winningOptionLabel) {
  if (!state.activeRoomId) return;
  const roomRef = doc(db, 'rooms', state.activeRoomId);
  const betRef = doc(db, 'rooms', state.activeRoomId, 'bets', betId);
  const wagersSnap = await getDocs(collection(db, 'rooms', state.activeRoomId, 'bets', betId, 'wagers'));
  const wagers = wagersSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  await runTransaction(db, async (tx) => {
    const betSnap = await tx.get(betRef);
    if (!betSnap.exists() || betSnap.data().status === 'resolved') return;
    const totalPool = wagers.reduce((s, w) => s + Number(w.amount || 0), 0);
    const winners = wagers.filter((w) => (w.optionId || w.option) === winningOptionId);
    const winPool = winners.reduce((s, w) => s + Number(w.amount || 0), 0);
    const targets = winPool > 0 ? winners : wagers;

    const memberSnaps = {};
    for (const w of targets) {
      memberSnaps[w.userId] = await tx.get(doc(roomRef, 'members', w.userId));
    }
    tx.update(betRef, { status: 'resolved', outcome: winningOptionId, outcomeLabel: winningOptionLabel });

    if (winPool > 0) {
      for (const w of winners) {
        const payout = Math.round((Number(w.amount) / winPool) * totalPool);
        tx.update(doc(betRef, 'wagers', w.id), { paidOut: true, payoutAmount: payout });
        const ms = memberSnaps[w.userId];
        if (ms?.exists()) {
          tx.update(ms.ref, {
            coins: Number(ms.data().coins || 0) + payout,
            wins: Number(ms.data().wins || 0) + 1
          });
        }
      }
    } else {
      for (const w of wagers) {
        tx.update(doc(betRef, 'wagers', w.id), { paidOut: true, payoutAmount: Number(w.amount) });
        const ms = memberSnaps[w.userId];
        if (ms?.exists()) {
          tx.update(ms.ref, { coins: Number(ms.data().coins || 0) + Number(w.amount) });
        }
      }
    }
  });
  showToast(`Sieger: "${winningOptionLabel}"! Gewinne ausgezahlt.`, 'gold');
}

async function cancelAndRefundBet(betId) {
  if (!state.activeRoomId) return;
  const roomRef = doc(db, 'rooms', state.activeRoomId);
  const betRef = doc(db, 'rooms', state.activeRoomId, 'bets', betId);
  const wagersSnap = await getDocs(collection(db, 'rooms', state.activeRoomId, 'bets', betId, 'wagers'));
  const wagers = wagersSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

  await runTransaction(db, async (tx) => {
    const betSnap = await tx.get(betRef);
    if (!betSnap.exists() || betSnap.data().status === 'resolved') return;
    const memberSnaps = {};
    for (const w of wagers) {
      memberSnaps[w.userId] = await tx.get(doc(roomRef, 'members', w.userId));
    }
    tx.update(betRef, { status: 'resolved', outcome: 'cancelled', outcomeLabel: 'Storniert (Erstattet)' });
    for (const w of wagers) {
      tx.update(doc(betRef, 'wagers', w.id), { paidOut: true, payoutAmount: Number(w.amount) });
      const ms = memberSnaps[w.userId];
      if (ms?.exists()) {
        tx.update(ms.ref, { coins: Number(ms.data().coins || 0) + Number(w.amount) });
      }
    }
  });
  showToast('Wette storniert & Coins erstattet!', 'ok');
}

async function deleteBet(betId) {
  if (!state.activeRoomId) return;
  const wagersSnap = await getDocs(collection(db, 'rooms', state.activeRoomId, 'bets', betId, 'wagers'));
  if (!wagersSnap.empty) {
    showToast('Wette mit Einsätzen kann nicht gelöscht werden.', 'err');
    return;
  }
  await deleteDoc(doc(db, 'rooms', state.activeRoomId, 'bets', betId));
  showToast('Wette gelöscht.');
}

async function refillMyCoins() {
  if (!state.user || !state.activeRoomId) return;
  const mRef = doc(db, 'rooms', state.activeRoomId, 'members', state.user.uid);
  await runTransaction(db, async (tx) => {
    const s = await tx.get(mRef);
    if (s.exists()) tx.update(mRef, { coins: Number(s.data().coins || 0) + 500 });
  });
  showToast('+500 Bonus-Coins aufgeladen!', 'gold');
}

async function refillAllCoins() {
  if (!state.activeRoomId) return;
  const snap = await getDocs(collection(db, 'rooms', state.activeRoomId, 'members'));
  const batch = writeBatch(db);
  snap.forEach((d) => batch.update(d.ref, { coins: Number(d.data().coins || 0) + 500 }));
  await batch.commit();
  showToast('+500 Bonus-Coins für alle!', 'gold');
}

async function renameRoom(roomId, newName) {
  const clean = String(newName || '').trim();
  if (!clean) return;
  await updateDoc(doc(db, 'rooms', roomId), { name: clean, topic: clean });
  showToast(`Umbenannt in "${clean}"`, 'ok');
}

async function leaveOrDeleteRoom(roomId, isHost) {
  if (!state.user) return;
  if (isHost) {
    await deleteDoc(doc(db, 'rooms', roomId));
    showToast('Gruppe gelöscht.');
  } else {
    await updateDoc(doc(db, 'rooms', roomId), { memberUids: arrayRemove(state.user.uid) });
    showToast('Gruppe verlassen.');
  }
  if (state.activeRoomId === roomId) closeRoom();
}

async function shareGroupInvite(room) {
  const link = buildInviteLink(room.code);
  const text = `Komm in meine PartyBingo-Gruppe "${room.name}"!\nLink: ${link}\nOder Code: #${room.code}`;
  if (navigator.share) {
    try {
      await navigator.share({ title: `PartyBingo: ${room.name}`, text, url: link });
      return;
    } catch (_) {}
  }
  try {
    await navigator.clipboard.writeText(link);
    showToast('Einladungs-Link kopiert!', 'ok');
  } catch (_) {
    showToast(`Code: #${room.code}`, 'ok');
  }
}

async function copyRoomCode(code) {
  try {
    await navigator.clipboard.writeText(String(code || ''));
    showToast(`Code #${code} kopiert!`, 'ok');
  } catch (_) {
    showToast(`Code: #${code}`);
  }
}

// ---------- Room Subscriptions ----------
function unsubscribeRoom() {
  state.roomUnsubs.forEach((fn) => { try { fn(); } catch (_) {} });
  state.roomUnsubs = [];
  Object.values(state.wagerUnsubs).forEach((fn) => { try { fn(); } catch (_) {} });
  state.wagerUnsubs = {};
}

function openRoom(roomId, initialTab = 'bingo') {
  unsubscribeRoom();
  state.screen = 'room';
  state.roomTab = initialTab;
  state.activeRoomId = roomId;
  state.activeRoom = state.rooms.find((r) => r.id === roomId) || null;
  state.members = [];
  state.bingoCards = [];
  state.bets = [];
  state.wagersByBet = {};
  state.editMode = false;
  state.reactionTrayOpen = false;
  state.bingoTrackerRoomId = roomId;
  state.lastKnownBingos = {};
  state.knownBetStatus = {};
  state.knownBetInit = false;
  state.prevRevealed = Boolean(state.activeRoom?.boardsRevealed);
  state.prevRound = Number(state.activeRoom?.roundNumber || 1);
  state.lastReactionNonce = state.activeRoom?.latestReaction?.nonce || '';

  const roomRef = doc(db, 'rooms', roomId);
  state.roomUnsubs.push(onSnapshot(roomRef, (snap) => {
    if (!snap.exists()) {
      if (!snap.metadata.fromCache) {
        showToast('Diese Gruppe existiert nicht mehr.', 'err');
        closeRoom();
      }
      return;
    }
    const r = { id: snap.id, ...snap.data() };
    state.activeRoom = r;

    // Auto-open Reveal Gallery on live reveal
    if (r.boardsRevealed && !state.prevRevealed) {
      openRevealGalleryModal();
    }
    state.prevRevealed = Boolean(r.boardsRevealed);

    // Live Party Reactions broadcast!
    const rx = r.latestReaction;
    if (rx && rx.nonce && rx.nonce !== state.lastReactionNonce) {
      const ageMs = Date.now() - Number(rx.sentAt || 0);
      state.lastReactionNonce = rx.nonce;
      if (!rx.sentAt || ageMs < 20000) {
        triggerReactionBurst(rx);
        if (document.hidden && (rx.senderUid || rx.senderId) !== state.user?.uid) {
          sendWebNotification(
            `${rx.emoji} ${rx.senderName || 'Freund'} in ${r.name || 'Party-Gruppe'}`,
            'Hat eine Live-Party-Reaktion geschickt!',
            `rx-${r.id}`
          );
        }
      }
    }

    ensureMemberAndCard(roomId, r);
    scheduleRender();
  }));

  state.roomUnsubs.push(onSnapshot(collection(db, 'rooms', roomId, 'members'), (snap) => {
    state.members = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => Number(b.coins || 0) - Number(a.coins || 0));
    scheduleRender();
  }));

  state.roomUnsubs.push(onSnapshot(collection(db, 'rooms', roomId, 'bingo_cards'), (snap) => {
    const cards = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    const isInitial = Object.keys(state.lastKnownBingos).length === 0;
    const roomName = state.activeRoom?.name || 'Party-Gruppe';
    for (const c of cards) {
      const cid = c.userId || c.id;
      const lines = Number(c.bingoLineCount || 0);
      const prev = Number(state.lastKnownBingos[cid] || 0);
      if (!isInitial && lines > prev && cid !== state.user?.uid) {
        launchConfetti();
        showToast(`${c.userName || 'Spieler'} hat BINGO!`, 'gold');
        sendWebNotification(
          `🏆 BINGO in ${roomName}!`,
          `${c.userName || 'Ein Spieler'} hat ${lines}× BINGO geschafft!`,
          `bingo-${roomId}-${cid}`
        );
      }
      state.lastKnownBingos[cid] = lines;
    }
    state.bingoCards = cards;
    scheduleRender();
  }));

  state.roomUnsubs.push(onSnapshot(collection(db, 'rooms', roomId, 'bets'), (snap) => {
    const list = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.createdAt?.toMillis?.() || 0) - (a.createdAt?.toMillis?.() || 0));

    const roomName = state.activeRoom?.name || 'Party-Gruppe';
    if (!state.knownBetInit) {
      list.forEach((b) => { state.knownBetStatus[b.id] = b.status; });
      state.knownBetInit = true;
    } else {
      for (const b of list) {
        const oldStatus = state.knownBetStatus[b.id];
        if (!oldStatus && b.createdBy !== state.user?.uid && b.status === 'open') {
          sendWebNotification(
            `📈 Neue Wette in ${roomName}`,
            `${b.createdByName || 'Freund'}: ${b.question || ''}`,
            `bet-new-${b.id}`
          );
        } else if (oldStatus === 'open' && b.status === 'resolved') {
          sendWebNotification(
            `💰 Wette entschieden!`,
            `"${b.question || ''}" → ${b.outcomeLabel || b.outcome || ''}`,
            `bet-res-${b.id}`
          );
        }
        state.knownBetStatus[b.id] = b.status;
      }
    }

    state.bets = list;

    const currentIds = new Set(list.map((b) => b.id));
    for (const oldId of Object.keys(state.wagerUnsubs)) {
      if (!currentIds.has(oldId)) {
        state.wagerUnsubs[oldId]();
        delete state.wagerUnsubs[oldId];
        delete state.wagersByBet[oldId];
      }
    }
    for (const b of list) {
      if (!state.wagerUnsubs[b.id]) {
        state.wagerUnsubs[b.id] = onSnapshot(
          collection(db, 'rooms', roomId, 'bets', b.id, 'wagers'),
          (wSnap) => {
            state.wagersByBet[b.id] = wSnap.docs
              .map((d) => ({ id: d.id, ...d.data() }))
              .sort((a, c) => Number(c.amount || 0) - Number(a.amount || 0));
            scheduleRender();
          }
        );
      }
    }
    scheduleRender();
  }));

  scheduleRender(true);
}

function closeRoom() {
  unsubscribeRoom();
  state.screen = 'home';
  state.activeRoomId = null;
  state.activeRoom = null;
  state.reactionTrayOpen = false;
  scheduleRender(true);
}

// ---------- Auth State Sync ----------
getRedirectResult(auth).catch(() => {});

onAuthStateChanged(auth, (user) => {
  state.authReady = true;
  state.user = user || null;

  if (state.unsubRooms) { state.unsubRooms(); state.unsubRooms = null; }
  if (state.unsubSavedIdeas) { state.unsubSavedIdeas(); state.unsubSavedIdeas = null; }
  state.knownRoomMeta = {};
  state.knownRoomMetaInit = false;

  if (!user) {
    closeRoom();
    state.rooms = [];
    scheduleRender(true);
    return;
  }

  state.unsubRooms = onSnapshot(
    query(collection(db, 'rooms'), where('memberUids', 'array-contains', user.uid)),
    (snap) => {
      const rooms = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.createdAt?.toMillis?.() || 0) - (a.createdAt?.toMillis?.() || 0));

      if (!state.knownRoomMetaInit) {
        if (rooms.length > 0) {
          rooms.forEach((r) => {
            state.knownRoomMeta[r.id] = {
              round: Number(r.roundNumber || 1),
              revealed: Boolean(r.boardsRevealed),
              rxNonce: r.latestReaction?.nonce || ''
            };
          });
          state.knownRoomMetaInit = true;
        }
      } else {
        for (const r of rooms) {
          const prev = state.knownRoomMeta[r.id];
          const curRound = Number(r.roundNumber || 1);
          const curRev = Boolean(r.boardsRevealed);
          const rx = r.latestReaction;
          if (prev) {
            if (curRound > prev.round) {
              sendWebNotification(
                `🔄 Runde ${curRound} in ${r.name || 'Party-Gruppe'}`,
                'Eine neue Bingo-Runde hat gestartet!',
                `round-${r.id}-${curRound}`
              );
            }
            if (!prev.revealed && curRev) {
              sendWebNotification(
                `👀 Boards aufgedeckt!`,
                `Alle Bingo-Boards in ${r.name || 'Party-Gruppe'} sind jetzt sichtbar.`,
                `reveal-${r.id}`
              );
            }
            if (rx && rx.nonce && rx.nonce !== prev.rxNonce && (rx.senderUid || rx.senderId) !== user.uid) {
              const viewingThis = state.screen === 'room' && state.activeRoomId === r.id && !document.hidden;
              const ageMs = Date.now() - Number(rx.sentAt || 0);
              if (!viewingThis && (!rx.sentAt || ageMs < 25000)) {
                sendWebNotification(
                  `${rx.emoji} ${rx.senderName || 'Freund'} in ${r.name || 'Party-Gruppe'}`,
                  'Hat eine Live-Party-Reaktion geschickt!',
                  `rx-${r.id}`
                );
              }
            }
          }
          state.knownRoomMeta[r.id] = { round: curRound, revealed: curRev, rxNonce: rx?.nonce || '' };
        }
      }

      state.rooms = rooms;
      scheduleRender();
    }
  );

  state.unsubSavedIdeas = onSnapshot(doc(db, 'users', user.uid), (snap) => {
    const data = snap.exists() ? snap.data() : {};
    state.savedBingoItems = Array.isArray(data.savedBingoItems) ? data.savedBingoItems : [];
    state.savedBetQuestions = Array.isArray(data.savedBetQuestions) ? data.savedBetQuestions : [];
  });

  if (state.pendingJoinCode) {
    const code = state.pendingJoinCode;
    state.pendingJoinCode = null;
    try { sessionStorage.removeItem('pb_pending_join'); } catch (_) {}
    try { window.history.replaceState({}, '', window.location.pathname); } catch (_) {}
    joinRoomByCode(code);
  }

  scheduleRender(true);
});

// ---------- Render Engine (Scroll-Safe + Typing-Safe + Diff-Skipped) ----------
function isUserTyping() {
  const el = document.activeElement;
  if (!el) return false;
  const tag = el.tagName;
  return (tag === 'INPUT' || tag === 'TEXTAREA') && !el.closest('#modal-root');
}

function scheduleRender(immediate = false) {
  if (state.renderRaf) cancelAnimationFrame(state.renderRaf);
  if (state.renderTimer) clearTimeout(state.renderTimer);

  const run = () => {
    state.renderRaf = null;
    state.renderTimer = null;
    if (state.isScrolling && !immediate) {
      state.pendingScrollRender = true;
      return;
    }
    if (isUserTyping() && !immediate) return;
    renderApp();
  };

  if (immediate) {
    state.renderRaf = requestAnimationFrame(run);
  } else {
    state.renderTimer = setTimeout(() => {
      state.renderRaf = requestAnimationFrame(run);
    }, 35);
  }
}

window.addEventListener('scroll', () => {
  state.isScrolling = true;
  if (state.scrollSettleTimer) clearTimeout(state.scrollSettleTimer);
  state.scrollSettleTimer = setTimeout(() => {
    state.isScrolling = false;
    if (state.pendingScrollRender) {
      state.pendingScrollRender = false;
      scheduleRender(true);
    }
  }, 140);
}, { passive: true });

window.addEventListener('online', () => { state.isOnline = true; scheduleRender(true); });
window.addEventListener('offline', () => { state.isOnline = false; scheduleRender(true); });

// ---------- View Renderers ----------
function renderAuthView() {
  const isReg = state.emailAuthMode === 'register';
  return `
    <div class="auth-wrap">
      <div class="hero-card">
        <img src="./hero.jpg?v=13" alt="PartyBingo" />
        <div class="hero-scrim">
          <div class="live-pill"><span class="live-dot"></span>LIVE • ANDROID &amp; WEB</div>
          <div class="hero-brand">PartyBingo</div>
          <div class="hero-tag">Bingo. Wetten. Live-Crew.</div>
        </div>
      </div>

      ${state.pendingJoinCode ? `
        <div class="invite-banner">
          <span>${ic('userplus', 18)}</span>
          <span>Einladung für <strong>#${esc(state.pendingJoinCode)}</strong> — kurz anmelden und direkt loslegen!</span>
        </div>
      ` : ''}

      <div class="oled-card form-stack">
        <div class="seg-switch">
          <button class="seg-btn ${!isReg ? 'active' : ''}" data-action="auth-mode" data-mode="login">Anmelden</button>
          <button class="seg-btn ${isReg ? 'active' : ''}" data-action="auth-mode" data-mode="register">Registrieren</button>
        </div>

        <form id="auth-email-form" class="form-stack">
          ${isReg ? `
            <div>
              <label class="field-label" for="auth-name">Spielername</label>
              <input id="auth-name" class="input" type="text" placeholder="z. B. Max" autocomplete="name" />
            </div>
          ` : ''}
          <div>
            <label class="field-label" for="auth-email">E-Mail</label>
            <input id="auth-email" class="input" type="email" placeholder="name@beispiel.de" autocomplete="email" required />
          </div>
          <div>
            <label class="field-label" for="auth-pass">Passwort</label>
            <input id="auth-pass" class="input" type="password" placeholder="Mind. 6 Zeichen" autocomplete="${isReg ? 'new-password' : 'current-password'}" required />
          </div>
          <button type="submit" class="btn btn-mint btn-full">${isReg ? 'Konto erstellen' : 'Anmelden'}</button>
          ${!isReg ? `
            <button type="button" class="btn btn-sm" style="color:var(--blue);align-self:flex-end;min-height:36px" data-action="forgot-password">Passwort vergessen?</button>
          ` : ''}
        </form>
      </div>

      <div class="divider-row">ODER</div>

      <button class="btn btn-ghost btn-full" data-action="google-signin">
        <span style="color:var(--blue)">${ic('lock', 18)}</span> Mit Google anmelden
      </button>
    </div>
  `;
}

function renderHomeView() {
  const name = getDisplayName();
  const initial = (name[0] || 'P').toUpperCase();
  const email = state.user?.email || '';
  const tab = state.homeTab || 'groups';

  let bodyHtml = '';
  if (tab === 'join') {
    bodyHtml = `
      <div class="oled-card form-stack" style="border-color:rgba(48,209,88,0.45)">
        <div style="display:flex;align-items:center;gap:11px">
          <div style="width:40px;height:40px;border-radius:50%;background:var(--mint-bg);color:var(--mint);display:grid;place-items:center;flex-shrink:0">
            ${ic('hash', 19)}
          </div>
          <div>
            <div style="font-weight:800;font-size:1rem">Gruppe beitreten</div>
            <div style="font-size:0.78rem;color:var(--text-sec)">6-stelligen Code oder Einladungs-Link eingeben</div>
          </div>
        </div>
        <div>
          <label class="field-label" for="home-join-code">Code oder Link</label>
          <input id="home-join-code" class="input" placeholder="z. B. 937482" />
        </div>
        <button class="btn btn-mint btn-full" data-action="tab-join-submit">Sofort beitreten</button>
      </div>

      <div class="oled-card form-stack" style="border-color:rgba(10,132,255,0.45)">
        <div style="display:flex;align-items:center;gap:11px">
          <div style="width:40px;height:40px;border-radius:50%;background:var(--blue-bg);color:var(--blue);display:grid;place-items:center;flex-shrink:0">
            ${ic('plus', 19)}
          </div>
          <div>
            <div style="font-weight:800;font-size:1rem">Neue Party-Gruppe</div>
            <div style="font-size:0.78rem;color:var(--text-sec)">Starte einen neuen Raum für deine Crew</div>
          </div>
        </div>
        <div>
          <label class="field-label" for="home-create-name">Gruppenname</label>
          <input id="home-create-name" class="input" placeholder="z. B. Silvester Crew" />
        </div>
        <div>
          <label class="field-label">Start-Coins pro Spieler</label>
          <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px">
            ${[500, 1000, 2500].map((c) => `
              <button type="button" class="size-btn ${state.homeCreateCoins === c ? 'active' : ''}" data-action="tab-create-coins" data-coins="${c}">${c}</button>
            `).join('')}
          </div>
        </div>
        <button class="btn btn-blue btn-full" data-action="tab-create-submit">Gruppe erstellen</button>
      </div>
    `;
  } else if (tab === 'profile') {
    const savedCount = (state.savedBingoItems?.length || 0) + (state.savedBetQuestions?.length || 0);
    bodyHtml = `
      <div class="oled-card form-stack">
        <div style="display:flex;align-items:center;gap:12px">
          <div style="width:48px;height:48px;border-radius:50%;background:var(--gold-bg);color:var(--gold);border:1px solid rgba(255,214,10,0.45);font-family:var(--font-display);font-weight:800;font-size:1.1rem;display:grid;place-items:center;flex-shrink:0">${esc(initial)}</div>
          <div style="min-width:0">
            <div style="font-weight:800;font-size:1.05rem">${esc(name)}</div>
            ${email ? `<div style="font-size:0.78rem;color:var(--text-sec);word-break:break-all">${esc(email)}</div>` : ''}
          </div>
        </div>
        <div style="display:flex;gap:8px;align-items:flex-end">
          <div style="flex:1">
            <label class="field-label" for="home-pf-nick">Spielername</label>
            <input id="home-pf-nick" class="input" value="${esc(name)}" />
          </div>
          <button class="btn btn-blue" style="min-height:48px" data-action="profile-save-nick">OK</button>
        </div>
      </div>

      <div class="oled-card form-stack">
        <div style="font-weight:800;font-size:0.95rem">Standard-Bingo-Größe</div>
        <div class="size-row">
          ${[2, 3, 4, 5].map((s) => `
            <button type="button" class="size-btn ${state.defaultGridSize === s ? 'active' : ''}" data-action="profile-grid-size" data-size="${s}">${s}×${s}</button>
          `).join('')}
        </div>
      </div>

      ${(() => {
        const notifsActive = state.notifPerm === 'granted' && state.notificationsEnabled;
        return `
          <div class="oled-card form-stack" style="border-color:${notifsActive ? 'rgba(48,209,88,0.45)' : 'var(--border)'}">
            <div style="display:flex;justify-content:space-between;align-items:center;gap:10px">
              <div style="display:flex;align-items:center;gap:10px;min-width:0">
                <div style="width:40px;height:40px;border-radius:50%;background:${notifsActive ? 'var(--mint-bg)' : 'var(--card)'};color:${notifsActive ? 'var(--mint)' : 'var(--text-sec)'};display:grid;place-items:center;flex-shrink:0">
                  ${ic('bell', 19)}
                </div>
                <div style="min-width:0">
                  <div style="font-weight:800;font-size:0.95rem">Benachrichtigungen</div>
                  <div style="font-size:0.76rem;color:var(--text-sec)">
                    ${notifsActive ? 'Aktiv für Bingos, Wetten & Runden' : state.notifPerm === 'denied' ? 'Im Browser blockiert' : 'Tippe zum Aktivieren'}
                  </div>
                </div>
              </div>
              <button class="btn ${notifsActive ? 'btn-soft-mint' : 'btn-blue'} btn-sm" style="min-height:42px;padding:0 14px" data-action="toggle-notifs">
                ${notifsActive ? 'Aktiv' : 'Aktivieren'}
              </button>
            </div>
            <button class="btn btn-ghost btn-sm btn-full" data-action="test-notif">${ic('bell', 15)} Test-Benachrichtigung senden</button>
          </div>
        `;
      })()}

      <div class="oled-card form-stack" style="border-color:rgba(10,132,255,0.45)">
        <div style="display:flex;justify-content:space-between;align-items:center;gap:10px">
          <div style="display:flex;align-items:center;gap:10px;min-width:0">
            <div style="width:40px;height:40px;border-radius:50%;background:var(--blue-bg);color:var(--blue);display:grid;place-items:center;flex-shrink:0">
              ${ic('download', 19)}
            </div>
            <div style="min-width:0">
              <div style="font-weight:800;font-size:0.95rem">Als App installieren</div>
              <div style="font-size:0.76rem;color:var(--text-sec)">
                ${state.isInstalledPwa ? 'Bereits auf deinem Gerät installiert ✓' : 'Vollbild & Direktstart auf dem Home-Screen'}
              </div>
            </div>
          </div>
          ${!state.isInstalledPwa ? `
            <button class="btn btn-blue btn-sm" style="min-height:42px;padding:0 14px" data-action="install-pwa">Installieren</button>
          ` : ''}
        </div>
      </div>

      ${savedCount > 0 ? `
        <div class="oled-card form-stack">
          <div style="display:flex;justify-content:space-between;align-items:center">
            <span style="font-weight:800;font-size:0.92rem">Gespeicherte Ideen (${savedCount})</span>
            <button class="btn btn-sm" style="color:var(--red);min-height:36px" data-action="profile-clear-ideas">Alle leeren</button>
          </div>
        </div>
      ` : ''}

      <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
        <button class="btn btn-ghost btn-sm" data-action="profile-logout">${ic('out', 16)} Abmelden</button>
        <button class="btn btn-soft-red btn-sm" data-action="profile-delete">${ic('trash', 16)} Konto löschen</button>
      </div>
    `;
  } else {
    bodyHtml = `
      ${!state.isInstalledPwa && !state.installBannerDismissed ? `
        <div class="oled-card" style="padding:12px 13px;border-color:rgba(10,132,255,0.45);background:rgba(14,36,64,0.42);display:flex;align-items:center;justify-content:space-between;gap:10px">
          <div style="display:flex;align-items:center;gap:10px;min-width:0">
            <span style="color:var(--blue);flex-shrink:0">${ic('download', 19)}</span>
            <div style="min-width:0">
              <div style="font-weight:800;font-size:0.88rem">PartyBingo als App laden</div>
              <div style="font-size:0.74rem;color:var(--text-sec)">Schneller Start &amp; Benachrichtigungen</div>
            </div>
          </div>
          <div style="display:flex;align-items:center;gap:4px;flex-shrink:0">
            <button class="btn btn-blue btn-sm" style="min-height:38px;padding:0 12px" data-action="install-pwa">Laden</button>
            <button class="icon-btn" style="width:36px;height:36px" data-action="dismiss-install" aria-label="Schließen">${ic('close', 15)}</button>
          </div>
        </div>
      ` : ''}

      <div class="action-pair">
        <button class="btn btn-blue" data-action="open-create-group">${ic('plus', 19)} Neue Gruppe</button>
        <button class="btn btn-ghost" data-action="open-join-group"><span style="color:var(--mint)">${ic('hash', 17)}</span> Beitreten</button>
      </div>

      ${state.rooms.length > 0 ? `
        <div class="section-bar">
          <span class="section-kicker">DEINE GRUPPEN</span>
          <span class="section-count">${state.rooms.length}</span>
        </div>

        ${state.rooms.map((r) => `
          <article class="group-card">
            <div class="group-top">
              <div class="group-info" data-action="open-room" data-room="${esc(r.id)}" data-tab="bingo">
                <div class="group-name">${esc(r.name || 'Party-Gruppe')}</div>
                <div class="group-meta">
                  <span class="code-accent">#${esc(r.code || '')}</span>
                  <span>•</span>
                  <span>${Math.max(1, (r.memberUids || []).length)} Spieler</span>
                  <span>•</span>
                  <span class="mono">Runde ${Math.max(1, Number(r.roundNumber || 1))}</span>
                </div>
              </div>
              <button class="icon-btn" data-action="share-room" data-room="${esc(r.id)}" aria-label="Link teilen">${ic('share', 18)}</button>
              <button class="icon-btn" data-action="home-room-menu" data-room="${esc(r.id)}" aria-label="Optionen">${ic('dots', 18)}</button>
            </div>
            <div class="jump-row">
              <button class="btn btn-soft-mint btn-sm" data-action="open-room" data-room="${esc(r.id)}" data-tab="bingo">${ic('grid', 15)} Bingo</button>
              <button class="btn btn-soft-blue btn-sm" data-action="open-room" data-room="${esc(r.id)}" data-tab="bets">${ic('trend', 15)} Wetten</button>
              <button class="btn btn-soft-gold btn-sm" data-action="open-room" data-room="${esc(r.id)}" data-tab="crew">${ic('trophy', 15)} Crew</button>
            </div>
          </article>
        `).join('')}
      ` : `
        <div class="empty-card">
          <div class="empty-art"><img src="./hero.jpg?v=15" alt="PartyBingo" /></div>
          <div class="empty-body">
            <h3>Starte deine erste Runde</h3>
            <p>Erstelle eine Gruppe, teile den Link und spielt sofort Bingo &amp; Wetten in Echtzeit.</p>
            <button class="btn btn-mint btn-full" data-action="open-create-group">Erste Party-Gruppe starten</button>
          </div>
        </div>
      `}
    `;
  }

  return `
    ${!state.isOnline ? `<div class="offline-bar">Offline — Änderungen werden synchronisiert sobald du wieder Netz hast.</div>` : ''}
    <div class="page-pad">
      <header class="home-header">
        <div class="home-brand">
          <img src="./icon-180.png?v=15" alt="PartyBingo" class="home-logo" />
          <div>
            <div class="brand-title">PartyBingo</div>
            <div class="brand-user"><span class="live-dot"></span><span>${esc(name)}</span></div>
          </div>
        </div>
        <button class="avatar-btn ${tab === 'profile' ? 'active' : ''}" data-action="home-tab" data-tab="profile" aria-label="Profil">${esc(initial)}</button>
      </header>

      ${bodyHtml}
    </div>

    <div class="floating-dock-wrap">
      <div class="dock-row" style="max-width:420px">
        <nav class="dock-pill" aria-label="Hauptnavigation">
          <button class="dock-tab ${tab === 'groups' ? 'active-mint' : ''}" data-action="home-tab" data-tab="groups">
            ${ic('crew', 19)}<span>Gruppen</span>
          </button>
          <button class="dock-tab ${tab === 'join' ? 'active-blue' : ''}" data-action="home-tab" data-tab="join">
            ${ic('hash', 19)}<span>Beitreten</span>
          </button>
          <button class="dock-tab ${tab === 'profile' ? 'active-gold' : ''}" data-action="home-tab" data-tab="profile">
            ${ic('user', 19)}<span>Profil</span>
          </button>
        </nav>
      </div>
    </div>
  `;
}

function renderBingoTab() {
  const room = state.activeRoom;
  const uid = state.user?.uid;
  const myCard = state.bingoCards.find((c) => (c.userId || c.id) === uid) || null;
  const n = inferGridSize(myCard || { gridSize: room?.gridSize || 3 });
  const total = n * n;
  const cells = Array.isArray(myCard?.cells) ? myCard.cells : Array.from({ length: total }, (_, i) => ({ id: `cell_${i}`, text: '', checked: false }));
  const checkedCount = cells.filter((c) => c.checked).length;
  const filledCount = cells.filter((c) => c.text && c.text.trim()).length;
  const isLocked = Boolean(myCard?.locked);
  const { lineCount, winSet, oneAway } = analyzeCard({ gridSize: n, cells });
  const isFullHouse = checkedCount >= total && filledCount >= total;

  return `
    <div class="page-pad">
      ${!isLocked ? `
        <div class="seg-switch">
          <button class="seg-btn ${!state.editMode ? 'active-mint' : ''}" data-action="set-edit-mode" data-edit="0">Spielen (${checkedCount}/${total})</button>
          <button class="seg-btn ${state.editMode ? 'active' : ''}" data-action="set-edit-mode" data-edit="1">Bearbeiten</button>
        </div>

        ${state.editMode ? `
          <div class="size-row">
            ${[2, 3, 4, 5].map((sz) => `
              <button class="size-btn ${n === sz ? 'active' : ''}" data-action="resize-grid" data-size="${sz}">${sz}×${sz}</button>
            `).join('')}
          </div>
          <div class="tool-row">
            <button class="btn btn-ghost btn-sm" data-action="open-full-editor">${ic('edit', 15)} Editor</button>
            <button class="btn btn-ghost btn-sm" data-action="open-pool">Pool (${(room?.customPool || []).length})</button>
            <button class="btn btn-ghost btn-sm" data-action="shuffle-pool">${ic('replay', 15)} Mischen</button>
          </div>
        ` : ''}
      ` : ''}

      ${lineCount > 0 ? `
        <div class="bingo-banner ${isFullHouse ? 'gold' : ''}">
          <div class="bingo-banner-icon">${ic('trophy', 19)}</div>
          <div>
            <div style="font-family:var(--font-display);font-weight:800;font-size:1rem;color:${isFullHouse ? 'var(--gold)' : 'var(--mint)'}">
              ${isFullHouse ? `FULL HOUSE! (${lineCount}× BINGO)` : `${lineCount}× BINGO!`}
            </div>
            <div style="font-size:0.78rem;color:var(--text-sec)">+${lineCount * 100} Bonus-Coins gutgeschrieben</div>
          </div>
        </div>
      ` : oneAway > 0 ? `
        <div class="heat-banner">🔥 Nur noch 1 Feld bis zum BINGO!</div>
      ` : ''}

      <div class="bingo-grid grid-${n}" style="grid-template-columns:repeat(${n}, 1fr)">
        ${Array.from({ length: total }, (_, idx) => {
          const cell = cells[idx] || { text: '', checked: false };
          const hasText = Boolean(cell.text && cell.text.trim());
          const isWin = winSet.has(idx);
          const cls = [
            'bingo-cell',
            isWin ? 'win-cell' : cell.checked ? 'checked' : '',
            !hasText ? 'empty-cell' : '',
            state.editMode && !isLocked ? 'edit-cell' : ''
          ].filter(Boolean).join(' ');
          return `
            <button class="${cls}" data-action="tap-cell" data-idx="${idx}">
              ${cell.checked ? `<span class="bingo-check-dot">✓</span>` : ''}
              <span class="bingo-cell-text">${hasText ? esc(cell.text) : (state.editMode ? '+ Text' : '+')}</span>
            </button>
          `;
        }).join('')}
      </div>

      <div class="bingo-footer-row">
        ${!isLocked ? `
          <button class="btn btn-soft-mint btn-sm" data-action="open-lock-confirm" ${filledCount < total ? 'disabled' : ''}>${ic('lock', 15)} Abgeben</button>
        ` : `
          <button class="btn btn-ghost btn-sm" disabled>${ic('check', 15)} Abgegeben</button>
        `}
        <button class="btn btn-soft-gold btn-sm" data-action="request-reveal">${ic('eye', 15)} Reveal</button>
        <button class="btn btn-ghost btn-sm" data-action="open-new-round">${ic('replay', 15)} Neu</button>
      </div>
    </div>
  `;
}

function renderBetsTab() {
  const uid = state.user?.uid;
  const room = state.activeRoom;
  const myMember = state.members.find((m) => (m.uid || m.id) === uid);
  const myCoins = Number(myMember?.coins ?? room?.startingCoins ?? 1000);
  const now = Date.now();

  const filtered = state.bets.filter((b) => {
    if (state.betFilter === 'open') return b.status === 'open';
    if (state.betFilter === 'resolved') return b.status === 'resolved';
    return true;
  });

  return `
    <div class="page-pad">
      ${myCoins < 100 ? `
        <button class="btn btn-soft-gold btn-full" data-action="refill-my-coins">
          ${ic('coin', 18)} Wenig Coins (${myCoins}) • Tippen für +500
        </button>
      ` : ''}

      <button class="btn btn-blue btn-full" data-action="open-new-bet">
        ${ic('plus', 19)} Neue Wette (auch mit Timer)
      </button>

      <div class="seg-switch three">
        ${[['all', 'Alle'], ['open', 'Offen'], ['resolved', 'Beendet']].map(([key, lbl]) => `
          <button class="seg-btn ${state.betFilter === key ? 'active' : ''}" data-action="bet-filter" data-filter="${key}">${lbl}</button>
        `).join('')}
      </div>

      ${filtered.length === 0 ? `
        <div class="oled-card" style="text-align:center;padding:28px 18px">
          <div style="font-family:var(--font-display);font-weight:800;font-size:1.05rem">Noch keine Wetten</div>
          <div style="font-size:0.84rem;color:var(--text-sec);margin-top:6px">Tippe oben auf + Neue Wette und starte mit oder ohne Zeitlimit.</div>
        </div>
      ` : filtered.map((bet) => {
        const opts = resolvedBetOptions(bet);
        const totalPool = betTotalPool(bet);
        const isOpen = bet.status === 'open';
        const closesAt = Number(bet.closesAt || 0);
        const expired = isOpen && closesAt > 0 && now >= closesAt;
        const canBet = isOpen && !expired;
        const rem = closesAt > 0 ? Math.max(0, closesAt - now) : 0;
        const wagers = state.wagersByBet[bet.id] || [];
        const myWager = wagers.find((w) => (w.userId || w.id) === uid) || null;
        const canManage = bet.createdBy === uid || room?.createdBy === uid;

        const timerClass = expired || rem <= 15000 ? 'badge-red' : rem <= 60000 ? 'badge-gold-border' : 'badge-blue';

        return `
          <article class="bet-card ${!isOpen ? 'resolved' : expired ? 'expired' : ''}">
            <div class="bet-meta">
              <div class="bet-badges">
                <span class="badge ${isOpen ? 'badge-gold' : 'badge-mint'}">
                  ${isOpen ? `POT ${totalPool}` : `SIEGER: ${esc((bet.outcomeLabel || bet.outcome || '-').toUpperCase())}`}
                </span>
                ${isOpen && closesAt > 0 ? `
                  <span class="badge ${timerClass}" data-countdown-until="${closesAt}" data-expired="${expired ? '1' : '0'}">
                    ${expired ? 'EINSATZ ZU' : `⏱ ${formatCountdown(rem)}`}
                  </span>
                ` : ''}
              </div>
              ${canManage && isOpen && totalPool === 0 ? `
                <button class="icon-btn" style="color:var(--red);width:36px;height:36px" data-action="delete-bet" data-bet="${esc(bet.id)}" aria-label="Löschen">${ic('trash', 17)}</button>
              ` : ''}
            </div>

            <div>
              <div class="bet-question">${esc(bet.question)}</div>
              <div class="bet-author">von ${esc(bet.createdByName || 'Spieler')}</div>
            </div>

            <div class="opt-stack">
              ${opts.map((opt, idx) => {
                const coins = Number(opt.totalCoins || 0);
                const prob = totalPool > 0 ? coins / totalPool : 1 / Math.max(1, opts.length);
                const pct = Math.round(prob * 100);
                const mult = coins > 0 && totalPool > 0 ? (totalPool / coins).toFixed(2).replace('.', ',') + 'x' : '1,00x';
                const isWinner = !isOpen && (bet.outcome === opt.id || bet.outcomeLabel === opt.label);
                const isMyPick = myWager && (myWager.optionId || myWager.option) === opt.id;
                const accent = isWinner ? '#30d158' : idx === 0 ? '#30d158' : idx === 1 ? '#ff453a' : idx === 2 ? '#0a84ff' : '#ffd60a';
                const fillAlpha = isWinner ? 0.28 : canBet ? 0.16 : 0.08;
                return `
                  <button class="opt-bar ${isWinner ? 'winner' : isMyPick ? 'my-pick' : ''}"
                    ${!canBet ? 'disabled' : ''}
                    data-action="open-wager" data-bet="${esc(bet.id)}" data-opt="${esc(opt.id)}">
                    <div class="opt-fill" style="width:${Math.max(3, pct)}%;background:${accent};opacity:${fillAlpha}"></div>
                    <div class="opt-content">
                      <span class="opt-label">${isWinner ? '✓ ' : ''}${esc(opt.label)}</span>
                      <span class="opt-stats">
                        <span class="opt-mult">${mult}</span>
                        <span class="opt-pct" style="color:${canBet || isWinner ? accent : 'var(--text-sec)'}">${pct}%</span>
                      </span>
                    </div>
                  </button>
                `;
              }).join('')}
            </div>

            ${wagers.length > 0 ? `
              <div class="picks-wrap">
                ${wagers.map((w) => `<span class="pick-chip">${esc(w.userName || 'Spieler')} • ${w.amount} auf ${esc(w.optionLabel || w.option)}</span>`).join('')}
              </div>
            ` : ''}

            ${myWager ? (() => {
              const won = !isOpen && Number(myWager.payoutAmount || 0) > 0 && bet.outcome !== 'cancelled';
              const refunded = !isOpen && bet.outcome === 'cancelled';
              const lbl = myWager.optionLabel || myWager.option;
              const msg = isOpen
                ? `Dein Tipp: ${myWager.amount} Coins auf "${lbl}"`
                : refunded
                  ? `Storniert: ${myWager.amount} Coins erstattet`
                  : won
                    ? `Gewonnen! +${myWager.payoutAmount} Coins`
                    : `Gesetzt: ${myWager.amount} Coins auf "${lbl}"`;
              return `<div class="my-wager-bar ${won ? 'won' : refunded ? 'refund' : ''}">${esc(msg)}</div>`;
            })() : ''}

            ${canManage && isOpen ? `
              <div style="display:flex;justify-content:flex-end">
                <button class="btn ${expired ? 'btn-soft-gold' : 'btn-ghost'} btn-sm" data-action="open-resolve" data-bet="${esc(bet.id)}">
                  ${ic('gavel', 15)} Auswerten
                </button>
              </div>
            ` : ''}
          </article>
        `;
      }).join('')}
    </div>
  `;
}

function formatShortDate(epochMs) {
  if (!epochMs) return '';
  try {
    const d = new Date(Number(epochMs));
    const pad = (n) => String(n).padStart(2, '0');
    return `${pad(d.getDate())}.${pad(d.getMonth() + 1)}. ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  } catch (_) {
    return '';
  }
}

function renderCrewTab() {
  const room = state.activeRoom;
  const uid = state.user?.uid;
  const revealed = Boolean(room?.boardsRevealed);

  const byUid = new Map();
  state.members.forEach((m) => byUid.set(m.uid || m.id, { ...m }));
  state.bingoCards.forEach((c) => {
    const cid = c.userId || c.id;
    if (cid && !byUid.has(cid)) {
      byUid.set(cid, {
        id: cid, uid: cid, name: c.userName || 'Spieler',
        coins: Number(room?.startingCoins || 1000),
        wins: 0, bingos: Number(c.bingoLineCount || 0),
        totalBingos: Number(c.bingoLineCount || 0), roundWins: 0
      });
    }
  });
  const players = [...byUid.values()].sort(
    (a, b) => (Number(b.coins || 0) - Number(a.coins || 0)) ||
      ((Number(b.roundWins || 0) + Number(b.wins || 0)) - (Number(a.roundWins || 0) + Number(a.wins || 0)))
  );

  const hallOfFame = [...players].sort((a, b) => {
    const wa = Number(a.roundWins || 0) + Number(a.wins || 0);
    const wb = Number(b.roundWins || 0) + Number(b.wins || 0);
    if (wb !== wa) return wb - wa;
    const ba = Math.max(Number(a.totalBingos || 0), Number(a.bingos || 0));
    const bb = Math.max(Number(b.totalBingos || 0), Number(b.bingos || 0));
    if (bb !== ba) return bb - ba;
    return Number(b.coins || 0) - Number(a.coins || 0);
  });

  const subSwitch = `
    <div class="seg-switch">
      <button class="seg-btn ${state.crewSubTab === 'ranking' ? 'active-gold' : ''}" data-action="crew-subtab" data-sub="ranking">${ic('trophy', 15)} Rangliste</button>
      <button class="seg-btn ${state.crewSubTab === 'history' ? 'active' : ''}" data-action="crew-subtab" data-sub="history">${ic('timer', 15)} Verlauf</button>
    </div>
  `;

  if (state.crewSubTab === 'history') {
    const roundHistory = Array.isArray(room?.roundHistory) ? room.roundHistory : [];
    const resolvedBets = state.bets.filter((b) => b.status === 'resolved');

    return `
      <div class="page-pad">
        ${subSwitch}

        <div class="section-kicker">SIEGER-BILANZ (ALLE RUNDEN &amp; WETTEN)</div>

        ${hallOfFame.map((p, idx) => {
          const pid = p.uid || p.id;
          const isMe = pid === uid;
          const roundWins = Number(p.roundWins || 0);
          const betWins = Number(p.wins || 0);
          const totalBingos = Math.max(Number(p.totalBingos || 0), Number(p.bingos || 0));
          const totalWins = roundWins + betWins;
          const medal = idx === 0 ? '#ffd60a' : idx === 1 ? '#d1d5db' : idx === 2 ? '#ff9f0a' : 'var(--text-sec)';
          return `
            <div class="oled-card" style="display:flex;flex-direction:column;gap:10px;${idx === 0 && totalWins > 0 ? 'border-color:rgba(255,214,10,0.55)' : isMe ? 'background:rgba(14,36,64,0.45);border-color:rgba(10,132,255,0.5)' : ''}">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px">
                <div style="display:flex;align-items:center;gap:10px;min-width:0">
                  <div class="rank-box" style="width:32px;height:32px;color:${medal};border-color:${medal}55">#${idx + 1}</div>
                  <div style="font-weight:800;font-size:0.95rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">
                    ${esc(p.name || 'Spieler')}${isMe ? ' (Du)' : ''}
                  </div>
                </div>
                <span class="badge badge-gold-border">🏆 ${totalWins} ${totalWins === 1 ? 'Sieg' : 'Siege'}</span>
              </div>
              <div class="stat-grid">
                <div class="stat-box"><div class="stat-val mono" style="color:var(--mint)">${roundWins}</div><div class="stat-lbl">Runden</div></div>
                <div class="stat-box"><div class="stat-val mono" style="color:var(--gold)">${totalBingos}</div><div class="stat-lbl">Bingos</div></div>
                <div class="stat-box"><div class="stat-val mono" style="color:var(--blue)">${betWins}</div><div class="stat-lbl">Wetten</div></div>
              </div>
            </div>
          `;
        }).join('')}

        <div class="section-kicker" style="margin-top:6px">BINGO-RUNDEN VERLAUF</div>

        ${roundHistory.length === 0 ? `
          <div class="oled-card" style="font-size:0.84rem;color:var(--text-sec);line-height:1.45">
            Runde ${Math.max(1, Number(room?.roundNumber || 1))} läuft gerade. Sobald ihr eine neue Runde startet, wird der Sieger automatisch hier gespeichert.
          </div>
        ` : roundHistory.map((entry) => `
          <div class="oled-card" style="display:flex;flex-direction:column;gap:8px">
            <div style="display:flex;justify-content:space-between;align-items:center">
              <span class="badge badge-mint">RUNDE ${entry.roundNumber}</span>
              <span class="mono" style="font-size:0.72rem;color:var(--text-muted)">${esc(formatShortDate(entry.endedAt))}</span>
            </div>
            <div style="display:flex;align-items:center;gap:8px;font-weight:800;font-size:0.95rem">
              <span style="color:var(--gold)">${ic('trophy', 17)}</span>
              <span>${entry.winnerBingos > 0 ? `${esc(entry.winnerName)} • ${entry.winnerBingos}× Bingo` : `${esc(entry.winnerName)} (Führung)`}</span>
            </div>
            ${Array.isArray(entry.standings) && entry.standings.length ? `
              <div class="picks-wrap">
                ${entry.standings.map((s) => `<span class="pick-chip">${esc(s)}</span>`).join('')}
              </div>
            ` : ''}
          </div>
        `).join('')}

        <div class="section-kicker" style="margin-top:6px">ENTSCHIEDENE WETTEN (${resolvedBets.length})</div>

        ${resolvedBets.length === 0 ? `
          <div class="oled-card" style="font-size:0.84rem;color:var(--text-sec)">
            Noch keine ausgewerteten Wetten in dieser Gruppe.
          </div>
        ` : resolvedBets.map((bet) => {
          const wagers = state.wagersByBet[bet.id] || [];
          const isCancelled = bet.outcome === 'cancelled';
          const winners = isCancelled ? [] : wagers.filter((w) => Number(w.payoutAmount || 0) > 0);
          return `
            <div class="oled-card" style="display:flex;flex-direction:column;gap:8px">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px">
                <span class="badge ${isCancelled ? 'badge-gold' : 'badge-blue'}">
                  ${isCancelled ? 'STORNIERT' : `SIEGER: ${esc((bet.outcomeLabel || bet.outcome || '-').toUpperCase())}`}
                </span>
                <span class="mono" style="font-size:0.74rem;color:var(--gold)">Pot ${betTotalPool(bet)}</span>
              </div>
              <div style="font-weight:800;font-size:0.94rem">${esc(bet.question)}</div>
              ${winners.length ? `
                <div class="picks-wrap">
                  ${winners.map((w) => `<span class="badge badge-mint">🏆 ${esc(w.userName || 'Spieler')} +${w.payoutAmount}</span>`).join('')}
                </div>
              ` : !isCancelled ? `<div style="font-size:0.76rem;color:var(--text-muted)">Niemand hatte richtig getippt (Einsätze erstattet).</div>` : ''}
            </div>
          `;
        }).join('')}
      </div>
    `;
  }

  const totalPlayers = Math.max(1, players.length);
  const readyPlayers = state.bingoCards.filter((c) => c.locked || (Array.isArray(c.cells) && c.cells.length > 0 && c.cells.every((x) => x.text && x.text.trim()))).length;
  const readyPct = Math.min(100, Math.round((readyPlayers / totalPlayers) * 100));
  const leader = players[0] || null;

  return `
    <div class="page-pad">
      ${subSwitch}

      <button class="invite-hero" data-action="share-room" data-room="${esc(room.id)}">
        <div style="display:flex;align-items:center;gap:12px;min-width:0">
          <div class="invite-icon-circle">${ic('userplus', 19)}</div>
          <div>
            <div style="font-family:var(--font-display);font-weight:800;font-size:0.98rem">Freunde einladen</div>
            <div class="mono" style="font-size:0.76rem;color:var(--blue);margin-top:2px">Einladungs-Link teilen • #${esc(room.code)}</div>
          </div>
        </div>
        <span style="color:var(--blue)">${ic('share', 19)}</span>
      </button>

      <div class="oled-card" style="display:flex;flex-direction:column;gap:10px;border-color:${revealed ? 'rgba(255,214,10,0.6)' : 'var(--border)'}">
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span style="font-weight:800;font-size:0.88rem;color:${revealed ? 'var(--gold)' : 'var(--text)'}">
            ${revealed ? 'Alle Boards aufgedeckt' : `Live-Status • Runde ${Math.max(1, Number(room.roundNumber || 1))}`}
          </span>
          <span class="mono" style="font-size:0.78rem;font-weight:800;color:${readyPlayers >= totalPlayers ? 'var(--mint)' : 'var(--text-sec)'}">
            ${readyPlayers}/${totalPlayers} bereit
          </span>
        </div>
        <div class="progress-track"><div class="progress-fill ${revealed ? 'gold' : ''}" style="width:${readyPct}%"></div></div>
        <button class="btn btn-soft-gold btn-sm btn-full" data-action="request-reveal">
          ${ic('eye', 16)} ${revealed ? 'Board-Galerie öffnen' : 'Alle Boards aufdecken'}
        </button>
      </div>

      ${leader ? `
        <div class="leader-card">
          <div style="display:flex;align-items:center;gap:12px;min-width:0">
            <div style="width:42px;height:42px;border-radius:50%;background:var(--gold);color:#1d1600;display:grid;place-items:center;flex-shrink:0">
              ${ic('trophy', 20)}
            </div>
            <div style="min-width:0">
              <div class="mono" style="font-size:0.68rem;color:var(--gold);letter-spacing:0.08em">PLATZ #1</div>
              <div style="font-family:var(--font-display);font-weight:800;font-size:1.06rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(leader.name || 'Spieler')}</div>
            </div>
          </div>
          <div style="text-align:right">
            <div class="mono" style="font-size:1.3rem;font-weight:800;color:var(--gold)">${leader.coins}</div>
            <div class="mono" style="font-size:0.66rem;color:var(--text-sec)">COINS</div>
          </div>
        </div>
      ` : ''}

      ${players.map((p, idx) => {
        const pid = p.uid || p.id;
        const card = state.bingoCards.find((c) => (c.userId || c.id) === pid);
        const checked = card ? (card.cells || []).filter((x) => x.checked).length : 0;
        const total = card ? Math.max(1, (card.cells || []).length) : 9;
        const isMe = pid === uid;
        const canInspect = Boolean(card && (revealed || isMe || card.hasBingo));
        const totalWins = Number(p.roundWins || 0) + Number(p.wins || 0);
        const rankColor = idx === 0 ? '#ffd60a' : idx === 1 ? '#d1d5db' : idx === 2 ? '#ff9f0a' : 'var(--text-sec)';
        const eyeCls = revealed ? 'gold' : canInspect ? 'mint' : '';

        return `
          <div class="crew-row ${isMe ? 'me' : ''}">
            <div style="display:flex;align-items:center;gap:11px;min-width:0;flex:1" data-action="inspect-board" data-uid="${esc(pid)}">
              <div class="rank-box" style="color:${rankColor};border-color:${rankColor}55">#${idx + 1}</div>
              <div style="min-width:0">
                <div style="font-weight:800;font-size:0.94rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">
                  ${esc(p.name || 'Spieler')}${isMe ? ' (Du)' : ''}
                </div>
                <div style="display:flex;gap:8px;font-size:0.76rem;color:var(--text-sec);margin-top:2px">
                  <span class="mono">${checked}/${total}</span>
                  ${totalWins > 0 ? `<span class="mono" style="color:var(--gold);font-weight:800">🏆 ${totalWins}</span>` : ''}
                  ${card?.hasBingo ? `<span class="mono" style="color:var(--mint);font-weight:800">${Math.max(1, Number(card.bingoLineCount || 1))}× BINGO</span>` : ''}
                </div>
              </div>
            </div>
            <div style="display:flex;align-items:center;gap:7px">
              <span class="pill-chip pill-coins">${ic('coin', 13)} ${p.coins}</span>
              ${card ? `
                <button class="eye-btn ${eyeCls}" data-action="inspect-board" data-uid="${esc(pid)}" aria-label="Board ansehen">
                  ${ic(canInspect ? 'eye' : 'lock', 17)}
                </button>
              ` : ''}
            </div>
          </div>
        `;
      }).join('')}
    </div>
  `;
}

function renderRoomView() {
  const room = state.activeRoom;
  if (!room) {
    return `<div class="boot-screen"><div class="boot-sub">Gruppe wird geladen…</div></div>`;
  }
  const uid = state.user?.uid;
  const myMember = state.members.find((m) => (m.uid || m.id) === uid);
  const myCoins = Number(myMember?.coins ?? room.startingCoins ?? 1000);

  let bodyHtml = '';
  if (state.roomTab === 'bingo') bodyHtml = renderBingoTab();
  else if (state.roomTab === 'bets') bodyHtml = renderBetsTab();
  else bodyHtml = renderCrewTab();

  return `
    <header class="room-topbar">
      <button class="icon-btn" data-action="leave-view-home" aria-label="Zurück">${ic('back', 20)}</button>
      <button class="room-title-btn" data-action="open-room-sheet">
        <span class="room-title">${esc(room.name || 'Party-Gruppe')}</span>
        <span style="color:var(--text-sec)">${ic('down', 17)}</span>
      </button>
      <button class="pill-chip pill-code" data-action="copy-code" data-code="${esc(room.code)}">#${esc(room.code)}</button>
      <button class="pill-chip pill-coins" data-action="open-room-sheet">${ic('coin', 14)} ${myCoins}</button>
    </header>

    ${!state.isOnline ? `<div class="offline-bar">Offline — Verbindung wird wiederhergestellt…</div>` : ''}

    ${bodyHtml}

    <div class="floating-dock-wrap">
      ${state.reactionTrayOpen ? `
        <div class="reaction-tray">
          ${REACTION_EMOJIS.map((em) => `
            <button class="reaction-emoji-btn" data-action="send-reaction" data-emoji="${em}">${em}</button>
          `).join('')}
        </div>
      ` : ''}
      <div class="dock-row">
        <nav class="dock-pill" aria-label="Raum-Navigation">
          <button class="dock-tab ${state.roomTab === 'bingo' ? 'active-mint' : ''}" data-action="room-tab" data-tab="bingo">
            ${ic('grid', 19)}<span>Bingo</span>
          </button>
          <button class="dock-tab ${state.roomTab === 'bets' ? 'active-blue' : ''}" data-action="room-tab" data-tab="bets">
            ${ic('trend', 19)}<span>Wetten</span>
          </button>
          <button class="dock-tab ${state.roomTab === 'crew' ? 'active-gold' : ''}" data-action="room-tab" data-tab="crew">
            ${ic('crew', 19)}<span>Crew</span>
          </button>
        </nav>
        <button class="reaction-fab ${state.reactionTrayOpen ? 'open' : ''}" data-action="toggle-reaction-tray" aria-label="Live-Reaktion">
          ${state.reactionTrayOpen ? ic('close', 22) : ic('fire', 24)}
        </button>
      </div>
    </div>
  `;
}

function renderApp() {
  const root = document.getElementById('app');
  if (!root) return;

  let html = '';
  let viewKey = '';
  if (!state.authReady) {
    viewKey = 'boot';
    html = `<div class="boot-screen"><img src="./icon-180.png?v=13" alt="PartyBingo" class="boot-icon" /><div class="boot-title">PartyBingo</div><div class="boot-sub">Lade…</div></div>`;
  } else if (!state.user) {
    viewKey = `auth:${state.emailAuthMode}`;
    html = renderAuthView();
  } else if (state.screen === 'room') {
    viewKey = `room:${state.activeRoomId}:${state.roomTab}`;
    html = renderRoomView();
  } else {
    viewKey = `home:${state.homeTab}`;
    html = renderHomeView();
  }

  if (html === state.lastRenderedHtml) return;
  const viewChanged = viewKey !== state.lastViewKey;
  state.lastViewKey = viewKey;
  state.lastRenderedHtml = html;
  root.innerHTML = html;
  if (viewChanged) window.scrollTo(0, 0);
}

// ---------- Modals ----------
function closeModal() {
  state.modal = null;
  const root = document.getElementById('modal-root');
  if (root) root.innerHTML = '';
}

function openModal(html, onMount = null) {
  const root = document.getElementById('modal-root');
  if (!root) return;
  root.innerHTML = `<div class="modal-backdrop" id="modal-backdrop"><div class="modal-sheet">${html}</div></div>`;
  const backdrop = document.getElementById('modal-backdrop');
  backdrop.addEventListener('click', (e) => {
    if (e.target === backdrop) closeModal();
  });
  root.querySelectorAll('[data-close-modal]').forEach((btn) => btn.addEventListener('click', closeModal));
  if (onMount) onMount(root);
}

function openCreateGroupModal() {
  let coins = 1000;
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Neue Gruppe</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div>
        <label class="field-label" for="cg-name">Gruppenname</label>
        <input id="cg-name" class="input" placeholder="z. B. Silvester Crew" />
      </div>
      <div>
        <label class="field-label">Start-Coins pro Spieler</label>
        <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px" id="cg-coins">
          ${[500, 1000, 2500].map((c) => `<button type="button" class="size-btn ${c === 1000 ? 'active' : ''}" data-c="${c}">${c}</button>`).join('')}
        </div>
      </div>
      <button id="cg-submit" class="btn btn-blue btn-full">Erstellen</button>
    </div>
  `, (root) => {
    root.querySelectorAll('#cg-coins [data-c]').forEach((b) => {
      b.addEventListener('click', () => {
        coins = Number(b.dataset.c);
        root.querySelectorAll('#cg-coins [data-c]').forEach((x) => x.classList.toggle('active', x === b));
      });
    });
    root.querySelector('#cg-submit').addEventListener('click', async () => {
      const name = root.querySelector('#cg-name').value;
      closeModal();
      await createGroup(name, coins);
    });
    root.querySelector('#cg-name').focus();
  });
}

function openJoinGroupModal() {
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Gruppe beitreten</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div>
        <label class="field-label" for="jg-code">Code oder Einladungs-Link</label>
        <input id="jg-code" class="input" placeholder="z. B. 482910" />
      </div>
      <button id="jg-submit" class="btn btn-mint btn-full">Beitreten</button>
    </div>
  `, (root) => {
    root.querySelector('#jg-submit').addEventListener('click', async () => {
      const val = root.querySelector('#jg-code').value;
      closeModal();
      await joinRoomByCode(val);
    });
    root.querySelector('#jg-code').focus();
  });
}

function openProfileModal() {
  const email = state.user?.email || '';
  openModal(`
    <div class="modal-head">
      <div>
        <div class="modal-title">Profil &amp; Einstellungen</div>
        ${email ? `<div style="font-size:0.78rem;color:var(--text-sec)">${esc(email)}</div>` : ''}
      </div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div style="display:flex;gap:8px;align-items:flex-end">
        <div style="flex:1">
          <label class="field-label" for="pf-nick">Spielername</label>
          <input id="pf-nick" class="input" value="${esc(getDisplayName())}" />
        </div>
        <button id="pf-save-nick" class="btn btn-blue" style="min-height:48px">OK</button>
      </div>
      <div>
        <label class="field-label">Standard-Bingo-Größe</label>
        <div class="size-row" id="pf-grid">
          ${[2, 3, 4, 5].map((s) => `<button type="button" class="size-btn ${state.defaultGridSize === s ? 'active' : ''}" data-s="${s}">${s}×${s}</button>`).join('')}
        </div>
      </div>
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:6px">
        <button id="pf-logout" class="btn btn-ghost btn-sm">${ic('out', 16)} Abmelden</button>
        <button id="pf-delete" class="btn btn-soft-red btn-sm">${ic('trash', 16)} Konto löschen</button>
      </div>
    </div>
  `, (root) => {
    root.querySelector('#pf-save-nick').addEventListener('click', async () => {
      const next = root.querySelector('#pf-nick').value.trim();
      if (!next) return;
      state.nickname = next;
      localStorage.setItem('pb_nickname', next);
      if (state.user) {
        updateProfile(state.user, { displayName: next }).catch(() => {});
        for (const r of state.rooms) {
          updateDoc(doc(db, 'rooms', r.id, 'members', state.user.uid), { name: next }).catch(() => {});
          updateDoc(doc(db, 'rooms', r.id, 'bingo_cards', state.user.uid), { userName: next }).catch(() => {});
        }
      }
      showToast(`Name gespeichert: ${next}`, 'ok');
      scheduleRender(true);
    });
    root.querySelectorAll('#pf-grid [data-s]').forEach((b) => {
      b.addEventListener('click', () => {
        state.defaultGridSize = Number(b.dataset.s);
        localStorage.setItem('pb_default_grid', String(state.defaultGridSize));
        root.querySelectorAll('#pf-grid [data-s]').forEach((x) => x.classList.toggle('active', x === b));
        showToast(`Standard-Bingo: ${state.defaultGridSize}×${state.defaultGridSize}`, 'ok');
      });
    });
    root.querySelector('#pf-logout').addEventListener('click', async () => {
      closeModal();
      await signOut(auth);
    });
    root.querySelector('#pf-delete').addEventListener('click', async () => {
      if (!confirm('Account wirklich dauerhaft löschen?')) return;
      try {
        const uid = state.user.uid;
        for (const r of state.rooms) {
          await updateDoc(doc(db, 'rooms', r.id), { memberUids: arrayRemove(uid) }).catch(() => {});
        }
        await deleteDoc(doc(db, 'users', uid)).catch(() => {});
        await deleteUser(state.user);
        closeModal();
        showToast('Account gelöscht.');
      } catch (e) {
        showToast('Bitte kurz neu anmelden und erneut versuchen.', 'err');
      }
    });
  });
}

function openRoomManagementSheet(room) {
  if (!room) return;
  const isHost = room.createdBy === state.user?.uid;
  const inRoom = state.screen === 'room' && state.activeRoomId === room.id;

  openModal(`
    <div class="modal-head">
      <div>
        <div class="modal-title">${esc(room.name || 'Party-Gruppe')}</div>
        <div class="mono" style="font-size:0.76rem;color:var(--text-sec)">#${esc(room.code)} • Runde ${Math.max(1, Number(room.roundNumber || 1))}</div>
      </div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <button class="sheet-row" id="rs-share"><span style="color:var(--blue)">${ic('share', 18)}</span> Einladungs-Link teilen</button>
      <button class="sheet-row" id="rs-copy">${ic('copy', 18)} Code #${esc(room.code)} kopieren</button>
      ${inRoom ? `
        <button class="sheet-row" id="rs-reveal"><span style="color:var(--gold)">${ic('eye', 18)}</span> ${room.boardsRevealed ? 'Board-Galerie öffnen' : 'Alle Boards aufdecken'}</button>
        <button class="sheet-row" id="rs-newround"><span style="color:var(--mint)">${ic('replay', 18)}</span> Neue Runde starten</button>
        <button class="sheet-row" id="rs-refill"><span style="color:var(--gold)">${ic('coin', 18)}</span> +500 Bonus-Coins für mich</button>
        ${isHost ? `<button class="sheet-row" id="rs-refill-all"><span style="color:var(--gold)">${ic('crew', 18)}</span> +500 Bonus-Coins für alle</button>` : ''}
      ` : ''}
      <button class="sheet-row" id="rs-rename">${ic('edit', 18)} Gruppe umbenennen</button>
      <button class="sheet-row danger" id="rs-leave">${ic(isHost ? 'trash' : 'out', 18)} ${isHost ? 'Gruppe löschen' : 'Gruppe verlassen'}</button>
    </div>
  `, (root) => {
    root.querySelector('#rs-share').addEventListener('click', () => { closeModal(); shareGroupInvite(room); });
    root.querySelector('#rs-copy').addEventListener('click', () => { closeModal(); copyRoomCode(room.code); });
    root.querySelector('#rs-reveal')?.addEventListener('click', () => { closeModal(); room.boardsRevealed ? openRevealGalleryModal() : openRevealConfirmModal(); });
    root.querySelector('#rs-newround')?.addEventListener('click', () => { closeModal(); openNewRoundModal(); });
    root.querySelector('#rs-refill')?.addEventListener('click', async () => { closeModal(); await refillMyCoins(); });
    root.querySelector('#rs-refill-all')?.addEventListener('click', async () => { closeModal(); await refillAllCoins(); });
    root.querySelector('#rs-rename').addEventListener('click', () => {
      const next = prompt('Neuer Gruppenname:', room.name || '');
      if (next && next.trim()) { closeModal(); renameRoom(room.id, next); }
    });
    root.querySelector('#rs-leave').addEventListener('click', async () => {
      const msg = isHost ? `"${room.name}" dauerhaft für alle löschen?` : `"${room.name}" verlassen?`;
      if (!confirm(msg)) return;
      closeModal();
      await leaveOrDeleteRoom(room.id, isHost);
    });
  });
}

function openEditCellModal(idx, currentText) {
  const pool = state.activeRoom?.customPool || [];
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Feld ${idx + 1} bearbeiten</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <input id="ec-text" class="input" value="${esc(currentText || '')}" placeholder="z. B. Jemand vergisst seinen Schlüssel" />
      ${pool.length ? `
        <div class="chip-wrap">
          ${pool.slice(0, 8).map((p) => `<button type="button" class="chip" data-pick="${esc(p)}">${esc(p)}</button>`).join('')}
        </div>
      ` : ''}
      <button id="ec-save" class="btn btn-mint btn-full">Speichern</button>
    </div>
  `, (root) => {
    const inp = root.querySelector('#ec-text');
    root.querySelectorAll('[data-pick]').forEach((b) => {
      b.addEventListener('click', () => { inp.value = b.dataset.pick; });
    });
    root.querySelector('#ec-save').addEventListener('click', async () => {
      const val = inp.value;
      closeModal();
      await saveSingleCellText(idx, val);
    });
    inp.focus();
  });
}

function openFullBoardEditorModal() {
  const uid = state.user?.uid;
  const myCard = state.bingoCards.find((c) => (c.userId || c.id) === uid);
  const n = inferGridSize(myCard || { gridSize: state.activeRoom?.gridSize || 3 });
  const total = n * n;
  const existing = Array.from({ length: total }, (_, i) => myCard?.cells?.[i]?.text || '');

  openModal(`
    <div class="modal-head">
      <div class="modal-title">Board-Editor (${n}×${n})</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div style="font-size:0.8rem;color:var(--text-sec)">Ein Eintrag pro Zeile (max. ${total} Felder):</div>
      <textarea id="fe-lines" class="input" rows="8" style="min-height:160px;resize:vertical">${esc(existing.join('\n'))}</textarea>
      <label style="display:flex;align-items:center;gap:8px;font-size:0.84rem;color:var(--text-sec)">
        <input id="fe-pool" type="checkbox" checked /> Auch im Gruppen-Pool speichern
      </label>
      <button id="fe-save" class="btn btn-mint btn-full">Board übernehmen</button>
    </div>
  `, (root) => {
    root.querySelector('#fe-save').addEventListener('click', async () => {
      const lines = root.querySelector('#fe-lines').value.split('\n').map((s) => s.trim());
      const addPool = root.querySelector('#fe-pool').checked;
      closeModal();
      await saveFullCustomBoard(n, lines, addPool);
    });
  });
}

function openPoolModal() {
  const renderPoolContent = () => {
    const pool = state.activeRoom?.customPool || [];
    openModal(`
      <div class="modal-head">
        <div class="modal-title">Gruppen-Pool (${pool.length})</div>
        <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
      </div>
      <div class="form-stack">
        <div style="display:flex;gap:8px">
          <input id="pl-add-input" class="input" placeholder="Neue Bingo-Idee…" />
          <button id="pl-add-btn" class="btn btn-blue" style="min-height:48px">${ic('plus', 18)}</button>
        </div>
        <div class="chip-wrap">
          ${pool.length ? pool.map((item) => `
            <button type="button" class="chip" data-del-pool="${esc(item)}">${esc(item)} ✕</button>
          `).join('') : `<div style="font-size:0.84rem;color:var(--text-sec)">Noch keine Pool-Ideen.</div>`}
        </div>
        ${pool.length ? `<button id="pl-shuffle" class="btn btn-soft-mint btn-full">${ic('replay', 16)} Mein Board aus Pool mischen</button>` : ''}
      </div>
    `, (root) => {
      root.querySelector('#pl-add-btn').addEventListener('click', async () => {
        const val = root.querySelector('#pl-add-input').value.trim();
        if (!val) return;
        await updateDoc(doc(db, 'rooms', state.activeRoomId), { customPool: arrayUnion(val) });
        renderPoolContent();
      });
      root.querySelectorAll('[data-del-pool]').forEach((b) => {
        b.addEventListener('click', async () => {
          await updateDoc(doc(db, 'rooms', state.activeRoomId), { customPool: arrayRemove(b.dataset.delPool) });
          renderPoolContent();
        });
      });
      root.querySelector('#pl-shuffle')?.addEventListener('click', async () => {
        closeModal();
        await shuffleMyBoardFromPool();
      });
    });
  };
  renderPoolContent();
}

function openNewBetModal() {
  let isCustom = false;
  let timerMinutes = 0;
  let customOpts = ['', ''];

  const renderComposer = (savedQ = '') => {
    const suggestions = [...new Set([...state.savedBetQuestions.slice(0, 2), ...QUICK_BET_TEMPLATES])].slice(0, 4);
    openModal(`
      <div class="modal-head">
        <div class="modal-title">Neue Wette</div>
        <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
      </div>
      <div class="form-stack">
        <div>
          <label class="field-label" for="nb-q">Wettfrage</label>
          <input id="nb-q" class="input" value="${esc(savedQ)}" placeholder="z. B. Wer zahlt die nächste Runde?" />
        </div>

        <div class="chip-wrap">
          ${suggestions.map((tpl) => `<button type="button" class="chip" data-tpl="${esc(tpl)}">${esc(tpl)}</button>`).join('')}
        </div>

        <div>
          <label class="field-label" style="color:${timerMinutes > 0 ? 'var(--gold)' : 'var(--text-sec)'}">
            ${ic('timer', 14)} ${timerMinutes > 0 ? `Zeitlimit: ${timerMinutes} Min` : 'Zeitlimit (optional)'}
          </label>
          <div class="chip-wrap">
            ${BET_TIMER_PRESETS.map((p) => `
              <button type="button" class="chip mono ${timerMinutes === p.minutes ? 'active-gold' : ''}" data-timer="${p.minutes}">${p.label}</button>
            `).join('')}
          </div>
        </div>

        <div class="seg-switch">
          <button type="button" class="seg-btn ${!isCustom ? 'active' : ''}" id="nb-yn">Ja / Nein</button>
          <button type="button" class="seg-btn ${isCustom ? 'active' : ''}" id="nb-custom">Eigene (2–6)</button>
        </div>

        ${isCustom ? `
          <div class="form-stack" id="nb-custom-wrap">
            ${customOpts.map((val, i) => `
              <input class="input" data-opt-idx="${i}" value="${esc(val)}" placeholder="Option ${i + 1}" />
            `).join('')}
            ${customOpts.length < 6 ? `<button type="button" class="btn btn-ghost btn-sm" id="nb-add-opt">${ic('plus', 15)} Weitere Option</button>` : ''}
          </div>
        ` : ''}

        <button id="nb-start" class="btn btn-blue btn-full">Starten</button>
      </div>
    `, (root) => {
      const qEl = root.querySelector('#nb-q');
      const syncCustomInputs = () => {
        root.querySelectorAll('[data-opt-idx]').forEach((inp) => {
          customOpts[Number(inp.dataset.optIdx)] = inp.value;
        });
      };
      root.querySelectorAll('[data-tpl]').forEach((b) => {
        b.addEventListener('click', () => { qEl.value = b.dataset.tpl; });
      });
      root.querySelectorAll('[data-timer]').forEach((b) => {
        b.addEventListener('click', () => {
          syncCustomInputs();
          timerMinutes = Number(b.dataset.timer);
          renderComposer(qEl.value);
        });
      });
      root.querySelector('#nb-yn').addEventListener('click', () => { syncCustomInputs(); isCustom = false; renderComposer(qEl.value); });
      root.querySelector('#nb-custom').addEventListener('click', () => { syncCustomInputs(); isCustom = true; renderComposer(qEl.value); });
      root.querySelector('#nb-add-opt')?.addEventListener('click', () => { syncCustomInputs(); customOpts.push(''); renderComposer(qEl.value); });
      root.querySelector('#nb-start').addEventListener('click', async () => {
        syncCustomInputs();
        const q = qEl.value.trim();
        const opts = isCustom ? customOpts.map((s) => s.trim()).filter(Boolean) : ['Ja', 'Nein'];
        if (!q || opts.length < 2) {
          showToast('Bitte Frage & mind. 2 Optionen angeben.', 'err');
          return;
        }
        closeModal();
        await createBet(q, opts, timerMinutes);
      });
    });
  };
  renderComposer();
}

function openWagerModal(betId, optionId) {
  const bet = state.bets.find((b) => b.id === betId);
  if (!bet) return;
  if (!isBettingOpen(bet)) {
    showToast('Zeit abgelaufen – keine Einsätze mehr möglich!', 'err');
    return;
  }
  const opt = resolvedBetOptions(bet).find((o) => o.id === optionId);
  if (!opt) return;
  const uid = state.user?.uid;
  const myMember = state.members.find((m) => (m.uid || m.id) === uid);
  const myCoins = Number(myMember?.coins ?? state.activeRoom?.startingCoins ?? 1000);
  const defaultAmt = Math.min(100, Math.max(10, myCoins));

  openModal(`
    <div class="modal-head">
      <div class="modal-title">Setzen: ${esc(opt.label)}</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div style="font-size:0.86rem;color:var(--text-sec)">${esc(bet.question)}</div>
      <div>
        <label class="field-label" for="wg-amt">Einsatz (Guthaben: ${myCoins} Coins)</label>
        <input id="wg-amt" class="input mono" type="number" min="1" max="${myCoins}" value="${defaultAmt}" />
      </div>
      <div class="chip-wrap">
        ${[50, 100, 250].map((v) => `<button type="button" class="chip mono" data-amt="${Math.min(v, myCoins)}">${v}</button>`).join('')}
        <button type="button" class="chip active-gold" data-amt="${myCoins}">All-In</button>
      </div>
      <div id="wg-preview" class="my-wager-bar won" style="display:flex;justify-content:space-between">
        <span>Möglicher Gewinn</span>
        <span class="mono" id="wg-est">—</span>
      </div>
      <button id="wg-submit" class="btn btn-blue btn-full">Setzen</button>
    </div>
  `, (root) => {
    const inp = root.querySelector('#wg-amt');
    const est = root.querySelector('#wg-est');
    const updateEst = () => {
      const a = Math.max(0, Math.floor(Number(inp.value || 0)));
      const tot = betTotalPool(bet) + a;
      const op = Number(opt.totalCoins || 0) + a;
      const pay = a > 0 && op > 0 ? Math.round((a / op) * tot) : 0;
      est.textContent = `~${pay} Coins`;
    };
    updateEst();
    inp.addEventListener('input', updateEst);
    root.querySelectorAll('[data-amt]').forEach((b) => {
      b.addEventListener('click', () => { inp.value = b.dataset.amt; updateEst(); });
    });
    root.querySelector('#wg-submit').addEventListener('click', async () => {
      const amt = Math.floor(Number(inp.value || 0));
      if (amt <= 0 || amt > myCoins) {
        showToast('Ungültiger Einsatz.', 'err');
        return;
      }
      closeModal();
      try {
        await placeWager(betId, opt.id, opt.label, amt);
      } catch (e) {
        showToast(e.message || 'Fehler beim Setzen.', 'err');
      }
    });
  });
}

function openResolveModal(betId) {
  const bet = state.bets.find((b) => b.id === betId);
  if (!bet) return;
  const opts = resolvedBetOptions(bet);
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Ergebnis festlegen</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <div style="font-weight:800">${esc(bet.question)}</div>
      <div style="font-size:0.82rem;color:var(--text-sec)">Pot (${betTotalPool(bet)} Coins) wird automatisch ausgezahlt.</div>
      ${opts.map((o) => `
        <button class="btn btn-soft-mint btn-full" data-win-id="${esc(o.id)}" data-win-label="${esc(o.label)}">${esc(o.label)} gewinnt</button>
      `).join('')}
      <button class="btn btn-soft-red btn-full" id="res-cancel">${ic('replay', 16)} Stornieren &amp; erstatten</button>
    </div>
  `, (root) => {
    root.querySelectorAll('[data-win-id]').forEach((b) => {
      b.addEventListener('click', async () => {
        closeModal();
        await resolveBet(betId, b.dataset.winId, b.dataset.winLabel);
      });
    });
    root.querySelector('#res-cancel').addEventListener('click', async () => {
      closeModal();
      await cancelAndRefundBet(betId);
    });
  });
}

function openInspectBoardModal(targetUid) {
  const card = state.bingoCards.find((c) => (c.userId || c.id) === targetUid);
  if (!card) return;
  const isMe = targetUid === state.user?.uid;
  const revealed = Boolean(state.activeRoom?.boardsRevealed);
  const canSee = revealed || isMe;
  const { n, winSet } = analyzeCard(card);

  openModal(`
    <div class="modal-head">
      <div class="modal-title">${isMe ? 'Dein Board' : `Board von ${esc(card.userName || 'Spieler')}`}</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    ${!canSee ? `
      <div class="oled-card" style="text-align:center;display:flex;flex-direction:column;gap:10px;align-items:center">
        <span style="color:var(--gold)">${ic('lock', 28)}</span>
        <div style="font-weight:800">Board noch geheim</div>
        <button id="ins-reveal" class="btn btn-gold btn-full">${ic('eye', 17)} Alle aufdecken</button>
      </div>
    ` : `
      <div class="mini-grid" style="grid-template-columns:repeat(${n}, 1fr)">
        ${Array.from({ length: n * n }, (_, i) => {
          const cell = card.cells?.[i];
          const win = winSet.has(i);
          return `<div class="mini-cell ${cell?.checked ? 'checked' : ''} ${win ? 'win' : ''}">${esc(cell?.text || '—')}</div>`;
        }).join('')}
      </div>
    `}
  `, (root) => {
    root.querySelector('#ins-reveal')?.addEventListener('click', () => {
      closeModal();
      openRevealConfirmModal();
    });
  });
}

function openRevealConfirmModal() {
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Alle Boards aufdecken?</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div style="font-size:0.88rem;color:var(--text-sec);line-height:1.45">
      Alle Spieler in "${esc(state.activeRoom?.name || 'Gruppe')}" sehen danach die Bretter der anderen. Ihr könnt danach einfach weiterspielen.
    </div>
    <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px">
      <button class="btn btn-ghost" data-close-modal>Abbrechen</button>
      <button id="rc-confirm" class="btn btn-gold">Ja, aufdecken</button>
    </div>
  `, (root) => {
    root.querySelector('#rc-confirm').addEventListener('click', async () => {
      closeModal();
      await revealAllBoards();
      openRevealGalleryModal();
    });
  });
}

function openRevealGalleryModal() {
  const sorted = [...state.bingoCards].sort((a, b) => (Number(b.bingoLineCount || 0) - Number(a.bingoLineCount || 0)));
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Boards aufgedeckt!</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      ${sorted.map((card) => {
        const { n, winSet } = analyzeCard(card);
        return `
          <div class="oled-card" style="padding:12px">
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px">
              <strong style="font-size:0.9rem">${esc(card.userName || 'Spieler')}</strong>
              <span class="badge ${card.hasBingo ? 'badge-mint' : 'badge-gold'}">${card.hasBingo ? `${card.bingoLineCount}× BINGO` : `${(card.cells || []).filter((x) => x.checked).length}/${n * n}`}</span>
            </div>
            <div class="mini-grid" style="grid-template-columns:repeat(${n}, 1fr)">
              ${Array.from({ length: n * n }, (_, i) => {
                const cell = card.cells?.[i];
                return `<div class="mini-cell ${cell?.checked ? 'checked' : ''} ${winSet.has(i) ? 'win' : ''}">${esc(cell?.text || '—')}</div>`;
              }).join('')}
            </div>
          </div>
        `;
      }).join('')}
      <button id="rg-newround" class="btn btn-blue btn-full">${ic('replay', 16)} Neue Runde starten</button>
    </div>
  `, (root) => {
    root.querySelector('#rg-newround').addEventListener('click', () => {
      closeModal();
      openNewRoundModal();
    });
  });
}

function openNewRoundModal() {
  const next = Math.max(1, Number(state.activeRoom?.roundNumber || 1)) + 1;
  openModal(`
    <div class="modal-head">
      <div class="modal-title">Runde ${next} starten</div>
      <button class="icon-btn" data-close-modal>${ic('close', 20)}</button>
    </div>
    <div class="form-stack">
      <button class="sheet-row" data-nr="SHUFFLE_POOL"><span style="color:var(--mint)">${ic('replay', 18)}</span> Neu mischen &amp; weiter (Coins bleiben)</button>
      <button class="sheet-row" data-nr="FRESH_EMPTY"><span style="color:var(--blue)">${ic('edit', 18)}</span> Leere Bretter (Coins bleiben)</button>
      <button class="sheet-row danger" data-nr="FULL_RESET_COINS">${ic('trash', 18)} Komplett-Reset (+ Coins zurücksetzen)</button>
    </div>
  `, (root) => {
    root.querySelectorAll('[data-nr]').forEach((b) => {
      b.addEventListener('click', async () => {
        if (!confirm(`Wirklich Runde ${next} für die ganze Gruppe starten?`)) return;
        closeModal();
        await startNewRound(b.dataset.nr);
      });
    });
  });
}

// ---------- Single-Bound Event Delegation (Ultra-Fast Mobile Performance!) ----------
function initDelegation() {
  const root = document.getElementById('app');
  if (!root) return;

  root.addEventListener('submit', async (e) => {
    if (e.target?.id === 'auth-email-form') {
      e.preventDefault();
      const email = (root.querySelector('#auth-email')?.value || '').trim();
      const pass = root.querySelector('#auth-pass')?.value || '';
      const name = (root.querySelector('#auth-name')?.value || '').trim();
      try {
        if (state.emailAuthMode === 'register') {
          if (pass.length < 6) { showToast('Passwort mind. 6 Zeichen.', 'err'); return; }
          const cred = await createUserWithEmailAndPassword(auth, email, pass);
          const finalName = name || email.split('@')[0] || 'Spieler';
          await updateProfile(cred.user, { displayName: finalName });
          state.nickname = finalName;
          localStorage.setItem('pb_nickname', finalName);
          showToast(`Willkommen, ${finalName}!`, 'ok');
        } else {
          await signInWithEmailAndPassword(auth, email, pass);
          showToast('Willkommen zurück!', 'ok');
        }
      } catch (err) {
        showToast(err?.message || 'Anmeldung fehlgeschlagen.', 'err');
      }
    }
  });

  root.addEventListener('click', async (e) => {
    const el = e.target.closest('[data-action]');
    if (!el) return;
    const action = el.dataset.action;

    switch (action) {
      case 'auth-mode':
        state.emailAuthMode = el.dataset.mode;
        scheduleRender(true);
        break;
      case 'forgot-password': {
        const email = (root.querySelector('#auth-email')?.value || '').trim();
        if (!email) { showToast('Bitte erst deine E-Mail eingeben.', 'err'); return; }
        try {
          await sendPasswordResetEmail(auth, email);
          showToast(`Reset-Link an ${email} gesendet!`, 'ok');
        } catch (err) {
          showToast(err?.message || 'Reset fehlgeschlagen.', 'err');
        }
        break;
      }
      case 'google-signin':
        try {
          await signInWithPopup(auth, googleProvider);
        } catch (err) {
          if (err?.code === 'auth/popup-blocked' || err?.code === 'auth/operation-not-supported-in-this-environment') {
            await signInWithRedirect(auth, googleProvider);
          } else {
            showToast(err?.message || 'Google-Login abgebrochen.', 'err');
          }
        }
        break;
      case 'install-pwa':
        await triggerPwaInstall();
        break;
      case 'dismiss-install':
        state.installBannerDismissed = true;
        localStorage.setItem('pb_hide_install', '1');
        scheduleRender(true);
        break;
      case 'toggle-notifs':
        if (state.notifPerm !== 'granted') {
          await requestWebNotificationPermission(false);
        } else {
          state.notificationsEnabled = !state.notificationsEnabled;
          localStorage.setItem('pb_notifs_enabled', state.notificationsEnabled ? '1' : '0');
          showToast(state.notificationsEnabled ? 'Benachrichtigungen aktiviert!' : 'Benachrichtigungen pausiert.');
          scheduleRender(true);
        }
        break;
      case 'test-notif':
        if (state.notifPerm !== 'granted') {
          await requestWebNotificationPermission(true);
        } else {
          const ok = await sendWebNotification('🎉 PartyBingo Test-Meldung', 'Echte Benachrichtigungen funktionieren einwandfrei!', 'pb-test', true);
          if (!ok) showToast('Benachrichtigung konnte nicht angezeigt werden.', 'err');
        }
        break;
      case 'home-tab':
        buzz(8);
        state.homeTab = el.dataset.tab || 'groups';
        scheduleRender(true);
        break;
      case 'tab-join-submit': {
        const val = (root.querySelector('#home-join-code')?.value || '').trim();
        if (!val) { showToast('Bitte Code oder Link eingeben.', 'err'); return; }
        await joinRoomByCode(val);
        break;
      }
      case 'tab-create-coins':
        state.homeCreateCoins = Number(el.dataset.coins || 1000);
        scheduleRender(true);
        break;
      case 'tab-create-submit': {
        const name = (root.querySelector('#home-create-name')?.value || '').trim();
        await createGroup(name, state.homeCreateCoins || 1000);
        break;
      }
      case 'profile-save-nick': {
        const next = (root.querySelector('#home-pf-nick')?.value || '').trim();
        if (!next) return;
        state.nickname = next;
        localStorage.setItem('pb_nickname', next);
        if (state.user) {
          updateProfile(state.user, { displayName: next }).catch(() => {});
          for (const r of state.rooms) {
            updateDoc(doc(db, 'rooms', r.id, 'members', state.user.uid), { name: next }).catch(() => {});
            updateDoc(doc(db, 'rooms', r.id, 'bingo_cards', state.user.uid), { userName: next }).catch(() => {});
          }
        }
        showToast(`Name gespeichert: ${next}`, 'ok');
        scheduleRender(true);
        break;
      }
      case 'profile-grid-size':
        state.defaultGridSize = Number(el.dataset.size || 3);
        localStorage.setItem('pb_default_grid', String(state.defaultGridSize));
        showToast(`Standard-Bingo: ${state.defaultGridSize}×${state.defaultGridSize}`, 'ok');
        scheduleRender(true);
        break;
      case 'profile-clear-ideas':
        if (state.user) {
          await setDoc(doc(db, 'users', state.user.uid), { savedBingoItems: [], savedBetQuestions: [] }, { merge: true }).catch(() => {});
          showToast('Ideen geleert.');
        }
        break;
      case 'profile-logout':
        await signOut(auth);
        break;
      case 'profile-delete':
        if (!confirm('Account wirklich dauerhaft löschen?')) return;
        try {
          const uid = state.user.uid;
          for (const r of state.rooms) {
            await updateDoc(doc(db, 'rooms', r.id), { memberUids: arrayRemove(uid) }).catch(() => {});
          }
          await deleteDoc(doc(db, 'users', uid)).catch(() => {});
          await deleteUser(state.user);
          showToast('Account gelöscht.');
        } catch (_) {
          showToast('Bitte kurz neu anmelden und erneut versuchen.', 'err');
        }
        break;
      case 'open-profile':
        state.homeTab = 'profile';
        scheduleRender(true);
        break;
      case 'open-create-group':
        openCreateGroupModal();
        break;
      case 'open-join-group':
        openJoinGroupModal();
        break;
      case 'open-room':
        openRoom(el.dataset.room, el.dataset.tab || 'bingo');
        break;
      case 'share-room': {
        const r = state.rooms.find((x) => x.id === el.dataset.room) || state.activeRoom;
        if (r) shareGroupInvite(r);
        break;
      }
      case 'home-room-menu': {
        const r = state.rooms.find((x) => x.id === el.dataset.room);
        if (r) openRoomManagementSheet(r);
        break;
      }
      case 'leave-view-home':
        closeRoom();
        break;
      case 'open-room-sheet':
        openRoomManagementSheet(state.activeRoom);
        break;
      case 'copy-code':
        copyRoomCode(el.dataset.code);
        break;
      case 'room-tab':
        buzz(8);
        state.roomTab = el.dataset.tab;
        state.reactionTrayOpen = false;
        scheduleRender(true);
        break;
      case 'crew-subtab':
        buzz(8);
        state.crewSubTab = el.dataset.sub;
        scheduleRender(true);
        break;
      case 'toggle-reaction-tray':
        buzz(10);
        state.reactionTrayOpen = !state.reactionTrayOpen;
        scheduleRender(true);
        break;
      case 'send-reaction':
        state.reactionTrayOpen = false;
        scheduleRender(true);
        sendPartyReaction(el.dataset.emoji);
        break;
      case 'set-edit-mode':
        state.editMode = el.dataset.edit === '1';
        scheduleRender(true);
        break;
      case 'resize-grid':
        await resizeMyBingoCard(Number(el.dataset.size));
        break;
      case 'open-full-editor':
        openFullBoardEditorModal();
        break;
      case 'open-pool':
        openPoolModal();
        break;
      case 'shuffle-pool':
        await shuffleMyBoardFromPool();
        break;
      case 'tap-cell': {
        const idx = Number(el.dataset.idx);
        const myCard = state.bingoCards.find((c) => (c.userId || c.id) === state.user?.uid);
        if (state.editMode && !myCard?.locked) {
          openEditCellModal(idx, myCard?.cells?.[idx]?.text || '');
        } else {
          await toggleBingoCell(idx);
        }
        break;
      }
      case 'open-lock-confirm':
        if (confirm('Board wirklich abgeben? Danach kannst du die Begriffe diese Runde nicht mehr ändern.')) {
          await lockMyBoard();
        }
        break;
      case 'request-reveal':
        if (state.activeRoom?.boardsRevealed) openRevealGalleryModal();
        else openRevealConfirmModal();
        break;
      case 'open-new-round':
        openNewRoundModal();
        break;
      case 'open-new-bet':
        openNewBetModal();
        break;
      case 'bet-filter':
        state.betFilter = el.dataset.filter;
        scheduleRender(true);
        break;
      case 'open-wager':
        openWagerModal(el.dataset.bet, el.dataset.opt);
        break;
      case 'open-resolve':
        openResolveModal(el.dataset.bet);
        break;
      case 'delete-bet':
        if (confirm('Wette wirklich löschen?')) await deleteBet(el.dataset.bet);
        break;
      case 'refill-my-coins':
        await refillMyCoins();
        break;
      case 'inspect-board':
        openInspectBoardModal(el.dataset.uid);
        break;
    }
  });
}

initDelegation();
renderApp();
