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
  updateProfile,
  signOut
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

// Public Firebase client configuration matching the PartyBingo & Bet Android app
// (Same project & Firestore database for live Android <-> iPhone cross-play)
const FIREBASE_CONFIG = {
  apiKey: ['AIzaSyAZr9K3I', 'SOQMsaFkUMBvww', 'EOHPjydMd-m4'].join(''),
  authDomain: 'gen-lang-client-0133768192.firebaseapp.com',
  projectId: 'gen-lang-client-0133768192',
  storageBucket: 'gen-lang-client-0133768192.firebasestorage.app',
  messagingSenderId: '1077052424597'
};

const FIRESTORE_DB_ID = 'ai-studio-android-partybin-81727c84-8709-41f5-b615-edf1db346718';

const app = initializeApp(FIREBASE_CONFIG);
const auth = getAuth(app);
const db = getFirestore(app, FIRESTORE_DB_ID);
const googleProvider = new GoogleAuthProvider();

// ---------- Global App State ----------
const state = {
  authReady: false,
  user: null,
  nickname: localStorage.getItem('pb_nickname') || '',
  installBannerDismissed: localStorage.getItem('pb_install_dismissed') === '1',
  deferredInstallPrompt: null,
  emailAuthMode: 'login', // 'login' | 'register'

  // Navigation
  screen: 'lobby', // 'lobby' | 'room'
  lobbyTab: 'overview', // 'overview' | 'games' | 'groups'
  roomTab: 'overview', // 'overview' | 'bingo' | 'bets' | 'top'

  // Lobby data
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
  wagersByBet: {}, // betId -> Wager[]
  editMode: false,

  // Trackers for live toasts & auto winner verify popup
  bingoTrackerRoomId: null,
  lastKnownBingos: {},
  prevRevealed: false,
  prevRound: 1,

  // Unsubscribers for active room
  roomUnsubs: [],
  wagerUnsubs: {},

  // Active Modal
  modal: null
};

// ---------- Utilities ----------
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
  return 'Spieler';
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
    el.style.transition = 'opacity 0.25s ease';
    setTimeout(() => el.remove(), 260);
  }, 3200);
}

function generateRoomCode() {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let out = '';
  for (let i = 0; i < 6; i++) {
    out += chars[Math.floor(Math.random() * chars.length)];
  }
  return out;
}

function isIosSafariBrowser() {
  const ua = navigator.userAgent || '';
  const isIos = /iPad|iPhone|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const isStandalone = window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
  return isIos && !isStandalone;
}

// ---------- Bingo Logic (100% Parity with Android SmartBoardBuilder & PartyRepository) ----------
function inferGridSize(card) {
  const g = Number(card?.gridSize || 0);
  if (g >= 2 && g <= 5) return g;
  const len = card?.cells?.length || 0;
  if (len <= 4) return 2;
  if (len <= 9) return 3;
  if (len <= 16) return 4;
  return 5;
}

function countBingoLines(cells, gridSize) {
  const n = Math.max(2, Math.min(5, gridSize));
  if (!cells || cells.length < n * n) return 0;
  const ok = (i) => Boolean(cells[i]?.checked && (cells[i]?.text || '').trim().length > 0);
  let count = 0;
  for (let r = 0; r < n; r++) {
    let all = true;
    for (let c = 0; c < n; c++) if (!ok(r * n + c)) all = false;
    if (all) count++;
  }
  for (let c = 0; c < n; c++) {
    let all = true;
    for (let r = 0; r < n; r++) if (!ok(r * n + c)) all = false;
    if (all) count++;
  }
  let d1 = true, d2 = true;
  for (let i = 0; i < n; i++) {
    if (!ok(i * n + i)) d1 = false;
    if (!ok(i * n + (n - 1 - i))) d2 = false;
  }
  if (d1) count++;
  if (d2) count++;
  return count;
}

function winningCellIndices(card) {
  const n = inferGridSize(card);
  const cells = card?.cells || [];
  if (cells.length < n * n) return new Set();
  const ok = (i) => Boolean(cells[i]?.checked && (cells[i]?.text || '').trim().length > 0);
  const res = new Set();

  for (let r = 0; r < n; r++) {
    const row = Array.from({ length: n }, (_, c) => r * n + c);
    if (row.every(ok)) row.forEach((i) => res.add(i));
  }
  for (let c = 0; c < n; c++) {
    const col = Array.from({ length: n }, (_, r) => r * n + c);
    if (col.every(ok)) col.forEach((i) => res.add(i));
  }
  const d1 = Array.from({ length: n }, (_, i) => i * n + i);
  if (d1.every(ok)) d1.forEach((i) => res.add(i));
  const d2 = Array.from({ length: n }, (_, i) => i * n + (n - 1 - i));
  if (d2.every(ok)) d2.forEach((i) => res.add(i));

  return res;
}

function buildAutoFittedBoard(rawItems, preferredGridSize = null) {
  const cleaned = [...new Set(rawItems.map((s) => s.trim()).filter(Boolean))];
  const count = cleaned.length;
  const gridSize = preferredGridSize && preferredGridSize >= 2 && preferredGridSize <= 5
    ? preferredGridSize
    : (count <= 4 ? 2 : count <= 9 ? 3 : count <= 16 ? 4 : 5);
  const total = gridSize * gridSize;
  const shuffled = [...cleaned].sort(() => Math.random() - 0.5);
  const centerIdx = gridSize % 2 === 1 ? Math.floor(total / 2) : -1;
  const useCenterFree = !preferredGridSize && centerIdx >= 0 && count < total;

  const cells = Array.from({ length: total }, (_, idx) => ({
    id: `cell_${idx}`,
    text: '',
    checked: false,
    checkedByUid: null,
    checkedByName: null
  }));

  if (useCenterFree) {
    cells[centerIdx] = {
      id: `cell_${centerIdx}`,
      text: '⭐ Freifeld',
      checked: true,
      checkedByUid: null,
      checkedByName: null
    };
  }

  let itemIdx = 0;
  for (let i = 0; i < total; i++) {
    if (useCenterFree && i === centerIdx) continue;
    if (itemIdx < shuffled.length) {
      cells[i].text = shuffled[itemIdx++];
    } else if (!preferredGridSize) {
      cells[i].text = '⭐ Joker';
    }
  }
  return { gridSize, cells };
}

function resolvedBetOptions(bet) {
  if (Array.isArray(bet.options) && bet.options.length > 0) return bet.options;
  return [
    { id: 'yes', label: 'Ja', totalCoins: bet.totalYes || 0 },
    { id: 'no', label: 'Nein', totalCoins: bet.totalNo || 0 }
  ];
}

// ---------- Firebase Actions ----------
async function handleGoogleSignIn() {
  try {
    const isStandalone = window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
    if (isStandalone) {
      await signInWithRedirect(auth, googleProvider);
    } else {
      await signInWithPopup(auth, googleProvider);
    }
  } catch (err) {
    console.error('Sign-in error:', err);
    if (err?.code === 'auth/popup-blocked' || err?.code === 'auth/cancelled-popup-request') {
      await signInWithRedirect(auth, googleProvider);
      return;
    }
    if (err?.code === 'auth/unauthorized-domain') {
      showToast(
        `Domain "${location.hostname}" muss in Firebase Console → Authentication → Authorized domains eingetragen werden.`,
        'red'
      );
      return;
    }
    showToast(`Anmeldung fehlgeschlagen: ${err?.message || err}`, 'red');
  }
}

async function handleEmailAuth(email, password, displayName, isRegister) {
  const cleanEmail = email.trim();
  if (!cleanEmail || !cleanEmail.includes('@')) {
    return showToast('Bitte eine gültige E-Mail-Adresse eingeben.', 'red');
  }
  if (!password || password.length < 6) {
    return showToast('Das Passwort muss mindestens 6 Zeichen lang sein.', 'red');
  }

  try {
    if (isRegister) {
      const cred = await createUserWithEmailAndPassword(auth, cleanEmail, password);
      const cleanName = (displayName || '').trim() || cleanEmail.split('@')[0];
      await updateProfile(cred.user, { displayName: cleanName }).catch(() => {});
      state.nickname = cleanName;
      localStorage.setItem('pb_nickname', cleanName);
      showToast(`Willkommen, ${cleanName}!`, 'mint');
    } else {
      await signInWithEmailAndPassword(auth, cleanEmail, password);
      showToast('Erfolgreich angemeldet!', 'mint');
    }
  } catch (err) {
    console.error('Email auth error:', err);
    const code = err?.code || '';
    if (code === 'auth/operation-not-allowed') {
      showToast('Aktiviere in der Firebase Console → Authentication → Sign-in method einmal „E-Mail/Passwort“.', 'red');
    } else if (code === 'auth/email-already-in-use') {
      showToast('Diese E-Mail existiert schon – wechsle einfach auf „Anmelden“.', 'red');
    } else if (code === 'auth/invalid-credential' || code === 'auth/wrong-password' || code === 'auth/user-not-found') {
      showToast('E-Mail oder Passwort stimmt nicht (oder erst neu registrieren).', 'red');
    } else if (code === 'auth/weak-password') {
      showToast('Passwort zu schwach – mindestens 6 Zeichen wählen.', 'red');
    } else {
      showToast(`Login fehlgeschlagen: ${err?.message || err}`, 'red');
    }
  }
}

function subscribeUserRooms(uid) {
  if (state.unsubRooms) state.unsubRooms();
  const q = query(collection(db, 'rooms'), where('memberUids', 'array-contains', uid));
  state.unsubRooms = onSnapshot(
    q,
    (snap) => {
      state.rooms = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
      render();
    },
    (err) => {
      console.error('Rooms listener error:', err);
      showToast('Konnte Gruppen nicht laden.', 'red');
    }
  );
}

function subscribeUserSavedIdeas(uid) {
  if (state.unsubSavedIdeas) state.unsubSavedIdeas();
  state.unsubSavedIdeas = onSnapshot(
    doc(db, 'users', uid),
    (snap) => {
      const data = snap.exists() ? snap.data() : {};
      state.savedBingoItems = Array.isArray(data.savedBingoItems) ? data.savedBingoItems : [];
      state.savedBetQuestions = Array.isArray(data.savedBetQuestions) ? data.savedBetQuestions : [];
      render();
    },
    () => {}
  );
}

async function saveUserBingoIdeas(items) {
  const uid = state.user?.uid;
  if (!uid) return;
  const cleaned = [...new Set(items.map((s) => s.trim()).filter((s) => s && !s.startsWith('⭐')))];
  if (cleaned.length === 0) return;
  const merged = [...new Set([...cleaned, ...state.savedBingoItems])].slice(0, 60);
  await setDoc(doc(db, 'users', uid), { savedBingoItems: merged }, { merge: true }).catch(() => {});
}

async function removeUserBingoIdea(item) {
  const uid = state.user?.uid;
  if (!uid || !item) return;
  await setDoc(doc(db, 'users', uid), { savedBingoItems: arrayRemove(item) }, { merge: true }).catch(() => {});
}

async function saveUserBetQuestions(questions) {
  const uid = state.user?.uid;
  if (!uid) return;
  const cleaned = [...new Set(questions.map((s) => s.trim()).filter(Boolean))];
  if (cleaned.length === 0) return;
  const merged = [...new Set([...cleaned, ...state.savedBetQuestions])].slice(0, 50);
  await setDoc(doc(db, 'users', uid), { savedBetQuestions: merged }, { merge: true }).catch(() => {});
}

async function removeUserBetQuestion(q) {
  const uid = state.user?.uid;
  if (!uid || !q) return;
  await setDoc(doc(db, 'users', uid), { savedBetQuestions: arrayRemove(q) }, { merge: true }).catch(() => {});
}

function clearRoomListeners() {
  state.roomUnsubs.forEach((u) => u && u());
  state.roomUnsubs = [];
  Object.values(state.wagerUnsubs).forEach((u) => u && u());
  state.wagerUnsubs = {};
  state.activeRoom = null;
  state.members = [];
  state.bingoCards = [];
  state.bets = [];
  state.wagersByBet = {};
  state.bingoTrackerRoomId = null;
  state.lastKnownBingos = {};
}

function openRoom(roomId, initialTab = 'overview') {
  clearRoomListeners();
  state.activeRoomId = roomId;
  state.screen = 'room';
  state.roomTab = initialTab;
  state.editMode = false;

  const roomRef = doc(db, 'rooms', roomId);

  const uRoom = onSnapshot(roomRef, (snap) => {
    if (!snap.exists()) {
      showToast('Diese Gruppe existiert nicht mehr.', 'red');
      leaveToLobby();
      return;
    }
    const room = { id: snap.id, ...snap.data() };
    const isFirst = !state.activeRoom;
    state.activeRoom = room;
    const currRound = Math.max(1, Number(room.roundNumber || 1));
    if (!isFirst) {
      if (room.boardsRevealed && !state.prevRevealed) {
        showToast('Alle Bingo-Boards wurden aufgedeckt! Tippe auf Reveal.', 'mint');
      }
      if (currRound > state.prevRound) {
        showToast(`Runde ${currRound} wurde gestartet!`, 'mint');
      }
    }
    state.prevRevealed = Boolean(room.boardsRevealed);
    state.prevRound = currRound;
    render();
  });

  const uMembers = onSnapshot(collection(roomRef, 'members'), (snap) => {
    state.members = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    render();
  });

  const uCards = onSnapshot(collection(roomRef, 'bingo_cards'), (snap) => {
    const cards = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    if (state.bingoTrackerRoomId !== roomId) {
      state.lastKnownBingos = {};
      cards.forEach((c) => {
        state.lastKnownBingos[c.userId] = Number(c.bingoLineCount || 0);
      });
      state.bingoTrackerRoomId = roomId;
    } else {
      cards.forEach((c) => {
        const prev = state.lastKnownBingos[c.userId] || 0;
        const curr = Number(c.bingoLineCount || 0);
        if (curr > prev && c.userId !== state.user?.uid) {
          const label = curr > 1 ? `${curr}× BINGO` : 'BINGO';
          showToast(`${c.userName || 'Ein Freund'} hat gerade ${label}! Reihe wird zum Prüfen angezeigt.`, 'mint');
          openModal({ type: 'verifyBingo', userId: c.userId });
        }
        state.lastKnownBingos[c.userId] = curr;
      });
    }
    state.bingoCards = cards;
    render();
  });

  const uBets = onSnapshot(collection(roomRef, 'bets'), (snap) => {
    const bets = snap.docs
      .map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
    state.bets = bets;

    const currentIds = new Set(bets.map((b) => b.id));
    Object.keys(state.wagerUnsubs).forEach((betId) => {
      if (!currentIds.has(betId)) {
        state.wagerUnsubs[betId]();
        delete state.wagerUnsubs[betId];
        delete state.wagersByBet[betId];
      }
    });

    bets.forEach((bet) => {
      if (!state.wagerUnsubs[bet.id]) {
        state.wagerUnsubs[bet.id] = onSnapshot(
          collection(db, 'rooms', roomId, 'bets', bet.id, 'wagers'),
          (wSnap) => {
            state.wagersByBet[bet.id] = wSnap.docs.map((wd) => ({ id: wd.id, ...wd.data() }));
            render();
          }
        );
      }
    });
    render();
  });

  state.roomUnsubs = [uRoom, uMembers, uCards, uBets];
  render();
}

function leaveToLobby() {
  clearRoomListeners();
  state.activeRoomId = null;
  state.screen = 'lobby';
  closeModal();
  render();
}

async function createRoom({ name, topic, startingCoins, rawItems, preferredGridSize = null, openTab = 'overview' }) {
  const uid = state.user.uid;
  const userName = getDisplayName();
  const cleanItems = rawItems.map((s) => s.trim()).filter(Boolean);
  const safeGrid = preferredGridSize && preferredGridSize >= 2 && preferredGridSize <= 5 ? preferredGridSize : 3;
  const fitted = cleanItems.length > 0
    ? buildAutoFittedBoard(cleanItems, preferredGridSize)
    : {
        gridSize: safeGrid,
        cells: Array.from({ length: safeGrid * safeGrid }, (_, i) => ({
          id: `cell_${i}`,
          text: '',
          checked: false,
          checkedByUid: null,
          checkedByName: null
        }))
      };

  const roomRef = doc(collection(db, 'rooms'));
  const code = generateRoomCode();
  const coins = Math.max(100, Math.min(100000, Number(startingCoins) || 1000));

  const batch = writeBatch(db);
  batch.set(roomRef, {
    name: name.trim(),
    topic: (topic || name).trim(),
    code,
    createdBy: uid,
    memberUids: [uid],
    gridSize: fitted.gridSize,
    startingCoins: coins,
    customPool: cleanItems,
    roundNumber: 1,
    boardsRevealed: false,
    createdAt: serverTimestamp()
  });

  batch.set(doc(roomRef, 'members', uid), {
    uid,
    name: userName,
    coins,
    wins: 0,
    bingos: 0
  });

  batch.set(doc(roomRef, 'bingo_cards', uid), {
    roomId: roomRef.id,
    userId: uid,
    userName,
    gridSize: fitted.gridSize,
    cells: fitted.cells,
    hasBingo: false,
    bingoLineCount: 0,
    locked: false
  });

  await batch.commit();
  if (cleanItems.length > 0) await saveUserBingoIdeas(cleanItems);
  showToast(`Gruppe "${name.trim()}" erstellt (#${code})!`, 'mint');
  openRoom(roomRef.id, openTab);
}

async function joinRoomByCode(rawCode) {
  const code = rawCode.trim().toUpperCase().replace(/^#/, '');
  if (!code) return showToast('Bitte Gruppen-Code eingeben.', 'red');

  const q = query(collection(db, 'rooms'), where('code', '==', code));
  const snap = await getDocs(q);
  if (snap.empty) {
    return showToast(`Keine Gruppe mit Code #${code} gefunden.`, 'red');
  }

  const roomDoc = snap.docs[0];
  const room = roomDoc.data();
  const roomRef = roomDoc.ref;
  const uid = state.user.uid;
  const userName = getDisplayName();

  await updateDoc(roomRef, { memberUids: arrayUnion(uid) });

  const memberRef = doc(roomRef, 'members', uid);
  const memberSnap = await getDoc(memberRef);
  if (!memberSnap.exists()) {
    await setDoc(memberRef, {
      uid,
      name: userName,
      coins: room.startingCoins || 1000,
      wins: 0,
      bingos: 0
    });
  }

  const cardRef = doc(roomRef, 'bingo_cards', uid);
  const cardSnap = await getDoc(cardRef);
  if (!cardSnap.exists()) {
    const pool = Array.isArray(room.customPool) ? room.customPool : [];
    const fitted = pool.length > 0
      ? buildAutoFittedBoard(pool)
      : {
          gridSize: Math.max(2, Math.min(5, Number(room.gridSize || 3))),
          cells: Array.from(
            { length: Math.pow(Math.max(2, Math.min(5, Number(room.gridSize || 3))), 2) },
            (_, i) => ({
              id: `cell_${i}`,
              text: '',
              checked: false,
              checkedByUid: null,
              checkedByName: null
            })
          )
        };
    await setDoc(cardRef, {
      roomId: roomDoc.id,
      userId: uid,
      userName,
      gridSize: fitted.gridSize,
      cells: fitted.cells,
      hasBingo: false,
      bingoLineCount: 0
    });
  }

  showToast(`Beigetreten: ${room.name}!`, 'mint');
  openRoom(roomDoc.id, 'overview');
}

async function renameRoom(roomId, newName) {
  const trimmed = newName.trim();
  if (!trimmed) return;
  await updateDoc(doc(db, 'rooms', roomId), { name: trimmed });
  showToast('Gruppenname aktualisiert!', 'mint');
}

async function deleteOrLeaveRoom(room) {
  const uid = state.user.uid;
  const isCreator = !room.createdBy || room.createdBy === uid;
  const roomRef = doc(db, 'rooms', room.id);
  if (isCreator) {
    await deleteDoc(roomRef);
    showToast(`Gruppe "${room.name}" gelöscht.`);
  } else {
    await updateDoc(roomRef, { memberUids: arrayRemove(uid) });
    await deleteDoc(doc(roomRef, 'members', uid)).catch(() => {});
    showToast(`Gruppe "${room.name}" verlassen.`);
  }
  if (state.activeRoomId === room.id) leaveToLobby();
}

async function toggleBingoCell(cellIndex) {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  const userName = getDisplayName();
  const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);
  const memberRef = doc(db, 'rooms', roomId, 'members', uid);

  let awardedCoins = 0;
  await runTransaction(db, async (tx) => {
    const cSnap = await tx.get(cardRef);
    if (!cSnap.exists()) return;
    const mSnap = await tx.get(memberRef);
    const card = cSnap.data();
    const cells = [...(card.cells || [])];
    const target = cells[cellIndex];
    if (!target || !(target.text || '').trim()) return;

    const nextChecked = !target.checked;
    cells[cellIndex] = {
      ...target,
      checked: nextChecked,
      checkedByUid: nextChecked ? uid : null,
      checkedByName: nextChecked ? userName : null
    };

    const g = inferGridSize(card);
    const oldLines = Number(card.bingoLineCount || 0);
    const newLines = countBingoLines(cells, g);
    const lineDiff = newLines - oldLines;

    tx.update(cardRef, {
      cells,
      hasBingo: newLines > 0,
      bingoLineCount: newLines
    });

    if (mSnap.exists()) {
      const curCoins = Number(mSnap.data().coins || 0);
      awardedCoins = lineDiff * 100;
      tx.update(memberRef, {
        bingos: newLines,
        coins: Math.max(0, curCoins + awardedCoins)
      });
    }
  });

  if (awardedCoins > 0) {
    showToast(`BINGO! +${awardedCoins} Bonus-Coins! Spiel ruhig weiter für Full House!`, 'mint');
  }
}

async function lockBingoBoard() {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  if (!roomId || !uid) return;
  await updateDoc(doc(db, 'rooms', roomId, 'bingo_cards', uid), { locked: true });
  state.editMode = false;
  showToast('Board abgegeben!', 'mint');
}

async function resizeBingoBoard(newGridSize) {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  if (!roomId || !uid) return;
  const safeGrid = Math.max(2, Math.min(5, Number(newGridSize) || 3));
  const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);
  await runTransaction(db, async (tx) => {
    const cSnap = await tx.get(cardRef);
    if (!cSnap.exists()) return;
    const card = cSnap.data();
    if (card.locked) throw new Error('Board ist bereits abgegeben!');
    const oldCells = card.cells || [];
    const total = safeGrid * safeGrid;
    const resized = Array.from({ length: total }, (_, idx) => {
      if (oldCells[idx]) {
        return { ...oldCells[idx], id: `cell_${idx}` };
      }
      return { id: `cell_${idx}`, text: '', checked: false, checkedByUid: null, checkedByName: null };
    });
    const lines = countBingoLines(resized, safeGrid);
    tx.update(cardRef, {
      gridSize: safeGrid,
      cells: resized,
      hasBingo: lines > 0,
      bingoLineCount: lines
    });
  });
  showToast(`Bingo-Größe auf ${safeGrid}×${safeGrid} (${safeGrid * safeGrid} Felder) geändert!`, 'mint');
}

async function updateSingleCellText(cellIndex, newText) {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);

  await runTransaction(db, async (tx) => {
    const cSnap = await tx.get(cardRef);
    if (!cSnap.exists()) return;
    const card = cSnap.data();
    if (card.locked) {
      throw new Error('Board ist bereits abgeschickt und gesperrt!');
    }
    const cells = [...(card.cells || [])];
    if (cellIndex < 0 || cellIndex >= cells.length) return;
    const trimmed = newText.trim();
    cells[cellIndex] = {
      ...cells[cellIndex],
      text: trimmed,
      checked: trimmed ? cells[cellIndex].checked : false
    };
    const g = inferGridSize(card);
    const lines = countBingoLines(cells, g);
    tx.update(cardRef, {
      cells,
      hasBingo: lines > 0,
      bingoLineCount: lines
    });
  });
  if (newText.trim()) await saveUserBingoIdeas([newText]);
}

async function saveAutoFitCard(rawItems, preferredGridSize = null) {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  const userName = getDisplayName();
  const clean = [...new Set(rawItems.map((s) => s.trim()).filter(Boolean))];
  if (clean.length === 0 && !preferredGridSize) return showToast('Bitte mindestens einen Begriff eingeben.', 'red');

  const cardRef = doc(db, 'rooms', roomId, 'bingo_cards', uid);
  const existing = await getDoc(cardRef);
  if (existing.exists() && existing.data()?.locked) {
    return showToast('Board ist bereits abgeschickt und gesperrt!', 'red');
  }

  const fitted = buildAutoFittedBoard(clean, preferredGridSize);
  await setDoc(cardRef, {
    roomId,
    userId: uid,
    userName,
    gridSize: fitted.gridSize,
    cells: fitted.cells,
    hasBingo: false,
    bingoLineCount: 0,
    locked: false
  });
  await updateDoc(doc(db, 'rooms', roomId, 'members', uid), { bingos: 0 }).catch(() => {});
  if (clean.length > 0) {
    await updateDoc(doc(db, 'rooms', roomId), {
      customPool: arrayUnion(...clean)
    }).catch(() => {});
    await saveUserBingoIdeas(clean);
  }
  showToast(`Neues ${fitted.gridSize}×${fitted.gridSize} Bingo erstellt!`, 'mint');
}

async function broadcastRevealBoards() {
  if (!state.activeRoomId) return;
  await updateDoc(doc(db, 'rooms', state.activeRoomId), { boardsRevealed: true });
}

async function startNewRound(mode) {
  const room = state.activeRoom;
  if (!room) return;
  const roomRef = doc(db, 'rooms', room.id);
  const nextRound = Math.max(1, Number(room.roundNumber || 1)) + 1;
  const pool = (room.customPool || []).map((s) => s.trim()).filter(Boolean);
  const defaultGrid = Math.max(2, Math.min(5, Number(room.gridSize || 3)));

  const [cardsSnap, membersSnap] = await Promise.all([
    getDocs(collection(roomRef, 'bingo_cards')),
    getDocs(collection(roomRef, 'members'))
  ]);

  const batch = writeBatch(db);
  batch.update(roomRef, {
    roundNumber: nextRound,
    boardsRevealed: false
  });

  cardsSnap.docs.forEach((cDoc) => {
    const existing = cDoc.data();
    let newCard;
    if (mode === 'FRESH_EMPTY') {
      const cells = Array.from({ length: defaultGrid * defaultGrid }, (_, i) => ({
        id: `cell_${i}`,
        text: '',
        checked: false,
        checkedByUid: null,
        checkedByName: null
      }));
      newCard = { ...existing, gridSize: defaultGrid, cells, hasBingo: false, bingoLineCount: 0, locked: false };
    } else if (pool.length > 0) {
      const fitted = buildAutoFittedBoard(pool);
      newCard = { ...existing, gridSize: fitted.gridSize, cells: fitted.cells, hasBingo: false, bingoLineCount: 0, locked: false };
    } else {
      const resetCells = (existing.cells || []).map((c) => ({
        ...c,
        checked: false,
        checkedByUid: null,
        checkedByName: null
      }));
      newCard = { ...existing, cells: resetCells, hasBingo: false, bingoLineCount: 0, locked: false };
    }
    batch.set(cDoc.ref, newCard);
  });

  membersSnap.docs.forEach((mDoc) => {
    if (mode === 'FULL_RESET_COINS') {
      batch.update(mDoc.ref, {
        bingos: 0,
        coins: Math.max(100, Math.min(100000, Number(room.startingCoins || 1000)))
      });
    } else {
      batch.update(mDoc.ref, { bingos: 0 });
    }
  });

  await batch.commit();
  showToast(`Runde ${nextRound} gestartet!`, 'mint');
}

async function createBet(question, optionsList) {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  const userName = getDisplayName();
  const cleanOpts = [...new Set(optionsList.map((s) => s.trim()).filter(Boolean))];
  const finalOpts = cleanOpts.length >= 2 ? cleanOpts : ['Ja', 'Nein'];

  const betRef = doc(collection(db, 'rooms', roomId, 'bets'));
  await setDoc(betRef, {
    roomId,
    question: question.trim(),
    category: 'Eigenes',
    createdBy: uid,
    createdByName: userName,
    createdAt: serverTimestamp(),
    status: 'open',
    outcome: null,
    outcomeLabel: null,
    options: finalOpts.map((label, idx) => ({
      id: `opt_${idx}`,
      label,
      totalCoins: 0
    })),
    totalYes: 0,
    totalNo: 0
  });
  await saveUserBetQuestions([question]);
  showToast('Wette live gestellt!', 'mint');
}

async function placeWager(betId, optionId, optionLabel, amount) {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  const userName = getDisplayName();
  const wagerAmt = Math.max(10, Math.floor(Number(amount) || 0));

  const betRef = doc(db, 'rooms', roomId, 'bets', betId);
  const memberRef = doc(db, 'rooms', roomId, 'members', uid);
  const wagerRef = doc(collection(betRef, 'wagers'));

  await runTransaction(db, async (tx) => {
    const [bSnap, mSnap] = await Promise.all([tx.get(betRef), tx.get(memberRef)]);
    if (!bSnap.exists()) throw new Error('Wette nicht gefunden.');
    if (!mSnap.exists()) throw new Error('Spielerprofil nicht gefunden.');
    const bet = bSnap.data();
    if (bet.status !== 'open') throw new Error('Diese Wette ist bereits beendet.');
    const curCoins = Number(mSnap.data().coins || 0);
    if (curCoins < wagerAmt) throw new Error('Nicht genug Coins! Hol dir +500 Nachschub.');

    const opts = resolvedBetOptions(bet).map((o) =>
      o.id === optionId ? { ...o, totalCoins: Number(o.totalCoins || 0) + wagerAmt } : o
    );

    tx.update(memberRef, { coins: curCoins - wagerAmt });
    tx.update(betRef, {
      options: opts,
      totalYes: optionId === 'yes' ? Number(bet.totalYes || 0) + wagerAmt : Number(bet.totalYes || 0),
      totalNo: optionId === 'no' ? Number(bet.totalNo || 0) + wagerAmt : Number(bet.totalNo || 0)
    });
    tx.set(wagerRef, {
      betId,
      userId: uid,
      userName,
      optionId,
      optionLabel,
      option: optionId,
      amount: wagerAmt,
      paidOut: false,
      payoutAmount: 0
    });
  });

  showToast(`${wagerAmt} Coins auf "${optionLabel}" gesetzt!`, 'mint');
}

async function resolveBet(bet, winningOptionId, winningOptionLabel) {
  const roomId = state.activeRoomId;
  const betRef = doc(db, 'rooms', roomId, 'bets', bet.id);
  const wagersSnap = await getDocs(collection(betRef, 'wagers'));
  const wagers = wagersSnap.docs.map((d) => ({ ref: d.ref, ...d.data() }));

  const totalPool = wagers.reduce((acc, w) => acc + Number(w.amount || 0), 0);
  const winningWagers = wagers.filter((w) => (w.optionId || w.option) === winningOptionId);
  const winningTotal = winningWagers.reduce((acc, w) => acc + Number(w.amount || 0), 0);

  const payoutsByUser = {};
  const winsByUser = {};

  const batch = writeBatch(db);
  batch.update(betRef, {
    status: 'resolved',
    outcome: winningOptionId,
    outcomeLabel: winningOptionLabel
  });

  wagers.forEach((w) => {
    const isWin = (w.optionId || w.option) === winningOptionId;
    const payout = isWin && winningTotal > 0 ? Math.round((Number(w.amount || 0) / winningTotal) * totalPool) : 0;
    batch.update(w.ref, { paidOut: true, payoutAmount: payout });
    if (payout > 0) {
      payoutsByUser[w.userId] = (payoutsByUser[w.userId] || 0) + payout;
      winsByUser[w.userId] = (winsByUser[w.userId] || 0) + 1;
    }
  });

  for (const [uid, payout] of Object.entries(payoutsByUser)) {
    const mRef = doc(db, 'rooms', roomId, 'members', uid);
    const mSnap = await getDoc(mRef);
    if (mSnap.exists()) {
      batch.update(mRef, {
        coins: Number(mSnap.data().coins || 0) + payout,
        wins: Number(mSnap.data().wins || 0) + (winsByUser[uid] || 1)
      });
    }
  }

  await batch.commit();
  showToast(`Aufgelöst: "${winningOptionLabel}" gewinnt!`, 'mint');
}

async function cancelAndRefundBet(bet) {
  const roomId = state.activeRoomId;
  const betRef = doc(db, 'rooms', roomId, 'bets', bet.id);
  const wagersSnap = await getDocs(collection(betRef, 'wagers'));
  const refundsByUser = {};

  const batch = writeBatch(db);
  wagersSnap.docs.forEach((d) => {
    const w = d.data();
    if (!w.paidOut) {
      refundsByUser[w.userId] = (refundsByUser[w.userId] || 0) + Number(w.amount || 0);
    }
    batch.delete(d.ref);
  });

  for (const [uid, refund] of Object.entries(refundsByUser)) {
    const mRef = doc(db, 'rooms', roomId, 'members', uid);
    const mSnap = await getDoc(mRef);
    if (mSnap.exists()) {
      batch.update(mRef, { coins: Number(mSnap.data().coins || 0) + refund });
    }
  }
  batch.delete(betRef);
  await batch.commit();
  showToast('Wette storniert & alle Einsätze erstattet!');
}

async function refillMyCoins() {
  const roomId = state.activeRoomId;
  const uid = state.user.uid;
  const mRef = doc(db, 'rooms', roomId, 'members', uid);
  await runTransaction(db, async (tx) => {
    const snap = await tx.get(mRef);
    if (!snap.exists()) return;
    tx.update(mRef, { coins: Number(snap.data().coins || 0) + 500 });
  });
  showToast('+500 Coins gutgeschrieben!', 'mint');
}

async function shareGroupInvite(room) {
  const link = `${location.origin}${location.pathname}`;
  const text = `Komm in unsere Gruppe "${room.name}" bei PartyBingo & Bet! Code: #${room.code} — iPhone Web-App: ${link}`;
  if (navigator.share) {
    try {
      await navigator.share({ title: `PartyBingo: ${room.name}`, text });
      return;
    } catch (_) {}
  }
  await navigator.clipboard?.writeText(text).catch(() => {});
  showToast(`Einladung mit Code #${room.code} kopiert!`, 'mint');
}

// ---------- Modals ----------
function openModal(modal) {
  state.modal = modal;
  renderModal();
}

function closeModal() {
  state.modal = null;
  renderModal();
}

function renderModal() {
  const root = document.getElementById('modal-root');
  if (!root) return;
  const m = state.modal;
  if (!m) {
    root.innerHTML = '';
    return;
  }

  let bodyHtml = '';

  if (m.type === 'createGroup') {
    const savedChips = state.savedBingoItems.slice(0, 10).map((item) =>
      `<button type="button" class="idea-chip mint" data-append-group-item="${esc(item)}">+ ${esc(item)}</button>`
    ).join('');
    bodyHtml = `
      <h2 class="modal-title">${m.mode === 'bingo' ? 'Neues Bingo starten' : 'Neue Freundesgruppe'}</h2>
      <div class="stack-sm">
        <label class="field-label">Gruppenname</label>
        <input id="m-group-name" class="input" placeholder="z. B. Malle Crew, WG-Abend…" />
      </div>
      <div class="stack-sm">
        <label class="field-label">Felder-Größe</label>
        <div class="size-picker-grid">
          ${[2, 3, 4, 5].map((sz) => `
            <button type="button" class="size-pill ${(m.gridSize || 3) === sz ? 'active' : ''}" data-modal-grid="${sz}">
              ${sz}×${sz}<small>${sz * sz} Felder</small>
            </button>
          `).join('')}
        </div>
      </div>
      <div class="stack-sm">
        <label class="field-label">Start-Coins pro Spieler</label>
        <input id="m-group-coins" class="input" type="number" value="1000" min="100" step="100" />
      </div>
      <div class="stack-sm">
        <label class="field-label">Bingo-Begriffe (eine Zeile pro Feld)</label>
        <textarea id="m-group-items" class="textarea" placeholder="Max kommt zu spät&#10;Jemand verliert Schlüssel&#10;Pizza wird bestellt…"></textarea>
        ${savedChips ? `<div class="field-label" style="color:var(--mint);margin-top:4px">Aus deinem Account:</div><div class="chip-wrap">${savedChips}</div>` : ''}
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        <button class="btn btn-mint btn-sm" id="m-create-group-go">${m.mode === 'bingo' ? 'Bingo starten' : 'Gruppe erstellen'}</button>
      </div>
    `;
  } else if (m.type === 'joinCode') {
    bodyHtml = `
      <h2 class="modal-title">Gruppe beitreten</h2>
      <div class="muted">Gib den 6-stelligen Code deiner Freunde ein (funktioniert mit Android &amp; iPhone!).</div>
      <input id="m-join-code" class="input" placeholder="z. B. A7K9P2" style="text-transform:uppercase;letter-spacing:0.14em;font-weight:800;text-align:center;font-size:1.2rem" maxlength="8" />
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        <button class="btn btn-primary btn-sm" id="m-join-code-go">Beitreten</button>
      </div>
    `;
  } else if (m.type === 'editNick') {
    bodyHtml = `
      <h2 class="modal-title">Spielername ändern</h2>
      <div class="stack-sm">
        <label class="field-label">Dein Name im Spiel</label>
        <input id="m-nick-input" class="input" value="${esc(getDisplayName())}" placeholder="Dein Name…" />
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        <button class="btn btn-primary btn-sm" id="m-nick-save-go">Speichern</button>
      </div>
    `;
  } else if (m.type === 'editCell') {
    const savedChips = state.savedBingoItems.slice(0, 10).map((item) =>
      `<button type="button" class="idea-chip mint" data-fill-cell="${esc(item)}">${esc(item)}</button>`
    ).join('');
    const poolChips = (state.activeRoom?.customPool || []).slice(0, 6).map((item) =>
      `<button type="button" class="idea-chip" data-fill-cell="${esc(item)}">${esc(item)}</button>`
    ).join('');
    bodyHtml = `
      <div class="row-between">
        <button class="icon-btn" data-close-modal aria-label="Zurück">←</button>
        <h2 class="modal-title" style="flex:1">Bingo-Feld bearbeiten</h2>
      </div>
      <div class="stack-sm">
        <label class="field-label">Was soll in diesem Feld stehen?</label>
        <input id="m-cell-text" class="input" value="${esc(m.text)}" placeholder="Insider oder Ereignis…" />
      </div>
      ${savedChips ? `<div class="stack-sm"><label class="field-label" style="color:var(--mint)">Aus deinem Account (gespeichert):</label><div class="chip-wrap">${savedChips}</div></div>` : ''}
      ${poolChips ? `<div class="stack-sm"><label class="field-label">Aus dem Gruppen-Pool:</label><div class="chip-wrap">${poolChips}</div></div>` : ''}
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Zurück</button>
        <button class="btn btn-mint btn-sm" id="m-save-cell-go">Speichern</button>
      </div>
    `;
  } else if (m.type === 'bulkAutoFit') {
    const poolText = (state.activeRoom?.customPool || []).join('\n');
    const savedChips = state.savedBingoItems.slice(0, 12).map((item) =>
      `<button type="button" class="idea-chip mint" data-append-bulk-item="${esc(item)}">+ ${esc(item)}</button>`
    ).join('');
    bodyHtml = `
      <div class="row-between">
        <button class="icon-btn" data-close-modal aria-label="Zurück">←</button>
        <h2 class="modal-title" style="flex:1">Bingo-Board füllen</h2>
      </div>
      <p class="muted" style="margin:0">Wähle deine Größe oder lass Auto-Fit entscheiden (eine Zeile pro Feld):</p>
      <div class="size-picker-grid">
        ${[2, 3, 4, 5].map((sz) => `
          <button type="button" class="size-pill ${(m.gridSize || inferGridSize(state.bingoCards.find((c) => c.userId === state.user?.uid))) === sz ? 'active' : ''}" data-modal-grid="${sz}">
            ${sz}×${sz}<small>${sz * sz} Felder</small>
          </button>
        `).join('')}
      </div>
      <textarea id="m-bulk-items" class="textarea" style="min-height:130px" placeholder="Jede Zeile ein Begriff…">${esc(poolText)}</textarea>
      ${savedChips ? `<div class="stack-sm"><label class="field-label" style="color:var(--mint)">Deine gespeicherten Ideen (Account):</label><div class="chip-wrap">${savedChips}</div></div>` : ''}
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Zurück</button>
        <button class="btn btn-mint btn-sm" id="m-bulk-go">Board erstellen</button>
      </div>
    `;
  } else if (m.type === 'confirmLockBoard') {
    bodyHtml = `
      <h2 class="modal-title">Abgeben?</h2>
      <p style="margin:0;font-weight:600">Bist du sicher? Nach dem Abgeben kannst du deine Felder in Runde ${Math.max(1, Number(state.activeRoom?.roundNumber || 1))} nicht mehr bearbeiten.</p>
      <div class="card" style="background:var(--surface);border-color:rgba(48,209,88,0.4);padding:12px">
        <div class="muted">Abhaken geht natürlich weiterhin ganz normal. Erst bei „Neue Runde“ kannst du wieder bearbeiten.</div>
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Zurück</button>
        <button class="btn btn-mint btn-sm" id="m-confirm-lock-go">Ja, abgeben</button>
      </div>
    `;
  } else if (m.type === 'confirmReveal') {
    const count = Math.max(state.members.length, state.bingoCards.length, 1);
    bodyHtml = `
      <h2 class="modal-title">Boards aufdecken?</h2>
      <p style="margin:0;font-weight:600">Bist du dir wirklich sicher, dass du jetzt alle Bingo-Bretter in "${esc(state.activeRoom?.name)}" aufdecken möchtest?</p>
      <div class="card" style="background:var(--surface);border-color:rgba(255,214,10,0.4);padding:12px">
        <div class="muted">Alle ${count} Spieler sehen danach die Bretter der anderen und bekommen eine Live-Meldung. Ihr könnt danach trotzdem einfach weiterspielen.</div>
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        <button class="btn btn-gold btn-sm" id="m-confirm-reveal-go">Ja, aufdecken</button>
      </div>
    `;
  } else if (m.type === 'groupReveal') {
    const sorted = [...state.bingoCards].sort((a, b) =>
      (Number(b.bingoLineCount || 0) - Number(a.bingoLineCount || 0)) ||
      ((b.cells || []).filter((c) => c.checked).length - (a.cells || []).filter((c) => c.checked).length)
    );
    const cardsHtml = sorted.map((card) => {
      const n = inferGridSize(card);
      const winSet = winningCellIndices(card);
      const checkedCount = (card.cells || []).filter((c) => c.checked).length;
      const total = n * n;
      const isFullHouse = checkedCount >= total && (card.cells || []).every((c) => (c.text || '').trim());
      const badge = isFullHouse
        ? `<span class="bet-badge" style="background:var(--gold-bg);color:var(--gold)">FULL HOUSE!</span>`
        : card.hasBingo
          ? `<span class="bet-badge badge-resolved">${card.bingoLineCount}× BINGO</span>`
          : `<span class="bet-badge" style="background:var(--card-elev);color:var(--text-sec)">${checkedCount}/${total}</span>`;
      const cellsHtml = (card.cells || []).slice(0, total).map((cell, idx) => {
        const cls = winSet.has(idx) ? 'winning' : cell.checked ? 'checked' : '';
        return `<div class="bingo-cell ${cls}" style="padding:3px"><div class="bingo-cell-text" style="font-size:${n <= 3 ? '0.66rem' : '0.54rem'}">${esc(cell.text || '—')}</div></div>`;
      }).join('');
      return `
        <div class="card" style="background:var(--surface);padding:12px">
          <div class="row-between" style="margin-bottom:8px">
            <strong>${esc(card.userName || 'Spieler')}${card.userId === state.user?.uid ? ' (Du)' : ''}</strong>
            ${badge}
          </div>
          <div class="bingo-grid grid-${n}" style="grid-template-columns:repeat(${n},1fr);gap:4px">${cellsHtml}</div>
        </div>
      `;
    }).join('');

    bodyHtml = `
      <div class="row-between">
        <div>
          <h2 class="modal-title">Boards aufgedeckt!</h2>
          <div class="muted">Runde ${Math.max(1, Number(state.activeRoom?.roundNumber || 1))} • ${sorted.length} Spieler</div>
        </div>
      </div>
      <div class="stack-md">${cardsHtml || '<div class="muted">Noch keine Boards vorhanden.</div>'}</div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Weiter spielen</button>
        <button class="btn btn-primary btn-sm" id="m-reveal-new-round">Neue Runde</button>
      </div>
    `;
  } else if (m.type === 'verifyBingo') {
    const card = state.bingoCards.find((c) => c.userId === m.userId);
    if (!card) {
      closeModal();
      return;
    }
    const n = inferGridSize(card);
    const winSet = winningCellIndices(card);
    const showFull = Boolean(state.activeRoom?.boardsRevealed) || card.userId === state.user?.uid;
    const cellsHtml = (card.cells || []).slice(0, n * n).map((cell, idx) => {
      const isWin = winSet.has(idx);
      if (showFull || isWin) {
        const cls = isWin ? 'winning' : cell.checked ? 'checked' : '';
        return `<div class="bingo-cell ${cls}" style="padding:4px"><div class="bingo-cell-text">${esc(cell.text || '—')}</div></div>`;
      }
      return `
        <div class="bingo-cell blurred-secret">
          <div class="blur-bars">
            <div class="blur-bar ${cell.checked ? 'mint' : ''}"></div>
            <div class="blur-bar short"></div>
          </div>
          <div class="blur-lock">🙈</div>
        </div>
      `;
    }).join('');

    bodyHtml = `
      <div>
        <h2 class="modal-title">🏆 ${esc(card.userName || 'Spieler')} hat BINGO!</h2>
        <div class="muted" style="color:var(--mint);font-weight:700">${card.bingoLineCount}× Bingo-Reihe • Runde ${Math.max(1, Number(state.activeRoom?.roundNumber || 1))}</div>
      </div>
      <div class="card" style="background:${showFull ? 'var(--mint-bg)' : 'var(--gold-bg)'};border-color:${showFull ? 'rgba(48,209,88,0.45)' : 'rgba(255,214,10,0.45)'};padding:10px 12px;font-size:0.82rem;font-weight:600">
        ${showFull ? 'Komplettes Board sichtbar.' : 'Bingo-Reihe zum Prüfen aufgedeckt — der Rest bleibt geblurrt!'}
      </div>
      <div class="bingo-grid grid-${n}" style="grid-template-columns:repeat(${n},1fr)">${cellsHtml}</div>
      <div class="modal-actions">
        ${!state.activeRoom?.boardsRevealed ? `<button class="btn btn-soft-gold btn-sm" id="m-verify-full-reveal">Alles aufdecken</button>` : ''}
        <button class="btn btn-mint btn-sm" data-close-modal>Weiter spielen</button>
      </div>
    `;
  } else if (m.type === 'newRound') {
    const nextRound = Math.max(1, Number(state.activeRoom?.roundNumber || 1)) + 1;
    if (!m.pendingMode) {
      bodyHtml = `
        <h2 class="modal-title">Runde ${nextRound} starten</h2>
        <div class="muted">Wähle, wie eure nächste Runde in "${esc(state.activeRoom?.name)}" aussehen soll:</div>
        <div class="stack-sm">
          <button class="card" style="text-align:left;border-color:rgba(48,209,88,0.45)" data-pick-round-mode="SHUFFLE_POOL">
            <strong style="color:var(--mint)">🔀 Neu mischen &amp; weiter</strong>
            <div class="muted" style="margin-top:4px">Alle bekommen frisch gemischte Bretter • Coins bleiben!</div>
          </button>
          <button class="card" style="text-align:left;border-color:rgba(10,132,255,0.45)" data-pick-round-mode="FRESH_EMPTY">
            <strong style="color:var(--blue)">✏️ Leere Bretter (Neu füllen)</strong>
            <div class="muted" style="margin-top:4px">Alle Felder werden geleert für neue Insider • Coins bleiben!</div>
          </button>
          <button class="card" style="text-align:left;border-color:rgba(255,214,10,0.45)" data-pick-round-mode="FULL_RESET_COINS">
            <strong style="color:var(--gold)">♻️ Komplett-Reset (+ Coins)</strong>
            <div class="muted" style="margin-top:4px">Neue Bretter UND alle starten wieder mit ${state.activeRoom?.startingCoins || 1000} Coins.</div>
          </button>
        </div>
        <div class="modal-actions">
          <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        </div>
      `;
    } else {
      const modeDesc = m.pendingMode === 'FULL_RESET_COINS'
        ? `Achtung: Alle Bingo-Bretter werden zurückgesetzt UND alle Coins werden auf ${state.activeRoom?.startingCoins || 1000} zurückgestellt!`
        : m.pendingMode === 'FRESH_EMPTY'
          ? 'Alle Bingo-Felder aller Spieler werden komplett geleert. Eure Coins bleiben erhalten.'
          : 'Alle aktuellen Bingo-Fortschritte werden zurückgesetzt und frisch gemischt. Eure Coins bleiben erhalten.';
      bodyHtml = `
        <h2 class="modal-title">Wirklich sicher?</h2>
        <p style="margin:0;font-weight:600">Du startest gleich Runde ${nextRound} für alle Spieler in "${esc(state.activeRoom?.name)}".</p>
        <div class="card" style="background:var(--surface);border-color:${m.pendingMode === 'FULL_RESET_COINS' ? 'rgba(255,69,58,0.55)' : 'rgba(10,132,255,0.45)'};padding:12px">
          <div class="muted">${esc(modeDesc)}</div>
        </div>
        <div style="color:var(--red);font-size:0.8rem;font-weight:700">Das lässt sich für diese Runde nicht rückgängig machen.</div>
        <div class="modal-actions">
          <button class="btn btn-soft btn-sm" id="m-round-back">Zurück</button>
          <button class="btn ${m.pendingMode === 'FULL_RESET_COINS' ? 'btn-danger' : 'btn-primary'} btn-sm" id="m-round-confirm-go">Ja, wirklich starten</button>
        </div>
      `;
    }
  } else if (m.type === 'createBet') {
    const savedBetChips = state.savedBetQuestions.slice(0, 8).map((q) =>
      `<button type="button" class="idea-chip blue" data-fill-bet-q="${esc(q)}">${esc(q)}</button>`
    ).join('');
    bodyHtml = `
      <h2 class="modal-title">Neue Wette erstellen</h2>
      <div class="stack-sm">
        <label class="field-label">Wettfrage</label>
        <input id="m-bet-q" class="input" placeholder="z. B. Wer zahlt die erste Runde?" />
      </div>
      ${savedBetChips ? `<div class="stack-sm"><label class="field-label" style="color:var(--blue)">Aus deinem Account (gespeichert):</label><div class="chip-wrap">${savedBetChips}</div></div>` : ''}
      <div class="stack-sm">
        <label class="field-label">Antwort-Optionen (eine Zeile pro Option, leer = Ja / Nein)</label>
        <textarea id="m-bet-opts" class="textarea" placeholder="Ja&#10;Nein"></textarea>
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        <button class="btn btn-primary btn-sm" id="m-create-bet-go">Wette starten</button>
      </div>
    `;
  } else if (m.type === 'placeWager') {
    const myCoins = getMyCoins();
    bodyHtml = `
      <h2 class="modal-title">Coins setzen</h2>
      <div class="muted">Auf: <strong style="color:var(--text)">${esc(m.optionLabel)}</strong> (Du hast ${myCoins} Coins)</div>
      <div class="stack-sm">
        <label class="field-label">Einsatz</label>
        <input id="m-wager-amt" class="input" type="number" min="10" max="${Math.max(10, myCoins)}" value="${Math.min(100, Math.max(10, myCoins))}" />
        <div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:4px">
          ${[50, 100, 250, 500].map((v) => `<button class="btn btn-soft btn-sm" data-quick-amt="${v}">${v}</button>`).join('')}
          <button class="btn btn-soft-gold btn-sm" data-quick-amt="${myCoins}">All-In</button>
        </div>
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
        <button class="btn btn-primary btn-sm" id="m-wager-go">Tipp platzieren</button>
      </div>
    `;
  } else if (m.type === 'resolveBet') {
    const opts = resolvedBetOptions(m.bet);
    bodyHtml = `
      <h2 class="modal-title">Wette auflösen</h2>
      <div class="muted">${esc(m.bet.question)}</div>
      <div class="stack-sm">
        ${opts.map((o) => `
          <button class="btn btn-soft-mint btn-block" data-resolve-opt="${esc(o.id)}" data-resolve-label="${esc(o.label)}">
            🏆 "${esc(o.label)}" gewinnt
          </button>
        `).join('')}
      </div>
      <div class="modal-actions" style="justify-content:space-between">
        <button class="btn btn-soft-red btn-sm" id="m-cancel-bet-go">Stornieren &amp; erstatten</button>
        <button class="btn btn-soft btn-sm" data-close-modal>Abbrechen</button>
      </div>
    `;
  } else if (m.type === 'roomSettings') {
    const room = state.activeRoom;
    const isCreator = !room?.createdBy || room.createdBy === state.user?.uid;
    bodyHtml = `
      <h2 class="modal-title">Gruppen-Einstellungen</h2>
      <div class="stack-sm">
        <label class="field-label">Gruppenname bearbeiten</label>
        <input id="m-rename-input" class="input" value="${esc(room?.name || '')}" />
        <button class="btn btn-soft-blue btn-sm" id="m-rename-go">Namen speichern</button>
      </div>
      <div class="stack-sm">
        <button class="btn btn-soft-gold btn-block" id="m-refill-go">🪙 +500 Coins Nachschub holen</button>
        <button class="btn btn-soft btn-block" id="m-share-go">📤 Freunde einladen (#${esc(room?.code)})</button>
        <button class="btn btn-soft-red btn-block" id="m-delete-room-go">
          ${isCreator ? '🗑️ Gruppe löschen' : '🚪 Gruppe verlassen'}
        </button>
      </div>
      <div class="modal-actions">
        <button class="btn btn-soft btn-sm" data-close-modal>Schließen</button>
      </div>
    `;
  }

  root.innerHTML = `
    <div class="modal-backdrop" id="modal-backdrop">
      <div class="modal-card">${bodyHtml}</div>
    </div>
  `;

  // Bind modal events
  document.getElementById('modal-backdrop')?.addEventListener('click', (e) => {
    if (e.target.id === 'modal-backdrop') closeModal();
  });
  root.querySelectorAll('[data-close-modal]').forEach((b) => b.addEventListener('click', closeModal));

  root.querySelectorAll('[data-modal-grid]').forEach((b) => {
    b.addEventListener('click', () => {
      m.gridSize = Number(b.dataset.modalGrid);
      root.querySelectorAll('[data-modal-grid]').forEach((el) => {
        el.classList.toggle('active', Number(el.dataset.modalGrid) === m.gridSize);
      });
    });
  });

  root.querySelectorAll('[data-append-group-item]').forEach((b) => {
    b.addEventListener('click', () => {
      const ta = document.getElementById('m-group-items');
      if (!ta) return;
      const cur = ta.value.trim();
      ta.value = cur ? `${cur}\n${b.dataset.appendGroupItem}` : b.dataset.appendGroupItem;
    });
  });

  root.querySelectorAll('[data-append-bulk-item]').forEach((b) => {
    b.addEventListener('click', () => {
      const ta = document.getElementById('m-bulk-items');
      if (!ta) return;
      const cur = ta.value.trim();
      ta.value = cur ? `${cur}\n${b.dataset.appendBulkItem}` : b.dataset.appendBulkItem;
    });
  });

  root.querySelectorAll('[data-fill-cell]').forEach((b) => {
    b.addEventListener('click', () => {
      const inp = document.getElementById('m-cell-text');
      if (inp) inp.value = b.dataset.fillCell;
    });
  });

  root.querySelectorAll('[data-fill-bet-q]').forEach((b) => {
    b.addEventListener('click', () => {
      const inp = document.getElementById('m-bet-q');
      if (inp) inp.value = b.dataset.fillBetQ;
    });
  });

  document.getElementById('m-join-code-go')?.addEventListener('click', async () => {
    const val = document.getElementById('m-join-code')?.value || '';
    closeModal();
    await joinRoomByCode(val);
  });

  document.getElementById('m-nick-save-go')?.addEventListener('click', () => {
    const val = (document.getElementById('m-nick-input')?.value || '').trim();
    if (!val) return;
    state.nickname = val;
    localStorage.setItem('pb_nickname', val);
    showToast(`Spielername gespeichert: ${val}`, 'mint');
    closeModal();
    render();
  });

  document.getElementById('m-create-group-go')?.addEventListener('click', async () => {
    const name = document.getElementById('m-group-name')?.value || '';
    if (!name.trim()) return showToast('Bitte einen Gruppennamen eingeben.', 'red');
    const startingCoins = document.getElementById('m-group-coins')?.value || 1000;
    const rawItems = (document.getElementById('m-group-items')?.value || '').split('\n');
    const preferredGridSize = m.gridSize || 3;
    const openTab = m.mode === 'bingo' ? 'bingo' : 'overview';
    closeModal();
    await createRoom({ name, topic: name, startingCoins, rawItems, preferredGridSize, openTab });
  });

  document.getElementById('m-save-cell-go')?.addEventListener('click', async () => {
    const val = document.getElementById('m-cell-text')?.value || '';
    const idx = m.cellIndex;
    closeModal();
    await updateSingleCellText(idx, val);
  });

  document.getElementById('m-bulk-go')?.addEventListener('click', async () => {
    const lines = (document.getElementById('m-bulk-items')?.value || '').split('\n');
    const gridSz = m.gridSize || null;
    closeModal();
    await saveAutoFitCard(lines, gridSz);
  });

  document.getElementById('m-confirm-lock-go')?.addEventListener('click', async () => {
    closeModal();
    await lockBingoBoard();
  });

  document.getElementById('m-confirm-reveal-go')?.addEventListener('click', async () => {
    await broadcastRevealBoards();
    openModal({ type: 'groupReveal' });
  });

  document.getElementById('m-reveal-new-round')?.addEventListener('click', () => {
    openModal({ type: 'newRound', pendingMode: null });
  });

  document.getElementById('m-verify-full-reveal')?.addEventListener('click', () => {
    if (state.activeRoom?.boardsRevealed) {
      openModal({ type: 'groupReveal' });
    } else {
      openModal({ type: 'confirmReveal' });
    }
  });

  root.querySelectorAll('[data-pick-round-mode]').forEach((btn) => {
    btn.addEventListener('click', () => {
      openModal({ type: 'newRound', pendingMode: btn.dataset.pickRoundMode });
    });
  });

  document.getElementById('m-round-back')?.addEventListener('click', () => {
    openModal({ type: 'newRound', pendingMode: null });
  });

  document.getElementById('m-round-confirm-go')?.addEventListener('click', async () => {
    const mode = m.pendingMode;
    closeModal();
    await startNewRound(mode);
  });

  document.getElementById('m-create-bet-go')?.addEventListener('click', async () => {
    const q = document.getElementById('m-bet-q')?.value || '';
    if (!q.trim()) return showToast('Bitte eine Wettfrage eingeben.', 'red');
    const opts = (document.getElementById('m-bet-opts')?.value || '').split('\n');
    closeModal();
    await createBet(q, opts);
  });

  root.querySelectorAll('[data-quick-amt]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const inp = document.getElementById('m-wager-amt');
      if (inp) inp.value = btn.dataset.quickAmt;
    });
  });

  document.getElementById('m-wager-go')?.addEventListener('click', async () => {
    const amt = Number(document.getElementById('m-wager-amt')?.value || 0);
    closeModal();
    try {
      await placeWager(m.betId, m.optionId, m.optionLabel, amt);
    } catch (err) {
      showToast(err.message || 'Konnte Einsatz nicht setzen.', 'red');
    }
  });

  root.querySelectorAll('[data-resolve-opt]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const optId = btn.dataset.resolveOpt;
      const optLabel = btn.dataset.resolveLabel;
      const bet = m.bet;
      closeModal();
      await resolveBet(bet, optId, optLabel);
    });
  });

  document.getElementById('m-cancel-bet-go')?.addEventListener('click', async () => {
    if (!confirm('Wette wirklich stornieren und alle Coins zurückzahlen?')) return;
    const bet = m.bet;
    closeModal();
    await cancelAndRefundBet(bet);
  });

  document.getElementById('m-rename-go')?.addEventListener('click', async () => {
    const val = document.getElementById('m-rename-input')?.value || '';
    if (!val.trim() || !state.activeRoom) return;
    await renameRoom(state.activeRoom.id, val);
    closeModal();
  });

  document.getElementById('m-refill-go')?.addEventListener('click', async () => {
    await refillMyCoins();
    closeModal();
  });

  document.getElementById('m-share-go')?.addEventListener('click', async () => {
    if (state.activeRoom) await shareGroupInvite(state.activeRoom);
  });

  document.getElementById('m-delete-room-go')?.addEventListener('click', async () => {
    if (!state.activeRoom) return;
    const ok = confirm(`"${state.activeRoom.name}" wirklich löschen/verlassen?`);
    if (!ok) return;
    const r = state.activeRoom;
    closeModal();
    await deleteOrLeaveRoom(r);
  });
}

function getMyCoins() {
  const me = state.members.find((m) => m.uid === state.user?.uid || m.id === state.user?.uid);
  return Number(me?.coins ?? state.activeRoom?.startingCoins ?? 1000);
}

function isStandaloneApp() {
  return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
}

function renderInstallBanner() {
  if (isStandaloneApp() || state.installBannerDismissed) return '';
  if (state.deferredInstallPrompt) {
    return `
      <div class="install-banner">
        <div style="font-size:1.35rem">📲</div>
        <div style="flex:1">
          <strong>Als App installieren:</strong> Starte PartyBingo direkt vom Startbildschirm im Vollbild!
        </div>
        <button class="btn btn-mint btn-sm" id="btn-trigger-pwa-install" style="min-height:36px;padding:6px 12px">Installieren</button>
        <button class="close-x" id="dismiss-install" aria-label="Schließen">✕</button>
      </div>
    `;
  }
  if (isIosSafariBrowser()) {
    return `
      <div class="install-banner">
        <div style="font-size:1.35rem">📲</div>
        <div style="flex:1">
          <strong>Auf iPhone installieren:</strong> Tippe unten in Safari auf <strong>Teilen ↑</strong> → <strong>„Zum Home-Bildschirm“</strong>.
        </div>
        <button class="close-x" id="dismiss-install" aria-label="Schließen">✕</button>
      </div>
    `;
  }
  return `
    <div class="install-banner">
      <div style="font-size:1.35rem">📲</div>
      <div style="flex:1">
        <strong>Als App installieren:</strong> Öffne das Browser-Menü (<strong>⋮</strong> oder <strong>Teilen ↑</strong>) → <strong>„App installieren“</strong> / <strong>„Zum Startbildschirm“</strong>.
      </div>
      <button class="close-x" id="dismiss-install" aria-label="Schließen">✕</button>
    </div>
  `;
}

function renderAuthScreen() {
  const isReg = state.emailAuthMode === 'register';
  return `
    ${renderInstallBanner()}
    <div class="auth-screen" style="min-height:auto;padding-top:28px;padding-bottom:36px">
      <img src="./icon-180.png" alt="PartyBingo &amp; Bet" class="auth-icon" />
      <div class="auth-title">PartyBingo &amp; Bet</div>
      <div class="auth-sub">
        Spiele Custom Auto-Fit Bingo &amp; private Freunde-Wetten live zusammen mit Android &amp; iPhone.
      </div>
      <button class="google-btn" id="btn-google-signin" style="width:100%;max-width:340px">
        <span>🔐</span>
        <span>Mit Google anmelden</span>
      </button>

      <div class="muted" style="margin:6px 0 2px;font-weight:700">— oder mit E-Mail (ohne Google) —</div>

      <form id="email-auth-form" class="card stack-sm" style="width:100%;max-width:340px;text-align:left">
        <div class="quick-grid">
          <button type="button" class="btn ${!isReg ? 'btn-primary' : 'btn-soft'} btn-sm" id="btn-mode-login">Anmelden</button>
          <button type="button" class="btn ${isReg ? 'btn-mint' : 'btn-soft'} btn-sm" id="btn-mode-register">Neu registrieren</button>
        </div>
        ${isReg ? `
          <div>
            <label class="field-label">Dein Name (Nickname)</label>
            <input id="auth-name" class="input" type="text" placeholder="z. B. Lena" autocomplete="name" />
          </div>
        ` : ''}
        <div>
          <label class="field-label">E-Mail-Adresse</label>
          <input id="auth-email" class="input" type="email" placeholder="name@icloud.com" autocomplete="email" required />
        </div>
        <div>
          <label class="field-label">Passwort (mind. 6 Zeichen)</label>
          <input id="auth-password" class="input" type="password" placeholder="••••••" autocomplete="${isReg ? 'new-password' : 'current-password'}" required />
        </div>
        <button type="submit" class="btn ${isReg ? 'btn-mint' : 'btn-primary'} btn-block" style="margin-top:4px">
          ${isReg ? 'Konto erstellen & loslegen' : 'Mit E-Mail anmelden'}
        </button>
      </form>

      <div class="muted" style="margin-top:4px;max-width:320px">
        Gleiche Gruppen &amp; Live-Sync wie in der Android-App.
      </div>
    </div>
  `;
}

function renderGroupCardHtml(r) {
  return `
    <div class="group-card">
      <div class="group-card-top">
        <div style="min-width:0;flex:1" data-open-room="${esc(r.id)}" data-open-tab="overview">
          <div class="group-name">🟢 ${esc(r.name)}</div>
          <div class="group-meta">
            <span class="code-chip">#${esc(r.code)}</span>
            <span class="code-chip" style="background:var(--mint-bg);color:var(--mint)">${Math.max(2, Math.min(5, Number(r.gridSize || 3)))}×${Math.max(2, Math.min(5, Number(r.gridSize || 3)))} Bingo</span>
            <span>Runde ${Math.max(1, Number(r.roundNumber || 1))} • ${(r.memberUids || []).length} Spieler</span>
          </div>
        </div>
        <div class="group-actions">
          <button class="icon-btn" data-rename-room="${esc(r.id)}" title="Umbenennen">✏️</button>
          <button class="icon-btn" data-share-room="${esc(r.id)}" title="Teilen">📤</button>
          <button class="icon-btn" style="color:var(--red)" data-delete-room="${esc(r.id)}" title="Löschen/Verlassen">🗑️</button>
        </div>
      </div>
      <div class="group-open-row">
        <button class="btn btn-soft-blue btn-sm" data-open-room="${esc(r.id)}" data-open-tab="overview">📊 Übersicht</button>
        <button class="btn btn-soft-mint btn-sm" data-open-room="${esc(r.id)}" data-open-tab="bingo">🎯 Bingo</button>
        <button class="btn btn-soft-orange btn-sm" data-open-room="${esc(r.id)}" data-open-tab="bets">📈 Wetten</button>
      </div>
    </div>
  `;
}

function renderLobbyScreen() {
  const displayName = getDisplayName();
  const initialChar = (displayName[0] || 'P').toUpperCase();
  const totalSaved = state.savedBingoItems.length + state.savedBetQuestions.length;
  let content = '';

  if (state.lobbyTab === 'overview') {
    const previewGroups = state.rooms.length === 0
      ? `
        <div class="empty-state">
          <div style="font-size:2rem;margin-bottom:8px">🎉</div>
          <strong>Noch keine Freundesgruppe</strong>
          <div class="muted" style="margin:6px 0 14px">Erstelle deine erste Gruppe für Bingo &amp; Wetten!</div>
          <button class="btn btn-primary btn-sm" id="btn-new-group-empty">➕ Erste Gruppe erstellen</button>
        </div>
      `
      : state.rooms.slice(0, 3).map(renderGroupCardHtml).join('');

    content = `
      <div class="hero-card">
        <div class="hero-pill">DEINE ÜBERSICHT</div>
        <h1 class="hero-title">Alles für deinen Abend im Blick</h1>
        <div class="hero-stat-grid">
          <button class="hero-stat-box" data-lobby-tab="groups">
            <div class="hero-stat-val" style="color:var(--mint)">${state.rooms.length}</div>
            <div class="hero-stat-lbl">Aktive Gruppen</div>
          </button>
          <button class="hero-stat-box" data-lobby-tab="games">
            <div class="hero-stat-val" style="color:var(--gold)">${totalSaved}</div>
            <div class="hero-stat-lbl">Account-Ideen</div>
          </button>
        </div>
        <div class="quick-grid">
          <button class="hero-mode-btn" id="btn-hero-bingo">
            <div class="hero-mode-top">
              <div class="hero-mode-ic" style="background:rgba(48,209,88,0.2);color:var(--mint)">🎯</div>
              <span>→</span>
            </div>
            <div>
              <div style="font-weight:800;font-size:1rem">Bingo</div>
              <div style="font-size:0.75rem;color:rgba(255,255,255,0.72)">Größe &amp; Ideen</div>
            </div>
          </button>
          <button class="hero-mode-btn" id="btn-hero-bets">
            <div class="hero-mode-top">
              <div class="hero-mode-ic" style="background:rgba(255,159,10,0.22);color:var(--orange)">📈</div>
              <span>→</span>
            </div>
            <div>
              <div style="font-weight:800;font-size:1rem">Wetten</div>
              <div style="font-size:0.75rem;color:rgba(255,255,255,0.72)">Freunde-Markt</div>
            </div>
          </button>
        </div>
      </div>

      <div class="section-header">
        <span class="section-title">Aktive Gruppen</span>
        <button style="color:var(--blue);font-weight:800;font-size:0.84rem" data-lobby-tab="groups">Alle (${state.rooms.length})</button>
      </div>
      <div class="stack-md">${previewGroups}</div>
    `;
  } else if (state.lobbyTab === 'games') {
    const savedBingoHtml = state.savedBingoItems.map((idea) =>
      `<button class="idea-chip mint" data-remove-saved-bingo="${esc(idea)}">${esc(idea)} <span>✕</span></button>`
    ).join('');
    const savedBetsHtml = state.savedBetQuestions.map((q) =>
      `<button class="idea-chip blue" data-remove-saved-bet="${esc(q)}">${esc(q)} <span>✕</span></button>`
    ).join('');

    content = `
      <div>
        <h2 style="margin:0;font-size:1.4rem;font-weight:800">Spiele starten</h2>
        <div class="muted" style="margin-top:3px">Wähle ein Spiel für deine Gruppe oder starte eine neue Runde</div>
      </div>

      <button class="card" id="btn-games-bingo" style="text-align:left;border-color:rgba(48,209,88,0.5);display:flex;align-items:center;gap:14px">
        <div class="hero-mode-ic" style="width:52px;height:52px;border-radius:16px;background:var(--mint-bg);color:var(--mint);font-size:1.5rem">🎯</div>
        <div style="flex:1">
          <div style="font-size:1.1rem;font-weight:800">Party-Bingo</div>
          <div class="muted">2×2 bis 5×5 Felder wählen, eigene Insider eintragen &amp; live spielen</div>
        </div>
        <span style="color:var(--mint);font-weight:800">→</span>
      </button>

      <button class="card" id="btn-games-bets" style="text-align:left;border-color:rgba(255,159,10,0.5);display:flex;align-items:center;gap:14px">
        <div class="hero-mode-ic" style="width:52px;height:52px;border-radius:16px;background:rgba(255,159,10,0.16);color:var(--orange);font-size:1.5rem">📈</div>
        <div style="flex:1">
          <div style="font-size:1.1rem;font-weight:800">Freunde-Wetten</div>
          <div class="muted">Ja/Nein oder eigene Antworten – tippt mit Spiel-Coins gegeneinander</div>
        </div>
        <span style="color:var(--orange);font-weight:800">→</span>
      </button>

      <button class="card" id="btn-open-join-modal" style="text-align:left;border-color:rgba(10,132,255,0.45);display:flex;align-items:center;gap:12px">
        <span style="font-size:1.3rem;color:var(--blue)">#</span>
        <div style="flex:1">
          <div style="font-weight:800">Spiel per #Code beitreten</div>
          <div class="muted">6-stelligen Code von Freunden eingeben</div>
        </div>
        <span style="color:var(--text-sec)">→</span>
      </button>

      <div class="card stack-md">
        <div>
          <div style="font-weight:800">🔖 Deine gespeicherten Ideen (Account)</div>
          <div class="muted" style="margin-top:2px">Bleiben in deinem Account gespeichert &amp; erscheinen in neuen Runden!</div>
        </div>
        ${totalSaved === 0
          ? `<div class="muted">Noch nichts gespeichert — tippe einfach eigene Bingo-Felder oder Wettfragen ein!</div>`
          : `
            ${savedBingoHtml ? `<div class="stack-sm"><div class="field-label" style="color:var(--mint);margin:0">Bingo-Ideen (${state.savedBingoItems.length})</div><div class="chip-wrap">${savedBingoHtml}</div></div>` : ''}
            ${savedBetsHtml ? `<div class="stack-sm"><div class="field-label" style="color:var(--blue);margin:0">Wettfragen (${state.savedBetQuestions.length})</div><div class="chip-wrap">${savedBetsHtml}</div></div>` : ''}
          `
        }
      </div>
    `;
  } else {
    const groupsHtml = state.rooms.length === 0
      ? `
        <div class="empty-state">
          <div style="font-size:2rem;margin-bottom:8px">🎉</div>
          <strong>Noch keine Freundesgruppe</strong>
          <div class="muted" style="margin-top:6px">Erstelle eine neue Gruppe oder tritt mit einem #Code deiner Freunde bei!</div>
        </div>
      `
      : state.rooms.map(renderGroupCardHtml).join('');

    content = `
      <div class="row-between">
        <div>
          <h2 style="margin:0;font-size:1.4rem;font-weight:800">Deine Gruppen</h2>
          <div class="muted">Alle Freundesgruppen mit Bingo &amp; Wetten</div>
        </div>
        <span class="code-chip">${state.rooms.length} aktiv</span>
      </div>
      <div class="quick-grid">
        <button class="btn btn-primary" id="btn-new-group">➕ Neue Gruppe</button>
        <button class="btn btn-soft" id="btn-open-join-modal"># Code eingeben</button>
      </div>
      <div class="stack-md">${groupsHtml}</div>
    `;
  }

  return `
    ${renderInstallBanner()}
    <div class="user-header">
      <button id="btn-edit-nick-header" style="display:flex;align-items:center;gap:12px;text-align:left;min-width:0;flex:1">
        <div class="user-avatar">${esc(initialChar)}</div>
        <div style="min-width:0">
          <div style="font-weight:800;font-size:1.02rem;display:flex;align-items:center;gap:6px">
            <span>${esc(displayName)}</span>
            <span style="color:var(--blue);font-size:0.85rem">✏️</span>
          </div>
          <div class="muted" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(state.user?.email || 'PartyBingo & Bet')}</div>
        </div>
      </button>
      <button class="icon-btn" id="btn-sign-out" title="Abmelden">🚪</button>
    </div>
    <div class="page-body">${content}</div>
    <nav class="floating-nav-wrap">
      <div class="floating-nav">
        <button class="nav-item ${state.lobbyTab === 'overview' ? 'active accent-blue' : ''}" data-lobby-tab="overview">
          <span class="nav-ic">📊</span><span>Übersicht</span>
        </button>
        <button class="nav-item ${state.lobbyTab === 'games' ? 'active accent-mint' : ''}" data-lobby-tab="games">
          <span class="nav-ic">🎮</span><span>Spiele</span>
        </button>
        <button class="nav-item ${state.lobbyTab === 'groups' ? 'active accent-orange' : ''}" data-lobby-tab="groups">
          <span class="nav-ic">👥</span><span>Gruppen</span>
        </button>
      </div>
    </nav>
  `;
}

function renderRoomScreen() {
  const room = state.activeRoom;
  if (!room) {
    return `<div class="boot-screen"><div class="boot-sub">Lade Gruppe…</div></div>`;
  }

  const myCoins = getMyCoins();
  const roundNum = Math.max(1, Number(room.roundNumber || 1));
  const playerCount = Math.max(state.members.length, state.bingoCards.length, 1);

  const winners = state.bingoCards
    .filter((c) => c.hasBingo && Number(c.bingoLineCount || 0) > 0)
    .sort((a, b) => Number(b.bingoLineCount || 0) - Number(a.bingoLineCount || 0));

  const winnersStrip = winners.length > 0 ? `
    <div class="bingo-strip">
      <span class="bingo-strip-label">🏆 BINGO:</span>
      ${winners.map((w) => {
        const label = w.userId === state.user?.uid ? 'Du' : (w.userName || 'Freund');
        return `<button class="winner-chip" data-inspect-winner="${esc(w.userId)}">${esc(label)} (${w.bingoLineCount}×) 👁️</button>`;
      }).join('')}
    </div>
  ` : '';

  let tabHtml = '';
  if (state.roomTab === 'overview') {
    const myCard = state.bingoCards.find((c) => c.userId === state.user?.uid);
    const n = inferGridSize(myCard || room);
    const totalCells = n * n;
    const filledCount = (myCard?.cells || []).filter((c) => (c.text || '').trim()).length;
    const checkedCount = (myCard?.cells || []).filter((c) => c.checked).length;
    const isLocked = Boolean(myCard?.locked);
    const openBets = state.bets.filter((b) => b.status === 'open');
    const resolvedBets = state.bets.filter((b) => b.status === 'resolved');
    const totalOpenPot = openBets.reduce((sum, b) => sum + resolvedBetOptions(b).reduce((s, o) => s + Number(o.totalCoins || 0), 0), 0);
    const sortedMembers = [...state.members].sort((a, b) =>
      (Number(b.bingos || 0) - Number(a.bingos || 0)) || (Number(b.coins || 0) - Number(a.coins || 0))
    );

    tabHtml = `
      <div class="hero-card">
        <div class="row-between" style="margin-bottom:10px">
          <div>
            <div class="hero-pill" style="margin-bottom:6px">GRUPPEN-ÜBERSICHT</div>
            <h1 class="hero-title" style="margin:0">${esc(room.name)}</h1>
          </div>
          <span class="hero-pill" style="margin:0">Runde ${roundNum}</span>
        </div>
        <div class="hero-stat-grid cols-3" style="margin-top:12px">
          <div class="hero-stat-box" style="text-align:center">
            <div class="hero-stat-val">${playerCount}</div>
            <div class="hero-stat-lbl">Spieler</div>
          </div>
          <div class="hero-stat-box" style="text-align:center">
            <div class="hero-stat-val" style="color:var(--gold)">${openBets.length}</div>
            <div class="hero-stat-lbl">Offene Wetten</div>
          </div>
          <div class="hero-stat-box" style="text-align:center">
            <div class="hero-stat-val" style="color:var(--mint)">${myCoins}</div>
            <div class="hero-stat-lbl">Deine Coins</div>
          </div>
        </div>
        <div class="quick-grid">
          <button class="btn btn-sm" id="btn-ov-copy-code" style="background:rgba(0,0,0,0.3);border:1px solid rgba(255,255,255,0.22);color:#fff">📋 #${esc(room.code)}</button>
          <button class="btn btn-sm" id="btn-ov-share" style="background:rgba(0,0,0,0.3);border:1px solid rgba(255,255,255,0.22);color:#fff">📤 Einladen</button>
        </div>
      </div>

      <div class="card stack-md" style="border-color:rgba(48,209,88,0.35)">
        <div class="row-between">
          <div>
            <strong style="font-size:1.05rem">🎯 Bingo</strong>
            <div class="muted">${n}×${n} Board • ${checkedCount}/${totalCells} abgehakt • ${(room.customPool || []).length} Pool-Ideen</div>
          </div>
          <span class="code-chip" style="background:${isLocked ? 'var(--mint-bg)' : 'var(--blue-bg)'};color:${isLocked ? 'var(--mint)' : 'var(--blue)'}">
            ${isLocked ? 'Abgegeben' : `${filledCount}/${totalCells}`}
          </span>
        </div>
        <div style="display:grid;grid-template-columns:1.3fr 0.85fr 0.85fr;gap:8px">
          <button class="btn btn-mint btn-sm" data-room-tab="bingo">▶ Bingo öffnen</button>
          <button class="btn btn-soft-gold btn-sm" data-open-reveal>Reveal</button>
          <button class="btn btn-soft-blue btn-sm" data-open-new-round>Neu</button>
        </div>
      </div>

      <div class="card stack-md" style="border-color:rgba(10,132,255,0.35)">
        <div>
          <strong style="font-size:1.05rem">📈 Freunde-Wetten</strong>
          <div class="muted">${openBets.length} offen • ${resolvedBets.length} beendet • Pot ${totalOpenPot} Coins</div>
        </div>
        ${openBets.length === 0
          ? `<div class="muted">Noch keine offene Wette in dieser Gruppe.</div>`
          : `<div class="stack-sm">${openBets.slice(0, 2).map((b) => {
              const pot = resolvedBetOptions(b).reduce((s, o) => s + Number(o.totalCoins || 0), 0);
              return `
                <button class="card" data-room-tab="bets" style="text-align:left;background:var(--bg);padding:11px 13px;border-radius:14px">
                  <div style="font-weight:700;font-size:0.9rem">${esc(b.question)}</div>
                  <div class="muted" style="font-size:0.76rem">Pot: ${pot} Coins • ${resolvedBetOptions(b).map((o) => esc(o.label)).join(' / ')}</div>
                </button>
              `;
            }).join('')}</div>`
        }
        <div class="quick-grid">
          <button class="btn btn-primary btn-sm" data-room-tab="bets">Alle Wetten (${state.bets.length})</button>
          <button class="btn btn-soft-blue btn-sm" id="btn-ov-new-bet">➕ Neue Wette</button>
        </div>
      </div>

      <div class="card stack-sm" style="border-color:rgba(255,214,10,0.3)">
        <div class="row-between">
          <strong style="font-size:1.05rem">🏆 Spieler &amp; Rangliste</strong>
          <button style="color:var(--gold);font-weight:800;font-size:0.84rem" data-room-tab="top">Alle</button>
        </div>
        ${sortedMembers.slice(0, 5).map((m, idx) => {
          const card = state.bingoCards.find((c) => c.userId === (m.uid || m.id));
          const isMe = (m.uid || m.id) === state.user?.uid;
          return `
            <div class="row-between" style="background:var(--bg);border:1px solid var(--border);border-radius:14px;padding:10px 12px">
              <div style="display:flex;align-items:center;gap:8px;min-width:0">
                <strong style="color:${idx === 0 ? 'var(--gold)' : 'var(--text-sec)'}">#${idx + 1}</strong>
                <strong style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(m.name || 'Spieler')}${isMe ? ' (Du)' : ''}</strong>
                ${card?.locked ? '<span title="Abgegeben">🔒</span>' : ''}
              </div>
              <div style="display:flex;align-items:center;gap:8px;white-space:nowrap;font-size:0.82rem">
                ${Number(m.bingos || 0) > 0 ? `<span style="color:var(--mint);font-weight:800">${m.bingos}× Bingo</span>` : ''}
                <strong style="color:var(--gold)">${Number(m.coins || 0)} 🪙</strong>
              </div>
            </div>
          `;
        }).join('')}
      </div>
    `;
  } else if (state.roomTab === 'bingo') {
    const myCard = state.bingoCards.find((c) => c.userId === state.user?.uid);
    const n = inferGridSize(myCard);
    const cells = myCard?.cells || [];
    const filledCount = cells.filter((c) => (c.text || '').trim()).length;
    const isLocked = Boolean(myCard?.locked);
    if (isLocked && state.editMode) state.editMode = false;
    const winSet = myCard ? winningCellIndices(myCard) : new Set();
    const checkedCount = cells.filter((c) => c.checked).length;
    const isFullHouse = myCard && checkedCount >= n * n && cells.every((c) => (c.text || '').trim());

    const bannerHtml = myCard?.hasBingo ? `
      <div class="bingo-banner">
        <div class="bingo-banner-title">
          ${isFullHouse ? '👑 FULL HOUSE! Unglaublich!' : `🎉 ${myCard.bingoLineCount}× BINGO geschafft!`}
        </div>
        <div class="bingo-banner-sub">
          ${isFullHouse ? 'Alle Felder abgehakt! Deckt jetzt alle Boards auf oder startet die nächste Runde.' : 'Spiel einfach weiter für Doppel-Bingo oder Full House (+100 Coins pro neue Reihe)!'}
        </div>
        <div class="action-pill-row">
          <button class="btn btn-soft-gold btn-sm" data-open-reveal>👁️ Reveal</button>
          <button class="btn btn-primary btn-sm" data-open-new-round>🔁 Neue Runde</button>
        </div>
      </div>
    ` : '';

    const gridHtml = cells.slice(0, n * n).map((cell, idx) => {
      const isEmpty = !(cell.text || '').trim();
      const cls = isEmpty ? 'empty' : winSet.has(idx) ? 'winning' : cell.checked ? 'checked' : '';
      return `
        <button class="bingo-cell ${cls}" data-cell-idx="${idx}">
          ${cell.checked && !isEmpty ? '<span class="bingo-cell-check">✓</span>' : ''}
          <div class="bingo-cell-text">${isEmpty ? (isLocked ? '—' : '+ Tippen') : esc(cell.text)}</div>
        </button>
      `;
    }).join('');

    const lockOrEditHeaderHtml = isLocked
      ? ''
      : `
        ${state.editMode ? `
          <button class="btn btn-soft-blue btn-block" id="btn-exit-edit-back" style="justify-content:flex-start">
            ← Zurück zum Spielen
          </button>
        ` : ''}
        <div class="card stack-sm" style="padding:12px">
          <div class="row-between">
            <strong style="font-size:0.86rem">📐 Felder-Größe</strong>
            <span class="code-chip" style="background:var(--mint-bg);color:var(--mint)">${n * n} Felder</span>
          </div>
          <div class="size-picker-grid">
            ${[2, 3, 4, 5].map((sz) => `
              <button class="size-pill ${n === sz ? 'active' : ''}" data-resize-grid="${sz}">
                ${sz}×${sz}<small>${sz * sz} Felder</small>
              </button>
            `).join('')}
          </div>
        </div>
        <button class="btn btn-mint btn-block" id="btn-open-lock-board" ${filledCount === 0 ? 'disabled style="opacity:0.45"' : ''}>
          Abgeben
        </button>
      `;

    tabHtml = `
      ${bannerHtml}
      ${lockOrEditHeaderHtml}
      <div class="action-pill-row">
        <button class="btn btn-soft-gold btn-sm" data-open-reveal>👁️ ${room.boardsRevealed ? 'Boards ansehen' : 'Reveal'}</button>
        <button class="btn btn-soft-blue btn-sm" data-open-new-round>🔁 Neue Runde</button>
      </div>
      <div class="card stack-md">
        <div class="row-between">
          <div>
            <strong>Dein ${n}×${n} Bingo-Board</strong>
            <div class="muted">${isLocked ? 'Tippe zum Abhaken • +100 Coins pro Reihe' : (state.editMode ? 'Bearbeitungsmodus: Tippe ein Feld zum Ändern' : 'Tippe zum Abhaken • +100 Coins pro Reihe')}</div>
          </div>
          ${isLocked ? '' : `
            <button class="btn ${state.editMode ? 'btn-soft-blue' : 'btn-soft'} btn-sm" id="btn-toggle-edit">
              ${state.editMode ? '← Zurück' : '✏️ Ändern'}
            </button>
          `}
        </div>
        <div class="bingo-grid grid-${n}" style="grid-template-columns:repeat(${n},1fr)">
          ${gridHtml}
        </div>
        ${isLocked ? '' : `<button class="btn btn-soft-mint btn-sm btn-block" id="btn-open-autofit">✨ Alle Felder neu füllen (2×2–5×5)</button>`}
      </div>
    `;
  } else if (state.roomTab === 'bets') {
    const lowCoinsBanner = myCoins < 100 ? `
      <div class="card row-between" style="border-color:rgba(255,214,10,0.45);background:var(--gold-bg)">
        <div>
          <strong style="color:var(--gold)">Coins knapp!</strong>
          <div class="muted">Hol dir kostenlos +500 Spiel-Coins.</div>
        </div>
        <button class="btn btn-gold btn-sm" id="btn-quick-refill">+500 🪙</button>
      </div>
    ` : '';

    const betsHtml = state.bets.length === 0
      ? `
        <div class="empty-state">
          <div style="font-size:2rem;margin-bottom:8px">📈</div>
          <strong>Noch keine Wetten offen</strong>
          <div class="muted" style="margin-top:6px">Erstelle die erste Freunde-Wette für "${esc(room.name)}"!</div>
        </div>
      `
      : state.bets.map((bet) => {
          const opts = resolvedBetOptions(bet);
          const totalPool = opts.reduce((acc, o) => acc + Number(o.totalCoins || 0), 0);
          const wagers = state.wagersByBet[bet.id] || [];
          const isOpen = bet.status === 'open';
          const optsHtml = opts.map((o) => {
            const pct = totalPool > 0 ? Math.round((Number(o.totalCoins || 0) / totalPool) * 100) : Math.round(100 / opts.length);
            const isWin = !isOpen && bet.outcome === o.id;
            return `
              <button class="option-btn ${isWin ? 'winner' : ''}" ${isOpen ? `data-bet-id="${esc(bet.id)}" data-opt-id="${esc(o.id)}" data-opt-label="${esc(o.label)}"` : 'disabled'}>
                <div class="option-top">
                  <span>${isWin ? '🏆 ' : ''}${esc(o.label)}</span>
                  <span style="color:${isWin ? 'var(--mint)' : 'var(--blue)'}">${pct}% • ${Number(o.totalCoins || 0)} 🪙</span>
                </div>
                <div class="option-bar-track"><div class="option-bar-fill" style="width:${pct}%"></div></div>
              </button>
            `;
          }).join('');

          const picksHtml = wagers.length > 0 ? `
            <div class="friend-picks">
              ${wagers.map((w) => `
                <span class="pick-pill"><strong>${esc(w.userName || 'Freund')}</strong>: ${esc(w.optionLabel || w.option)} (${w.amount} 🪙)</span>
              `).join('')}
            </div>
          ` : '';

          return `
            <div class="bet-card">
              <div class="bet-header">
                <div class="bet-question">${esc(bet.question)}</div>
                <span class="bet-badge ${isOpen ? 'badge-open' : 'badge-resolved'}">${isOpen ? 'Offen' : 'Beendet'}</span>
              </div>
              <div class="muted">Pool: ${totalPool} Coins • Von ${esc(bet.createdByName || 'Freund')}</div>
              <div class="stack-sm">${optsHtml}</div>
              ${picksHtml}
              ${isOpen ? `
                <div class="row-between">
                  <span class="muted">Tippe eine Option zum Setzen</span>
                  <button class="btn btn-soft-mint btn-sm" data-open-resolve="${esc(bet.id)}">⚖️ Auflösen</button>
                </div>
              ` : ''}
            </div>
          `;
        }).join('');

    tabHtml = `
      ${lowCoinsBanner}
      <button class="btn btn-primary btn-block" id="btn-open-create-bet">➕ Neue Wette erstellen</button>
      <div class="stack-md">${betsHtml}</div>
    `;
  } else {
    const sorted = [...state.members].sort((a, b) =>
      (Number(b.coins || 0) - Number(a.coins || 0)) || (Number(b.bingos || 0) - Number(a.bingos || 0))
    );
    tabHtml = `
      <div class="section-header">
        <span class="section-title">Rangliste • Runde ${roundNum}</span>
      </div>
      <div class="stack-sm">
        ${sorted.map((m, idx) => {
          const rankCls = idx === 0 ? 'top1' : idx === 1 ? 'top2' : idx === 2 ? 'top3' : '';
          const card = state.bingoCards.find((c) => c.userId === (m.uid || m.id));
          const bingos = Math.max(Number(m.bingos || 0), Number(card?.bingoLineCount || 0));
          return `
            <div class="leader-row">
              <div class="leader-rank ${rankCls}">${idx + 1}</div>
              <div style="flex:1;min-width:0">
                <strong>${esc(m.name || 'Spieler')}${(m.uid || m.id) === state.user?.uid ? ' (Du)' : ''}</strong>
                <div class="muted">${bingos}× Bingo • ${Number(m.wins || 0)} Wett-Siege</div>
              </div>
              <div class="coin-pill">🪙 ${Number(m.coins || 0)}</div>
            </div>
          `;
        }).join('')}
      </div>
    `;
  }

  return `
    <header class="topbar">
      <div class="topbar-left">
        <button class="icon-btn" id="btn-back-lobby" aria-label="Zurück">←</button>
        <div style="min-width:0;flex:1">
          <div class="topbar-title" id="btn-title-settings">${esc(room.name)}</div>
          <div class="topbar-sub">
            <button class="code-chip" id="btn-copy-code">#${esc(room.code)} 📋</button>
            <span>Runde ${roundNum} • ${playerCount} Spieler</span>
          </div>
        </div>
      </div>
      <button class="coin-pill" id="btn-open-settings">🪙 ${myCoins}</button>
      <button class="icon-btn" id="btn-open-settings-gear" aria-label="Einstellungen">⚙️</button>
    </header>
    ${winnersStrip}
    <div class="page-body">${tabHtml}</div>
    <nav class="floating-nav-wrap">
      <div class="floating-nav">
        <button class="nav-item ${state.roomTab === 'overview' ? 'active accent-blue' : ''}" data-room-tab="overview">
          <span class="nav-ic">📊</span><span>Übersicht</span>
        </button>
        <button class="nav-item ${state.roomTab === 'bingo' ? 'active accent-mint' : ''}" data-room-tab="bingo">
          <span class="nav-ic">🎯</span><span>Bingo</span>
        </button>
        <button class="nav-item ${state.roomTab === 'bets' ? 'active accent-orange' : ''}" data-room-tab="bets">
          <span class="nav-ic">📈</span><span>Wetten</span>
        </button>
        <button class="nav-item ${state.roomTab === 'top' ? 'active accent-gold' : ''}" data-room-tab="top">
          <span class="nav-ic">🏆</span><span>Top</span>
        </button>
      </div>
    </nav>
  `;
}

function render() {
  const root = document.getElementById('app');
  if (!root) return;

  if (!state.authReady) return;

  if (!state.user) {
    root.innerHTML = renderAuthScreen();
  } else if (state.screen === 'room') {
    root.innerHTML = renderRoomScreen();
  } else {
    root.innerHTML = renderLobbyScreen();
  }

  bindScreenEvents();
  if (state.modal) renderModal();
}

function bindScreenEvents() {
  document.getElementById('dismiss-install')?.addEventListener('click', () => {
    state.installBannerDismissed = true;
    localStorage.setItem('pb_install_dismissed', '1');
    render();
  });

  document.getElementById('btn-trigger-pwa-install')?.addEventListener('click', async () => {
    const promptEvent = state.deferredInstallPrompt;
    if (!promptEvent) return;
    promptEvent.prompt();
    const { outcome } = await promptEvent.userChoice.catch(() => ({ outcome: 'dismissed' }));
    if (outcome === 'accepted') {
      showToast('PartyBingo & Bet wird auf deinem Homescreen installiert!', 'mint');
    }
    state.deferredInstallPrompt = null;
    render();
  });

  document.getElementById('btn-google-signin')?.addEventListener('click', handleGoogleSignIn);

  document.getElementById('btn-mode-login')?.addEventListener('click', () => {
    state.emailAuthMode = 'login';
    render();
  });
  document.getElementById('btn-mode-register')?.addEventListener('click', () => {
    state.emailAuthMode = 'register';
    render();
  });
  document.getElementById('email-auth-form')?.addEventListener('submit', (e) => {
    e.preventDefault();
    const email = document.getElementById('auth-email')?.value || '';
    const password = document.getElementById('auth-password')?.value || '';
    const name = document.getElementById('auth-name')?.value || '';
    handleEmailAuth(email, password, name, state.emailAuthMode === 'register');
  });

  // Lobby events
  document.querySelectorAll('[data-lobby-tab]').forEach((b) => {
    b.addEventListener('click', () => {
      state.lobbyTab = b.dataset.lobbyTab;
      render();
    });
  });
  document.getElementById('btn-edit-nick-header')?.addEventListener('click', () => openModal({ type: 'editNick' }));
  document.getElementById('btn-new-group')?.addEventListener('click', () => openModal({ type: 'createGroup', mode: 'group', gridSize: 3 }));
  document.getElementById('btn-new-group-empty')?.addEventListener('click', () => openModal({ type: 'createGroup', mode: 'group', gridSize: 3 }));
  document.getElementById('btn-hero-bingo')?.addEventListener('click', () => openModal({ type: 'createGroup', mode: 'bingo', gridSize: 3 }));
  document.getElementById('btn-games-bingo')?.addEventListener('click', () => openModal({ type: 'createGroup', mode: 'bingo', gridSize: 3 }));
  document.getElementById('btn-hero-bets')?.addEventListener('click', () => {
    if (state.rooms.length > 0) {
      openRoom(state.rooms[0].id, 'bets');
      setTimeout(() => openModal({ type: 'createBet' }), 150);
    } else {
      openModal({ type: 'createGroup', mode: 'group', gridSize: 3 });
    }
  });
  document.getElementById('btn-games-bets')?.addEventListener('click', () => {
    if (state.rooms.length > 0) {
      openRoom(state.rooms[0].id, 'bets');
      setTimeout(() => openModal({ type: 'createBet' }), 150);
    } else {
      openModal({ type: 'createGroup', mode: 'group', gridSize: 3 });
    }
  });
  document.getElementById('btn-open-join-modal')?.addEventListener('click', () => openModal({ type: 'joinCode' }));
  document.getElementById('btn-sign-out')?.addEventListener('click', () => signOut(auth));

  document.querySelectorAll('[data-remove-saved-bingo]').forEach((b) => {
    b.addEventListener('click', () => removeUserBingoIdea(b.dataset.removeSavedBingo));
  });
  document.querySelectorAll('[data-remove-saved-bet]').forEach((b) => {
    b.addEventListener('click', () => removeUserBetQuestion(b.dataset.removeSavedBet));
  });

  document.querySelectorAll('[data-open-room]').forEach((b) => {
    b.addEventListener('click', () => openRoom(b.dataset.openRoom, b.dataset.openTab || 'overview'));
  });
  document.querySelectorAll('[data-share-room]').forEach((b) => {
    b.addEventListener('click', () => {
      const r = state.rooms.find((x) => x.id === b.dataset.shareRoom);
      if (r) shareGroupInvite(r);
    });
  });
  document.querySelectorAll('[data-rename-room]').forEach((b) => {
    b.addEventListener('click', async () => {
      const r = state.rooms.find((x) => x.id === b.dataset.renameRoom);
      if (!r) return;
      const next = prompt('Neuer Gruppenname:', r.name);
      if (next && next.trim()) await renameRoom(r.id, next);
    });
  });
  document.querySelectorAll('[data-delete-room]').forEach((b) => {
    b.addEventListener('click', async () => {
      const r = state.rooms.find((x) => x.id === b.dataset.deleteRoom);
      if (!r) return;
      if (confirm(`Gruppe "${r.name}" wirklich löschen/verlassen?`)) {
        await deleteOrLeaveRoom(r);
      }
    });
  });

  // Room events
  document.getElementById('btn-back-lobby')?.addEventListener('click', leaveToLobby);
  document.getElementById('btn-copy-code')?.addEventListener('click', () => {
    if (!state.activeRoom) return;
    navigator.clipboard?.writeText(state.activeRoom.code).catch(() => {});
    showToast(`Code #${state.activeRoom.code} kopiert!`, 'mint');
  });
  document.getElementById('btn-ov-copy-code')?.addEventListener('click', () => {
    if (!state.activeRoom) return;
    navigator.clipboard?.writeText(state.activeRoom.code).catch(() => {});
    showToast(`Code #${state.activeRoom.code} kopiert!`, 'mint');
  });
  document.getElementById('btn-ov-share')?.addEventListener('click', () => {
    if (state.activeRoom) shareGroupInvite(state.activeRoom);
  });
  document.getElementById('btn-ov-new-bet')?.addEventListener('click', () => {
    state.roomTab = 'bets';
    render();
    openModal({ type: 'createBet' });
  });
  ['btn-open-settings', 'btn-open-settings-gear', 'btn-title-settings'].forEach((id) => {
    document.getElementById(id)?.addEventListener('click', () => openModal({ type: 'roomSettings' }));
  });

  document.querySelectorAll('[data-room-tab]').forEach((b) => {
    b.addEventListener('click', () => {
      state.roomTab = b.dataset.roomTab;
      render();
    });
  });

  document.querySelectorAll('[data-resize-grid]').forEach((b) => {
    b.addEventListener('click', () => {
      resizeBingoBoard(Number(b.dataset.resizeGrid));
    });
  });

  document.querySelectorAll('[data-inspect-winner]').forEach((b) => {
    b.addEventListener('click', () => openModal({ type: 'verifyBingo', userId: b.dataset.inspectWinner }));
  });

  document.querySelectorAll('[data-open-reveal]').forEach((b) => {
    b.addEventListener('click', () => {
      if (state.activeRoom?.boardsRevealed) {
        openModal({ type: 'groupReveal' });
      } else {
        openModal({ type: 'confirmReveal' });
      }
    });
  });

  document.querySelectorAll('[data-open-new-round]').forEach((b) => {
    b.addEventListener('click', () => openModal({ type: 'newRound', pendingMode: null }));
  });

  document.getElementById('btn-toggle-edit')?.addEventListener('click', () => {
    state.editMode = !state.editMode;
    render();
  });

  document.getElementById('btn-exit-edit-back')?.addEventListener('click', () => {
    state.editMode = false;
    render();
  });

  document.getElementById('btn-open-lock-board')?.addEventListener('click', () => {
    openModal({ type: 'confirmLockBoard' });
  });

  document.getElementById('btn-open-autofit')?.addEventListener('click', () => openModal({ type: 'bulkAutoFit' }));

  document.querySelectorAll('[data-cell-idx]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const idx = Number(btn.dataset.cellIdx);
      const myCard = state.bingoCards.find((c) => c.userId === state.user?.uid);
      const cell = myCard?.cells?.[idx];
      if (!cell) return;
      const isLocked = Boolean(myCard?.locked);
      if (!isLocked && (state.editMode || !(cell.text || '').trim())) {
        openModal({ type: 'editCell', cellIndex: idx, text: cell.text || '' });
      } else if ((cell.text || '').trim()) {
        toggleBingoCell(idx);
      }
    });
  });

  document.getElementById('btn-open-create-bet')?.addEventListener('click', () => openModal({ type: 'createBet' }));
  document.getElementById('btn-quick-refill')?.addEventListener('click', refillMyCoins);

  document.querySelectorAll('[data-bet-id]').forEach((btn) => {
    btn.addEventListener('click', () => {
      openModal({
        type: 'placeWager',
        betId: btn.dataset.betId,
        optionId: btn.dataset.optId,
        optionLabel: btn.dataset.optLabel
      });
    });
  });

  document.querySelectorAll('[data-open-resolve]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const bet = state.bets.find((b) => b.id === btn.dataset.openResolve);
      if (bet) openModal({ type: 'resolveBet', bet });
    });
  });
}

// ---------- Boot ----------
window.addEventListener('beforeinstallprompt', (e) => {
  e.preventDefault();
  state.deferredInstallPrompt = e;
  render();
});

window.addEventListener('appinstalled', () => {
  state.deferredInstallPrompt = null;
  render();
});

getRedirectResult(auth).catch((err) => {
  if (err?.code === 'auth/unauthorized-domain') {
    showToast(`Domain "${location.hostname}" in Firebase Auth freischalten.`, 'red');
  }
});

onAuthStateChanged(auth, (user) => {
  state.authReady = true;
  state.user = user;
  if (user) {
    subscribeUserRooms(user.uid);
    subscribeUserSavedIdeas(user.uid);
  } else {
    if (state.unsubRooms) state.unsubRooms();
    if (state.unsubSavedIdeas) state.unsubSavedIdeas();
    clearRoomListeners();
    state.rooms = [];
    state.savedBingoItems = [];
    state.savedBetQuestions = [];
    state.screen = 'lobby';
  }
  render();
});
