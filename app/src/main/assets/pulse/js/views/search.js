/* ═══════════════════════════════════════════════════════
   PULSE search view — unified local + online search
   ═══════════════════════════════════════════════════════ */
'use strict';

const SearchView = {
  query: '',
  onlineResults: null,
  loading: false,
  recent: JSON.parse(localStorage.getItem('pulse.recentSearches') || '[]')
};

app.register('search', {
  render(view) {
    view.appendChild(UI.searchbar(
      'Melodii, filme, cărți, YouTube…',
      q => SearchView.filterLocal(q),
      q => SearchView.submit(q)
    ));

    if (!SearchView.query && !SearchView.loading) {
      this.renderIdle(view);
      return;
    }

    /* local results */
    const q = SearchView.query.toLowerCase();
    if (q) {
      const musicHits = S.music.filter(t =>
        (t.title || '').toLowerCase().includes(q) ||
        (t.artist || '').toLowerCase().includes(q) ||
        (t.album || '').toLowerCase().includes(q)).slice(0, 8);
      const videoHits = S.videos.filter(v =>
        (v.title || '').toLowerCase().includes(q)).slice(0, 6);
      const bookHits = S.books.filter(b =>
        (b.title || '').toLowerCase().includes(q)).slice(0, 6);

      if (musicHits.length) {
        const sec = UI.section('Melodii locale');
        musicHits.forEach(t => {
          sec.shelf.appendChild(UI.squareCard({
            id: t.id, title: t.title, sub: t.artist, album: t.album
          }, () => Player.playTrack(t, musicHits)));
        });
        view.appendChild(sec.el);
      }
      if (videoHits.length) {
        const sec = UI.section('Video locale');
        videoHits.forEach(v => {
          sec.shelf.appendChild(UI.wideCard({
            title: v.title, thumb: RES.videoThumb(v.id),
            duration: (v.duration || 0) / 1000
          }, () => Player.playVideo(v)));
        });
        view.appendChild(sec.el);
      }
      if (bookHits.length) {
        const sec = UI.section('Cărți');
        bookHits.forEach(b => {
          sec.shelf.appendChild(UI.posterCard({
            id: b.id, provider: 'book', title: b.title
          }, () => Reader.open(b)));
        });
        view.appendChild(sec.el);
      }
      if (!musicHits.length && !videoHits.length && !bookHits.length && !SearchView.loading && !SearchView.onlineResults) {
        view.appendChild(UI.empty('search', 'Nimic local', 'Caută online cu motorul yt-dlp mai jos.'));
      }
    }

    /* online results */
    if (SearchView.loading) {
      view.appendChild(UI.skeletonRows(5));
    } else if (SearchView.onlineResults && SearchView.onlineResults.length) {
      const sec = UI.section('Rezultate YouTube (yt-dlp)');
      SearchView.onlineResults.forEach(r => {
        sec.shelf.appendChild(UI.wideCard({
          title: r.title,
          thumb: r.thumbnail,
          duration: r.duration,
          sub: r.uploader
        }, () => Detail.openYtdlp(r)));
      });
      view.appendChild(sec.el);
    } else if (SearchView.onlineResults && !SearchView.onlineResults.length && q) {
      view.appendChild(UI.empty('wifi', 'Niciun rezultat online', 'Încearcă alt termen.'));
    }
  },

  renderIdle(view) {
    /* recent searches */
    if (SearchView.recent.length) {
      const sec = UI.section('Căutări recente', () => {
        SearchView.recent = [];
        localStorage.setItem('pulse.recentSearches', '[]');
        app.render();
      }, 'Șterge');
      SearchView.recent.forEach(q => {
        sec.shelf.appendChild(h('button', {
          class: 'chip',
          text: q,
          onclick: () => SearchView.submit(q)
        }));
      });
      view.appendChild(sec.el);
    }

    /* suggestions */
    const suggestions = ['lofi hip hop', 'film clasic', 'jazz relaxant', 'documentare', 'rock romanesc', 'pian'];
    const sec = UI.section('Încearcă');
    suggestions.forEach(q => {
      sec.shelf.appendChild(h('button', {
        class: 'chip',
        text: q,
        onclick: () => SearchView.submit(q)
      }));
    });
    view.appendChild(sec.el);
  },

  filterLocal(q) {
    SearchView.query = q.trim();
    SearchView.onlineResults = q.trim() ? SearchView.onlineResults : null;
    if (!q.trim()) {
      app.render();
      return;
    }
    /* live filter: re-render local sections only if not focused typing issue */
    app.render();
    /* keep input focused after re-render */
    const input = $('.searchbar input');
    if (input) {
      input.value = q;
      /* move caret to end */
      input.focus();
      input.setSelectionRange(q.length, q.length);
    }
  },

  async submit(q) {
    if (!q || !q.trim()) return;
    q = q.trim();
    SearchView.query = q;
    SearchView.recent = [q].concat(SearchView.recent.filter(x => x !== q)).slice(0, 8);
    localStorage.setItem('pulse.recentSearches', JSON.stringify(SearchView.recent));

    /* URL passthrough */
    if (/^https?:\/\//i.test(q)) {
      Detail.openUrl(q);
      return;
    }

    SearchView.loading = true;
    SearchView.onlineResults = null;
    app.render();
    const input = $('.searchbar input');
    if (input) input.value = q;

    const r = await Api.ytdlpSearch(q);
    SearchView.loading = false;
    SearchView.onlineResults = (r && r.items) || [];
    if (r && r.error) UI.toast(r.error);
    if (app.current === 'search') {
      app.render();
      const inp = $('.searchbar input');
      if (inp) {
        inp.value = q;
        inp.blur();
      }
    }
  }
});
