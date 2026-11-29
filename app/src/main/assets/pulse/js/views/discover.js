/* ═══════════════════════════════════════════════════════
   PULSE discover view — provider catalogs + yt-dlp search
   ═══════════════════════════════════════════════════════ */
'use strict';

const Discover = {
  catalog: 'ia-featured',
  page: 1,
  items: [],
  hasMore: true,
  loading: false,
  mode: 'catalog', // catalog | ytdlp
  ytdlpResults: []
};

const IA_CATALOGS = [
  { id: 'ia-featured', label: 'Filme clasice' },
  { id: 'ia-scifi', label: 'Sci-Fi & Horror' },
  { id: 'ia-animation', label: 'Animație' },
  { id: 'ia-noir', label: 'Film Noir' },
  { id: 'ia-tv', label: 'Seriale' },
  { id: 'ia-live', label: 'Concerte' },
  { id: 'ia-books', label: 'Cărți' }
];

app.register('discover', {
  render(view) {
    view.appendChild(UI.searchbar(
      'Caută pe YouTube sau lipește un link…',
      null,
      q => Discover.ytdlp(q)
    ));

    /* mode: catalog chips or ytdlp results */
    if (Discover.mode === 'ytdlp') {
      this.renderYtdlp(view);
      return;
    }

    view.appendChild(UI.chips(IA_CATALOGS, Discover.catalog, id => {
      Discover.catalog = id;
      Discover.page = 1;
      Discover.items = [];
      Discover.hasMore = true;
      app.render();
    }));

    const grid = h('div', { class: 'grid grid-posters' });
    view.appendChild(grid);
    Discover.gridEl = grid;

    if (!Discover.items.length && !Discover.loading) {
      Discover.loadMore();
    } else {
      Discover.items.forEach(it => grid.appendChild(UI.posterCard(it, item => Detail.open(item.provider, item.id))));
      if (Discover.hasMore) this.addSentinel(view);
    }
  },

  addSentinel(view) {
    const sentinel = h('div', { style: 'height:2px' });
    view.appendChild(sentinel);
    if (Discover._io) Discover._io.disconnect();
    Discover._io = new IntersectionObserver(entries => {
      if (entries[0].isIntersecting) Discover.loadMore();
    }, { rootMargin: '400px' });
    Discover._io.observe(sentinel);
  },

  renderYtdlp(view) {
    const bar = h('div', { class: 'chips', style: 'padding:8px 18px 4px' },
      h('button', {
        class: 'chip on', text: '← Cataloage',
        onclick: () => { Discover.mode = 'catalog'; app.render(); }
      })
    );
    view.appendChild(bar);
    if (Discover.ytdlpLoading) {
      view.appendChild(UI.skeletonRows(6));
      return;
    }
    if (!Discover.ytdlpResults.length) {
      view.appendChild(UI.empty('search', 'Niciun rezultat', 'Încearcă alt termen de căutare.'));
      return;
    }
    const list = h('div', { class: 'list' });
    Discover.ytdlpResults.forEach(r => {
      const img = h('img', {
        src: r.thumbnail ? RES.proxy(r.thumbnail) : '',
        style: 'width:100%;height:100%;object-fit:cover;display:block',
        onerror() { this.remove(); }
      });
      list.appendChild(UI.row({
        art: img.src ? img : null,
        iconName: img.src ? null : 'video',
        title: r.title,
        sub: (r.uploader || '') + (r.duration ? ' · ' + fmtDur(r.duration) : ''),
        playing: false,
        end: fmtDur(r.duration),
        onclick: () => Detail.openYtdlp(r)
      }));
    });
    view.appendChild(list);
  },

  async loadMore() {
    if (Discover.loading || !Discover.hasMore) return;
    Discover.loading = true;
    const r = await Api.engineBrowse('ia', Discover.catalog, Discover.page);
    Discover.loading = false;
    if (r && r.items) {
      Discover.items = Discover.items.concat(r.items);
      Discover.hasMore = !!r.hasMore;
    }
    if (app.current === 'discover') app.render();
  },

  async ytdlp(q) {
    if (!q || !q.trim()) return;
    q = q.trim();
    Discover.mode = 'ytdlp';
    Discover.ytdlpLoading = true;
    Discover.ytdlpResults = [];
    app.render();
    const r = await Api.ytdlpSearch(q);
    Discover.ytdlpLoading = false;
    if (r && r.items) Discover.ytdlpResults = r.items;
    if (!r || (r && r.error)) UI.toast((r && r.error) || 'Căutarea a eșuat');
    if (app.current === 'discover') app.render();
  }
});
