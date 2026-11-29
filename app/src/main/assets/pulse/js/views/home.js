/* ═══════════════════════════════════════════════════════
   PULSE home view — greeting, hero, shelves
   ═══════════════════════════════════════════════════════ */
'use strict';

app.register('home', {
  render(view) {
    /* greeting */
    view.appendChild(h('div', { class: 'greeting' },
      h('div', { class: 'g-hi', text: UI.greeting() }),
      h('div', { class: 'g-sub', text: app.info && app.info.ytdlpReady ? 'Motor yt-dlp pregătit · ' + (app.info.ytdlpVersion || 'yt-dlp') : 'Se pornește motorul yt-dlp…' })
    ));

    /* hero from home shelves or local videos */
    const shelves = (S.homeShelves && S.homeShelves.shelves) || [];
    const featured = [];
    shelves.forEach(sh => (sh.items || []).slice(0, 3).forEach(it => {
      if (featured.length < 5) featured.push({
        id: it.id, provider: it.provider, title: it.title,
        poster: it.poster, year: it.year, creator: it.creator,
        kicker: sh.title
      });
    }));
    if (featured.length === 0 && S.videos.length) {
      S.videos.slice(0, 4).forEach(v => {
        if (featured.length < 4) featured.push({
          id: v.id, provider: 'local', title: v.title,
          thumb: RES.videoThumb(v.id), poster: null,
          duration: v.duration, kicker: 'Din biblioteca ta'
        });
      });
    }
    if (featured.length) {
      const hero = UI.hero(featured, (item, action) => {
        if (item.provider === 'local') {
          app.go('library');
        } else {
          Detail.open(item.provider, item.id);
        }
      });
      if (hero) { app.hero = hero; view.appendChild(hero); }
    } else {
      view.appendChild(UI.skeletonShelf('wide'));
    }

    /* quick links */
    view.appendChild(h('div', { style: 'height:18px' }));
    view.appendChild(UI.magnetLink(
      S.music.length + ' melodii locale', 'Redă muzica din device', 'music',
      () => { app.go('library'); LibraryView.setTab('music'); }
    ));
    view.appendChild(UI.magnetLink(
      S.videos.length + ' videoclipuri', 'Filme, seriale și anime', 'film',
      () => { app.go('library'); LibraryView.setTab('movies'); }
    ));
    view.appendChild(UI.magnetLink(
      S.books.length + ' cărți', 'Reader: CBZ, PDF, EPUB', 'book',
      () => { app.go('library'); LibraryView.setTab('reader'); }
    ));

    /* continue watching */
    const cont = Object.keys(S.videoProgress)
      .map(k => S.videoProgress[k])
      .filter(p => p && p.position > 10000 && !(p.duration > 0 && p.position > p.duration * 0.96));
    if (cont.length) {
      const sec = UI.section('Continuă să vizionezi', () => { app.go('library'); LibraryView.setTab('movies'); });
      cont.slice(0, 6).forEach(p => {
        const pct = p.duration > 0 ? Math.round(p.position / p.duration * 100) : 0;
        sec.shelf.appendChild(UI.wideCard({
          title: p.title || 'Redare',
          thumb: null,
          progressPct: pct,
          sub: fmtMs(p.position) + ' / ' + fmtMs(p.duration),
          duration: null
        }, () => {
          UI.toast('Deschide din Local pentru a relua');
          app.go('library');
          LibraryView.setTab('movies');
        }));
      });
      view.appendChild(sec.el);
    }

    /* shelves from provider engine */
    if (shelves.length) {
      shelves.forEach(sh => {
        const sec = UI.section(sh.title, () => app.go('discover'));
        (sh.items || []).slice(0, 12).forEach(it => {
          sec.shelf.appendChild(UI.posterCard(it, item => Detail.open(item.provider, item.id)));
        });
        view.appendChild(sec.el);
      });
    } else if (!Api.isNative) {
      /* demo shelves */
      DEMO.shelves.shelves.forEach(sh => {
        const sec = UI.section(sh.title, () => app.go('discover'));
        sh.items.forEach(it => {
          sec.shelf.appendChild(UI.posterCard(it, item => {
            UI.toast('Mod demo — deschide în aplicația PULSE');
          }));
        });
        view.appendChild(sec.el);
      });
    } else if (!S.homeShelves) {
      const sk = UI.section('Se încarcă recomandările…');
      sk.shelf.appendChild(UI.skeletonShelf('poster'));
      view.appendChild(sk.el);
    }

    /* recently added music */
    if (S.music.length) {
      const recent = S.music.slice(0, 14);
      const sec = UI.section('Adăugate recent', () => { app.go('library'); LibraryView.setTab('music'); });
      recent.forEach(t => {
        sec.shelf.appendChild(UI.squareCard({
          id: t.id, art: null, title: t.title,
          sub: t.artist, album: t.album
        }, () => Player.playTrack(t, recent)));
      });
      view.appendChild(sec.el);
    }
  }
});
