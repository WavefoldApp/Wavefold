import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import kotlinx.coroutines.*
import java.net.InetAddress
import java.net.ServerSocket

private val unhandled = java.util.concurrent.atomic.AtomicInteger()
private val listenerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO +
    CoroutineExceptionHandler { _, _ -> unhandled.incrementAndGet() })
private suspend fun openPort(): Pair<EmbeddedServer<*, *>, Int>? =
    run {
        var created: EmbeddedServer<*, *>? = null
        try {
            val candidateServer = listenerScope.embeddedServer(CIO, port = 0, host = "127.0.0.1") { routing {} }
            created = candidateServer
            candidateServer.start(wait = false)
            val bound = withTimeoutOrNull(5_000) { candidateServer.engine.resolvedConnectors().firstOrNull()?.port }
            if (bound == null || bound <= 0) error("Connect port unavailable")
            candidateServer to bound
        } catch (failure: Exception) {
            withContext(NonCancellable) { runCatching { created?.stop(0, 1000) } }
            if (failure is CancellationException && !currentCoroutineContext().isActive) throw failure
            null
        }
    }
fun main() = runBlocking {
    val loopback = InetAddress.getByName("127.0.0.1")
    ServerSocket(47231, 8, loopback).use {
        ServerSocket(47232, 8, loopback).use {
            val a = checkNotNull(openPort())
            val b = checkNotNull(openPort())
            check(a.second != b.second)
            check(a.second !in listOf(47231,47232) && b.second !in listOf(47231,47232))
            a.first.stop(0, 1000)
            b.first.stop(0, 1000)
        }
    }
    check(unhandled.get() == 0)
    listenerScope.cancel()
    println("PASS: original and another fixed port occupied; two Wavefold-style Ktor listeners bound distinct OS-assigned ports concurrently.")
}
