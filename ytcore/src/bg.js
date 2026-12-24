// Credencial de YouTube (PoToken) con BgUtils (MIT), dentro de un WebView escondido de la app.
// La app (Kotlin) hace los pedidos de red y le pasa los datos por el puente "Puente".
import { BotGuardClient } from 'bgutils-js/botguard';
import { WebPoMinter } from 'bgutils-js/webpo';

let salida = [];
let minter = null;

window.__bgIniciar = async () => {
  try {
    new Function(Puente.dato('interprete'))();
    const cli = await BotGuardClient.create({ program: Puente.dato('programa'), globalName: Puente.dato('global'), globalObject: window });
    salida = [];
    const snap = await cli.snapshot({ webPoSignalOutput: salida });
    Puente.respuesta('snap', snap);
  } catch (e) { Puente.respuesta('error', String((e && e.message) || e)); }
};

window.__bgMinter = async (token) => {
  try {
    minter = await WebPoMinter.create({ integrityToken: token }, salida);
    Puente.respuesta('minter', 'ok');
  } catch (e) { Puente.respuesta('error', String((e && e.message) || e)); }
};

window.__bgMint = async (n, id) => {
  try { Puente.mint(n, await minter.mintAsWebsafeString(id), ''); }
  catch (e) { Puente.mint(n, '', String((e && e.message) || e)); }
};
