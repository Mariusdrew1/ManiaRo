/* ═══════════════════════════════════════════════════════
   PULSE env — native bridge client, helpers, demo fallback
   ═══════════════════════════════════════════════════════ */
'use strict';

const PULSE = { version: '1.0.0', booted: false };

/* ---------- tiny DOM helpers ---------- */

const $ = (sel, root) => (root || document).querySelector(sel);
const $$ = (sel, root) => Array.from((root || document).querySelectorAll(sel));

function h(tag, attrs) {
  const el = document.createElement(tag);
  if (attrs) {
    for (const k in attrs) {
      const v = attrs[k];
      if (v == null) continue;
      if (k === 'class') el.className = v;
      else if (k === 'text') el.textContent = v;
      else if (k === 'html') el.innerHTML = v;
      else if (k === 'style') el.style.cssText = v;
      else if (k.slice(0, 2) === 'on') el.addEventListener(k.slice(2), v);
      else el.setAttribute(k, v);
    }
  }
  for (let i = 2; i < arguments.length; i++) {
    const c = arguments[i];
    if (c == null || c === false) continue;
    if (Array.isArray(c)) c.forEach(x => x && el.appendChild(typeof x === 'string' ? document.createTextNode(x) : x));
    else el.appendChild(typeof c === 'string' ? document.createTextNode(c) : c);
  }
  return el;
}

function esc(s) {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}

/* ---------- icons ---------- */

const ICONS = {
  play: 'M8 5v14l11-7z',
  pause: 'M6 5h4v14H6zM14 5h4v14h-4z',
  next: 'M6 5l9 7-9 7V5zm11 0h2v14h-2z',
  prev: 'M18 5l-9 7 9 7V5zM5 5h2v14H5z',
  shuffle: 'M17 3l4 4-4 4V8.5h-1.6c-1.4 0-2.3.6-3.3 1.9l-.9 1.2-1.2-1.6.8-1C12.1 6.8 13.6 6 15.4 6H17V3zM3 7h3.5c1.5 0 2.7.6 3.7 1.8l5 6.3c.8 1 1.5 1.4 2.8 1.4V14l4 4-4 4v-2.5h-1.6c-2 0-3.3-.8-4.4-2.2l-4.9-6.2C6 10.3 5.4 9.9 4.4 9.9H3V7zm14 9.5h-.9c.3-.2.6-.4.9-.7v.7z',
  repeat: 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z',
  repeat1: 'M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4zm-5-4h1.5V8H10l.5-.8 1.3.9-2 3 .7.4 2.3-3.4L11 7l-1 .7V13z',
  close: 'M6 5l6 6 6-6 1.5 1.5L13.5 12l6 6L18 19.5l-6-6-6 6L4.5 18l6-6-6-6z',
  x: 'M5.5 4l6.5 6.5L18.5 4 20 5.5 13.5 12l6.5 6.5-1.5 1.5-6.5-6.5-6.5 6.5L4 18.5 10.5 12 4 5.5z',
  back: 'M15.5 4l-8 8 8 8 1.5-1.5L10.5 12l6.5-6.5z',
  film: 'M4 4h16a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zm1 2v2h2V6H5zm12 0v2h2V6h-2zM5 10v2h2v-2H5zm12 0v2h2v-2h-2zM5 14v2h2v-2H5zm12 0v2h2v-2h-2zM9 6v6h6V6H9zm0 8v4h6v-4H9z',
  music: 'M12 3v10.55A4 4 0 1 0 14 17V7h4V3h-6z',
  book: 'M6 3h13v16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zm0 2v14h11V5H6zm2 3h7v2H8V8zm0 4h7v2H8v-2z',
  download: 'M12 3v10.6l3.3-3.3 1.4 1.4L12 17.4l-4.7-4.7 1.4-1.4L12 13.6V3zM5 19h14v2H5z',
  trash: 'M9 3h6l1 2h4v2H4V5h4l1-2zM6 9h12l-1 12H7L6 9z',
  gear: 'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm0 2a2 2 0 1 1 0 4 2 2 0 0 1 0-4zm-2-8h4l.5 2.4 2 .8 2-1.4 2.8 2.8-1.4 2 .8 2 2.4.5v4l-2.4.5-.8 2 1.4 2-2.8 2.8-2-1.4-2 .8-.5 2.4h-4l-.5-2.4-2-.8-2 1.4-2.8-2.8 1.4-2-.8-2L2 14v-4l2.4-.5.8-2-1.4-2 2.8-2.8 2 1.4 2-.8.5-2.4z',
  search: 'M10.5 3a7.5 7.5 0 1 0 4.55 13.46l4.24 4.25 1.42-1.42-4.25-4.24A7.5 7.5 0 0 0 10.5 3zm0 2a5.5 5.5 0 1 1 0 11 5.5 5.5 0 0 1 0-11z',
  folder: 'M4 5h5l2 2h9a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
  clock: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 2a7 7 0 1 1 0 14 7 7 0 0 1 0-14zm-1 3v6l4.5 2.6.8-1.3-3.8-2.2V8h-1.5z',
  wave: 'M3 10h2.6v4H3zM7.2 7h2.6v10H7.2zM11.4 3.5h2.6v17h-2.6zM15.6 8h2.6v8h-2.6zM19.8 10.5h2.4v3h-2.4z',
  star: 'M12 2l2.9 6.3 6.9.8-5.1 4.7 1.4 6.8L12 17l-6.1 3.6 1.4-6.8L2.2 9.1l6.9-.8z',
  wifi: 'M12 18.5a1.75 1.75 0 1 1 0 3.5 1.75 1.75 0 0 1 0-3.5zM7.8 15.1l1.5 1.4a4 4 0 0 1 5.4 0l1.5-1.4a6 6 0 0 0-8.4 0zM4.6 11.7l1.5 1.4a8.5 8.5 0 0 1 11.8 0l1.5-1.4a10.5 10.5 0 0 0-14.8 0zM1.4 8.3l1.5 1.4a13 13 0 0 1 18.2 0l1.5-1.4a15 15 0 0 0-21.2 0z',
  doc: 'M6 2h9l5 5v15H6V2zm8 1.5V8h4.5L14 3.5zM8 12h8v2H8v-2zm0 4h8v2H8v-2z',
  video: 'M4 6h11a1 1 0 0 1 1 1v3.5l4-3v9l-4-3V17a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z',
  refresh: 'M12 4a8 8 0 0 1 7.4 5H17l4 4.5L24.5 9H21A10 10 0 0 0 3.5 6.5l1.6 1.2A8 8 0 0 1 12 4zM2 12a10 10 0 0 0 18.5 5.5l-1.6-1.2A8 8 0 0 1 4 12H2z',
  open: 'M14 3h7v7h-2V6.4l-9.3 9.3-1.4-1.4L17.6 5H14V3zM5 5h5v2H6v11h11v-4h2v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z',
  plus: 'M11 4h2v7h7v2h-7v7h-2v-7H4v-2h7z',
  check: 'M9.5 17.5L4 12l1.5-1.5 4 4 9-9L20 7z',
  list: 'M4 6h2v2H4V6zm4 0h12v2H8V6zM4 11h2v2H4v-2zm4 0h12v2H8v-2zM4 16h2v2H4v-2zm4 0h12v2H8v-2z',
  sun: 'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm0 2a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM11 2h2v3h-2V2zm0 17h2v3h-2v-3zM2 11h3v2H2v-2zm17 0h3v2h-3v-2zM4.2 5.6l1.4-1.4 2.1 2.1-1.4 1.4-2.1-2.1zm12.1 12.1l1.4-1.4 2.1 2.1-1.4 1.4-2.1-2.1zM4.2 18.4l2.1-2.1 1.4 1.4-2.1 2.1-1.4-1.4zM16.3 6.3l2.1-2.1 1.4 1.4-2.1 2.1-1.4-1.4z'
};

function icon(name, size) {
  const s = size || 24;
  return '<svg viewBox="0 0 24 24" width="' + s + '" height="' + s + '" fill="currentColor"><path d="' + (ICONS[name] || ICONS.wave) + '"/></svg>';
}

/* ---------- formatting ---------- */

function fmtTime(sec) {
  sec = Math.max(0, Math.floor(sec || 0));
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return m + ':' + (s < 10 ? '0' : '') + s;
}

function fmtMs(ms) { return fmtTime((ms || 0) / 1000); }

function fmtDur(sec) {
  sec = Math.floor(sec || 0);
  if (sec >= 3600) return Math.floor(sec / 3600) + 'h ' + Math.floor((sec % 3600) / 60) + 'm';
  if (sec >= 60) return Math.floor(sec / 60) + 'm';
  return sec + 's';
}

function fmtBytes(b) {
  b = b || 0;
  const u = ['B', 'KB', 'MB', 'GB', 'TB'];
  let i = 0;
  while (b >= 1024 && i < u.length - 1) { b /= 1024; i++; }
  return (b >= 100 || i === 0 ? Math.round(b) : b.toFixed(1)) + ' ' + u[i];
}

function hue(str) {
  let x = 0;
  const s = String(str || 'x');
  for (let i = 0; i < s.length; i++) x = (x * 31 + s.charCodeAt(i)) % 360;
  return x;
}

function artGradient(seed) {
  const a = hue(seed);
  const b = (a + 60) % 360;
  return 'linear-gradient(135deg, hsl(' + a + ',62%,34%), hsl(' + b + ',72%,22%))';
}

function debounce(fn, ms) {
  let t = 0;
  return function () {
    const a = arguments;
    clearTimeout(t);
    t = setTimeout(() => fn.apply(null, a), ms);
  };
}

/* ---------- native bridge ---------- */

const Native = {
  ok: typeof window.PulseNative === 'object' && window.PulseNative !== null,
  call(method) {
    if (!this.ok) return null;
    try {
      const args = Array.prototype.slice.call(arguments, 1);
      return window.PulseNative[method].apply(window.PulseNative, args);
    } catch (e) {
      console.warn('[bridge]', method, e);
      return null;
    }
  },
  json(method) {
    const raw = this.call.apply(this, arguments);
    if (raw == null) return null;
    try { return JSON.parse(raw); } catch (e) { return null; }
  }
};

window.__pulseEvent = function (name, payload) {
  document.dispatchEvent(new CustomEvent('pulse:' + name, { detail: payload }));
};

function on(name, fn) {
  document.addEventListener('pulse:' + name, e => fn(e.detail));
}

/* ---------- state ---------- */

const S = {
  music: [],
  videos: [],
  books: [],
  homeShelves: null,
  player: { playing: false, queue: [], index: -1 },
  downloads: [],
  settings: {},
  videoProgress: JSON.parse(localStorage.getItem('pulse.vprog') || '{}'),
  readerProgress: JSON.parse(localStorage.getItem('pulse.rprog') || '{}'),
  recent: JSON.parse(localStorage.getItem('pulse.recent') || '[]')
};

function saveLS(key, val) {
  try { localStorage.setItem(key, JSON.stringify(val)); } catch (e) { }
}

/* ---------- demo data (browser preview only) ---------- */

const DEMO = {
  music: [
    { id: 'd1', uri: '', title: 'Aurora Nights', artist: 'Nova Drift', album: 'Neon Skyline', albumId: '1', duration: 214000 },
    { id: 'd2', uri: '', title: 'Midnight Pulse', artist: 'Voltage Kids', album: 'Static Dreams', albumId: '2', duration: 187000 },
    { id: 'd3', uri: '', title: 'Gravity Well', artist: 'Event Horizon', album: 'Singularity', albumId: '3', duration: 253000 }
  ],
  videos: [
    { id: 'dv1', uri: '', title: 'Night of the Living Dead', duration: 5742000, category: 'movies', bucket: 'PULSE' },
    { id: 'dv2', uri: '', title: 'Plan 9 from Outer Space', duration: 4740000, category: 'movies', bucket: 'PULSE' }
  ],
  books: [
    { id: 'db1', path: '', title: 'Dracula', type: 'epub', pages: 412 },
    { id: 'db2', path: '', title: 'Sherlock Holmes', type: 'cbz', pages: 168 }
  ],
  shelves: {
    shelves: [
      { id: 'ia-featured', title: 'Filme clasice', provider: 'ia', kind: 'movies', items: [
        { id: 'night_of_the_living_dead', provider: 'ia', title: 'Night of the Living Dead', year: '1968', creator: 'George A. Romero', poster: 'https://archive.org/services/img/night_of_the_living_dead' },
        { id: 'plan_9_from_outer_space', provider: 'ia', title: 'Plan 9 from Outer Space', year: '1957', creator: 'Ed Wood', poster: 'https://archive.org/services/img/plan_9_from_outer_space_1957' }
      ] },
      { id: 'ia-live', title: 'Concerte live', provider: 'ia', kind: 'music', items: [
        { id: 'gd1977', provider: 'ia', title: 'Grateful Dead — Cornell 1977', year: '1977', creator: 'Grateful Dead', poster: 'https://archive.org/services/img/gd1977-05-08.shure57.stevenson.29303.flac16' }
      ] }
    ]
  }
};

/* ---------- unified API ---------- */

const Api = {
  get isNative() { return Native.ok; },
  get isDemo() { return !Native.ok; },

  appInfo() {
    return Native.json('appInfo') || { name: 'PULSE', version: PULSE.version, platform: 'web', ytdlpReady: false };
  },

  scanMusic() {
    if (!Native.ok) { S.music = DEMO.music.slice(); return Promise.resolve(S.music); }
    return new Promise(res => {
      const r = Native.json('scanMusic');
      S.music = (r && r.items) || [];
      res(S.music);
    });
  },

  scanVideos() {
    if (!Native.ok) { S.videos = DEMO.videos.slice(); return Promise.resolve(S.videos); }
    return new Promise(res => {
      const r = Native.json('scanVideos');
      S.videos = (r && r.items) || [];
      res(S.videos);
    });
  },

  scanBooks(force) {
    if (!Native.ok) { S.books = DEMO.books.slice(); return Promise.resolve(S.books); }
    return new Promise(res => {
      const r = Native.json('scanBooks', !!force);
      S.books = (r && r.items) || [];
      S.books.forEach(b => {
        const p = S.readerProgress[b.id];
        if (p) { b.progress = p; }
      });
      res(S.books);
    });
  },

  playerLoad(tracks, startIndex) {
    if (!Native.ok) {
      S.player = { playing: true, index: startIndex || 0, queue: tracks, position: 0, duration: (tracks[0] || {}).duration || 0 };
      app.refreshPlayer();
      return;
    }
    Native.call('playerLoad', JSON.stringify(tracks), startIndex || 0);
  },

  playerCommand(cmd, arg) {
    if (!Native.ok) {
      if (cmd === 'toggle') S.player.playing = !S.player.playing;
      if (cmd === 'next') S.player.index = (S.player.index + 1) % S.player.queue.length;
      if (cmd === 'prev') S.player.index = Math.max(0, S.player.index - 1);
      app.refreshPlayer();
      return;
    }
    Native.call('playerCommand', cmd, String(arg == null ? '' : arg));
  },

  playerState() {
    if (!Native.ok) return S.player;
    const r = Native.json('playerState');
    return r && r.queue ? r : S.player;
  },

  playVideo(url, title, formats, headers) {
    if (!Native.ok) { toast('Redarea video funcționează doar în aplicația PULSE'); return; }
    Native.call('playVideo', JSON.stringify({ url, title: title || '', formats: formats || '', headers: headers || '' }));
  },

  engineHome() {
    if (!Native.ok) { S.homeShelves = DEMO.shelves; return Promise.resolve(S.homeShelves); }
    return new Promise(res => {
      const r = Native.json('engineHome');
      S.homeShelves = r || { shelves: [] };
      res(S.homeShelves);
    });
  },

  engineBrowse(provider, catalog, page) {
    if (!Native.ok) return Promise.resolve({ items: [], hasMore: false });
    return Promise.resolve(Native.json('engineBrowse', provider, catalog, page || 1) || { items: [], hasMore: false });
  },

  engineSearch(q) {
    if (!Native.ok) return Promise.resolve({ items: [] });
    return Promise.resolve(Native.json('engineSearch', q) || { items: [] });
  },

  engineDetail(provider, id) {
    if (!Native.ok) return Promise.resolve(null);
    return Promise.resolve(Native.json('engineDetail', provider, id));
  },

  engineProviders() {
    if (!Native.ok) return Promise.resolve({ items: [] });
    return Promise.resolve(Native.json('engineProviders') || { items: [] });
  },

  engineInstallProvider(json) {
    if (!Native.ok) return Promise.resolve({ ok: false, error: 'doar în aplicație' });
    return Promise.resolve(Native.json('engineInstallProvider', json) || {});
  },

  engineRemoveProvider(id) {
    if (!Native.ok) return Promise.resolve({ ok: false });
    return Promise.resolve(Native.json('engineRemoveProvider', id) || {});
  },

  ytdlpStatus() {
    if (!Native.ok) return { ready: false, version: 'demo' };
    return Native.json('ytdlpStatus') || { ready: false };
  },

  ytdlpResolve(url) {
    if (!Native.ok) return Promise.resolve({ error: 'yt-dlp rulează doar în aplicație' });
    return Promise.resolve(Native.json('ytdlpResolve', url) || { error: 'eroare' });
  },

  ytdlpSearch(q) {
    if (!Native.ok) return Promise.resolve({ items: [] });
    return Promise.resolve(Native.json('ytdlpSearch', q) || { items: [] });
  },

  ytdlpUpdate() {
    if (!Native.ok) return;
    Native.call('ytdlpUpdate');
  },

  downloadStart(url, title, kind, formatId, ext) {
    if (!Native.ok) { toast('Descărcările funcționează doar în aplicație'); return; }
    Native.call('downloadStart', JSON.stringify({ url, title, kind, formatId, ext }));
  },

  downloadList() {
    if (!Native.ok) { S.downloads = []; return Promise.resolve([]); }
    return new Promise(res => {
      const r = Native.json('downloadList');
      S.downloads = (r && r.items) || [];
      res(S.downloads);
    });
  },

  downloadCancel(id) { if (Native.ok) Native.call('downloadCancel', id); },
  downloadRemove(id, del) { if (Native.ok) Native.call('downloadRemove', id, !!del); },

  readerMeta(bookId) {
    if (!Native.ok) return Promise.resolve({ pages: 10, type: 'cbz' });
    return Promise.resolve(Native.json('readerMeta', bookId) || { error: 'negăsit' });
  },

  readerProgress(bookId, json) {
    if (Native.ok) Native.call('readerProgress', bookId, JSON.stringify(json));
    S.readerProgress[bookId] = json;
    saveLS('pulse.rprog', S.readerProgress);
  },

  epubChapter(bookId, n) {
    if (!Native.ok) return Promise.resolve({ error: 'demo' });
    return Promise.resolve(Native.json('epubChapter', bookId, n) || { error: 'eroare' });
  },

  deleteBook(bookId) {
    if (!Native.ok) return Promise.resolve({ ok: false });
    return Promise.resolve(Native.json('deleteBook', bookId) || {});
  },

  pickBook() { if (Native.ok) Native.call('pickBook'); },
  requestAllFiles() { if (Native.ok) Native.call('requestAllFiles'); },
  clearArtCache() { if (Native.ok) Native.call('clearArtCache'); },
  vibrate(ms) { if (Native.ok) Native.call('vibrate', ms || 12); },

  getSetting(key) {
    if (Native.ok) return Native.call('getSetting', key) || '';
    return localStorage.getItem('pulse.set.' + key) || '';
  },

  setSetting(key, value) {
    if (Native.ok) Native.call('setSetting', key, String(value));
    else localStorage.setItem('pulse.set.' + key, value);
  },

  rescanMedia(path) { if (Native.ok) Native.call('rescanMedia', path); }
};

/* ---------- resource URLs ---------- */

const RES = {
  albumArt(albumId) { return 'http://pulse.local/art/album/' + albumId; },
  videoThumb(id) { return 'http://pulse.local/art/video/' + id; },
  bookCover(id, w) { return 'http://pulse.local/book/' + id + '/cover?w=' + (w || 400); },
  bookPage(id, n, w) { return 'http://pulse.local/book/' + id + '/page/' + n + '?w=' + (w || 900); },
  proxy(url) { return 'http://pulse.local/proxy?u=' + encodeURIComponent(url); }
};

function imgFallback(el, seed) {
  el.style.background = artGradient(seed || Math.random());
}
