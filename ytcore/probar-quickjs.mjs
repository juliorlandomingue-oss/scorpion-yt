// Prueba en la PC: corre ytcore.js dentro de QuickJS (el mismo motor que va en Play Pro). Los pedidos web los hace
// Node, como en Android los hará OkHttp.
import { getQuickJS } from 'quickjs-emscripten';
import { readFileSync } from 'node:fs';
const QJS = await getQuickJS();
const rt = QJS.newRuntime(); rt.setMemoryLimit(256 * 1024 * 1024); rt.setMaxStackSize(4 * 1024 * 1024);
const vm = rt.newContext();
const pump = () => { const r = rt.executePendingJobs(-1); if (r.error) { console.log('JOB ERROR', vm.dump(r.error)); r.error.dispose(); } };
const later = (h, args) => { const call = () => { const a = args.map(x => typeof x === 'number' ? vm.newNumber(x) : x == null ? vm.null : vm.newString(String(x))); const r = vm.callFunction(h, vm.undefined, ...a); a.forEach(x => x.alive && x !== vm.null && x.dispose()); if (r.error) { console.log('CB ERROR', vm.dump(r.error)); r.error.dispose(); } else r.value.dispose(); h.dispose(); pump(); }; call(); };
let nHttp = 0, msHttp = 0;
vm.setProp(vm.global, '__log', vm.newFunction('__log', (s) => { console.log('[js]', vm.getString(s)); }));
vm.setProp(vm.global, '__timer', vm.newFunction('__timer', (ms, cb) => { const h = cb.dup(); setTimeout(() => later(h, []), vm.getNumber(ms)); }));
vm.setProp(vm.global, '__http', vm.newFunction('__http', (reqH, cbH) => {
  const req = JSON.parse(vm.getString(reqH)); const h = cbH.dup(); const t = Date.now(); nHttp++;
  fetch(req.url, { method: req.method, headers: req.headers, body: req.body ? Buffer.from(req.body, 'base64') : undefined, redirect: 'follow' })
    .then(async (res) => {
      const buf = Buffer.from(await res.arrayBuffer()); const hd = {}; res.headers.forEach((v, k) => hd[k] = v); msHttp += Date.now() - t;
      const isText = /json|text|javascript|xml/.test(hd['content-type'] || '');
      // Igual que Play Pro: el JSON pasa con los caracteres especiales como \uXXXX.
      const esc = (t) => t.replace(/[\u007f-\uffff]/g, (c) => '\\u' + ('000' + c.charCodeAt(0).toString(16)).slice(-4));
      let text = isText ? buf.toString('utf8') : null;
      if (text != null && /[^\x00-\x7e]/.test(text)) text = /json/.test(hd['content-type'] || '') ? esc(text) : null;
      later(h, [res.status, JSON.stringify(hd), text != null ? '' : buf.toString('base64'), res.url, null, text]);
    }).catch((e) => later(h, [0, '{}', '', req.url, String(e)]));
}));
let t = Date.now();
const r = vm.evalCode(readFileSync('../app/src/main/assets/ytcore.js', 'utf8'), 'ytcore.js');
if (r.error) { console.log('CARGA ERROR', vm.dump(r.error)); process.exit(1); } r.value.dispose();
console.log('carga del núcleo', Date.now() - t, 'ms');
const call = (m, a) => new Promise((ok) => {
  const t0 = Date.now(); nHttp = 0; msHttp = 0;
  const cb = vm.newFunction('cb', (s) => { const j = JSON.parse(vm.getString(s)); j.ms = Date.now() - t0; j.http = nHttp; j.msHttp = msHttp; ok(j); });
  const fn = vm.getProp(vm.global, '__yt'); const ma = vm.newString(m), aa = vm.newString(a || '');
  const res = vm.callFunction(fn, vm.undefined, ma, aa, cb); [fn, ma, aa, cb].forEach(x => x.dispose());
  if (res.error) { console.log('CALL ERROR', vm.dump(res.error)); res.error.dispose(); } else res.value.dispose(); pump();
});
const show = (name, j, f) => console.log(name.padEnd(10), j.ok ? 'OK ' : 'ERROR', j.ms + 'ms', `(js ${j.ms - j.msHttp}ms, web ${j.http}×)`, j.ok ? f(j.data) : j.error);
if (process.argv[2] === 'musica') {
  const h = await call('mhome'); show('m.inicio', h, d => d.sections.map(x => `${x.title}(${x.songs.length}c/${x.items.length}t)`).join(' | '));
  const s = await call('msearch', 'Karol G'); show('m.buscar', s, d => `canciones ${d.songs.length} · artistas ${d.artists.length} · álbumes ${d.albums.length} · listas ${d.playlists.length} · next ${!!d.next} · ej ${JSON.stringify(d.songs[0]).slice(0, 260)}`);
  const mm = await call('mmore', s.data?.next); show('m.más', mm, d => `canciones ${d.songs.length}`);
  const g = await call('msongs', 'cumbia paraguaya'); show('m.género', g, d => `canciones ${d.songs.length} · ${d.songs.slice(0, 3).map(x => x.title + ' - ' + x.artist).join(' | ')}`);
  const sg = s.data.songs[0];
  const r = await call('mradio', sg.id); show('m.radio', r, d => `${d.songs.length} · ${d.songs.slice(1, 4).map(x => x.title + ' - ' + x.artist + ' ' + x.duration + 's ' + (x.thumb ? 'img' : 'sin img')).join(' | ')}`);
  const ar = await call('martist', s.data.artists[0].id); show('m.artista', ar, d => `${d.name} · ${d.subtitle} · img ${!!d.thumb} · top ${d.songs.length} · todas ${d.allSongs} · ${d.sections.map(x => x.title + '(' + x.items.length + ')').join(', ')}`);
  if (ar.data?.allSongs) { const all = await call('mplaylist', ar.data.allSongs); show('m.todas', all, d => `${d.title} · ${d.songs.length}`); }
  const al = await call('malbum', s.data.albums[0].id); show('m.álbum', al, d => `${d.title} · ${d.subtitle} · ${d.songs.length} · img ${!!d.thumb} · ej ${JSON.stringify(d.songs[0]).slice(0, 200)}`);
  const pl = await call('mplaylist', s.data.playlists[0].id); show('m.lista', pl, d => `${d.title} · ${d.subtitle} · ${d.songs.length}`);
  const ly = await call('mlyrics', sg.id); show('m.letra', ly, d => `${d.text.slice(0, 60).replace(/\n/g, ' / ')} · ${d.source}`);
  const au = await call('maudio', sg.id); show('m.audio', au, d => `${d.duration}s · ${d.audio.map(x => x.mime + ' ' + Math.round(x.bitrate / 1000) + 'k').join(', ')} · clen ${/clen=/.test(d.audio[0].url)}`);
  if (au.ok) { const u = au.data.audio[0].url + '&range=0-999999'; const t = Date.now(); const r2 = await fetch(u); const b = await r2.arrayBuffer(); console.log('descarga  ', r2.status, b.byteLength, 'bytes en', Date.now() - t, 'ms'); }
  process.exit(0);
}
if (process.argv[2]) { const ls = await call('stream', 'https://www.youtube.com/watch?v=' + process.argv[2]); show('en vivo', ls, d => `${d.title.slice(0, 40)} · live ${d.live} · hls ${d.hls.slice(0, 60)} · video ${d.video.length}`);
  if (ls.ok && ls.data.hls) { const r = await fetch(ls.data.hls); console.log('hls', r.status, (await r.text()).slice(0, 60).replace(/\n/g, ' ')); } process.exit(0); }
const h = await call('home'); show('inicio', h, d => `${d.items.length} items · ej: ${JSON.stringify(d.items[0]).slice(0, 220)}`);
const m = await call('more', h.data?.next); show('más', m, d => `${d.items.length} items`);
const s = await call('search', 'polka paraguaya'); show('búsqueda', s, d => `${d.items.length} items, canales ${d.items.filter(i => i.type === 'channel').length}`);
const v = s.data.items.find(i => i.type === 'video' && !i.live);
const c = await call('channel', v.channelUrl); show('canal', c, d => `${d.name} · ${d.items.length} videos · subs ${d.subscribers} · avatar ${!!d.avatar} · ej: ${JSON.stringify(d.items[0]).slice(0, 200)}`);
const st = await call('stream', v.url); show('video', st, d => `${d.title.slice(0, 40)} · video ${d.video.length} (máx ${Math.max(...d.video.map(x => x.height))}p avc ${d.video.filter(x => x.codec.startsWith('avc')).length}) · audio ${d.audio.length} · subs ${d.subs.length} · rel ${d.related.length} · rel con canal ${d.related.filter(r=>r.channel).length}, con vistas ${d.related.filter(r=>r.views>0).length}, con duración ${d.related.filter(r=>r.duration>0).length}, con url canal ${d.related.filter(r=>r.channelUrl).length}`);
if (st.ok) {
  const vv = st.data.video.filter(x => x.codec.startsWith('avc')).sort((a, b) => b.height - a.height)[0];
  const t1 = Date.now(); let mb = 0;
  for (let i = 0; i < 4; i++) { const r = await fetch(vv.url + `&range=${i * 1048576}-${(i + 1) * 1048576 - 1}`); mb += (await r.arrayBuffer()).byteLength / 1048576; }
  console.log('descarga  ', vv.height + 'p', mb.toFixed(1), 'MB en', Date.now() - t1, 'ms');
  if (st.data.subs[0]) { const r = await fetch(st.data.subs[0].url); console.log('subtítulo ', r.status, (await r.text()).slice(0, 30).replace(/\n/g, ' ')); }
}
const lv = await call('search', 'noticias en vivo paraguay');
const live = lv.data?.items.find(i => i.live);
if (live) { const ls = await call('stream', live.url); show('en vivo', ls, d => `${d.title.slice(0, 40)} · hls ${!!d.hls} · live ${d.live}`); } else console.log('en vivo    (no apareció ninguno marcado en vivo en la búsqueda)');
process.exit(0);
