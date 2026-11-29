/* ═══════════════════════════════════════════════════════
   PULSE settings view — appearance, engine, providers, about
   ═══════════════════════════════════════════════════════ */
'use strict';

const SettingsView = {
  tmdbKey: ''
};

app.register('settings', {
  render(view) {
    this.renderAppearance(view);
    this.renderEngine(view);
    this.renderProviders(view);
    this.renderStorage(view);
    this.renderAbout(view);
  },

  /* ---------- appearance ---------- */

  renderAppearance(view) {
    const current = Api.getSetting('accent') || 'aurora';
    const accents = [
      { id: 'aurora', label: 'Aurora' },
      { id: 'ice', label: 'Ice' },
      { id: 'emerald', label: 'Emerald' },
      { id: 'sunset', label: 'Sunset' },
      { id: 'candy', label: 'Candy' }
    ];
    const group = h('div', { class: 'set-group' },
      h('div', { class: 'sg-title', text: 'Aspect' }),
      h('div', { class: 'set-card' },
        h('div', { class: 'set-row' },
          h('div', { class: 'sr-icon', html: icon('star', 17) }),
          h('div', { class: 'sr-main' },
            h('div', { class: 'sr-title', text: 'Culoare de accent' }),
            h('div', { class: 'sr-sub', text: 'Schimbă nuanța gradientului din toată aplicația.' }))
        ),
        h('div', { class: 'swatches' },
          accents.map(a => h('div', {
            class: 'swatch' + (current === a.id ? ' on' : ''),
            'data-accent': a.id,
            title: a.label,
            onclick: () => {
              Api.setSetting('accent', a.id);
              document.documentElement.setAttribute('data-accent', a.id);
              $$('.swatch').forEach(s => s.classList.toggle('on', s.dataset.accent === a.id));
              UI.toast('Accent: ' + a.label);
              Api.vibrate(10);
            }
          })))
        )
      )
    );
    view.appendChild(group);
  },

  /* ---------- engine ---------- */

  renderEngine(view) {
    const st = Api.ytdlpStatus();
    const group = h('div', { class: 'set-group' },
      h('div', { class: 'sg-title', text: 'Motor yt-dlp' })
    );
    const card = h('div', { class: 'set-card' });

    card.appendChild(h('div', { class: 'set-row' },
      h('div', { class: 'sr-icon', html: icon('video', 17) }),
      h('div', { class: 'sr-main' },
        h('div', { class: 'sr-title' },
          h('span', {
            class: 'dot ' + (st.ready ? 'ok' : st.failed ? 'err' : 'wait')
          }),
          st.ready ? 'Motor activ' : st.failed ? 'Motor indisponibil' : 'Se pornește…'),
        h('div', { class: 'sr-sub', text: st.ready ? 'Versiune yt-dlp: ' + (st.version || 'necunoscută') : 'Runtime-ul Python se extrage la prima pornire (~2s).' }))
      ),
      h('button', {
        class: 'btn btn-ghost btn-sm', text: 'Actualizează',
        onclick: e => {
          const btn = e.target.closest('button');
          btn.textContent = '…';
          btn.disabled = true;
          Api.ytdlpUpdate();
          UI.toast('Se actualizează yt-dlp în fundal…');
          setTimeout(() => { btn.textContent = 'Actualizează'; btn.disabled = false; }, 4000);
        }
      })
    ));

    /* TMDB key */
    SettingsView.tmdbKey = Api.getSetting('tmdb_key') || '';
    card.appendChild(h('div', { class: 'set-row', style: 'cursor:default' },
      h('div', { class: 'sr-icon', html: icon('film', 17) }),
      h('div', { class: 'sr-main' },
        h('div', { class: 'sr-title', text: 'Cheie TMDB (opțional)' }),
        h('div', { class: 'sr-sub', text: 'Activează catalogul TMDB în Descoperă. Cheie gratuită de pe themoviedb.org.' }))
    ));
    card.appendChild(h('div', { class: 'tmdb-input' },
      h('input', {
        type: 'text', placeholder: 'Cheia API TMDB',
        value: SettingsView.tmdbKey,
        oninput: e => { SettingsView.tmdbKey = e.target.value; },
        onchange: () => {
          Api.setSetting('tmdb_key', SettingsView.tmdbKey);
          UI.toast(SettingsView.tmdbKey ? 'Cheie TMDB salvată' : 'Cheie TMDB ștearsă');
        }
      }),
      h('button', {
        class: 'btn btn-primary btn-sm', text: 'Salvează',
        onclick: () => {
          Api.setSetting('tmdb_key', SettingsView.tmdbKey);
          UI.toast('Cheie TMDB salvată');
        }
      })
    ));

    group.appendChild(card);
    view.appendChild(group);
  },

  /* ---------- providers ---------- */

  renderProviders(view) {
    const group = h('div', { class: 'set-group' },
      h('div', { class: 'sg-title', text: 'Extensii (stil CloudStream)' })
    );
    const card = h('div', { class: 'set-card' });
    card.appendChild(h('div', { class: 'set-row', style: 'cursor:default' },
      h('div', { class: 'sr-icon', html: icon('open', 17) }),
      h('div', { class: 'sr-main' },
        h('div', { class: 'sr-title', text: 'Provideri activi' }),
        h('div', { class: 'sr-sub', text: 'Internet Archive + yt-dlp sunt integrate. Adaugă extensii CSX via JSON.' }))
    ));
    const list = h('div', { id: 'provider-list', style: 'padding:0 16px 8px' });
    card.appendChild(list);
    group.appendChild(card);
    view.appendChild(group);

    Api.engineProviders().then(r => {
      const items = (r && r.items) || [
        { id: 'ia', name: 'Internet Archive', builtin: true },
        { id: 'ytdlp', name: 'yt-dlp (universal)', builtin: true }
      ];
      list.innerHTML = '';
      items.forEach(p => {
        list.appendChild(h('div', { class: 'set-row', style: 'cursor:default' },
          h('div', { class: 'sr-icon', html: icon(p.builtin ? 'check' : 'list', 17) }),
          h('div', { class: 'sr-main' },
            h('div', { class: 'sr-title', text: p.name || p.id }),
            h('div', { class: 'sr-sub', text: p.builtin ? 'Integrat' : 'CSX: ' + p.id })),
          p.builtin ? null : h('button', {
            class: 'btn btn-danger btn-sm', text: 'Șterge',
            onclick: () => {
              Api.engineRemoveProvider(p.id);
              UI.toast('Extensie ștearsă');
              setTimeout(() => app.render(), 300);
            }
          })
        ));
      });

      /* install CSX via textarea */
      const ta = h('textarea', {
        placeholder: '{\n  "id": "extensie",\n  "name": "Nume",\n  "catalogs": [{"id":"c1","title":"Noutăți","url":"https://…?page={page}"}],\n  "search": "https://…?q={query}",\n  "detail": "https://…?id={id}",\n  "map": {"items":"results","id":"id","title":"title"}\n}',
        style: 'width:100%;height:150px;border-radius:13px;border:1px solid var(--line);background:var(--bg);color:var(--text);padding:12px 14px;font-size:12px;font-family:ui-monospace,monospace;resize:vertical;outline:none'
      });
      const install = h('div', { class: 'tmdb-input' },
        ta,
        h('button', {
          class: 'btn btn-primary btn-sm', text: 'Instalează',
          onclick: () => {
            const raw = ta.value.trim();
            if (!raw) { UI.toast('Lipește JSON-ul extensiei'); return; }
            Api.engineInstallProvider(raw).then(r => {
              if (r && r.ok) {
                UI.toast('Extensie instalată');
                app.render();
              } else {
                UI.toast('JSON invalid: ' + ((r && r.error) || 'eroare'));
              }
            });
          }
        })
      );
      list.appendChild(install);
    });
  },

  /* ---------- storage ---------- */

  renderStorage(view) {
    const group = h('div', { class: 'set-group' },
      h('div', { class: 'sg-title', text: 'Stocare' })
    );
    const card = h('div', { class: 'set-card' });
    const info = app.info || {};
    card.appendChild(h('div', { class: 'set-row' },
      h('div', { class: 'sr-icon', html: icon('download', 17) }),
      h('div', { class: 'sr-main' },
        h('div', { class: 'sr-title', text: 'Locația descărcărilor' }),
        h('div', { class: 'sr-sub', style: 'word-break:break-all', text: info.downloadDir || '(Android/data/com.pulse.app)' })),
      h('button', {
        class: 'btn btn-ghost btn-sm', text: 'Acces total',
        onclick: () => Api.requestAllFiles()
      })
    ));
    card.appendChild(h('div', { class: 'set-row' },
      h('div', { class: 'sr-icon', html: icon('refresh', 17) }),
      h('div', { class: 'sr-main' },
        h('div', { class: 'sr-title', text: 'Golește cache-ul de imagini' }),
        h('div', { class: 'sr-sub', text: 'Coperte, thumbnail-uri și pagini re-renderizate la cerere.' })),
      h('button', {
        class: 'btn btn-ghost btn-sm', text: 'Golește',
        onclick: e => {
          Api.clearArtCache();
          UI.toast('Cache golit');
          Api.vibrate(12);
        }
      })
    ));
    group.appendChild(card);
    view.appendChild(group);
  },

  /* ---------- about ---------- */

  renderAbout(view) {
    view.appendChild(h('div', { class: 'set-group' },
      h('div', { class: 'sg-title', text: 'Despre' }),
      h('div', { class: 'set-card' },
        h('div', { class: 'set-row', style: 'cursor:default' },
          h('div', {
            class: 'sr-icon',
            style: 'border-radius:50%;background:var(--grad);color:#fff',
            html: icon('wave', 17)
          }),
          h('div', { class: 'sr-main' },
            h('div', { class: 'sr-title', text: 'PULSE 1.0.0' }),
            h('div', { class: 'sr-sub', text: 'Hub media unificat — muzică, filme, seriale, anime și lectură, într-un singur loc.' }))
        ),
        h('div', { class: 'set-row', style: 'cursor:default' },
          h('div', { class: 'sr-icon', html: icon('list', 17) }),
          h('div', { class: 'sr-main' },
            h('div', { class: 'sr-title', text: 'Tehnologii' }),
            h('div', { class: 'sr-sub', text: 'Android WebView hibrid · Media3 ExoPlayer · yt-dlp (Python runtime) · ffmpeg · Internet Archive API · TMDB (opțional)' }))
        ),
        h('div', { class: 'set-row', style: 'cursor:default' },
          h('div', { class: 'sr-icon', html: icon('book', 17) }),
          h('div', { class: 'sr-main' },
            h('div', { class: 'sr-title', text: 'Licențe' }),
            h('div', { class: 'sr-sub', text: 'yt-dlp: Unlicense · Media3: Apache 2.0 · ffmpeg: LGPL/GPL' }))
        )
      )
    ));
  }
});
