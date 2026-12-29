package io.github.victorchavespc.bornal.farol

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import javax.net.SocketFactory

data class RedePropria(val nome: String, val senha: String)

/** Quem está na mesma rede local que este celular. A rede do celular (4G, 5G) e VPN nunca contam. */
class RedeLocal(private val contexto: Context) {
    private val conexoes = contexto.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION")
    private fun redes(): List<Pair<Network, NetworkCapabilities>> =
        conexoes.allNetworks.mapNotNull { rede -> conexoes.getNetworkCapabilities(rede)?.let { rede to it } }

    private fun NetworkCapabilities.foraDoLocal() = hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || hasTransport(NetworkCapabilities.TRANSPORT_VPN)

    private fun Network.enderecos(): List<InetAddress> = conexoes.getLinkProperties(this)?.linkAddresses.orEmpty().map { it.address }

    /** Endereços deste celular em redes locais. Os do ponto de acesso, que o Android não lista como rede, vêm primeiro. */
    fun enderecos(): List<InetAddress> {
        val redes = redes()
        val deFora = redes.filter { it.second.foraDoLocal() }.flatMap { it.first.enderecos() }.toSet()
        val deRedes = redes.flatMap { it.first.enderecos() }.toSet()
        // Interface da operadora pode ter número de rede local; pelo nome se reconhece mesmo quando não está em uso.
        return runCatching { NetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
            .filter { runCatching { it.isUp && !it.isLoopback && !it.isPointToPoint }.getOrDefault(false) && OPERADORA.none { nome -> it.name.startsWith(nome) } }
            .flatMap { it.inetAddresses.toList() }.filter { it is Inet4Address && it.isSiteLocalAddress && it !in deFora }.sortedBy { it in deRedes }
    }

    /** Endereço do aparelho que criou a rede em que estamos: é onde o Farol costuma estar. */
    fun donosDaRede(): List<InetAddress> = redes().filterNot { it.second.foraDoLocal() }
        .flatMap { (rede) -> conexoes.getLinkProperties(rede)?.routes.orEmpty().mapNotNull { it.gateway } }.filter { it is Inet4Address && it.isSiteLocalAddress }.distinct()

    /** Sai pela rede em que o vizinho está. Sem isto, um Wi-Fi sem internet perderia a vez para a rede do celular. */
    fun saidaPara(vizinho: InetAddress): SocketFactory = redes().filterNot { it.second.foraDoLocal() }.firstOrNull { (rede) ->
        conexoes.getLinkProperties(rede)?.routes.orEmpty().any { !it.isDefaultRoute && it.matches(vizinho) }
    }?.first?.socketFactory ?: SocketFactory.getDefault()

    companion object {
        private val OPERADORA = listOf("rmnet", "ccmni", "pdp", "ppp", "tun", "wwan", "v4-", "clat")

        /** Falta para servir ou visitar um aparelho na rede local. */
        fun permissoesDaRede(contexto: Context) = buildList {
            if (Build.VERSION.SDK_INT >= 37) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }.filter { contexto.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        /** Falta, além disso, para criar uma rede. */
        fun permissoesParaCriar(contexto: Context) = permissoesDaRede(contexto) + listOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION,
        ).filter { contexto.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }
}

/** Rede Wi-Fi criada pelo app, só entre aparelhos, sem internet e sem gastar dados. */
class PontoDeAcesso(contexto: Context) {
    private val wifi = contexto.getSystemService(WifiManager::class.java)
    private var reserva: WifiManager.LocalOnlyHotspotReservation? = null
    private var pedido = 0

    enum class Falha { RECUSADA, SEM_PERMISSAO, CAIU }

    /** As respostas chegam na linha principal. */
    @SuppressLint("MissingPermission") // Quem chama pede antes; se faltar, o Android responde com SecurityException.
    fun criar(aoPronta: (RedePropria) -> Unit, aoFalhar: (Falha) -> Unit) {
        desligar()
        val este = ++pedido
        try {
            wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(nova: WifiManager.LocalOnlyHotspotReservation) {
                    if (este != pedido) { nova.close(); return }
                    reserva = nova
                    dados(nova)?.let(aoPronta) ?: run { desligar(); aoFalhar(Falha.RECUSADA) }
                }

                override fun onFailed(motivo: Int) {
                    Log.w("BornalFarol", "Rede não criada: $motivo")
                    if (este == pedido) aoFalhar(Falha.RECUSADA)
                }

                override fun onStopped() {
                    if (este == pedido && reserva != null) { reserva = null; aoFalhar(Falha.CAIU) }
                }
            }, Handler(Looper.getMainLooper()))
        } catch (erro: SecurityException) {
            // Também acontece no Android 10 a 12 com a localização desligada.
            Log.w("BornalFarol", "Rede sem permissão", erro); aoFalhar(Falha.SEM_PERMISSAO)
        } catch (erro: IllegalStateException) {
            Log.w("BornalFarol", "Rede já pedida", erro); aoFalhar(Falha.RECUSADA)
        }
    }

    fun desligar() {
        pedido++
        reserva?.close()
        reserva = null
    }

    private fun dados(reserva: WifiManager.LocalOnlyHotspotReservation): RedePropria? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        reserva.softApConfiguration.run {
            @Suppress("DEPRECATION")
            val nome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) wifiSsid?.toString()?.removeSurrounding("\"") else ssid
            nome?.let { RedePropria(it, passphrase.orEmpty()) }
        }
    } else {
        @Suppress("DEPRECATION")
        reserva.wifiConfiguration?.run { SSID?.let { RedePropria(it.removeSurrounding("\""), preSharedKey.orEmpty().removeSurrounding("\"")) } }
    }
}

/** O texto que a câmera dos celulares entende como "entrar nesta rede". */
fun RedePropria.paraQr(): String {
    fun String.protegido() = replace(Regex("([\\\\;,:\"])"), "\\\\$1")
    return if (senha.isEmpty()) "WIFI:T:nopass;S:${nome.protegido()};;" else "WIFI:T:WPA;S:${nome.protegido()};P:${senha.protegido()};;"
}
