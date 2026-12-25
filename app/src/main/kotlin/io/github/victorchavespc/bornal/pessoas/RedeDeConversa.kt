package io.github.victorchavespc.bornal.pessoas

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import io.github.victorchavespc.bornal.farol.RedeLocal
import io.github.victorchavespc.bornal.nucleo.PortaDeConversa
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** A conversa pelo Wi-Fi em que os celulares estão ou pelo ponto de acesso de um deles. Nunca pela rede do celular. */
class RedeDeConversa(private val contexto: Context, private val escopo: CoroutineScope, private val portas: Iterable<Int>) {
    private val rede = RedeLocal(contexto)
    private val gerente = contexto.getSystemService(NsdManager::class.java)
    private val achados = ConcurrentHashMap<String, InetSocketAddress>()
    @Volatile private var locais: Set<InetAddress> = emptySet()
    private var servidor: PortaDeConversa? = null
    private var anuncio: NsdManager.RegistrationListener? = null
    private var procura: NsdManager.DiscoveryListener? = null

    /** Falso se nenhuma porta estava livre. */
    @Synchronized fun ligar(atender: (InputStream, OutputStream) -> Unit): Boolean {
        if (servidor != null) return true
        locais = rede.enderecos().toSet()
        val novo = PortaDeConversa({ nosso -> nosso.isLoopbackAddress || nosso in locais || nosso in rede.enderecos().toSet().also { locais = it } }) { atender(it.getInputStream(), it.getOutputStream()) }
        val porta = try { novo.ligar(portas) } catch (erro: IOException) { Log.w(MARCA, "Sem porta livre", erro); return false }
        servidor = novo
        anunciar(porta); procurar()
        return true
    }

    @Synchronized fun desligar() {
        servidor?.desligar(); servidor = null
        anuncio?.let { runCatching { gerente.unregisterService(it) } }; anuncio = null
        procura?.let { runCatching { gerente.stopServiceDiscovery(it) } }; procura = null
        achados.clear()
    }

    fun haRede() = rede.enderecos().isNotEmpty()

    /** Quem se anunciou na rede e o dono do ponto de acesso, que alguns aparelhos não deixam se anunciar. */
    fun vizinhos(): Set<InetSocketAddress> {
        val nossos = rede.enderecos().toSet()
        if (nossos.isEmpty()) return emptySet()
        return (achados.values + rede.donosDaRede().map { InetSocketAddress(it, PortaDeConversa.PORTAS.first) }).filterTo(LinkedHashSet()) { it.address !in nossos }
    }

    /** Lança [IOException] se ninguém atender. Bloqueia: use fora da tela. */
    fun <T> chamar(vizinho: InetSocketAddress, conversar: (InputStream, OutputStream) -> T): T = rede.saidaPara(vizinho.address).createSocket().use {
        it.connect(vizinho, ESPERA); it.soTimeout = PortaDeConversa.ESPERA; it.tcpNoDelay = true
        conversar(it.getInputStream(), it.getOutputStream())
    }

    private fun anunciar(porta: Int) {
        val escuta = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, erro: Int) { Log.i(MARCA, "Sem anúncio na rede: $erro") }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, erro: Int) = Unit
        }
        runCatching { gerente.registerService(NsdServiceInfo().apply { serviceName = "Bornal"; serviceType = TIPO; port = porta }, NsdManager.PROTOCOL_DNS_SD, escuta); anuncio = escuta }.onFailure { Log.i(MARCA, "Sem anúncio na rede", it) }
    }

    private fun procurar() {
        val vez = Mutex()
        val escuta = object : NsdManager.DiscoveryListener {
            // O Android só resolve um nome por vez.
            override fun onServiceFound(info: NsdServiceInfo) { escopo.launch(Dispatchers.IO) { vez.withLock { resolver(info)?.let { achados[info.serviceName] = it } } } }
            override fun onServiceLost(info: NsdServiceInfo) { achados.remove(info.serviceName) }
            override fun onDiscoveryStarted(tipo: String) = Unit
            override fun onDiscoveryStopped(tipo: String) = Unit
            override fun onStartDiscoveryFailed(tipo: String, erro: Int) { Log.i(MARCA, "Sem procura na rede: $erro") }
            override fun onStopDiscoveryFailed(tipo: String, erro: Int) = Unit
        }
        runCatching { gerente.discoverServices(TIPO, NsdManager.PROTOCOL_DNS_SD, escuta); procura = escuta }.onFailure { Log.i(MARCA, "Sem procura na rede", it) }
    }

    @Suppress("DEPRECATION") // O jeito novo fica avisando a cada mudança; aqui basta uma resposta.
    private suspend fun resolver(info: NsdServiceInfo): InetSocketAddress? = withTimeoutOrNull(8_000) {
        suspendCancellableCoroutine { volta ->
            gerente.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, erro: Int) { if (volta.isActive) volta.resume(null) }
                override fun onServiceResolved(info: NsdServiceInfo) { if (volta.isActive) volta.resume(info.host?.let { InetSocketAddress(it, info.port) }) }
            })
        }
    }

    private companion object {
        const val MARCA = "BornalConversa"
        const val TIPO = "_bornal-gente._tcp."
        const val ESPERA = 4_000
    }
}
