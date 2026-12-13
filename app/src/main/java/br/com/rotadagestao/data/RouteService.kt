package br.com.rotadagestao.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import br.com.rotadagestao.domain.City
import br.com.rotadagestao.domain.RouteError
import br.com.rotadagestao.domain.RouteOutcome
import br.com.rotadagestao.domain.RouteParsing
import br.com.rotadagestao.domain.RouteResult
import br.com.rotadagestao.domain.RouteStage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

/**
 * Distância pela estrada entre duas cidades.
 *
 * Por que era lento antes: a versão 1.0/1.1 não calculava rota — o modo GPS só somava a distância
 * enquanto o caminhão andava, e ficava parado esperando sinal de satélite.
 *
 * Agora:
 *  - coordenadas vêm da base IBGE do próprio aparelho (instantâneo, sem internet);
 *  - UMA requisição curta ao serviço de rotas (OSRM, sem traçado do percurso: resposta de poucos KB);
 *  - tempo limite de conexão (8 s) e de resposta (15 s), com 1 nova tentativa automática se a rede cair;
 *  - verificação de conexão antes de tentar (falha na hora quando está sem internet);
 *  - resultado salvo no aparelho: a mesma rota não é consultada de novo;
 *  - pedidos iguais ao mesmo tempo são unificados (nunca duas requisições para a mesma rota);
 *  - tudo fora da thread principal: a tela nunca trava.
 *
 * Só são enviadas as coordenadas das duas cidades. Nenhum dado financeiro sai do aparelho.
 */
object RouteService {
    const val BASE_URL = "https://router.project-osrm.org"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val PREFS = "rota_routes_cache"

    private val inFlight = HashMap<String, CompletableDeferred<RouteOutcome>>()

    fun cached(context: Context, from: City, to: City): RouteResult? {
        val v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(RouteParsing.cacheKey(from, to), null) ?: return null
        val p = v.split(';')
        val m = p.getOrNull(0)?.toDoubleOrNull() ?: return null
        val s = p.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        return RouteResult(m, s, fromCache = true)
    }

    private fun save(context: Context, from: City, to: City, r: RouteResult) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(RouteParsing.cacheKey(from, to), "${r.distanceMeters};${r.durationSeconds}").apply()
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Calcula a rota informando cada etapa real em [onStage] (e mensagens extras em [onNote]).
     * Cancelável: se a tela for fechada, a conexão é interrompida.
     */
    suspend fun calculate(
        context: Context,
        from: City?,
        to: City?,
        onStage: (RouteStage) -> Unit,
        onNote: (String?) -> Unit = {}
    ): RouteOutcome = withContext(Dispatchers.IO) {
        onStage(RouteStage.COORDINATES)
        if (from == null || to == null) return@withContext RouteOutcome.Failure(RouteError.MISSING_CITY)
        if (from.ibge == to.ibge) return@withContext RouteOutcome.Failure(RouteError.SAME_CITY)

        onStage(RouteStage.PREPARING)
        cached(context, from, to)?.let {
            onStage(RouteStage.FINISHING)
            return@withContext RouteOutcome.Success(it)
        }
        if (!isOnline(context)) return@withContext RouteOutcome.Failure(RouteError.OFFLINE)

        val key = RouteParsing.cacheKey(from, to)
        val (deferred, owner) = synchronized(inFlight) {
            val existing = inFlight[key]
            if (existing != null) existing to false
            else CompletableDeferred<RouteOutcome>().also { inFlight[key] = it } to true
        }
        onStage(RouteStage.QUERYING)
        if (!owner) return@withContext deferred.await() // já existe um cálculo igual em andamento

        val outcome = try {
            queryWithRetry(RouteParsing.osrmUrl(BASE_URL, from, to), onNote)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) {
                synchronized(inFlight) { inFlight.remove(key) }
                deferred.cancel()
                throw e
            }
            RouteOutcome.Failure(RouteError.UNKNOWN, e.message)
        }

        if (outcome is RouteOutcome.Success) {
            onStage(RouteStage.PROCESSING)
            onStage(RouteStage.FINISHING)
            save(context, from, to, outcome.result)
        }
        synchronized(inFlight) { inFlight.remove(key) }
        deferred.complete(outcome)
        outcome
    }

    private suspend fun queryWithRetry(url: String, onNote: (String?) -> Unit): RouteOutcome {
        val maxAttempts = 2
        var last: RouteOutcome = RouteOutcome.Failure(RouteError.UNKNOWN)
        for (attempt in 1..maxAttempts) {
            coroutineContext.ensureActive()
            last = queryOnce(url)
            val retry = last is RouteOutcome.Failure && (last.error == RouteError.TIMEOUT || last.error == RouteError.OFFLINE ||
                last.error == RouteError.UNAVAILABLE || last.error == RouteError.BUSY)
            if (!retry || attempt == maxAttempts) break
            onNote("Conexão lenta ou instável — tentando novamente (tentativa ${attempt + 1} de $maxAttempts)…")
            delay(if ((last as RouteOutcome.Failure).error == RouteError.BUSY) 2_000 else 800)
        }
        onNote(null)
        return last
    }

    /**
     * Uma requisição em thread própria. Se o cálculo for cancelado (tela fechada ou novo pedido),
     * a conexão é derrubada na hora, sem esperar o tempo limite.
     */
    private suspend fun queryOnce(url: String): RouteOutcome = suspendCancellableCoroutine { cont ->
        val conn = URL(url).openConnection() as HttpURLConnection
        cont.invokeOnCancellation { runCatching { conn.disconnect() } }
        Thread({
            val r = request(conn)
            if (cont.isActive) cont.resume(r)
        }, "rota-route-request").start()
    }

    private fun request(conn: HttpURLConnection): RouteOutcome = try {
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "RotaDaGestao/1.2 (Android; app de gestao para caminhoneiros)")
        conn.setRequestProperty("Accept", "application/json")
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) }
        RouteParsing.parseOsrm(code, body)
    } catch (e: SocketTimeoutException) {
        RouteOutcome.Failure(RouteError.TIMEOUT)
    } catch (e: UnknownHostException) {
        RouteOutcome.Failure(RouteError.OFFLINE)
    } catch (e: SSLException) {
        RouteOutcome.Failure(RouteError.UNAVAILABLE, "falha de segurança na conexão")
    } catch (e: InterruptedIOException) {
        RouteOutcome.Failure(RouteError.TIMEOUT)
    } catch (e: IOException) {
        RouteOutcome.Failure(RouteError.OFFLINE, e.message)
    } catch (e: Exception) {
        RouteOutcome.Failure(RouteError.UNKNOWN, e.message)
    } finally {
        runCatching { conn.disconnect() }
    }
}
