/* ═══════════════════════════════════════════════════════
   PULSE downloads view — active + finished downloads
   ═══════════════════════════════════════════════════════ */
'use strict';

const ViewsDownloads = {
  timer: 0,

  refresh() {
    Api.downloadList().then(() => {
      if (app.current === 'downloads') app.render();
    });
  },

  kindIcon(kind) {
    return kind === 'audio' ? 'music' : kind === 'book' ? 'book' : 'film';
  },

  openFinished(d) {
    if (d.kind === 'audio' && d.path) {
      const name = (d.title || 'Descărcare').replace(/\.[^.]+$/, '');
      Api.playerLoad([{
        id: d.id, uri: 'file://' + d.path, title: name,
        artist: 'PULSE Downloads', album: 'Descărcate', albumId: '', duration: 0
      }], 0);
      setTimeout(() => { app.refreshPlayer(); NowPlaying.open(); }, 400);
    } else if (d.kind === 'video' && d.path) {
      Player.playVideo({ uri: 'file://' + d.path, title: d.title });
    } else if (d.kind === 'book') {
      Api.scanBooks(true).then(() => {
        const b = S.books.find(x => (d.title || '').startsWith(x.title) || x.title.startsWith((d.title || '').slice(0, 30)));
        if (b) Reader.open(b);
        else {
          UI.toast('Cartea a fost adăugată în bibliotecă');
          app.go('library');
          LibraryView.setTab('reader');
        }
      });
    }
  }
};

app.register('downloads', {
  render(view) {
    if (!Api.isNative) {
      view.appendChild(UI.empty('download', 'Mod demo', 'Descărcările funcționează în aplicația PULSE cu motorul yt-dlp.', 'Descoperă conținut', () => app.go('discover')));
      return;
    }

    const active = (S.downloads || []).filter(d =>
      d.status === 'running' || d.status === 'queued');
    const finished = (S.downloads || []).filter(d =>
      d.status === 'done');

    /* header with storage info */
    if (app.info && app.info.downloadDir) {
      view.appendChild(h('div', {
        style: 'padding:8px 18px 0;color:var(--text-3);font-size:11.5px;line-height:1.5;word-break:break-all',
        text: '📁 ' + app.info.downloadDir
      }));
    }

    if (!active.length && !finished.length) {
      view.appendChild(UI.empty('download',
        'Nicio descărcare',
        'Descarcă videoclipuri, muzică sau cărți din tab-ul Descoperă sau caută un link.',
        'Descoperă conținut', () => app.go('discover')));
      return;
    }

    /* active downloads */
    if (active.length) {
      const sec = UI.section('În curs (' + active.length + ')');
      active.forEach(d => {
        const pct = Math.round((d.progress || 0) * 100);
        const card = h('div', { class: 'dl-card' });
        card.appendChild(h('div', { class: 'dl-top' },
          h('div', { class: 'dl-icon', html: icon(ViewsDownloads.kindIcon(d.kind), 19) }),
          h('div', { class: 'dl-main' },
            h('div', { class: 'dl-title', text: d.title || 'Se pregătește…' }),
            h('div', { class: 'dl-sub', text: d.status === 'queued' ? 'În așteptare' :
              (d.speed ? d.speed + (d.eta > 0 ? ' · ETA ' + fmtDur(d.eta) : '') : 'Se conectează…') })
          ),
          h('button', {
            class: 'dl-x', html: icon('x', 15),
            onclick: () => {
              Api.downloadCancel(d.id);
              UI.toast('Anulat');
            }
          })
        ));
        card.appendChild(h('div', { class: 'dl-bar' }, h('div', { style: 'width:' + pct + '%' })));
        card.appendChild(h('div', { class: 'dl-stats' },
          h('span', { text: pct + '%' }),
          h('span', { text: d.size > 0 ? fmtBytes(d.size) : '' }),
          h('span', { text: d.format || '' })));
        sec.shelf.appendChild(card);
      });
      view.appendChild(sec.el);

      /* auto-refresh while active */
      if (this._timer) clearInterval(this._timer);
      this._timer = setInterval(() => {
        if (app.current !== 'downloads') {
          clearInterval(this._timer);
          this._timer = 0;
          return;
        }
        Api.downloadList().then(() => app.render());
      }, 1500);
    } else if (this._timer) {
      clearInterval(this._timer);
      this._timer = 0;
    }

    /* finished */
    if (finished.length) {
      const sec = UI.section('Finalizate (' + finished.length + ')');
      finished.forEach(d => {
        const card = h('div', { class: 'dl-card done' });
        card.appendChild(h('div', { class: 'dl-top' },
          h('div', { class: 'dl-icon', html: icon(ViewsDownloads.kindIcon(d.kind), 19) }),
          h('div', { class: 'dl-main' },
            h('div', { class: 'dl-title', text: d.title || d.id }),
            h('div', { class: 'dl-sub', text: (d.path || '').split('/').pop() + ' · ' + fmtBytes(d.size || 0) })
          ),
          h('div', { class: 'r-end' },
            h('button', {
              class: 'mp-btn', style: 'width:34px;height:34px',
              html: icon('play', 14),
              onclick: () => ViewsDownloads.openFinished(d)
            }),
            h('button', {
              class: 'mp-btn', style: 'width:34px;height:34px',
              html: icon('trash', 14),
              onclick: () => {
                Api.downloadRemove(d.id, true);
                UI.toast('Șters');
                setTimeout(() => ViewsDownloads.refresh(), 200);
              }
            })
          )
        ));
        sec.shelf.appendChild(card);
      });
      view.appendChild(sec.el);
    }
  }
});
