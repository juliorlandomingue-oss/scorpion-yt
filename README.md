# YouTube S y YT Music S

Código fuente de las apps para Android **YouTube S** (video) y **YT Music S** (música), versión 1.4.2.

Licencia: **GPL-3.0** (ver `LICENSE`). Se puede usar, estudiar, cambiar y repartir bajo esos términos.

No son productos de Google ni de YouTube, ni están asociados a ellos.

## Compilar

Hace falta JDK 17 o más nuevo y el SDK de Android 35.

```
./gradlew :app:assembleVideoRelease     # YouTube S
./gradlew :app:assembleMusicaRelease    # YT Music S
```

Sin `keystore.properties`, el APK sale sin firmar.

`app/src/musica/assets/ytcore.js` se arma con `ytcore/`: `npm ci && npm run build` (YouTube.js, core-js y piezas propias).

## Ayudante de YouTube para PC

`pc-ayudante/` es el programa aparte que usa **Play Pro para PC** (Windows) para buscar y reproducir YouTube. Usa el mismo motor que las apps de Android. Play Pro lo abre y le habla por texto, una línea JSON por pedido. Se arma con `gradle jar` (JDK 21).

## Piezas de otros

- [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0) y el generador de tokens de [NewPipe](https://github.com/TeamNewPipe/NewPipe) (GPL-3.0), en `motor/potoken`.
- [YouTube.js](https://github.com/LuanRT/YouTube.js) (MIT), [core-js](https://github.com/zloirock/core-js) (MIT), [QuickJS](https://bellard.org/quickjs/) (MIT) y [quickjs-wrapper](https://github.com/HarlonWang/quickjs-wrapper). Los avisos están en `app/src/musica/assets/ytcore-licencias.txt`.
- AndroidX, Media3, OkHttp, RxJava, Coil y ZXing (Apache-2.0).
