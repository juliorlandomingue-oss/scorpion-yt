// Piezas de navegador que QuickJS no trae y YouTube.js usa. Lo que llega de afuera (Play Pro o la prueba en la PC):
//   __http(pedidoJson, cb)  → cb(estado, cabecerasJson, cuerpoBase64, urlFinal, error, cuerpoTexto)
//                              (si la respuesta es texto llega en cuerpoTexto y cuerpoBase64 viene vacío)
//   __timer(ms, cb)         → llama cb() después de ms
//   __log(texto)
import 'core-js/actual/url';
import 'core-js/actual/url-search-params';

const g = globalThis;

/** Texto solo con caracteres simples (lo demás como \uXXXX), para pasarlo sin problemas entre JavaScript y Kotlin. */
export function ascii(json) { return json.replace(/[\u007f-\uffff]/g, (c) => '\\u' + ('000' + c.charCodeAt(0).toString(16)).slice(-4)); }

if (!g.console) {
  const out = (...a) => { try { g.__log && g.__log(a.map(String).join(' ')); } catch (_) { } };
  g.console = { log: out, info: out, warn: out, error: out, debug: () => { }, trace: () => { } };
}

// ---- base64 ----
const B64 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
const B64I = new Uint8Array(128); for (let i = 0; i < 64; i++) B64I[B64.charCodeAt(i)] = i;
export function bytesToB64(b) {
  let s = '', i = 0;
  for (; i + 2 < b.length; i += 3) { const n = (b[i] << 16) | (b[i + 1] << 8) | b[i + 2]; s += B64[n >> 18] + B64[(n >> 12) & 63] + B64[(n >> 6) & 63] + B64[n & 63]; }
  if (i < b.length) {
    const n = (b[i] << 16) | ((i + 1 < b.length ? b[i + 1] : 0) << 8);
    s += B64[n >> 18] + B64[(n >> 12) & 63] + (i + 1 < b.length ? B64[(n >> 6) & 63] : '=') + '=';
  }
  return s;
}
export function b64ToBytes(s) {
  s = String(s).replace(/[^A-Za-z0-9+/]/g, '');
  const out = new Uint8Array((s.length * 3) >> 2); let o = 0;
  for (let i = 0; i < s.length; i += 4) {
    const n = (B64I[s.charCodeAt(i)] << 18) | (B64I[s.charCodeAt(i + 1)] << 12) | ((B64I[s.charCodeAt(i + 2)] || 0) << 6) | (B64I[s.charCodeAt(i + 3)] || 0);
    out[o++] = n >> 16; if (i + 2 < s.length) out[o++] = (n >> 8) & 255; if (i + 3 < s.length) out[o++] = n & 255;
  }
  return out.subarray(0, o);
}
if (!g.btoa) g.btoa = (s) => { s = String(s); const b = new Uint8Array(s.length); for (let i = 0; i < s.length; i++) b[i] = s.charCodeAt(i) & 255; return bytesToB64(b); };
if (!g.atob) g.atob = (s) => { const b = b64ToBytes(s); let r = ''; for (let i = 0; i < b.length; i++) r += String.fromCharCode(b[i]); return r; };

// ---- texto UTF-8 ----
if (!g.TextEncoder) g.TextEncoder = class TextEncoder {
  get encoding() { return 'utf-8'; }
  encode(str = '') {
    str = String(str); const out = [];
    for (let i = 0; i < str.length; i++) {
      let c = str.charCodeAt(i);
      if (c >= 0xd800 && c < 0xdc00 && i + 1 < str.length) { const d = str.charCodeAt(i + 1); if (d >= 0xdc00 && d < 0xe000) { c = 0x10000 + ((c - 0xd800) << 10) + (d - 0xdc00); i++; } }
      if (c < 0x80) out.push(c);
      else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63));
      else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
      else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63));
    }
    return new Uint8Array(out);
  }
};
if (!g.TextDecoder) g.TextDecoder = class TextDecoder {
  get encoding() { return 'utf-8'; }
  decode(buf) {
    if (!buf) return '';
    const b = buf instanceof Uint8Array ? buf : ArrayBuffer.isView(buf) ? new Uint8Array(buf.buffer, buf.byteOffset, buf.byteLength) : new Uint8Array(buf);
    let s = '', chunk = [];
    for (let i = 0; i < b.length;) {
      let c = b[i++];
      if (c >= 0xf0) c = ((c & 7) << 18) | ((b[i++] & 63) << 12) | ((b[i++] & 63) << 6) | (b[i++] & 63);
      else if (c >= 0xe0) c = ((c & 15) << 12) | ((b[i++] & 63) << 6) | (b[i++] & 63);
      else if (c >= 0xc0) c = ((c & 31) << 6) | (b[i++] & 63);
      if (c >= 0x10000) { c -= 0x10000; chunk.push(0xd800 + (c >> 10), 0xdc00 + (c & 1023)); } else chunk.push(c);
      if (chunk.length > 8000) { s += String.fromCharCode.apply(null, chunk); chunk = []; }
    }
    return s + String.fromCharCode.apply(null, chunk);
  }
};

// ---- temporizadores ----
let timerId = 0; const timers = new Map();
if (!g.setTimeout) {
  g.setTimeout = (fn, ms = 0, ...args) => {
    const id = ++timerId; timers.set(id, true);
    g.__timer(Math.max(0, ms | 0), () => { if (timers.delete(id)) { try { fn(...args); } catch (e) { console.error(e); } } });
    return id;
  };
  g.clearTimeout = (id) => { timers.delete(id); };
  g.setInterval = (fn, ms = 0) => {
    const id = ++timerId; timers.set(id, true);
    const tick = () => g.__timer(Math.max(1, ms | 0), () => { if (timers.has(id)) { try { fn(); } catch (e) { console.error(e); } tick(); } });
    tick(); return id;
  };
  g.clearInterval = (id) => { timers.delete(id); };
}
if (!g.queueMicrotask) g.queueMicrotask = (fn) => Promise.resolve().then(fn);
if (!g.structuredClone) g.structuredClone = (v) => v === undefined ? v : JSON.parse(JSON.stringify(v));
if (!g.performance) g.performance = { now: () => Date.now() };
if (!g.Intl) g.Intl = { DateTimeFormat: () => ({ resolvedOptions: () => ({ timeZone: 'America/Asuncion' }) }) };

// ---- números al azar ----
if (!g.crypto) g.crypto = {};
if (!g.crypto.getRandomValues) g.crypto.getRandomValues = (a) => { for (let i = 0; i < a.length; i++) a[i] = Math.floor(Math.random() * 256); return a; };

// ---- eventos ----
if (!g.Event) g.Event = class Event {
  constructor(type, init = {}) { this.type = type; this.bubbles = !!init.bubbles; this.cancelable = !!init.cancelable; this.defaultPrevented = false; }
  preventDefault() { this.defaultPrevented = true; }
  stopPropagation() { } stopImmediatePropagation() { }
};
if (!g.CustomEvent) g.CustomEvent = class CustomEvent extends g.Event {
  constructor(type, init = {}) { super(type, init); this.detail = init.detail === undefined ? null : init.detail; }
};
if (!g.EventTarget) g.EventTarget = class EventTarget {
  constructor() { Object.defineProperty(this, '__l', { value: new Map() }); }
  addEventListener(type, fn, opts) {
    if (!fn) return; const l = this.__l.get(type) || []; if (l.some(x => x.fn === fn)) return;
    l.push({ fn, once: !!(opts && opts.once) }); this.__l.set(type, l);
  }
  removeEventListener(type, fn) { const l = this.__l.get(type); if (l) this.__l.set(type, l.filter(x => x.fn !== fn)); }
  dispatchEvent(ev) {
    const l = (this.__l.get(ev.type) || []).slice();
    for (const x of l) {
      if (x.once) this.removeEventListener(ev.type, x.fn);
      try { typeof x.fn === 'function' ? x.fn.call(this, ev) : x.fn.handleEvent(ev); } catch (e) { console.error(e); }
    }
    return !ev.defaultPrevented;
  }
};
if (!g.AbortSignal) g.AbortSignal = class AbortSignal extends g.EventTarget {
  constructor() { super(); this.aborted = false; this.reason = undefined; }
  throwIfAborted() { if (this.aborted) throw this.reason; }
};
if (!g.AbortController) g.AbortController = class AbortController {
  constructor() { this.signal = new g.AbortSignal(); }
  abort(reason) { if (this.signal.aborted) return; this.signal.aborted = true; this.signal.reason = reason || new Error('Aborted'); this.signal.dispatchEvent(new g.Event('abort')); }
};

// ---- pedidos web (fetch) ----
export class Headers {
  constructor(init) {
    this._m = new Map();
    if (!init) return;
    if (init instanceof Headers) init.forEach((v, k) => this.append(k, v));
    else if (Array.isArray(init)) init.forEach(([k, v]) => this.append(k, v));
    else if (typeof init.forEach === 'function' && typeof init.get === 'function') init.forEach((v, k) => this.append(k, v));
    else Object.keys(init).forEach(k => this.append(k, init[k]));
  }
  append(k, v) { k = String(k).toLowerCase(); const o = this._m.get(k); this._m.set(k, o === undefined ? String(v) : o + ', ' + v); }
  set(k, v) { this._m.set(String(k).toLowerCase(), String(v)); }
  get(k) { const v = this._m.get(String(k).toLowerCase()); return v === undefined ? null : v; }
  has(k) { return this._m.has(String(k).toLowerCase()); }
  delete(k) { this._m.delete(String(k).toLowerCase()); }
  forEach(fn, self) { this._m.forEach((v, k) => fn.call(self, v, k, this)); }
  *entries() { yield* this._m.entries(); }
  *keys() { yield* this._m.keys(); }
  *values() { yield* this._m.values(); }
  [Symbol.iterator]() { return this.entries(); }
  getSetCookie() { const v = this.get('set-cookie'); return v ? [v] : []; }
}

function toBytes(body) {
  if (body == null) return null;
  if (typeof body === 'string') return new g.TextEncoder().encode(body);
  if (body instanceof ArrayBuffer) return new Uint8Array(body);
  if (ArrayBuffer.isView(body)) return new Uint8Array(body.buffer, body.byteOffset, body.byteLength);
  if (body instanceof URLSearchParams) return new g.TextEncoder().encode(body.toString());
  return new g.TextEncoder().encode(String(body));
}

export class Request {
  constructor(input, init = {}) {
    const from = input instanceof Request ? input : null;
    this.url = from ? from.url : String(input instanceof URL ? input.href : input);
    this.method = String(init.method || (from && from.method) || 'GET').toUpperCase();
    this.headers = new Headers(init.headers || (from && from.headers) || undefined);
    this.body = init.body !== undefined ? init.body : from ? from.body : null;
    this.redirect = init.redirect || (from && from.redirect) || 'follow';
    this.signal = init.signal || (from && from.signal) || null;
    this.credentials = init.credentials || 'include';
  }
  clone() { return new Request(this); }
  async text() { const b = toBytes(this.body); return b ? new g.TextDecoder().decode(b) : ''; }
  async json() { return JSON.parse(await this.text()); }
  async arrayBuffer() { const b = toBytes(this.body) || new Uint8Array(0); return b.slice().buffer; }
}

export class Response {
  constructor(body, init = {}) {
    this._t = init._text != null ? init._text : null;
    this._b = this._t != null ? null : (toBytes(body) || new Uint8Array(0));
    this.status = init.status === undefined ? 200 : init.status;
    this.statusText = init.statusText || '';
    this.headers = new Headers(init.headers);
    this.url = init.url || '';
    this.ok = this.status >= 200 && this.status < 300;
    this.redirected = false;
    this.type = 'basic';
    this.bodyUsed = false;
  }
  get body() { return null; }
  _bytes() { if (!this._b) this._b = new g.TextEncoder().encode(this._t); return this._b; }
  clone() { return new Response(this._t != null ? null : this._b.slice(), { status: this.status, statusText: this.statusText, headers: this.headers, url: this.url, _text: this._t }); }
  async arrayBuffer() { this.bodyUsed = true; return this._bytes().slice().buffer; }
  async text() { this.bodyUsed = true; return this._t != null ? this._t : new g.TextDecoder().decode(this._b); }
  async json() { return JSON.parse(await this.text()); }
  async blob() { return this._bytes(); }
}

export function fetch(input, init = {}) {
  const req = input instanceof Request && !init.headers && init.body === undefined ? input : new Request(input, init);
  const headers = {}; req.headers.forEach((v, k) => { headers[k] = v; });
  const body = toBytes(req.body);
  return new Promise((resolve, reject) => {
    if (req.signal && req.signal.aborted) return reject(req.signal.reason || new Error('Aborted'));
    g.__http(ascii(JSON.stringify({ url: req.url, method: req.method, headers, body: body ? bytesToB64(body) : null })),
      (status, headersJson, bodyB64, finalUrl, error, bodyText) => {
        if (error) return reject(new TypeError('fetch failed: ' + error));
        let h = {}; try { h = JSON.parse(headersJson || '{}'); } catch (_) { }
        const init = { status, headers: h, url: finalUrl || req.url };
        if (bodyText != null) init._text = bodyText;
        const r = new Response(bodyText != null ? null : b64ToBytes(bodyB64 || ''), init);
        resolve(r);
      });
  });
}

if (!g.Headers) g.Headers = Headers;
if (!g.Request) g.Request = Request;
if (!g.Response) g.Response = Response;
if (!g.fetch) g.fetch = fetch;
if (!g.FormData) g.FormData = class FormData { constructor() { this._d = []; } append(k, v) { this._d.push([k, v]); } };
if (!g.File) g.File = class File { constructor(bits, name) { this.name = name; this._b = bits; } };
