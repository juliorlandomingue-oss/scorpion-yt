package com.scorpiontv.yt.motor

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

/**
 * El Inicio de YouTube, armado por nosotros: YouTube sacó su página de Tendencias y lo que quedaba por defecto era la
 * sección "En vivo" (todo transmisiones). Mezcla lo último de los canales que sigue o mira con una búsqueda de cada
 * sección (noticias, fútbol, estrenos, música, variados). Sin en vivos, sin cortos y sin videos de hace años.
 */
object YtHomeFeed {
    private const val TOKEN = "inicio:"
    private const val PAGES = 5
    private const val PER_SEARCH = 5
    private const val PER_CHANNEL = 3
    private const val CHANNELS = 4

    private val sections = listOf(
        listOf("noticias Paraguay hoy", "último momento Paraguay", "noticias internacionales en español hoy"),
        listOf("resumen fútbol paraguayo goles", "Copa Libertadores resumen goles", "selección paraguaya", "fútbol internacional resumen goles español"),
        listOf("tráiler oficial español latino", "estrenos de películas tráiler latino", "series nuevas tráiler español latino"),
        listOf("música nueva video oficial", "estreno reggaetón video oficial", "cumbia nueva video oficial", "música paraguaya nueva"),
        listOf("documental completo en español", "entrevista podcast en español", "tecnología novedades en español", "recetas fáciles", "humor en español", "curiosidades del mundo en español")
    )

    fun isToken(next: String) = next.startsWith(TOKEN)

    /** `variant` = cuántas veces se tocó Recargar: cambia las búsquedas y los canales. */
    suspend fun first(c: Context, variant: Int): YtList = page(c, variant, PAGES - 1)

    suspend fun more(c: Context, next: String): YtList {
        val (n, left) = next.removePrefix(TOKEN).split(":").map { it.toInt() }
        return page(c, n, left)
    }

    private suspend fun page(c: Context, n: Int, left: Int): YtList = coroutineScope {
        val channels = myChannels(c)
        val turn = if (channels.isEmpty()) emptyList()
            else (0 until CHANNELS).map { channels[(n * CHANNELS + it) % channels.size] }.distinct()
        val jobs = turn.map { url -> async { runCatching { withTimeout(20_000) { good(YtClient.channel(c, url).list.items).take(PER_CHANNEL) } } } } +
            sections.map { qs -> async { runCatching { withTimeout(20_000) { good(YtClient.search(c, qs[n % qs.size]).items).take(PER_SEARCH) } } } }
        val results = jobs.awaitAll()
        val lists = results.mapNotNull { it.getOrNull() }
        if (lists.isEmpty()) throw results.first().exceptionOrNull() as? YtException ?: YtException("No se pudo cargar. Probá de nuevo.")
        // Uno de cada lista por vuelta, para que arriba haya de todo.
        val mixed = (0 until PER_SEARCH).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinctBy { it.url }
        YtList(mixed, if (left > 0) "$TOKEN${n + 1}:${left - 1}" else null)
    }

    /** Primero los que sigue; después los de los últimos videos que miró. */
    private fun myChannels(c: Context): List<String> {
        val store = YtStore(c)
        return (store.channels().map { it.url } + store.history().take(12).map { it.channelUrl }).filter { it.isNotBlank() }.distinct()
    }

    private val old = Regex("\\b(years?|años?)\\b", RegexOption.IGNORE_CASE)
    private val wasLive = Regex("^(streamed|transmitido|emitido)", RegexOption.IGNORE_CASE)

    private fun good(items: List<YtItem>) = items.filter {
        it.isVideo && !it.live && it.duration >= 60 && !old.containsMatchIn(it.date) && !wasLive.containsMatchIn(it.date)
    }
}
