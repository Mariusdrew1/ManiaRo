/* ═══════════════════════════════════════════════════════
   PULSE app — router, boot, mini player, event wiring
   ═══════════════════════════════════════════════════════ */
'use strict';

const app = { routes: {}, current: '', hero: null, booted: false };

/* ---------- router ---------- */

app.register = function (name, mod) { app.routes[name] = mod; };

app.go = function (name, arg) {
  location.hash = '#/' + name + (arg ? '/' + encodeURIComponent(arg) : '');
};

app.parse = function () {
  const h = location.hash.replace(/^#\/?/, '');
  const parts = h.split('/').filter(Boolean);
  return { name: parts[0] || 'home', arg: parts[1] ? decodeURIComponent(parts[1]) : null };
};

app.render = function () {
  const { name, arg } = app.parse();
  const mod = app.routes[name];
  const view = $('#view');
  if (app.hero && app.hero._destroy) app.hero._destroy();
  app.hero = null;
  view.innerHTML = '';
  view.scrollTop = 0;
  $$('.tab').forEach(t => t.classList.toggle('active', t.dataset.route === name));
  if (mod && mod.render) {
    const page = h('div', { class: 'page' });
    view.appendChild(page);
    mod.render(page, arg);
  } else {
    view.appendChild(UI.empty('wave', 'Pagină negăsită', 'Ruta „' + name + '” nu există.', 'Înapoi acasă', () => app.go('home')));
  }
  app.current = name;
};

/* ---------- library cache ---------- */

app.loadLibrary = async function (force) {
  await Promise.all([Api.scanMusic(), Api.scanVideos(), Api.scanBooks(force)]);
  app.updateNavBadge();
};

app.updateNavBadge = function () {
  const active = (S.downloads || []).filter(d => d.status === 'running' || d.status === 'queued').length;
  UI.setNavBadge(active);
};

/* ---------- mini player + now playing ---------- */

app.player = { state: null };

app.refreshPlayer = function () {
  const s = Api.playerState();
  if (!s) return;
  app.player.state = s;
  app.renderMini(s);
};

app.renderMini = function (s) {
  const mp = $('#miniplayer');
  const has = s && s.queue && s.queue.length > 0;
  const np = $('#nowplaying');
  const npOpen = !np.classList.contains('hidden');
  if (!has) {
    if (!npOpen) {
      mp.classList.add('hidden');
      $('#app').classList.remove('has-mini');
    }
    return;
  }
  mp.classList.remove('hidden');
  $('#app').classList.add('has-mini');
  const cur = s.queue[s.index] || {};
  $('#mp-title').textContent = cur.title || '—';
  $('#mp-artist').textContent = cur.artist || '';
  const art = $('#mp-art');
  if (cur.art) art.style.background = 'url(' + cur.art + ') center / cover';
  else art.style.background = artGradient(cur.title || 'x');
  $('#mp-play').innerHTML = icon(s.playing ? 'pause' : 'play', 18);
  $('#mp-next').innerHTML = icon('next', 16);
  const dur = s.duration || 0;
  const pos = s.position || 0;
  $('#mp-bar').style.width = (dur > 0 ? Math.min(100, (pos / dur) * 100) : 0) + '%';
  if (npOpen && window.NowPlaying) NowPlaying.sync(s);
};

app.togglePlay = function () {
  Api.playerCommand('toggle');
  setTimeout(app.refreshPlayer, 120);
};

/* ---------- native events ---------- */

app.wireEvents = function () {
  on('ytdlp', d => {
    if (d && d.ready) {
      app.ytdlpReady = true;
      app.ytdlpVersion = d.version || '';
      if (app.current === 'settings' || app.current === 'home') app.render();
    }
    if (d && d.updated) UI.toast('yt-dlp actualizat (' + d.updated + ')');
    if (d && d.updateError) UI.toast('Actualizare eșuată: ' + d.updateError);
  });

  on('download', d => {
    if (!d) return;
    const i = S.downloads.findIndex(x => x.id === d.id);
    if (i >= 0) S.downloads[i] = d; else S.downloads.unshift(d);
    app.updateNavBadge();
    if (app.current === 'downloads' && window.ViewsDownloads) {
      ViewsDownloads.refresh();
    }
  });

  on('download_done', d => {
    if (d) UI.toast('„' + (d.title || 'Media') + '” descărcat');
    Api.scanMusic();
    Api.scanVideos();
    Api.scanBooks(true);
  });

  on('video', d => {
    if (!d) return;
    const key = d.url || d.title;
    if (d.ended) delete S.videoProgress[key];
    else S.videoProgress[key] = { position: d.position, duration: d.duration, title: d.title };
    saveLS('pulse.vprog', S.videoProgress);
  });

  on('picked', d => {
    if (d && d.ok) {
      UI.toast('Carte importată');
      Api.scanBooks(true).then(() => {
        if (app.current === 'library') app.render();
      });
    } else if (d && d.ok === false) {
      UI.toast('Import anulat');
    }
  });

  window.addEventListener('online', () => $('#offline-chip').classList.add('hidden'));
  window.addEventListener('offline', () => $('#offline-chip').classList.remove('hidden'));
};

/* ---------- boot ---------- */

PULSE.boot = async function () {
  if (PULSE.booted) return;
  PULSE.booted = true;

  // shell wiring
  $$('.tab').forEach(t => {
    t.addEventListener('click', () => app.go(t.dataset.route));
  });
  $('#avatar-btn').addEventListener('click', () => app.go('settings'));
  $('#mp-play').addEventListener('click', e => { e.stopPropagation(); app.togglePlay(); });
  $('#mp-next').addEventListener('click', e => { e.stopPropagation(); Api.playerCommand('next'); });
  $('.mp-body').addEventListener('click', () => NowPlaying.open());

  NowPlaying.wire();
  app.wireEvents();

  const info = Api.appInfo();
  app.info = info;
  if (info && info.ytdlpReady) app.ytdlpReady = true;

  if (!navigator.onLine) $('#offline-chip').classList.remove('hidden');

  // router
  window.addEventListener('hashchange', app.render);
  app.render();

  // poll player state
  setInterval(app.refreshPlayer, 700);
  app.refreshPlayer();

  // async data
  app.loadLibrary().then(() => {
    if (app.current === 'home') app.render();
  });
  Api.downloadList().then(() => app.updateNavBadge());
  Api.engineHome().then(() => {
    if (app.current === 'home') app.render();
  });

  // hide splash when content is ready (min 900ms for the animation)
  setTimeout(() => {
    $('#splash').classList.add('gone');
    setTimeout(() => $('#splash').remove(), 600);
    $('#app').classList.remove('hidden');
  }, 950);
};
