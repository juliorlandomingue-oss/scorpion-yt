// Núcleo de YouTube que corre dentro de Play Pro (motor QuickJS). Devuelve lo mismo que la ayudante, en JSON,
// así las pantallas de Play Pro no cambian. Play Pro llama:  __yt(metodo, argumento, cb)  → cb(textoJson)
//   {ok:true, data:{...}}  o  {ok:false, error:"..."}
import { Headers, Request, Response, fetch, ascii } from './polyfills.js';
import { Innertube, Platform, Log } from 'youtubei.js/web';

class MemCache {
  constructor() { this.m = new Map(); }
  get cache_dir() { return ''; }
  async get(k) { return this.m.get(k); }
  async set(k, v) { this.m.set(k, v); }
  async remove(k) { this.m.delete(k); }
}

Platform.load({
  runtime: 'quickjs',
  server: true,
  Cache: MemCache,
  sha1Hash: async (s) => sha1(s),
  uuidv4() {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0; return (c === 'x' ? r : (r & 3) | 8).toString(16);
    });
  },
  eval: async (data, env) => {
    const props = [];
    if (env.n) props.push(`n: exportedVars.nFunction(${JSON.stringify(env.n)})`);
    if (env.sig) props.push(`sig: exportedVars.sigFunction(${JSON.stringify(env.sig)})`);
    return new Function(`${data.output}\nreturn { ${props.join(', ')} }`)();
  },
  fetch, Request, Response, Headers,
  FormData: globalThis.FormData,
  File: globalThis.File,
  ReadableStream: globalThis.ReadableStream,
  CustomEvent: globalThis.CustomEvent
});
Log.setLevel(Log.Level.NONE);

// ---------- sesión ----------
// La app arma la credencial (BgUtils en un WebView) para el visitante de esta sesión y la pasa con 'sesion'.
// Los videos se piden como el visor de Apple (VISIONOS) con la credencial del video: así YouTube no los corta.
const S = { visitor: '', po: '' };
let ytPromise = null;
function yt() {
  if (!ytPromise) {
    ytPromise = Innertube.create({
      lang: 'es', location: 'PY', timezone: 'America/Asuncion',
      retrieve_player: false, generate_session_locally: !S.visitor, enable_session_cache: false,
      visitor_data: S.visitor || undefined, po_token: S.po || undefined
    }).catch((e) => { ytPromise = null; throw e; });
  }
  return ytPromise;
}

/** Un visitante nuevo, pedido a YouTube (no inventado): para él se arma la credencial. */
async function visitor() {
  const y = await Innertube.create({ lang: 'es', location: 'PY', retrieve_player: false, generate_session_locally: false, enable_session_cache: false });
  // Junto con el visitante, el desafío de BotGuard para armar su credencial.
  const r = await y.getAttestationChallenge('ENGAGEMENT_TYPE_UNBOUND');
  const bg = (r && r.bg_challenge) || {};
  const url = (bg.interpreter_url && bg.interpreter_url.private_do_not_access_or_else_trusted_resource_url_wrapped_value) || '';
  if (!url || !bg.program) throw new Error('YouTube no mandó el desafío');
  return { visitor: y.session.context.client.visitorData || '', url: url.startsWith('//') ? 'https:' + url : url, program: bg.program, globalName: bg.global_name };
}

/** La app pasa el visitante y su credencial: desde acá se usan en todo. */
async function sesion(arg) {
  const a = JSON.parse(arg || '{}');
  S.visitor = a.visitor || ''; S.po = a.po || '';
  ytPromise = null;
  await yt();
  return { ok: true };
}

/** Pedido de un video: el texto puede ser el enlace solo o {url|id, pot} con la credencial del video. */
function pedido(arg) {
  const s = String(arg || '');
  if (s.startsWith('{')) { const a = JSON.parse(s); return { ref: a.url || a.id || '', pot: a.pot || undefined }; }
  return { ref: s, pot: undefined };
}

/** YouTube pidió "confirmá que no sos un robot": la app arma otra sesión y prueba de nuevo. */
function revisar(ps) {
  if (!ps || !ps.status || ps.status === 'OK') return;
  if (ps.status === 'LOGIN_REQUIRED' && /bot/i.test(ps.reason || '')) throw new Error('ROBOT: ' + (ps.reason || ''));
  throw new Error(ps.reason || ps.status);
}

// ---------- páginas siguientes ("más") ----------
const pages = new Map();
let pageN = 0;
function keep(fetchNext) {
  if (!fetchNext) return null;
  if (pages.size > 300) pages.clear();
  const k = 'p' + (++pageN) + '_' + Date.now().toString(36);
  pages.set(k, fetchNext);
  return k;
}

// ---------- ayudas ----------
const txt = (t) => (t == null ? '' : typeof t === 'string' ? t : (t.text != null ? String(t.text) : String(t.toString ? t.toString() : '')));
const absUrl = (u) => (!u ? '' : u.startsWith('//') ? 'https:' + u : u.startsWith('/') ? 'https://www.youtube.com' + u : u);
function best(images, h) {
  if (!images || !images.length) return '';
  const known = images.filter((i) => i && i.height > 0);
  const pick = known.length ? known.reduce((a, b) => (Math.abs(b.height - h) < Math.abs(a.height - h) ? b : a)) : images[images.length - 1];
  return absUrl(pick && pick.url);
}
const videoUrl = (id) => 'https://www.youtube.com/watch?v=' + id;
const channelUrl = (id) => (id ? 'https://www.youtube.com/channel/' + id : '');
function idFrom(url) {
  const m = /[?&]v=([\w-]{6,})/.exec(url) || /youtu\.be\/([\w-]{6,})/.exec(url) || /\/(?:shorts|live|embed)\/([\w-]{6,})/.exec(url);
  return m ? m[1] : url;
}
function channelIdFrom(url) {
  const m = /\/channel\/(UC[\w-]+)/.exec(url);
  return m ? m[1] : null;
}
/** "4.415.421 visualizaciones" → 4415421 · "4,4 M de visualizaciones" → 4400000 · "158 K" → 158000 · "12 mil" → 12000 */
function num(t) {
  t = txt(t).toLowerCase();
  if (!t) return -1;
  const m = /([\d.,]+)\s*(k|m|mil|mill|b)?/.exec(t);
  if (!m) return -1;
  let s = m[1];
  const mult = m[2] === 'k' || m[2] === 'mil' ? 1e3 : m[2] === 'm' || m[2] === 'mill' ? 1e6 : m[2] === 'b' ? 1e9 : 1;
  if (mult === 1) s = s.replace(/[.,]/g, '');
  else s = s.replace(/\.(?=\d{3}\b)/g, '').replace(',', '.');
  const n = parseFloat(s);
  return isNaN(n) ? -1 : Math.round(n * mult);
}
/** "1:02:03" → 3723 */
function secs(t) {
  t = txt(t);
  if (!/^\d+(:\d{1,2}){1,2}$/.test(t.trim())) return 0;
  return t.trim().split(':').reduce((a, b) => a * 60 + parseInt(b, 10), 0);
}
const isLiveText = (t) => /en vivo|en directo|live/i.test(txt(t));

// ---------- un elemento de lista → formato de la ayudante ----------
function item(n) {
  if (!n || !n.type) return null;
  switch (n.type) {
    case 'Video': case 'CompactVideo': case 'GridVideo': case 'PlaylistVideo': case 'VideoCard': {
      const id = n.video_id || n.id; if (!id) return null;
      const live = !!n.is_live || (n.badges || []).some((b) => isLiveText(b.label || b.text));
      return {
        type: 'video', url: videoUrl(id), title: txt(n.title), thumb: best(n.thumbnails, 360),
        channel: (n.author && n.author.name) || '', channelUrl: channelUrl(n.author && n.author.id),
        duration: (n.duration && n.duration.seconds) || secs(n.length_text) || 0,
        views: num(n.view_count || n.short_view_count), date: txt(n.published), live, short: false
      };
    }
    case 'LockupView': {
      if (n.content_type !== 'VIDEO' || !n.content_id) return null;
      const meta = n.metadata || {};
      const rows = (meta.metadata && meta.metadata.metadata_rows) || [];
      const parts = rows.map((r) => (r.metadata_parts || []).map((p) => txt(p.text)).filter(Boolean));
      const badges = [];
      for (const o of (n.content_image && n.content_image.overlays) || []) for (const b of o.badges || []) badges.push(txt(b.text));
      const dur = badges.map(secs).find((s) => s > 0) || 0;
      const live = badges.some(isLiveText);
      const ep = meta.image && meta.image.renderer_context && meta.image.renderer_context.command_context
        && meta.image.renderer_context.command_context.on_tap;
      const chId = ep && ep.payload && ep.payload.browseId;
      // Filas: [canal] y [vistas, fecha] (en un canal solo viene [vistas, fecha]).
      let channel = '', views = -1, date = '';
      for (const r of parts) {
        for (const p of r) {
          if (views < 0 && /\d/.test(p) && /(vista|visualiz|view|\bk\b|\bm\b|mil)/i.test(p + ' ')) views = num(p);
          else if (!date && /(hace|ago|año|mes|semana|día|hora|minuto|streamed|transmitido)/i.test(p)) date = p;
          else if (!channel && r === parts[0] && !/\d{2,}/.test(p)) channel = p.trim();
        }
      }
      return {
        type: 'video', url: videoUrl(n.content_id), title: txt(meta.title),
        thumb: best(n.content_image && (n.content_image.image || n.content_image.thumbnail), 360),
        channel, channelUrl: channelUrl(chId), duration: dur, views, date, live, short: false
      };
    }
    case 'Channel': case 'GridChannel': {
      const id = n.id || (n.author && n.author.id); if (!id) return null;
      return {
        type: 'channel', url: channelUrl(id), title: (n.author && n.author.name) || txt(n.title),
        thumb: best(n.author && n.author.thumbnails, 176), subscribers: num(n.subscriber_count || n.subscribers), videos: num(n.video_count)
      };
    }
    default: return null;
  }
}
function items(list) {
  const out = []; const seen = new Set();
  for (const n of list || []) {
    const it = item(n);
    if (it && !seen.has(it.url)) { seen.add(it.url); out.push(it); }
  }
  return out;
}

// ---------- listas ----------
async function feedResult(feed, getItems) {
  const list = getItems(feed);
  const next = feed.has_continuation ? keep(async () => {
    const f2 = await feed.getContinuation();
    return feedResult(f2, getItems);
  }) : null;
  return { items: items(list), next };
}
const searchItems = (f) => f.results || [];

async function search(q) {
  const y = await yt();
  return feedResult(await y.search(q), searchItems);
}

async function home() {
  // Sin cuenta de Google YouTube no arma un inicio: se muestran tendencias de Paraguay.
  return search('tendencias Paraguay');
}

async function more(token) {
  const f = pages.get(token);
  if (!f) return { items: [], next: null };
  pages.delete(token);
  return f();
}

async function channel(url) {
  const y = await yt();
  let id = channelIdFrom(url);
  if (!id) {
    const r = await y.resolveURL(url);
    id = r && r.payload && r.payload.browseId;
  }
  if (!id) throw new Error('Canal no encontrado');
  const ch = await y.getChannel(id);
  const md = ch.metadata || {};
  const header = ch.header || {};
  let banner = '';
  try {
    const b = header.content && header.content.banner && header.content.banner.image;
    banner = best(b || (header.banner || []), 400);
  } catch (_) { }
  let subs = -1;
  try {
    const rows = header.content && header.content.metadata && header.content.metadata.metadata_rows;
    for (const r of rows || []) for (const p of r.metadata_parts || []) { const t = txt(p.text); if (/suscript|subscri/i.test(t)) subs = num(t); }
  } catch (_) { }
  const out = { name: md.title || '', avatar: best(md.avatar, 176), banner, subscribers: subs, items: [], next: null };
  let vids = null;
  try { vids = await ch.getVideos(); } catch (_) { }
  if (vids) {
    const r = await feedResult(vids, (f) => f.videos || []);
    out.items = r.items; out.next = r.next;
  }
  return out;
}

async function stream(arg) {
  const y = await yt();
  const p = pedido(arg);
  const id = idFrom(p.ref);
  const info = await y.getInfo(id, { client: 'VISIONOS', po_token: p.pot });
  revisar(info.playability_status);
  const bi = info.basic_info || {};
  const sd = info.streaming_data || {};
  const fmts = sd.adaptive_formats || [];
  const codec = (m) => { const x = /codecs="([^"]+)"/.exec(m || ''); return x ? x[1] : ''; };
  const mime = (m) => String(m || '').split(';')[0];
  const owner = info.secondary_info && info.secondary_info.owner && info.secondary_info.owner.author;
  // En vivo: VISIONOS ya trae el HLS; si faltara, el de ANDROID.
  let hls = sd.hls_manifest_url || '';
  if (bi.is_live && !hls) {
    try {
      const a = await y.getBasicInfo(id, { client: 'ANDROID' });
      hls = (a.streaming_data && a.streaming_data.hls_manifest_url) || '';
    } catch (_) { }
    if (!hls) throw new Error('No se pudo abrir esta transmisión en vivo');
  }
  return {
    id: bi.id || id,
    // Título y descripción en español (como en la lista): los de primary/secondary vienen traducidos; bi trae el original.
    title: txt(info.primary_info && info.primary_info.title) || bi.title || '',
    channel: bi.author || (bi.channel && bi.channel.name) || '',
    channelUrl: channelUrl(bi.channel_id || (bi.channel && bi.channel.id)),
    channelAvatar: best(owner && owner.thumbnails, 88),
    views: bi.view_count == null ? -1 : bi.view_count,
    duration: bi.duration || 0,
    live: !!bi.is_live,
    thumb: best(bi.thumbnail, 720),
    description: String(txt(info.secondary_info && info.secondary_info.description) || bi.short_description || '').slice(0, 1500),
    hls,
    dash: sd.dash_manifest_url || '',
    muxed: (sd.formats || []).filter((f) => f.url).map((f) => ({ url: f.url, height: f.height || 0, mime: mime(f.mime_type) })),
    video: fmts.filter((f) => f.has_video && f.url).map((f) => ({
      url: f.url, height: f.height || 0, fps: f.fps || 30, mime: mime(f.mime_type), codec: codec(f.mime_type), bitrate: f.bitrate || 0
    })),
    audio: fmts.filter((f) => f.has_audio && !f.has_video && f.url).map((f) => ({
      url: f.url, bitrate: f.average_bitrate || f.bitrate || 0, mime: mime(f.mime_type), codec: codec(f.mime_type),
      lang: f.language || '', original: f.is_original !== false && !f.is_dubbed
    })),
    subs: ((info.captions && info.captions.caption_tracks) || []).map((t) => ({
      url: absUrl(t.base_url) + '&fmt=vtt', lang: t.language_code || '', auto: t.kind === 'asr',
      mime: 'text/vtt', name: txt(t.name) || t.language_code || ''
    })),
    related: items(info.watch_next_feed)
  };
}

// ---------- Música (YouTube Music) ----------
const artistsOf = (n) => (n.artists || n.authors || []).filter((a) => a && a.name);
function song(n) {
  if (!n) return null;
  const id = n.video_id || n.id || (n.endpoint && n.endpoint.payload && n.endpoint.payload.videoId);
  if (!id || !/^[\w-]{11}$/.test(id)) return null;
  if (n.item_type && n.item_type !== 'song' && n.item_type !== 'video' && n.type !== 'PlaylistPanelVideo') return null;
  const ar = artistsOf(n);
  let artist = ar.map((a) => a.name).join(', ');
  if (!artist && n.author) artist = typeof n.author === 'string' ? n.author : (n.author.name || '');
  const th = n.thumbnail && (n.thumbnail.contents || n.thumbnail);
  return {
    type: 'song', id, title: txt(n.title) || txt(n.name),
    artist, artistId: (ar.find((a) => a.channel_id) || {}).channel_id || '',
    album: (n.album && n.album.name) || '', albumId: (n.album && n.album.id) || '',
    duration: (n.duration && n.duration.seconds) || 0,
    thumb: best(Array.isArray(th) ? th : [], 544), video: n.item_type === 'video'
  };
}
function songs(list) {
  const out = []; const seen = new Set();
  for (const n of list || []) { const s = song(n); if (s && !seen.has(s.id)) { seen.add(s.id); out.push(s); } }
  return out;
}
/** Álbum, lista o artista (tarjeta). */
function coll(n) {
  if (!n) return null;
  const kind = n.item_type;
  if (kind !== 'album' && kind !== 'playlist' && kind !== 'artist' && kind !== 'single' && kind !== 'ep') return null;
  let id = n.id || (n.endpoint && n.endpoint.payload && n.endpoint.payload.browseId);
  if (!id) return null;
  const th = n.thumbnail && (n.thumbnail.contents || n.thumbnail);
  return {
    type: kind === 'artist' ? 'artist' : kind === 'playlist' ? 'playlist' : 'album', id,
    title: txt(n.title) || txt(n.name), subtitle: txt(n.subtitle) || (artistsOf(n).map((a) => a.name).join(', ')),
    thumb: best(Array.isArray(th) ? th : [], 400)
  };
}
function colls(list) {
  const out = []; const seen = new Set();
  for (const n of list || []) { const c = coll(n); if (c && !seen.has(c.id)) { seen.add(c.id); out.push(c); } }
  return out;
}
function shelf(sec) {
  const title = txt(sec.header && sec.header.title) || txt(sec.title);
  const s = songs(sec.contents); const c = colls(sec.contents);
  return { title, songs: s, items: c };
}
async function music() { const y = await yt(); return y.music; }

async function mhome() {
  const m = await music();
  const [h, e] = await Promise.all([m.getHomeFeed().catch(() => null), m.getExplore().catch(() => null)]);
  const out = [];
  for (const sec of [...((h && h.sections) || []), ...((e && e.sections) || [])]) {
    if (!sec || !sec.contents || !sec.contents.length) continue;
    const sh = shelf(sec);
    if (sh.songs.length || sh.items.length) out.push(sh);
  }
  return { sections: out };
}

function songFeed(res) {
  const cs = res.contents;
  const sh = Array.isArray(cs) ? (cs.find((c) => c.type === 'MusicShelf') || cs[0]) : cs;
  const next = res.has_continuation ? keep(async () => songFeed(await res.getContinuation())) : null;
  return { songs: songs(sh ? sh.contents : []), next };
}

async function msongs(q) {
  const m = await music();
  return songFeed(await m.search(q, { type: 'song' }));
}

async function msearch(q) {
  const m = await music();
  const [s, a, al, pl] = await Promise.all([
    m.search(q, { type: 'song' }),
    m.search(q, { type: 'artist' }).catch(() => null),
    m.search(q, { type: 'album' }).catch(() => null),
    m.search(q, { type: 'playlist' }).catch(() => null)
  ]);
  const first = (r) => (r && r.contents && r.contents[0] && r.contents[0].contents) || [];
  const f = songFeed(s);
  return { songs: f.songs, next: f.next, artists: colls(first(a)).slice(0, 12), albums: colls(first(al)).slice(0, 12), playlists: colls(first(pl)).slice(0, 12) };
}

async function mmore(token) {
  const f = pages.get(token);
  if (!f) return { songs: [], next: null };
  pages.delete(token);
  return f();
}

/** Radio: la canción y las que siguen (unas 50). */
async function mradio(id) {
  const m = await music();
  const up = await m.getUpNext(id, true);
  return { songs: songs(up.contents) };
}

async function mplaylist(id) {
  const m = await music();
  const pid = id.replace(/^VL/, '');
  const p = await m.getPlaylist(pid);
  const hd = p.header || {};
  const th = hd.thumbnail && (hd.thumbnail.contents || hd.thumbnail);
  let list = songs(p.items || p.contents);
  let cur = p; let guard = 0;
  while (cur.has_continuation && list.length < 300 && guard++ < 5) {
    try { cur = await cur.getContinuation(); list = list.concat(songs(cur.items || cur.contents)); } catch (_) { break; }
  }
  return { title: txt(hd.title), subtitle: txt(hd.subtitle) || txt(hd.second_subtitle), thumb: best(Array.isArray(th) ? th : [], 544), songs: list };
}

async function malbum(id) {
  const m = await music();
  const a = await m.getAlbum(id);
  const hd = a.header || {};
  const th = hd.thumbnail && (hd.thumbnail.contents || hd.thumbnail);
  const cover = best(Array.isArray(th) ? th : [], 544);
  const artist = txt(hd.strapline_text_one) || (hd.author && hd.author.name) || '';
  const list = songs(a.contents).map((s) => ({ ...s, thumb: s.thumb || cover, artist: s.artist || artist, album: s.album || txt(hd.title), albumId: s.albumId || id }));
  return { title: txt(hd.title), subtitle: [artist, txt(hd.subtitle)].filter(Boolean).join(' · '), thumb: cover, songs: list };
}

async function martist(id) {
  const m = await music();
  const a = await m.getArtist(id);
  const hd = a.header || {};
  const th = hd.thumbnail && (hd.thumbnail.contents || hd.thumbnail);
  const out = { name: txt(hd.title), thumb: best(Array.isArray(th) ? th : [], 544), subtitle: txt(hd.subscription_button && (hd.subscription_button.subscriber_count_text || hd.subscription_button.subscriber_count)) || txt(hd.monthly_listener_count), songs: [], sections: [] };
  for (const sec of a.sections || []) {
    const sh = shelf(sec);
    if (sec.type === 'MusicShelf' && !out.songs.length) {
      out.songs = sh.songs;
      // "Ver todo": la lista con todas las canciones del artista.
      const ep = sec.bottom_endpoint || (sec.title && sec.title.endpoint);
      const bid = ep && ep.payload && ep.payload.browseId;
      if (bid) out.allSongs = bid;
    } else if (sh.items.length || sh.songs.length) out.sections.push(sh);
  }
  return out;
}

async function mlyrics(id) {
  const m = await music();
  const l = await m.getLyrics(id);
  return { text: txt(l && l.description), source: txt(l && l.footer) };
}

/** El audio de una canción (solo el sonido, MP4/AAC). */
async function maudio(arg) {
  const y = await yt();
  const p = pedido(arg);
  const id = p.ref;
  const info = await y.getBasicInfo(id, { client: 'VISIONOS', po_token: p.pot });
  revisar(info.playability_status);
  const fmts = ((info.streaming_data && info.streaming_data.adaptive_formats) || []).filter((f) => f.has_audio && !f.has_video && f.url);
  const mp4 = fmts.filter((f) => /mp4/.test(f.mime_type || ''));
  const list = (mp4.length ? mp4 : fmts).map((f) => ({ url: f.url, bitrate: f.average_bitrate || f.bitrate || 0, mime: String(f.mime_type || '').split(';')[0] }))
    .sort((a, b) => b.bitrate - a.bitrate);
  if (!list.length) throw new Error('Esta canción no se puede escuchar');
  const bi = info.basic_info || {};
  return { id, duration: bi.duration || 0, audio: list };
}

// ---------- sha1 (solo se usa con cuenta de Google; se deja por las dudas) ----------
function sha1(str) {
  const b = new TextEncoder().encode(str);
  const ml = b.length * 8; const l = ((b.length + 9 + 63) >> 6) << 6; const m = new Uint8Array(l); m.set(b); m[b.length] = 0x80;
  const dv = new DataView(m.buffer); dv.setUint32(l - 4, ml >>> 0); dv.setUint32(l - 8, Math.floor(ml / 2 ** 32));
  let h0 = 0x67452301, h1 = 0xefcdab89, h2 = 0x98badcfe, h3 = 0x10325476, h4 = 0xc3d2e1f0; const w = new Uint32Array(80);
  for (let i = 0; i < l; i += 64) {
    for (let t = 0; t < 16; t++) w[t] = dv.getUint32(i + t * 4);
    for (let t = 16; t < 80; t++) { const x = w[t - 3] ^ w[t - 8] ^ w[t - 14] ^ w[t - 16]; w[t] = (x << 1) | (x >>> 31); }
    let a = h0, b2 = h1, c = h2, d = h3, e = h4;
    for (let t = 0; t < 80; t++) {
      const f = t < 20 ? (b2 & c) | (~b2 & d) : t < 40 ? b2 ^ c ^ d : t < 60 ? (b2 & c) | (b2 & d) | (c & d) : b2 ^ c ^ d;
      const k = t < 20 ? 0x5a827999 : t < 40 ? 0x6ed9eba1 : t < 60 ? 0x8f1bbcdc : 0xca62c1d6;
      const tmp = (((a << 5) | (a >>> 27)) + f + e + k + w[t]) >>> 0; e = d; d = c; c = (b2 << 30) | (b2 >>> 2); b2 = a; a = tmp;
    }
    h0 = (h0 + a) >>> 0; h1 = (h1 + b2) >>> 0; h2 = (h2 + c) >>> 0; h3 = (h3 + d) >>> 0; h4 = (h4 + e) >>> 0;
  }
  return [h0, h1, h2, h3, h4].map((x) => x.toString(16).padStart(8, '0')).join('');
}

// ---------- entrada desde Play Pro ----------
const api = {
  home, search, more, channel, stream,
  mhome, msearch, msongs, mmore, mradio, mplaylist, malbum, martist, mlyrics, maudio, visitor, sesion,
  version: async () => ({ engine: 'youtubei.js', version: '18.3.0' }) };
globalThis.__yt = function (method, arg, cb) {
  const fn = api[method];
  if (!fn) { cb(JSON.stringify({ ok: false, error: 'Método desconocido: ' + method })); return; }
  Promise.resolve().then(() => fn(arg)).then(
    (data) => cb(ascii(JSON.stringify({ ok: true, data }))),
    (e) => cb(ascii(JSON.stringify({ ok: false, error: String((e && (e.message || e)) || 'Error') })))
  );
};
