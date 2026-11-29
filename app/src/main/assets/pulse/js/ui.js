/* ═══════════════════════════════════════════════════════
   PULSE ui — reusable components & render helpers
   ═══════════════════════════════════════════════════════ */
'use strict';

const UI = {};

/* ---------- toast ---------- */

UI.toast = function (msg, ms) {
  const root = $('#toast-root');
  const t = h('div', { class: 'toast', text: msg });
  root.appendChild(t);
  setTimeout(() => {
    t.classList.add('out');
    setTimeout(() => t.remove(), 350);
  }, ms || 2400);
};

/* ---------- bottom sheet ---------- */

UI.sheet = function (opts) {
  const root = $('#sheet-root');
  const ov = h('div', { class: 'overlay' });
  const sheet = h('div', { class: 'sheet' + (opts.full ? ' full' : '') });
  if (opts.full) ov.classList.add('full');
  sheet.appendChild(h('div', { class: 'grab' }));
  const body = h('div', { class: 'sheet-body' });
  sheet.appendChild(body);
  ov.appendChild(sheet);
  root.appendChild(ov);

  requestAnimationFrame(() => ov.classList.add('show'));

  const close = () => {
    ov.classList.remove('show');
    setTimeout(() => ov.remove(), 380);
    if (opts.onClose) opts.onClose();
  };
  ov.addEventListener('click', e => {
    if (e.target === ov) close();
  });
  sheet.addEventListener('touchstart', e => {
    if (e.target.closest('input, button, .no-drag')) return;
    const startY = e.touches[0].clientY;
    let moved = false;
    const move = ev => {
      const dy = ev.touches[0].clientY - startY;
      if (dy > 8) {
        moved = true;
        sheet.style.transition = 'none';
        sheet.style.transform = 'translateY(' + Math.max(0, dy) + 'px)';
      }
    };
    const end = ev => {
      sheet.removeEventListener('touchmove', move);
      sheet.removeEventListener('touchend', end);
      const dy = ev.changedTouches[0].clientY - startY;
      sheet.style.transition = '';
      sheet.style.transform = '';
      if (dy > 110) close();
      else if (moved) sheet.style.transform = 'translateY(100%)';
      requestAnimationFrame(() => { sheet.style.transform = ''; });
    };
    sheet.addEventListener('touchmove', move, { passive: true });
    sheet.addEventListener('touchend', end);
  });

  if (opts.render) opts.render(body, close);
  return { close, body, ov };
};

/* ---------- card builders ---------- */

UI.posterCard = function (item, onOpen) {
  const badge = item.year ? h('span', { class: 'p-badge', text: item.year }) : null;
  const img = h('div', { class: 'p-img' });
  if (item.poster) {
    const i = h('img', {
      src: item.poster.startsWith('http') ? RES.proxy(item.poster) : item.poster,
      style: 'width:100%;height:100%;object-fit:cover;display:block',
      onerror() { this.remove(); }
    });
    img.appendChild(i);
  } else {
    img.style.background = artGradient(item.title || item.id);
  }
  const card = h('div', {
    class: 'poster',
    onclick: () => onOpen && onOpen(item)
  },
    h('div', { class: 'p-img' }, img, badge),
    h('div', { class: 'p-title', text: item.title || '—' }),
    item.creator || item.uploader ? h('div', { class: 'p-sub', text: item.creator || item.uploader }) : null
  );
  // replace double p-img nesting (img wrapper inside)
  return card;
};

UI.squareCard = function (item, onOpen) {
  const img = h('div', { class: 'p-img' });
  if (item.art) {
    img.appendChild(h('img', {
      src: item.art,
      style: 'width:100%;height:100%;object-fit:cover;display:block',
      onerror() { this.remove(); }
    }));
  } else {
    img.style.background = artGradient(item.album || item.title || item.id);
  }
  return h('div', { class: 'sq', onclick: () => onOpen && onOpen(item) },
    img,
    h('div', { class: 'p-title', text: item.title || item.album || '—' }),
    item.sub ? h('div', { class: 'p-sub', text: item.sub }) : null
  );
};

UI.wideCard = function (item, onOpen) {
  const imgWrap = h('div', { class: 'p-img' });
  if (item.thumb) {
    imgWrap.appendChild(h('img', {
      src: item.thumb.startsWith('http') ? RES.proxy(item.thumb) : item.thumb,
      style: 'width:100%;height:100%;object-fit:cover;display:block',
      onerror() { this.remove(); }
    }));
  } else {
    imgWrap.style.background = artGradient(item.title || item.id);
  }
  if (item.duration) {
    imgWrap.appendChild(h('span', { class: 'p-dur', text: fmtDur(item.duration) }));
  }
  const prog = item.progressPct != null ? h('div', { class: 'p-progress' }, h('div', { style: 'width:' + item.progressPct + '%' })) : null;
  return h('div', { class: 'wide', onclick: () => onOpen && onOpen(item) },
    imgWrap, prog,
    h('div', { class: 'p-title', text: item.title || '—' }),
    item.sub ? h('div', { class: 'p-sub', text: item.sub }) : null
  );
};

UI.row = function (opts) {
  const art = h('div', { class: 'r-art' });
  if (opts.art) {
    art.appendChild(h('img', {
      src: opts.art,
      style: 'width:100%;height:100%;object-fit:cover;display:block',
      onerror() { this.remove(); }
    }));
  } else if (opts.iconName) {
    art.innerHTML = icon(opts.iconName, 20);
  } else {
    art.style.background = artGradient(opts.title || '');
  }
  const main = h('div', { class: 'r-main' },
    h('div', { class: 'r-title', text: opts.title || '—' }),
    opts.sub ? h('div', { class: 'r-sub', text: opts.sub }) : null
  );
  const end = h('div', { class: 'r-end' },
    opts.playing ? h('div', { class: 'r-eq' }, h('i'), h('i'), h('i')) : null,
    opts.end != null ? h('span', { class: 'r-dur', text: opts.end }) : null
  );
  return h('div', {
    class: 'row' + (opts.playing ? ' playing' : ''),
    onclick: opts.onclick
  }, art, main, end);
};

/* ---------- shelves / grids ---------- */

UI.section = function (title, moreFn, moreLabel) {
  const head = h('div', { class: 'section-head' },
    h('div', { class: 'section-title', text: title })
  );
  if (moreFn) {
    head.appendChild(h('button', {
      class: 'section-more', text: moreLabel || 'Vezi tot',
      onclick: moreFn
    }));
  }
  const shelf = h('div', { class: 'shelf' });
  return { el: h('div', { class: 'section' }, head, shelf), shelf };
};

UI.skeletonShelf = function (kind) {
  const wrap = h('div', { class: 'sk-shelf' });
  for (let i = 0; i < 5; i++) {
    if (kind === 'wide') wrap.appendChild(h('div', { class: 'sk sk-wide' }));
    else if (kind === 'sq') wrap.appendChild(h('div', { class: 'sk', style: 'width:132px;aspect-ratio:1' }));
    else wrap.appendChild(h('div', { class: 'sk', style: 'width:128px;aspect-ratio:2/3' }));
  }
  return wrap;
};

UI.skeletonRows = function (n) {
  const wrap = h('div');
  for (let i = 0; i < (n || 6); i++) {
    wrap.appendChild(h('div', { class: 'row' },
      h('div', { class: 'sk', style: 'width:50px;height:50px;border-radius:12px' }),
      h('div', { class: 'r-main' },
        h('div', { class: 'sk sk-line', style: 'width:55%' }),
        h('div', { class: 'sk sk-line', style: 'width:35%' })
      )
    ));
  }
  return wrap;
};

/* ---------- empty state ---------- */

UI.empty = function (iconName, title, text, actionLabel, actionFn) {
  return h('div', { class: 'empty' },
    h('div', { class: 'e-glow', html: icon(iconName, 34) }),
    h('div', { class: 'e-title', text: title }),
    text ? h('div', { class: 'e-text', text }) : null,
    actionLabel ? h('button', { class: 'btn btn-primary btn-sm', text: actionLabel, onclick: actionFn }) : null
  );
};

/* ---------- misc ---------- */

UI.greeting = function () {
  const hr = new Date().getHours();
  if (hr < 5) return 'Noapte bună';
  if (hr < 12) return 'Bună dimineața';
  if (hr < 18) return 'Bună ziua';
  return 'Bună seara';
};

UI.setNavBadge = function (n) {
  const el = $('.tab[data-route="downloads"] .badge-slot');
  if (el) el.setAttribute('data-badge', n > 0 ? String(n) : '');
};

UI.hero = function (slides, onOpen) {
  if (!slides || !slides.length) return null;
  let idx = 0;
  const hero = h('div', { class: 'hero' });
  const dots = h('div', { class: 'h-dots' });
  const img = h('div', { class: 'h-img' });
  const kicker = h('div', { class: 'h-kicker' });
  const title = h('div', { class: 'h-title' });
  const meta = h('div', { class: 'h-meta' });
  const playBtn = h('button', {
    class: 'btn btn-primary',
    html: icon('play', 16) + '<span>Redă</span>'
  });
  const infoBtn = h('button', {
    class: 'btn btn-ghost',
    html: icon('list', 16) + '<span>Detalii</span>'
  });

  function render(i) {
    const s = slides[i];
    img.style.backgroundImage = 'none';
    img.style.background = '';
    if (s.poster) {
      const url = s.poster.startsWith('http') ? RES.proxy(s.poster) : s.poster;
      const pre = new Image();
      pre.onload = () => { img.style.background = 'url(' + url + ') center / cover'; };
      pre.src = url;
      img.style.background = artGradient(s.title);
    } else {
      img.style.background = artGradient(s.title);
    }
    kicker.textContent = s.kicker || 'Recomandat';
    title.textContent = s.title || '';
    meta.innerHTML = '';
    [s.year, s.creator, s.kindLabel].filter(Boolean).forEach(m => {
      meta.appendChild(h('span', { class: 'm', text: m }));
    });
    dots.innerHTML = '';
    slides.forEach((_, j) => dots.appendChild(h('i', { class: j === i ? 'on' : '' })));
    playBtn.onclick = e => { e.stopPropagation(); onOpen(s, 'play'); };
    infoBtn.onclick = e => { e.stopPropagation(); onOpen(s, 'info'); };
  }

  hero.appendChild(img);
  hero.appendChild(dots);
  hero.appendChild(h('div', { class: 'h-content' },
    kicker, title, meta,
    h('div', { class: 'h-actions' }, playBtn, infoBtn)
  ));
  hero.onclick = () => onOpen(slides[idx], 'info');

  render(0);
  const timer = setInterval(() => {
    idx = (idx + 1) % slides.length;
    render(idx);
  }, 6500);

  hero._destroy = () => clearInterval(timer);
  return hero;
};

UI.chips = function (items, activeId, onPick) {
  const wrap = h('div', { class: 'chips' });
  items.forEach(it => {
    wrap.appendChild(h('button', {
      class: 'chip' + (it.id === activeId ? ' on' : ''),
      onclick: () => onPick(it.id)
    }, it.label, it.count != null ? h('span', { class: 'cnt', text: it.count }) : null));
  });
  return wrap;
};

UI.seg = function (items, activeId, onPick) {
  const wrap = h('div', { class: 'seg' + (items.length === 2 ? ' cols-2' : '') });
  const thumb = h('div', { class: 'seg-thumb' });
  wrap.appendChild(thumb);
  let activeIdx = Math.max(0, items.findIndex(i => i.id === activeId));
  items.forEach((it, i) => {
    wrap.appendChild(h('button', {
      class: i === activeIdx ? 'on' : '',
      onclick: () => {
        activeIdx = i;
        thumb.style.transform = 'translateX(' + (i * 100) + '%)';
        $$('button', wrap).forEach((b, j) => b.classList.toggle('on', j === i));
        onPick(it.id);
      }
    }, it.label, it.count != null ? h('span', { class: 'cnt', text: it.count }) : null));
  });
  requestAnimationFrame(() => {
    thumb.style.transform = 'translateX(' + (activeIdx * 100) + '%)';
  });
  return wrap;
};

UI.searchbar = function (placeholder, onInput, onSubmit) {
  const input = h('input', {
    type: 'search', placeholder: placeholder || 'Caută…',
    enterkeyhint: 'search'
  });
  const clearBtn = h('button', {
    class: 'sb-clear hidden',
    html: icon('x', 12),
    onclick: () => { input.value = ''; clearBtn.classList.add('hidden'); onInput(''); input.focus(); }
  });
  input.addEventListener('input', debounce(() => {
    clearBtn.classList.toggle('hidden', !input.value);
    onInput(input.value);
  }, 350));
  input.addEventListener('keydown', e => {
    if (e.key === 'Enter' && onSubmit) { onSubmit(input.value); input.blur(); }
  });
  return h('div', { class: 'searchbar' },
    h('span', { html: icon('search', 18) }),
    input, clearBtn
  );
};

UI.magnetLink = function (title, sub, iconName, onclick) {
  return h('div', { class: 'pill-link', onclick },
    h('span', { html: icon(iconName, 18) }),
    h('div', { class: 'pl-main' },
      h('div', { class: 'pl-t', text: title }),
      sub ? h('div', { class: 'pl-s', text: sub }) : null
    ),
    h('span', { html: icon('back', 16), style: 'transform:rotate(180deg);display:flex' })
  );
};
