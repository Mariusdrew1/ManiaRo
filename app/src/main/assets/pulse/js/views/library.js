/* ═══════════════════════════════════════════════════════
   PULSE library view — Local: Movies / Reader / Music
   Mihon-style segmented switch with swipeable pages.
   Also hosts the Player controller shared across views.
   ═══════════════════════════════════════════════════════ */
'use strict';

/* ---------- Player controller ---------- */

const Player = {
  queue: [],
  index: -1,

  trackToQueueItem(t) {
    return {
      id: String(t.id || ''),
      uri: t.uri || '',
      title: t.title || 'Necunoscut',
      artist: t.artist || '',
      album: t.album || '',
      albumId: String(t.albumId || ''),
      duration: t.duration || 0
    };
  },

  playTrack(track, list) {
    const source = list && list.length ? list : [track];
    this.queue = source.map(x => this.trackToQueueItem(x));
    const idx = Math.max(0, this.queue.findIndex(x =>
      x.id === String(track.id) || x.title === track.title));
    this.index = idx;
    Api.playerLoad(this.queue, idx);
    Api.vibrate(14);
    setTimeout(() => { app.refreshPlayer(); NowPlaying.maybeOpen(); }, 350);
  },

  playAll(list, shuffle) {
    if (!list || !list.length) return;
    let source = list.slice();
    if (shuffle) {
      for (let i = source.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1));
        const t = source[i]; source[i] = source[j]; source[j] = t;
      }
    }
    this.playTrack(source[0], source);
  },

  playVideo(video, formats) {
    Api.playVideo(JSON.stringify({
      url: video.uri,
      title: video.title || 'Redare',
      formats: formats || ''
    }));
    Api.vibrate(14);
  },

  currentState() {
    return app.player.state || {};
  }
};

/* ---------- LibraryView ---------- */

const LibraryView = {
  tab: 'music',
  movieFilter: 'all',
  musicSub: 'songs',

  setTab(tab) {
    LibraryView.tab = tab;
    if (app.current === 'library') app.render();
  },

  counts() {
    return {
      movies: S.videos.length,
      reader: S.books.length,
      music: S.music.length
    };
  }
};

app.register('library', {
  render(view) {
    const c = LibraryView.counts();
    const items = [
      { id: 'movies', label: 'Filme', count: c.movies },
      { id: 'reader', label: 'Reader', count: c.reader },
      { id: 'music', label: 'Muzică', count: c.music }
    ];
    view.appendChild(UI.seg(items, LibraryView.tab, id => {
      LibraryView.tab = id;
      app.render();
    }));

    const page = h('div', { class: 'page-body' });
    view.appendChild(page);

    if (LibraryView.tab === 'movies') this.renderMovies(page);
    else if (LibraryView.tab === 'reader') this.renderReader(page);
    else this.renderMusic(page);
  },

  /* ---------- MUSIC ---------- */

  renderMusic(page) {
    if (!Api.isNative) {
      page.appendChild(UI.empty('music', 'Mod demo', 'Biblioteca muzicală locală apare în aplicația PULSE.', 'Caută online', () => app.go('discover')));
      return;
    }
    if (!S.music.length) {
      page.appendChild(UI.empty('music', 'Nicio melodie găsită', 'Acordă permisiunea de acces la media sau adaugă fișiere pe device.', 'Reîmprospătează', () => {
        Api.scanMusic().then(() => app.render());
      }));
      return;
    }

    /* sub tabs: songs / albums / artists */
    page.appendChild(UI.chips([
      { id: 'songs', label: 'Melodii' },
      { id: 'albums', label: 'Albume' },
      { id: 'artists', label: 'Artiști' }
    ], LibraryView.musicSub, id => {
      LibraryView.musicSub = id;
      app.render();
    }));

    /* shuffle + play all */
    const actions = h('div', { class: 'chips', style: 'padding:6px 18px' },
      h('button', {
        class: 'chip on',
        html: icon('shuffle', 14) + ' Amestecă tot',
        onclick: () => Player.playAll(S.music, true)
      }),
      h('button', {
        class: 'chip',
        html: icon('play', 14) + ' Redă tot',
        onclick: () => Player.playAll(S.music, false)
      })
    );
    page.appendChild(actions);

    if (LibraryView.musicSub === 'songs') this.renderSongs(page);
    else if (LibraryView.musicSub === 'albums') this.renderAlbums(page);
    else this.renderArtists(page);
  },

  renderSongs(page) {
    const list = h('div', { class: 'list' });
    const st = Player.currentState();
    S.music.forEach((t, i) => {
      const art = h('div', { class: 'r-art' });
      if (t.albumId) {
        art.style.background = 'url(' + RES.albumArt(t.albumId) + ') center / cover';
      } else {
        art.style.background = artGradient(t.title);
      }
      const isCur = st.queue && st.queue[st.index] &&
        String(st.queue[st.index].id) === String(t.id);
      list.appendChild(UI.row({
        art: null,
        iconName: null,
        title: t.title,
        sub: t.artist + (t.album ? ' · ' + t.album : ''),
        playing: isCur && st.playing,
        end: fmtMs(t.duration),
        onclick: () => Player.playTrack(t, S.music)
      }));
      /* replace the generated art with our own (albumArt URL with fallback) */
      const rowEl = list.lastChild;
      const artEl = rowEl.querySelector('.r-art');
      if (artEl && t.albumId) {
        const img = h('img', {
          src: RES.albumArt(t.albumId),
          style: 'width:100%;height:100%;object-fit:cover;display:block',
          onerror() { this.remove(); artEl.style.background = artGradient(t.title); }
        });
        artEl.style.background = 'none';
        artEl.appendChild(img);
      } else if (artEl) {
        artEl.style.background = artGradient(t.title);
      }
    });
    page.appendChild(list);
  },

  renderAlbums(page) {
    const albums = {};
    S.music.forEach(t => {
      const key = t.album || 'Necunoscut';
      if (!albums[key]) albums[key] = { name: key, artist: t.artist, albumId: t.albumId, tracks: [] };
      albums[key].tracks.push(t);
    });
    const grid = h('div', { class: 'grid grid-covers' });
    Object.values(albums).forEach(a => {
      const card = UI.squareCard({
        id: a.albumId, title: a.name,
        sub: a.artist + ' · ' + a.tracks.length + ' melodii'
      }, () => {
        Detail.openAlbum(a);
      });
      /* set art */
      const artEl = card.querySelector('.p-img');
      if (artEl && a.albumId) {
        artEl.style.background = 'url(' + RES.albumArt(a.albumId) + ') center / cover';
      } else if (artEl) {
        artEl.style.background = artGradient(a.name);
      }
      grid.appendChild(card);
    });
    page.appendChild(grid);
  },

  renderArtists(page) {
    const artists = {};
    S.music.forEach(t => {
      const key = t.artist || 'Necunoscut';
      if (!artists[key]) artists[key] = { name: key, tracks: [] };
      artists[key].tracks.push(t);
    });
    const list = h('div', { class: 'list' });
    Object.values(artists).sort((a, b) => a.name.localeCompare(b.name)).forEach(a => {
      const art = h('div', {
        class: 'r-art',
        style: 'border-radius:50%;background:' + artGradient(a.name) +
          ';display:flex;align-items:center;justify-content:center;font-weight:800;color:#fff;font-size:16px'
      }, a.name.slice(0, 2).toUpperCase());
      list.appendChild(h('div', {
        class: 'row',
        onclick: () => Player.playAll(a.tracks, false)
      },
        art,
        h('div', { class: 'r-main' },
          h('div', { class: 'r-title', text: a.name }),
          h('div', { class: 'r-sub', text: a.tracks.length + ' melodii' })
        ),
        h('div', { class: 'r-end', html: icon('play', 16), style: 'color:var(--text-3)' })
      ));
    });
    page.appendChild(list);
  },

  /* ---------- MOVIES ---------- */

  renderMovies(page) {
    if (!Api.isNative) {
      page.appendChild(UI.empty('film', 'Mod demo', 'Biblioteca video locală apare în aplicația PULSE.', 'Caută online', () => app.go('discover')));
      return;
    }
    const cats = [
      { id: 'all', label: 'Toate', count: S.videos.length },
      { id: 'movies', label: 'Filme', count: S.videos.filter(v => v.category === 'movies').length },
      { id: 'series', label: 'Seriale', count: S.videos.filter(v => v.category === 'series').length },
      { id: 'anime', label: 'Anime', count: S.videos.filter(v => v.category === 'anime').length },
      { id: 'downloads', label: 'Descărcate', count: S.videos.filter(v => v.category === 'downloads').length }
    ];
    page.appendChild(UI.chips(cats, LibraryView.movieFilter, id => {
      LibraryView.movieFilter = id;
      app.render();
    }));

    let vids = S.videos;
    if (LibraryView.movieFilter !== 'all') {
      vids = S.videos.filter(v => v.category === LibraryView.movieFilter);
    }
    if (!vids.length) {
      page.appendChild(UI.empty('film', 'Niciun video', 'Adaugă videoclipuri pe device sau descarcă din tab-ul Descoperă.', 'Descoperă conținut', () => app.go('discover')));
      return;
    }
    const grid = h('div', { class: 'grid grid-wide' });
    vids.forEach(v => {
      const prog = S.videoProgress[v.uri];
      const pct = prog && prog.duration > 0 ? Math.round(prog.position / prog.duration * 100) : null;
      const card = UI.wideCard({
        title: v.title,
        thumb: null,
        duration: (v.duration || 0) / 1000,
        progressPct: pct,
        sub: v.bucket || v.category
      }, () => Player.playVideo(v));
      /* set thumbnail */
      const imgEl = card.querySelector('.p-img');
      if (imgEl) {
        const img = h('img', {
          src: RES.videoThumb(v.id),
          style: 'width:100%;height:100%;object-fit:cover;display:block;position:absolute;inset:0',
          onerror() { this.remove(); imgEl.style.background = artGradient(v.title); }
        });
        imgEl.style.background = artGradient(v.title);
        imgEl.insertBefore(img, imgEl.firstChild);
      }
      grid.appendChild(card);
    });
    page.appendChild(grid);
  },

  /* ---------- READER ---------- */

  renderReader(page) {
    if (!Api.isNative) {
      page.appendChild(UI.empty('book', 'Mod demo', 'Reader-ul funcționează în aplicația PULSE.', 'OK', null));
      return;
    }
    /* import button */
    page.appendChild(h('div', { class: 'chips', style: 'padding:6px 18px' },
      h('button', {
        class: 'chip on',
        html: icon('plus', 14) + ' Importă carte',
        onclick: () => Api.pickBook()
      }),
      h('button', {
        class: 'chip',
        html: icon('refresh', 14) + ' Rescanare',
        onclick: () => Api.scanBooks(true).then(() => { app.render(); UI.toast('Biblioteca rescanată'); })
      })
    ));

    if (!S.books.length) {
      page.appendChild(UI.empty('book', 'Biblioteca goală', 'Importă fișiere CBZ, PDF sau EPUB. Acestea apar aici și offline.', 'Importă', () => Api.pickBook()));
      return;
    }

    const grid = h('div', { class: 'grid grid-covers' });
    S.books.forEach(b => {
      const prog = b.progress || {};
      const pct = prog.total ? Math.round((prog.page || 0) / prog.total * 100) : (b.pages > 0 ? null : null);
      const card = UI.posterCard({
        id: b.id, provider: 'book',
        title: b.title,
        year: b.type ? b.type.toUpperCase() : null
      }, () => Reader.open(b));
      /* cover */
      const imgEl = card.querySelector('.p-img');
      if (imgEl) {
        const img = h('img', {
          src: RES.bookCover(b.id, 400),
          style: 'width:100%;height:100%;object-fit:cover;display:block;position:absolute;inset:0',
          onerror() { this.remove(); }
        });
        imgEl.insertBefore(img, imgEl.firstChild);
        if (pct != null && pct > 0) {
          imgEl.appendChild(h('div', {
            style: 'position:absolute;left:0;right:0;bottom:0;height:4px;background:rgba(255,255,255,.2);z-index:2'
          }, h('div', { style: 'height:100%;width:' + pct + '%;background:var(--grad)' })));
        }
      }
      grid.appendChild(card);
    });
    page.appendChild(grid);
  }
});
