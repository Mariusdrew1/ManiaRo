/* ═══════════════════════════════════════════════════════
   PULSE detail + NowPlaying — media detail sheets and the
   full-screen music player overlay.
   ═══════════════════════════════════════════════════════ */
'use strict';

const Detail = {
  _cache: {}
};

/* ---------- provider detail ---------- */

Detail.open = function (provider, id) {
  if (provider === 'book') {
    const b = S.books.find(x => x.id === id);
    if (b) Reader.open(b);
    return;
  }
  if (provider === 'local') {
    app.go('library');
    return;
  }
  UI.sheet({
    render(body, close) {
      body.appendChild(UI.skeletonRows(3));
      Api.engineDetail(provider, id).then(d => {
        if (!d || d.error) {
          body.innerHTML = '';
          body.appendChild(UI.empty('wifi', 'Nu s-au putut încărca detaliile', d ? d.error : 'Eroare de rețea'));
          return;
        }
        Detail._cache[provider + ':' + id] = d;
        body.innerHTML = '';
        Detail.renderProvider(body, d, close);
      });
    }
  });
};

Detail.renderProvider = function (body, d, close) {
  /* hero */
  const poster = h('div', { class: 'dh-poster' });
  if (d.poster) {
    poster.style.background = 'url(' + (d.poster.startsWith('http') ? RES.proxy(d.poster) : d.poster) + ') center / cover';
  } else {
    poster.style.background = artGradient(d.title);
  }
  const backdrop = d.backdrop
    ? (d.backdrop.startsWith('http') ? RES.proxy(d.backdrop) : d.backdrop) : null;

  const meta = h('div', { class: 'dh-meta' });
  [d.year, d.creator, d.rating ? '★ ' + d.rating : null, d.runtime ? fmtDur(d.runtime * 60) : null]
    .filter(Boolean).forEach(m => {
      const isRate = String(m).startsWith('★');
      meta.appendChild(h('span', { class: 'm' + (isRate ? ' rate' : ''), text: String(m) }));
    });

  body.appendChild(h('div', { class: 'detail-hero' },
    h('div', { class: 'dh-row' },
      poster,
      h('div', { class: 'dh-main' },
        h('div', { class: 'dh-title', text: d.title || '—' }),
        h('div', { class: 'dh-sub', text: d.uploader || d.creator || '' }),
        meta
      )
    )
  ));

  if (backdrop) {
    body.insertBefore(h('div', {
      style: 'height:140px;border-radius:20px;margin:14px 18px 0;background:url(' + backdrop + ') center / cover;box-shadow:var(--shadow)'
    }), body.firstChild.nextSibling);
  }

  /* actions */
  const actions = h('div', { class: 'detail-actions' });
  const streams = d.streams || [];
  const tracks = d.tracks || [];
  const downloads = d.downloads || [];

  if (streams.length) {
    const best = streams[0];
    actions.appendChild(h('button', {
      class: 'btn btn-primary',
      html: icon('play', 16) + '<span>Redă</span>',
      onclick: () => {
        Player.playVideo({ uri: best.url, title: d.title }, streams.map(s => ({ label: s.label, url: s.url })));
        close();
      }
    }));
  } else if (d.findQuery) {
    actions.appendChild(h('button', {
      class: 'btn btn-primary',
      html: icon('search', 16) + '<span>Caută surse</span>',
      onclick: () => {
        close();
        app.go('search');
        setTimeout(() => SearchView.submit(d.findQuery), 300);
      }
    }));
  }

  if (tracks.length) {
    actions.appendChild(h('button', {
      class: 'btn btn-ghost',
      html: icon('music', 16) + '<span>Ascultă (' + tracks.length + ')</span>',
      onclick: () => {
        const q = tracks.map(t => ({
          id: t.url, uri: t.url, title: t.title || d.title,
          artist: d.creator || '', album: d.title, albumId: '',
          duration: Math.round((t.duration || 0) * 1000)
        }));
        Api.playerLoad(q, 0);
        setTimeout(() => { app.refreshPlayer(); NowPlaying.open(); }, 400);
        close();
      }
    }));
  }

  if (downloads.length) {
    actions.appendChild(h('button', {
      class: 'btn btn-ghost',
      html: icon('download', 16) + '<span>Descarcă</span>',
      onclick: () => Detail.downloadSheet(d, downloads)
    }));
  }

  if (streams.length) {
    actions.appendChild(h('button', {
      class: 'btn btn-ghost',
      text: 'Surse (' + streams.length + ')',
      onclick: () => Detail.sourcesSheet(d, streams)
    }));
  }

  if (actions.children.length) body.appendChild(actions);

  /* overview */
  if (d.overview) {
    body.appendChild(h('div', { class: 'detail-body' },
      h('h4', { text: 'Descriere' }),
      h('div', { class: 'overview', text: d.overview })
    ));
  }

  /* tags */
  if (d.tags && d.tags.length) {
    body.appendChild(h('div', { class: 'detail-body' },
      h('h4', { text: 'Etichete' }),
      h('div', { class: 'tags' }, d.tags.slice(0, 10).map(t =>
        h('span', { class: 'm', text: String(t) })))
    ));
  }

  /* cast */
  if (d.cast && d.cast.length) {
    body.appendChild(h('div', { class: 'detail-body' },
      h('h4', { text: 'Distribuție' }),
      h('div', { class: 'cast-row' }, d.cast.map(c =>
        h('span', { class: 'c', text: String(c) })))
    ));
  }

  /* track list for concerts */
  if (tracks.length) {
    const list = h('div', { class: 'list' });
    tracks.forEach((t, i) => {
      list.appendChild(UI.row({
        iconName: 'music',
        title: t.title,
        sub: fmtDur(t.duration),
        end: fmtDur(t.duration),
        onclick: () => {
          const q = tracks.map(x => ({
            id: x.url, uri: x.url, title: x.title || d.title,
            artist: d.creator || '', album: d.title, albumId: '',
            duration: Math.round((x.duration || 0) * 1000)
          }));
          Api.playerLoad(q, i);
          setTimeout(() => { app.refreshPlayer(); NowPlaying.open(); }, 400);
        }
      }));
    });
    body.appendChild(h('div', { class: 'detail-body' },
      h('h4', { text: 'Tracklist' }), list));
  }
};

Detail.sourcesSheet = function (d, streams) {
  UI.sheet({
    render(body) {
      body.appendChild(h('div', { class: 'sheet-head' },
        h('div', { class: 'sh-title', text: 'Surse disponibile' })));
      const list = h('div', { class: 'src-list' });
      streams.forEach(s => {
        list.appendChild(h('div', { class: 'src-item', onclick: () => {
          Player.playVideo({ uri: s.url, title: d.title }, streams.map(x => ({ label: x.label, url: x.url })));
        } },
          h('div', { class: 'si-main' },
            h('div', { class: 'si-title', text: d.title }),
            h('div', { class: 'si-sub', text: s.label })),
          h('span', { class: 'si-badge', text: s.kind || 'direct' })));
      });
      body.appendChild(list);
    }
  });
};

Detail.downloadSheet = function (d, downloads) {
  UI.sheet({
    render(body) {
      body.appendChild(h('div', { class: 'sheet-head' },
        h('div', { class: 'sh-title', text: 'Descarcă' })));
      const list = h('div', { class: 'src-list' });
      downloads.forEach(dl => {
        list.appendChild(h('div', { class: 'src-item', onclick: () => {
          Api.downloadStart(dl.url, d.title + ' — ' + (dl.label || ''), 'book', '', dl.ext);
          UI.toast('Descărcare începută');
        } },
          h('div', { class: 'si-main' },
            h('div', { class: 'si-title', text: dl.label || 'Fișier' }),
            h('div', { class: 'si-sub', text: d.title })),
          h('span', { class: 'si-badge', text: dl.ext.toUpperCase() })));
      });
      body.appendChild(list);
    }
  });
};

/* ---------- yt-dlp result detail ---------- */

Detail.openYtdlp = function (r) {
  UI.sheet({
    render(body, close) {
      const img = h('div', {
        class: 'sk',
        style: 'width:100%;aspect-ratio:16/9;border-radius:16px'
      });
      if (r.thumbnail) {
        img.style.background = 'url(' + RES.proxy(r.thumbnail) + ') center / cover';
        img.className = '';
      } else {
        img.style.background = artGradient(r.title);
        img.className = '';
      }
      body.appendChild(h('div', { style: 'padding:10px 18px 0' }, img));
      body.appendChild(h('div', { class: 'detail-hero', style: 'padding-top:12px' },
        h('div', { class: 'dh-main' },
          h('div', { class: 'dh-title', text: r.title || '—' }),
          h('div', { class: 'dh-sub', text: (r.uploader || '') + (r.duration ? ' · ' + fmtDur(r.duration) : '') })
        )
      ));
      body.appendChild(h('div', { style: 'padding:8px 18px;color:var(--text-3);font-size:12px' },
        'Se analizează formatele cu yt-dlp…'));
      body.appendChild(UI.skeletonRows(2));

      Api.ytdlpResolve(r.url).then(info => {
        body.innerHTML = '';
        if (!info || info.error) {
          body.appendChild(UI.empty('wifi', 'Rezolvare eșuată', (info && info.error) || 'yt-dlp nu a putut extrage fluxurile.'));
          return;
        }
        Detail.renderYtdlpFormats(body, r, info, close);
      });
    }
  });
};

Detail.renderYtdlpFormats = function (body, r, info, close) {
  const img = h('div', {
    style: 'width:100%;aspect-ratio:16/9;border-radius:16px;margin:10px 18px 0;box-shadow:var(--shadow)' +
      (info.thumbnail ? ';background:url(' + RES.proxy(info.thumbnail) + ') center / cover' : ';background:' + artGradient(info.title || r.title))
  });
  body.appendChild(img);
  body.appendChild(h('div', { class: 'detail-hero', style: 'padding-top:12px' },
    h('div', { class: 'dh-main' },
      h('div', { class: 'dh-title', text: info.title || r.title || '—' }),
      h('div', { class: 'dh-sub', text: (info.uploader || r.uploader || '') + (info.duration ? ' · ' + fmtDur(info.duration) : '') })
    )
  ));

  const fmts = info.formats || [];
  const playable = fmts.filter(f => f.hasVideo && f.hasAudio);
  const audioOnly = fmts.filter(f => !f.hasVideo && f.hasAudio);
  const videoOnly = fmts.filter(f => f.hasVideo && !f.hasAudio);

  const actions = h('div', { class: 'detail-actions' });
  const bestPlayable = playable[0];
  const bestAudio = audioOnly[0];

  if (bestPlayable) {
    actions.appendChild(h('button', {
      class: 'btn btn-primary',
      html: icon('play', 16) + '<span>Redă ' + (bestPlayable.height ? bestPlayable.height + 'p' : '') + '</span>',
      onclick: () => {
        Player.playVideo(
          { uri: bestPlayable.url, title: info.title || r.title },
          playable.map(f => ({ label: f.label, url: f.url }))
        );
        close();
      }
    }));
  }
  if (bestAudio) {
    actions.appendChild(h('button', {
      class: 'btn btn-ghost',
      html: icon('music', 16) + '<span>Audio</span>',
      onclick: () => {
        Api.playerLoad([{
          id: r.url, uri: bestAudio.url,
          title: info.title || r.title,
          artist: info.uploader || '', album: 'yt-dlp', albumId: '',
          duration: Math.round((info.duration || 0) * 1000)
        }], 0);
        setTimeout(() => { app.refreshPlayer(); NowPlaying.open(); }, 400);
        close();
      }
    }));
  }
  if (bestPlayable || bestAudio) {
    actions.appendChild(h('button', {
      class: 'btn btn-ghost',
      html: icon('download', 16) + '<span>Descarcă</span>',
      onclick: () => Detail.ytdlpDownloadSheet(info, fmts, r)
    }));
  }
  body.appendChild(actions);

  /* format list */
  const list = h('div', { class: 'src-list', style: 'padding:0 18px 16px' });
  const addFmt = (f, kind) => {
    list.appendChild(h('div', { class: 'src-item', onclick: () => {
      if (kind === 'play') {
        Player.playVideo({ uri: f.url, title: info.title },
          playable.map(x => ({ label: x.label, url: x.url })));
      } else if (kind === 'audio') {
        Api.playerLoad([{
          id: r.url, uri: f.url, title: info.title,
          artist: info.uploader || '', album: 'yt-dlp', albumId: '',
          duration: Math.round((info.duration || 0) * 1000)
        }], 0);
      } else {
        Api.downloadStart(r.url, info.title || r.title, f.hasVideo ? 'video' : 'audio', f.id, f.ext);
        UI.toast('Descărcare începută');
      }
    } },
      h('div', { class: 'si-main' },
        h('div', { class: 'si-title', text: f.label || f.id }),
        h('div', { class: 'si-sub', text: (f.ext || '') + (f.filesize ? ' · ' + fmtBytes(f.filesize) : '') })),
      h('span', { class: 'si-badge', text: kind === 'play' ? 'redă' : kind === 'audio' ? 'audio' : 'descarcă' })));
  };
  playable.slice(0, 6).forEach(f => addFmt(f, 'play'));
  audioOnly.slice(0, 3).forEach(f => addFmt(f, 'audio'));
  videoOnly.slice(0, 4).forEach(f => addFmt(f, 'download'));
  body.appendChild(list);
};

Detail.ytdlpDownloadSheet = function (info, fmts, r) {
  UI.sheet({
    render(body) {
      body.appendChild(h('div', { class: 'sheet-head' },
        h('div', { class: 'sh-title', text: 'Alege calitatea' })));
      const list = h('div', { class: 'src-list' });
      const both = fmts.filter(f => f.hasVideo && f.hasAudio);
      const audio = fmts.filter(f => !f.hasVideo && f.hasAudio);

      both.slice(0, 6).forEach(f => {
        list.appendChild(h('div', { class: 'src-item', onclick: () => {
          Api.downloadStart(r.url, info.title, 'video', f.id, f.ext);
          UI.toast('Descărcare video începută');
        } },
          h('div', { class: 'si-main' },
            h('div', { class: 'si-title', text: f.label }),
            h('div', { class: 'si-sub', text: (f.ext || '') + (f.filesize ? ' · ' + fmtBytes(f.filesize) : '') })),
          h('span', { class: 'si-badge', text: 'video' })));
      });
      audio.slice(0, 3).forEach(f => {
        list.appendChild(h('div', { class: 'src-item', onclick: () => {
          Api.downloadStart(r.url, info.title, 'audio', f.id, f.ext);
          UI.toast('Descărcare audio începută');
        } },
          h('div', { class: 'si-main' },
            h('div', { class: 'si-title', text: f.label || 'Audio' }),
            h('div', { class: 'si-sub', text: (f.ext || '') + (f.filesize ? ' · ' + fmtBytes(f.filesize) : '') })),
          h('span', { class: 'si-badge', text: 'audio' })));
      });
      body.appendChild(list);
    }
  });
};

/* ---------- URL passthrough ---------- */

Detail.openUrl = function (url) {
  UI.sheet({
    render(body, close) {
      body.appendChild(h('div', { class: 'sheet-head' },
        h('div', { class: 'sh-title', text: 'Analizez linkul…' })));
      body.appendChild(UI.skeletonRows(2));
      Api.ytdlpResolve(url).then(info => {
        body.innerHTML = '';
        if (!info || info.error) {
          body.appendChild(UI.empty('wifi', 'Link nesuportat', (info && info.error) || 'yt-dlp nu a putut rezolva acest URL.'));
          return;
        }
        Detail.renderYtdlpFormats(body, { url, title: info.title, uploader: info.uploader, duration: info.duration }, info, close);
      });
    }
  });
};

/* ---------- album detail ---------- */

Detail.openAlbum = function (album) {
  UI.sheet({
    full: false,
    render(body, close) {
      const art = h('div', {
        class: 'dh-poster', style: 'width:140px;border-radius:18px' +
          (album.albumId ? ';background:url(' + RES.albumArt(album.albumId) + ') center / cover' : ';background:' + artGradient(album.name))
      });
      body.appendChild(h('div', { class: 'detail-hero' },
        h('div', { class: 'dh-row' },
          art,
          h('div', { class: 'dh-main' },
            h('div', { class: 'dh-title', text: album.name }),
            h('div', { class: 'dh-sub', text: album.artist || '' }),
            h('div', { class: 'dh-meta' },
              h('span', { class: 'm', text: album.tracks.length + ' melodii' }),
              h('span', { class: 'm', text: fmtMs(album.tracks.reduce((s, t) => s + (t.duration || 0), 0)) }))
          ))));
      body.appendChild(h('div', { class: 'detail-actions' },
        h('button', {
          class: 'btn btn-primary',
          html: icon('play', 16) + '<span>Redă</span>',
          onclick: () => { Player.playAll(album.tracks, false); close(); }
        }),
        h('button', {
          class: 'btn btn-ghost',
          html: icon('shuffle', 16) + '<span>Amestecă</span>',
          onclick: () => { Player.playAll(album.tracks, true); close(); }
        })
      ));
      const list = h('div', { class: 'list' });
      album.tracks.forEach((t, i) => {
        const artEl = h('div', { class: 'r-art' });
        if (t.albumId) {
          const img = h('img', {
            src: RES.albumArt(t.albumId),
            style: 'width:100%;height:100%;object-fit:cover;display:block',
            onerror() { this.remove(); artEl.style.background = artGradient(t.title); }
          });
          artEl.appendChild(img);
        } else {
          artEl.style.background = artGradient(t.title);
        }
        list.appendChild(h('div', {
          class: 'row',
          onclick: () => Player.playTrack(t, album.tracks)
        },
          h('span', { style: 'width:24px;text-align:center;color:var(--text-3);font-size:12px;font-variant-numeric:tabular-nums', text: i + 1 }),
          artEl,
          h('div', { class: 'r-main' },
            h('div', { class: 'r-title', text: t.title }),
            h('div', { class: 'r-sub', text: t.artist || '' })),
          h('span', { class: 'r-dur', text: fmtMs(t.duration) })
        ));
      });
      body.appendChild(list);
    }
  });
};

/* ═══════════════════════════════════════════════════════
   NowPlaying — full-screen music player overlay
   ═══════════════════════════════════════════════════════ */

const NowPlaying = {
  openState: false,
  dragging: false,

  maybeOpen() {
    const st = Player.currentState();
    if (st.queue && st.queue.length) NowPlaying.open();
  },

  open() {
    this.openState = true;
    const np = $('#nowplaying');
    np.classList.remove('hidden');
    requestAnimationFrame(() => np.classList.add('show'));
    this.sync(Player.currentState());
  },

  close() {
    this.openState = false;
    const np = $('#nowplaying');
    np.classList.remove('show');
    setTimeout(() => np.classList.add('hidden'), 380);
  },

  wire() {
    const np = $('#nowplaying');
    $('#np-grab').addEventListener('click', () => this.close());

    /* swipe down to close */
    np.addEventListener('touchstart', e => {
      if (e.target.closest('input, button')) return;
      const startY = e.touches[0].clientY;
      const sheet = np.querySelector('.sheet');
      let dy = 0;
      const move = ev => { dy = Math.max(0, ev.touches[0].clientY - startY); if (dy > 0) { sheet.style.transition = 'none'; sheet.style.transform = 'translateY(' + dy + 'px)'; } };
      const end = () => {
        np.removeEventListener('touchmove', move);
        np.removeEventListener('touchend', end);
        sheet.style.transition = '';
        sheet.style.transform = '';
        if (dy > 120) NowPlaying.close();
      };
      np.addEventListener('touchmove', move, { passive: true });
      np.addEventListener('touchend', end);
    });

    $('#np-play').addEventListener('click', () => {
      Api.playerCommand('toggle');
      setTimeout(() => app.refreshPlayer(), 150);
    });
    $('#np-next').addEventListener('click', () => {
      Api.playerCommand('next');
      setTimeout(() => app.refreshPlayer(), 150);
    });
    $('#np-prev').addEventListener('click', () => {
      Api.playerCommand('prev');
      setTimeout(() => app.refreshPlayer(), 150);
    });
    $('#np-shuffle').addEventListener('click', () => {
      const st = Player.currentState();
      Api.playerCommand('shuffle', st.shuffle ? 'false' : 'true');
      setTimeout(() => app.refreshPlayer(), 150);
    });
    $('#np-repeat').addEventListener('click', () => {
      const st = Player.currentState();
      const next = ((st.repeat || 0) + 1) % 3;
      Api.playerCommand('repeat', String(next));
      setTimeout(() => app.refreshPlayer(), 150);
    });

    const slider = $('#np-slider');
    slider.addEventListener('input', () => {
      this.dragging = true;
      const v = slider.value;
      $('#np-fill') && ($('#np-fill').style.setProperty('--np-fill', (v / 10) + '%'));
      $('#np-pos').textContent = fmtMs(v * $('#np-slider').max / 1 || 0);
    });
    slider.addEventListener('change', () => {
      const st = Player.currentState();
      const frac = slider.value / 1000;
      const target = Math.round((st.duration || 0) * frac);
      Api.playerCommand('seekTo', String(target));
      this.dragging = false;
    });

    $('#np-queue-btn').addEventListener('click', () => this.queueSheet());
  },

  sync(st) {
    if (!this.openState || !st || !st.queue || !st.queue.length) return;
    const np = $('#nowplaying');
    np.classList.toggle('playing', !!st.playing);
    const cur = st.queue[st.index] || {};

    $('#np-title').textContent = cur.title || '—';
    $('#np-artist').textContent = cur.artist || '';

    const art = $('#np-art');
    const ambient = $('#np-ambient');
    if (cur.art) {
      const url = cur.art.startsWith('http') ? cur.art : 'http://pulse.local' + cur.art;
      art.style.background = 'url(' + url + ') center / cover';
      ambient.style.background = 'url(' + url + ') center / cover';
    } else {
      const g = artGradient(cur.title || 'x');
      art.style.background = g;
      ambient.style.background = g;
    }

    $('#np-play').innerHTML = icon(st.playing ? 'pause' : 'play', 30);
    $('#np-shuffle').classList.toggle('on', !!st.shuffle);
    const repBtn = $('#np-repeat');
    repBtn.classList.toggle('on', (st.repeat || 0) > 0);
    repBtn.innerHTML = icon(st.repeat === 1 ? 'repeat1' : 'repeat', 20);

    if (!this.dragging) {
      const dur = st.duration || 0;
      const pos = st.position || 0;
      const slider = $('#np-slider');
      slider.max = 1000;
      slider.value = dur > 0 ? Math.round(pos / dur * 1000) : 0;
      slider.style.setProperty('--np-fill', (dur > 0 ? (pos / dur * 100) : 0) + '%');
      $('#np-pos').textContent = fmtMs(pos);
      $('#np-dur').textContent = dur > 0 ? fmtMs(dur) : '--:--';
    }
  },

  queueSheet() {
    const st = Player.currentState();
    if (!st.queue || !st.queue.length) return;
    UI.sheet({
      render(body) {
        body.appendChild(h('div', { class: 'sheet-head' },
          h('div', { class: 'sh-title', text: 'Coada de redare (' + st.queue.length + ')' })));
        const list = h('div', { class: 'list' });
        st.queue.forEach((t, i) => {
          const isCur = i === st.index;
          list.appendChild(UI.row({
            iconName: 'music',
            title: t.title || '—',
            sub: t.artist || '',
            playing: isCur && st.playing,
            end: t.duration ? fmtMs(t.duration) : '',
            onclick: () => {
              Api.playerCommand('playIndex', String(i));
              setTimeout(() => app.refreshPlayer(), 200);
            }
          }));
        });
        body.appendChild(list);
      }
    });
  }
};
