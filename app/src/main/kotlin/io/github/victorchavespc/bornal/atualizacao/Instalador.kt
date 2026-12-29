package io.github.victorchavespc.bornal.atualizacao

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.StringRes
import androidx.core.content.IntentCompat
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.servicos
import java.io.File
import java.io.IOException
import kotlinx.coroutines.launch

/** Por que a atualização não entrou, em linguagem simples, e o que fazer. */
enum class Falha(@StringRes val motivo: Int, @StringRes val caminho: Int) {
    SEM_PERMISSAO(R.string.falha_permissao, R.string.falha_permissao_caminho),
    BLOQUEADA(R.string.falha_bloqueada, R.string.falha_bloqueada_caminho),
    DESENVOLVEDOR(R.string.falha_desenvolvedor, R.string.falha_desenvolvedor_caminho),
    DESENVOLVEDOR_SEM_INTERNET(R.string.falha_desenvolvedor_rede, R.string.falha_desenvolvedor_rede_caminho),
    CANCELADA(R.string.falha_cancelada, R.string.falha_cancelada_caminho),
    SEM_ESPACO(R.string.falha_espaco, R.string.falha_espaco_caminho),
    ARQUIVO_INVALIDO(R.string.falha_arquivo, R.string.falha_arquivo_caminho),
    INCOMPATIVEL(R.string.falha_incompativel, R.string.falha_incompativel_caminho),
    OUTRA(R.string.falha_outra, R.string.falha_outra_caminho),
}

class Instalador(private val contexto: Context) {
    fun instalar(apk: File) {
        val instalador = contexto.packageManager.packageInstaller
        val parametros = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(contexto.packageName)
            setSize(apk.length())
            if (semConfirmar) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        var numero = -1
        try {
            numero = instalador.createSession(parametros)
            instalador.openSession(numero).use { sessao ->
                sessao.openWrite("bornal", 0, apk.length()).use { saida ->
                    apk.inputStream().use { it.copyTo(saida) }
                    sessao.fsync(saida)
                }
                confirmar(instalador, sessao, numero)
            }
        } catch (erro: IOException) {
            abandonar(instalador, numero)
            throw ErroDeAtualizacao(Falha.SEM_ESPACO, erro.message.orEmpty())
        } catch (erro: SecurityException) {
            abandonar(instalador, numero)
            throw ErroDeAtualizacao(Falha.BLOQUEADA, erro.message.orEmpty())
        }
    }

    private fun confirmar(instalador: PackageInstaller, sessao: PackageInstaller.Session, numero: Int) {
        val retorno = PendingIntent.getBroadcast(
            contexto, numero,
            Intent(contexto, RecebeResultado::class.java).setPackage(contexto.packageName),
            // O sistema acrescenta o resultado ao aviso, por isso ele precisa ser mutável.
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
        ).intentSender
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && souOInstaladorRegistrado() && !contexto.servicos.presenca.naTela) {
            try {
                instalador.commitSessionAfterInstallConstraintsAreMet(
                    numero, retorno, PackageInstaller.InstallConstraints.GENTLE_UPDATE, ESPERA_MAXIMA,
                )
                return
            } catch (erro: SecurityException) {
                Log.i("BornalAtualiza", "Sistema não aceitou a espera; confirmando direto", erro)
            }
        }
        // Na primeira atualização o Bornal foi instalado à mão: quem chamou já conferiu que ele não está em uso.
        sessao.commit(retorno)
    }

    private fun souOInstaladorRegistrado(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        runCatching { contexto.packageManager.getInstallSourceInfo(contexto.packageName).installingPackageName }.getOrNull() == contexto.packageName

    private fun abandonar(instalador: PackageInstaller, numero: Int) {
        if (numero >= 0) runCatching { instalador.abandonSession(numero) }
    }

    companion object {
        private const val ESPERA_MAXIMA = 10 * 60 * 1000L
        /** Do Android 12 em diante, o app troca de versão sem perguntar. Antes, a pessoa sempre confirma com um toque. */
        val semConfirmar: Boolean @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S) get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
}

/** Recebe do sistema o resultado da instalação. */
class RecebeResultado : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val atualizador = contexto.servicos.atualizador
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val mensagem = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        Log.i("BornalAtualiza", "Resultado da instalação: $status $mensagem")
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> atualizador.concluir(EstadoAtualizacao.EmDia)
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmar = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                atualizador.aguardarToque()
                confirmar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (contexto.servicos.presenca.naTela) contexto.startActivity(confirmar) else Avisos.confirmar(contexto, confirmar)
            }
            else -> if (status == ESGOTOU_ESPERA) atualizador.adiar() else atualizador.falhou(interpretar(status, mensagem, intent))
        }
    }

    companion object {
        /** STATUS_FAILURE_TIMEOUT, que só existe a partir do Android 14. */
        private const val ESGOTOU_ESPERA = 8
        private const val MOTIVO_DESENVOLVEDOR = "android.content.pm.extra.DEVELOPER_VERIFICATION_FAILURE_REASON"
        private const val DESENVOLVEDOR_SEM_REDE = 1

        fun interpretar(status: Int, mensagem: String, intent: Intent? = null): Falha = when {
            intent?.hasExtra(MOTIVO_DESENVOLVEDOR) == true ->
                if (intent.getIntExtra(MOTIVO_DESENVOLVEDOR, 0) == DESENVOLVEDOR_SEM_REDE) Falha.DESENVOLVEDOR_SEM_INTERNET
                else Falha.DESENVOLVEDOR
            "DEVELOPER_VERIFICATION" in mensagem -> Falha.DESENVOLVEDOR
            status == PackageInstaller.STATUS_FAILURE_ABORTED -> Falha.CANCELADA
            status == PackageInstaller.STATUS_FAILURE_BLOCKED -> Falha.BLOQUEADA
            status == PackageInstaller.STATUS_FAILURE_STORAGE -> Falha.SEM_ESPACO
            status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> Falha.INCOMPATIVEL
            status == PackageInstaller.STATUS_FAILURE_INVALID || status == PackageInstaller.STATUS_FAILURE_CONFLICT -> Falha.ARQUIVO_INVALIDO
            "VERIFICATION" in mensagem || "BLOCKED" in mensagem -> Falha.BLOQUEADA
            else -> Falha.OUTRA
        }
    }
}

/** Roda na versão nova, logo depois de ela entrar. */
class RecebeAtualizado : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendente = goAsync()
        val servicos = contexto.servicos
        servicos.escopo.launch {
            try {
                servicos.atualizador.concluir(EstadoAtualizacao.EmDia)
                servicos.armazenamento.reavaliar()
                Avisos.novidades(contexto, BuildConfig.VERSION_NAME, contexto.novidades().take(PRIMEIRAS_NOVIDADES))
            } finally {
                pendente.finish()
            }
        }
    }
}

/** As que aparecem no aviso e, no Início, antes de "Ver mais": vão primeiro em `novidades.txt`. */
const val PRIMEIRAS_NOVIDADES = 3

fun Context.novidades(): List<String> =
    assets.open("novidades.txt").bufferedReader().useLines { linhas -> linhas.map(String::trim).filter(String::isNotEmpty).toList() }
