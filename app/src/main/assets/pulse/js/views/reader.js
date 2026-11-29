/* ═══════════════════════════════════════════════════════
   PULSE reader — immersive book reader for CBZ / PDF / EPUB
   with paginated + webtoon modes, chapters and progress.
   ═══════════════════════════════════════════════════════ */
'use strict';

const Reader = {
  book: null,
  meta: null,
  page: 0,
  chapter: 0,
  total: 1,
  mode: 'paginated', // paginated | webtoon | epub
  uiVisible: false,
  dim: 0,
  pagesCache: new Map(),

  open(book) {
    this.book = book;
    this.meta = null;
    this.page = 0;
    this.chapter = 0;
    this.mode = 'paginated';
    this.uiVisible = false;
    this.dim = parseInt(localStorage.getItem('pulse.rdim') || '0', 10);

    const rd = $('#reader');
    rd.classList.remove('hidden');
    requestAnimationFrame(() => rd.classList.add('ui'));

    const saved = S.readerProgress[book.id];
    if (saved) {
      this.page = saved.page || 0;
      this.chapter = saved.chapter || 0;
    }

    $('#rd-title').textContent = book.title || 'Carte';
    $('#rd-sub').textContent = 'Se încarcă…';
    this.applyDim();

    Api.readerMeta(book.id).then(meta => {
      if (!meta || meta.error) {
        this.showError(meta ? meta.error : 'Cartea nu a putut fi deschisă');
        return;
      }
      this.meta = meta;
      if (meta.type === 'epub' && meta.chapters) {
        this.mode = 'epub';
        this.total = meta.chapters.length;
        if (this.chapter >= this.total) this.chapter = 0;
        this.loadEpubChapter();
      } else if (meta.pages && meta.pages > 0) {
        this.total = meta.pages;
        if (this.page >= this.total) this.page = 0;
        this.loadPage();
      } else {
        this.showError('Format nesuportat');
      }
    });
  },

  showError(msg) {
    $('#rd-sub').textContent = '';
    const stage = $('#rd-stage');
    stage.innerHTML = '';
    stage.appendChild(UI.empty('book', 'Eroare', msg || 'Cartea nu poate fi afișată.'));
  },

  /* ---------- paginated / webtoon (images) ---------- */

  loadPage() {
    if (this.mode === 'paginated') {
      const stage = $('#rd-stage');
      const w = Math.min(window.innerWidth * (window.devicePixelRatio || 1), 1200);
      const url = RES.bookPage(this.book.id, this.page, Math.round(w));
      const img = h('img', { class: 'rd-page', src: url });
      img.onerror = () => {
        if (this.page < this.total - 1) {
          this.page++;
          this.saveProgress();
          this.loadPage();
        }
      };
      stage.innerHTML = '';
      stage.appendChild(img);
      this.preload(this.page + 1, w);
      this.preload(this.page + 2, w);
    }
    this.updateHud();
  },

  preload(n, w) {
    if (n >= this.total) return;
    const url = RES.bookPage(this.book.id, n, Math.round(w));
    const img = new Image();
    img.src = url;
  },

  setWebtoon() {
    this.mode = 'webtoon';
    const stage = $('#rd-stage');
    stage.innerHTML = '';
    const wrap = h('div', { class: 'rd-webtoon' });
    const w = Math.min(window.innerWidth * (window.devicePixelRatio || 1), 1200);
    const start = Math.max(0, this.page - 1);
    for (let i = start; i < this.total; i++) {
      wrap.appendChild(h('img', { src: RES.bookPage(this.book.id, i, Math.round(w)) }));
    }
    stage.appendChild(w);
    /* scroll to current page */
    setTimeout(() => {
      const imgs = wrap.querySelectorAll('img');
      if (imgs[this.page - start]) {
        stage.scrollTop = imgs[this.page - start].offsetTop - 10;
      }
    }, 200);
    /* track scroll → page */
    stage.onscroll = () => {
      const imgs = wrap.querySelectorAll('img');
      for (let i = 0; i < imgs.length; i++) {
        if (imgs[i].offsetTop > stage.scrollTop + stage.clientHeight * 0.4) break;
        this.page = start + i;
      }
      this.updateHud(false);
    };
    this.updateHud();
  },

  setPaginated() {
    this.mode = 'paginated';
    const stage = $('#rd-stage');
    stage.onscroll = null;
    this.loadPage();
  },

  toggleMode() {
    if (this.meta && this.meta.type === 'epub') return;
    if (this.mode === 'webtoon') this.setPaginated();
    else this.setWebtoon();
  },

  /* ---------- epub ---------- */

  loadEpubChapter() {
    const stage = $('#rd-stage');
    stage.innerHTML = '';
    const holder = h('div', { class: 'rd-epub' });
    holder.textContent = 'Se încarcă capitolul…';
    stage.appendChild(holder);

    Api.epubChapter(this.book.id, this.chapter).then(r => {
      if (!r || r.error) {
        holder.textContent = '';
        holder.appendChild(UI.empty('book', 'Capitol indisponibil', r ? r.error : 'Eroare'));
        return;
      }
      holder.innerHTML = r.html;
      /* restore scroll position */
      const saved = S.readerProgress[this.book.id];
      if (saved && saved.chapter === this.chapter && saved.scroll) {
        setTimeout(() => { stage.scrollTop = saved.scroll; }, 100);
      }
      /* track scroll for progress */
      stage.onscroll = () => {
        const max = stage.scrollHeight - stage.clientHeight;
        if (max > 0 && stage.scrollTop > max - 60) {
          /* near end → preload next chapter hint */
        }
        this.saveProgress(stage.scrollTop);
      };
    });
    this.updateHud();
  },

  epubChapterSheet() {
    if (!this.meta || !this.meta.chapters) return;
    UI.sheet({
      render(body) {
        body.appendChild(h('div', { class: 'sheet-head' },
          h('div', { class: 'sh-title', text: 'Cuprins (' + Reader.meta.chapters.length + ' capitole)' })));
        const list = h('div', { class: 'list' });
        Reader.meta.chapters.forEach((c, i) => {
          list.appendChild(UI.row({
            iconName: 'book',
            title: c,
            sub: 'Capitol ' + (i + 1),
            playing: i === Reader.chapter,
            end: '',
            onclick: () => {
              Reader.chapter = i;
              Reader.page = 0;
              Reader.saveProgress();
              Reader.loadEpubChapter();
            }
          }));
        });
        body.appendChild(list);
      }
    });
  },

  /* ---------- navigation ---------- */

  next() {
    if (this.mode === 'epub') {
      if (this.chapter < this.total - 1) {
        this.chapter++;
        this.page = 0;
        this.saveProgress();
        this.loadEpubChapter();
      }
      return;
    }
    if (this.page < this.total - 1) {
      this.page++;
      this.saveProgress();
      if (this.mode === 'paginated') this.loadPage();
      else this.setWebtoon();
    }
  },

  prev() {
    if (this.mode === 'epub') {
      if (this.chapter > 0) {
        this.chapter--;
        this.page = 0;
        this.saveProgress();
        this.loadEpubChapter();
      }
      return;
    }
    if (this.page > 0) {
      this.page--;
      this.saveProgress();
      if (this.mode === 'paginated') this.loadPage();
      else this.setWebtoon();
    }
  },

  saveProgress(scroll) {
    if (!this.book) return;
    const prog = {
      page: this.page,
      chapter: this.chapter,
      total: this.total,
      updatedAt: Date.now()
    };
    if (scroll != null) prog.scroll = scroll;
    Api.readerProgress(this.book.id, JSON.stringify(prog));
  },

  updateHud(slider) {
    $('#rd-sub').textContent = this.mode === 'epub'
      ? (this.meta && this.meta.chapters ? this.meta.chapters[this.chapter] : 'Capitol ' + (this.chapter + 1))
      : ('Pagina ' + (this.page + 1) + ' / ' + this.total);

    const s = $('#rd-slider');
    if (this.mode === 'epub') {
      s.max = Math.max(1, this.total - 1);
      s.value = this.chapter;
      s.style.setProperty('--rd-fill', (this.total > 1 ? this.chapter / (this.total - 1) * 100 : 0) + '%');
    } else {
      s.max = Math.max(1, this.total - 1);
      s.value = this.page;
      s.style.setProperty('--rd-fill', (this.total > 1 ? this.page / (this.total - 1) * 100 : 0) + '%');
    }
  },

  /* ---------- UI toggles ---------- */

  toggleUI() {
    this.uiVisible = !this.uiVisible;
    $('#reader').classList.toggle('ui', this.uiVisible);
  },

  applyDim() {
    $('#rd-dim').style.opacity = this.dim / 100;
  },

  adjustDim(delta) {
    this.dim = Math.max(0, Math.min(90, this.dim + delta));
    localStorage.setItem('pulse.rdim', String(this.dim));
    this.applyDim();
    UI.toast(this.dim > 0 ? 'Luminozitate -' + this.dim + '%' : 'Luminozitate normală');
  },

  close() {
    this.saveProgress();
    $('#reader').classList.remove('ui');
    const rd = $('#reader');
    rd.classList.add('hidden');
    $('#rd-stage').innerHTML = '';
    $('#rd-stage').onscroll = null;
    this.book = null;
    this.meta = null;
    if (app.current === 'library') app.render();
  },

  wire() {
    $('#rd-back').addEventListener('click', () => this.close());
    $('#rd-toc').addEventListener('click', () => this.epubChapterSheet());
    $('#rd-mode').addEventListener('click', () => this.toggleMode());
    $('#rd-bright').addEventListener('click', () => this.adjustDim(15));

    const stage = $('#rd-stage');
    /* tap zones: left 33% prev, right 33% next, center toggle UI */
    stage.addEventListener('click', e => {
      if (e.target.closest('a')) return;
      const x = e.clientX;
      const w = window.innerWidth;
      if (this.mode === 'epub') {
        this.toggleUI();
        return;
      }
      if (x < w * 0.3) this.prev();
      else if (x > w * 0.7) this.next();
      else this.toggleUI();
    });

    const s = $('#rd-slider');
    s.addEventListener('input', () => {
      const v = parseInt(s.value, 10);
      $('#rd-sub').textContent = this.mode === 'epub'
        ? 'Capitol ' + (v + 1)
        : 'Pagina ' + (v + 1) + ' / ' + this.total;
    });
    s.addEventListener('change', () => {
      const v = parseInt(s.value, 10);
      if (this.mode === 'epub') {
        this.chapter = v;
        this.loadEpubChapter();
      } else {
        this.page = v;
        if (this.mode === 'paginated') this.loadPage();
        else this.setWebtoon();
      }
      this.saveProgress();
    });
  }
};
