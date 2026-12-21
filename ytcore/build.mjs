// Arma app/src/main/assets/ytcore.js (YouTube.js + piezas de navegador) para el motor QuickJS de Play Pro.
import { build } from 'esbuild';
import { readFileSync, writeFileSync, statSync } from 'node:fs';
const out = '../app/src/musica/assets/ytcore.js';
await build({
  entryPoints: ['src/main.js'],
  bundle: true,
  format: 'iife',
  platform: 'neutral',
  mainFields: ['module', 'main'],
  conditions: ['default'],
  target: 'es2020',
  minify: !process.env.DEBUG,
  legalComments: 'none',
  outfile: out,
  logLevel: 'warning'
});
console.log('ytcore.js', (statSync(out).size / 1024).toFixed(0), 'KB');
// Avisos de licencia de lo que va adentro (archivo dentro del APK, no se muestra en pantalla).
const lic = (p) => readFileSync('node_modules/' + p + '/LICENSE', 'utf8');
writeFileSync('../app/src/musica/assets/ytcore-licencias.txt',
  'youtubei.js (YouTube.js) - https://github.com/LuanRT/YouTube.js\n\n' + lic('youtubei.js') +
  '\n\n----------------------------------------\ncore-js - https://github.com/zloirock/core-js\n\n' + lic('core-js') +
  '\n\n----------------------------------------\nQuickJS - https://bellard.org/quickjs/\n\n' + readFileSync('licencias/quickjs.txt', 'utf8') +
  '\n\n----------------------------------------\nquickjs-wrapper - https://github.com/HarlonWang/quickjs-wrapper\n\n' + readFileSync('licencias/quickjs-wrapper.txt', 'utf8') + '\n');
