package io.github.victorchavespc.bornal.atualizacao

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Avaliacao
import io.github.victorchavespc.bornal.nucleo.Baixador
import io.github.victorchavespc.bornal.nucleo.Conexao
import io.github.victorchavespc.bornal.nucleo.DownloadParado
import io.github.victorchavespc.bornal.nucleo.DownloadRecusado
import io.github.victorchavespc.bornal.nucleo.FalhaDeDownload
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.ManifestoVersao
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.RegrasAtualizacao
import io.github.victorchavespc.bornal.nucleo.TipoItem
import io.github.victorchavespc.bornal.pasta.versaoDoApk
import io.github.victorchavespc.bornal.servicos
import io.github.victorchavespc.bornal.tarefa.SegundoPlano
import io.github.victorchavespc.bornal.tarefa.Transferencia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface EstadoAtualizacao {
    data object Parado : EstadoAtualizacao
    data object Consultando : EstadoAtualizacao
    data object EmDia : EstadoAtualizacao
    data class Baixando(val versao: String, val parte: Float) : EstadoAtualizacao
    data class Pronta(val versao: String) : EstadoAtualizacao
    data class Instalando(val versao: String) : EstadoAtualizacao
    data object SemInternet : EstadoAtualizacao
    data class Falhou(val falha: Falha) : EstadoAtualizacao
}

class ErroDeAtualizacao(val falha: Falha, detalhe: String) : Exception(detalhe)

/** Consulta, baixa, confere e instala a versão nova por cima da atual. */
class Atualizador(
    private val contexto: Context,
    private val ajustes: Ajustes,
    private val presenca: Presenca,
) {
    private val trava = Mutex()
    private val _estado = MutableStateFlow<EstadoAtualizacao>(
        ajustes.falhaAtualizacao?.let { nome -> Falha.entries.firstOrNull { it.name == nome } }?.let(EstadoAtualizacao::Falhou)
            ?: EstadoAtualizacao.Parado,
    )
    val estado: StateFlow<EstadoAtualizacao> = _estado
    private val instalador = Instalador(contexto)
    private val conexao = Conexao()
    @Volatile private var instalarNaTela = false
    @Volatile private var atendendo = false
    /** Temporário na área interna; vira definitivo só quando o sistema instala. */
    private val temporarios = RaizSegura(File(contexto.cacheDir, "atualizacao"))

    fun aoAbrir() {
        limparAntigos()
        if (ajustes.atualizarSozinho.value) agendar() else cancelar()
    }

    fun mudarAutomatica(ligada: Boolean) {
        ajustes.mudarAtualizarSozinho(ligada)
        if (ligada) agendar() else cancelar()
    }

    private fun agendar() {
        val semCobranca = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()
        val trabalhos = WorkManager.getInstance(contexto)
        trabalhos.enqueueUniquePeriodicWork(
            DIARIO, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<TrabalhoAtualizar>(1, TimeUnit.DAYS).setConstraints(semCobranca).build(),
        )
        trabalhos.enqueueUniqueWork(
            AO_ABRIR, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<TrabalhoAtualizar>().setConstraints(semCobranca)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES).build(),
        )
    }

    private fun cancelar() = WorkManager.getInstance(contexto).run {
        cancelUniqueWork(DIARIO)
        cancelUniqueWork(AO_ABRIR)
        cancelUniqueWork(INSTALAR)
    }

    /** Quando a pessoa sai do app, a versão já baixada entra pouco depois. */
    fun tentarInstalarDepois(minutos: Long = 1) {
        if (!ajustes.atualizarSozinho.value || baixada() == null) return
        WorkManager.getInstance(contexto).enqueueUniqueWork(
            INSTALAR, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TrabalhoInstalar>().setInitialDelay(minutos, TimeUnit.MINUTES).build(),
        )
    }

    /** A pessoa pediu: segue até o fim, mesmo que ela saia do app ou apague a tela. [naTela] instala também com o app aberto. */
    fun pedir(naTela: Boolean) {
        instalarNaTela = naTela
        if (atendendo) return
        val semRede = contexto.getSystemService(ConnectivityManager::class.java).activeNetwork == null
        _estado.update { if (it is EstadoAtualizacao.Baixando) it else if (semRede) EstadoAtualizacao.SemInternet else EstadoAtualizacao.Consultando }
        SegundoPlano.agendar(contexto, Transferencia.ATUALIZACAO, soSemCobranca = false)
    }

    suspend fun atenderPedido(parado: () -> Boolean, aoBaixar: (String, Float) -> Unit): Boolean {
        atendendo = true
        try {
            return executar(instalarNaTela, parado, aoBaixar)
        } finally {
            atendendo = false
        }
    }

    /** @param pedida a pessoa tocou em "Atualizar agora": instala mesmo com o app na tela. */
    suspend fun executar(pedida: Boolean, parado: () -> Boolean = { false }, aoBaixar: (String, Float) -> Unit = { _, _ -> }): Boolean = tentar {
        if (parado()) throw DownloadParado()
        _estado.value = EstadoAtualizacao.Consultando
        val manifesto = consultar()
        ajustes.ultimaConsulta = System.currentTimeMillis()
        when (val resultado = RegrasAtualizacao.avaliar(manifesto, BuildConfig.VERSION_CODE.toLong(), Build.VERSION.SDK_INT)) {
            Avaliacao.EmDia -> concluir(EstadoAtualizacao.EmDia)
            is Avaliacao.Recusar -> throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, resultado.motivo)
            is Avaliacao.Baixar -> {
                baixar(manifesto.versionName, manifesto.versionCode, manifesto.url, manifesto.tamanho, manifesto.sha256, conexao, parado, aoBaixar)
                // Antes de dizer "pronta": arquivo com outra chave nunca vai entrar.
                conferirAssinatura(temporarios.resolver(nomeDoArquivo(manifesto.versionCode)))
                _estado.value = EstadoAtualizacao.Pronta(manifesto.versionName)
                instalarSePuder(pedida)
            }
        }
    }

    /** Falso quando a rede faltou e vale tentar de novo. */
    private suspend fun tentar(tarefa: () -> Unit): Boolean = withContext(Dispatchers.IO) {
        trava.withLock {
            try {
                tarefa()
                true
            } catch (erro: ErroDeAtualizacao) {
                Log.w(MARCA, erro.message, erro)
                falhou(erro.falha)
                true
            } catch (_: DownloadParado) {
                Log.i(MARCA, "Interrompido: continua de onde parou")
                _estado.value = EstadoAtualizacao.SemInternet
                false
            } catch (erro: IOException) {
                Log.i(MARCA, "Sem acesso à versão nova", erro)
                _estado.value = EstadoAtualizacao.SemInternet
                false
            }
        }
    }

    suspend fun instalarBaixada(pedida: Boolean) = withContext(Dispatchers.IO) {
        trava.withLock {
            try {
                instalarSePuder(pedida)
            } catch (erro: ErroDeAtualizacao) {
                Log.w(MARCA, erro.message, erro)
                falhou(erro.falha)
            }
        }
    }

    private fun instalarSePuder(pedida: Boolean) {
        val apk = baixada() ?: return
        val ocupacoes = presenca.ocupacoes.value
        if (!RegrasAtualizacao.podeInstalar(naTela = presenca.naTela && !pedida, ocupacoes = ocupacoes)) {
            // Ainda em uso: ao sair da tela o app tenta de novo; se for uma tarefa longa, tenta mais tarde.
            if (!presenca.naTela) tentarInstalarDepois(minutos = 30)
            return
        }
        if (!contexto.packageManager.canRequestPackageInstalls()) throw ErroDeAtualizacao(Falha.SEM_PERMISSAO, "Instalação não autorizada")
        conferirAssinatura(apk)
        _estado.value = EstadoAtualizacao.Instalando(nomeDaVersao(apk))
        instalador.instalar(apk)
    }

    private fun consultar(): ManifestoVersao = conexao.baixar(RegrasAtualizacao.ENDERECO_MANIFESTO, LIMITE_MANIFESTO).toString(Charsets.UTF_8).let { texto ->
        runCatching { ManifestoVersao.ler(texto) }.getOrElse { throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, "versao.json ilegível") }
    }

    private fun baixar(
        versao: String, codigo: Long, url: String, tamanho: Long, sha256: String, conexao: Conexao,
        parado: () -> Boolean = { false }, aoBaixar: (String, Float) -> Unit = { _, _ -> },
    ) {
        temporarios.raiz.mkdirs()
        if (temporarios.raiz.usableSpace < tamanho * 3) throw ErroDeAtualizacao(Falha.SEM_ESPACO, "Pouco espaço")
        try {
            Baixador(temporarios, conexao).baixar(Pacote("app", versao, TipoItem.APP, versao, url, tamanho, nomeDoArquivo(codigo), sha256 = sha256), parado) { feito, total ->
                _estado.value = EstadoAtualizacao.Baixando(versao, feito.toFloat() / total)
                aoBaixar(versao, feito.toFloat() / total)
            }
        } catch (erro: DownloadRecusado) {
            throw ErroDeAtualizacao(if (erro.falha == FalhaDeDownload.SEM_ESPACO) Falha.SEM_ESPACO else Falha.ARQUIVO_INVALIDO, "Download recusado: ${erro.falha}")
        }
    }

    /** Versão mais nova vinda de outro Bornal na rede local: a prova de que é legítima é a assinatura, conferida antes de instalar. */
    suspend fun receberDeVizinho(versao: String, codigo: Long, instalador: ItemIndice, url: String, vizinho: Conexao) = tentar {
        if (codigo > BuildConfig.VERSION_CODE) {
            baixar(versao, codigo, url, instalador.tamanho, instalador.sha256, vizinho)
            _estado.value = EstadoAtualizacao.Pronta(versao)
            instalarSePuder(pedida = true)
        }
    }

    /** O arquivo tem de ser do Bornal, mais novo e assinado com a mesma chave do app instalado. */
    private fun conferirAssinatura(apk: File) {
        val gerente = contexto.packageManager
        // O Android 10 só lê a assinatura de um arquivo se o pedido antigo também vier junto.
        @Suppress("DEPRECATION")
        val marca = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        val novo = gerente.getPackageArchiveInfo(apk.path, marca)
        val atual = gerente.getPackageInfo(contexto.packageName, marca)
        val chaves = { info: android.content.pm.PackageInfo -> info.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty() }
        if (novo == null || novo.packageName != contexto.packageName || novo.longVersionCode <= atual.longVersionCode ||
            chaves(novo).isEmpty() || chaves(novo) != chaves(atual)
        ) {
            temporarios.apagar(apk.name)
            throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, "Assinatura ou versão não confere")
        }
    }

    private fun baixada(): File? = temporarios.raiz.takeIf { it.isDirectory }?.let { temporarios.listar() }.orEmpty()
        .filter { it.endsWith(".apk") }
        .map { temporarios.resolver(it) }
        .filter { (contexto.versaoDoApk(it) ?: 0) > BuildConfig.VERSION_CODE }
        .maxByOrNull { contexto.versaoDoApk(it) ?: 0 }

    private fun limparAntigos() {
        if (!temporarios.raiz.isDirectory) return
        // O pedaço de uma versão mais nova fica: o download continua dele.
        val continua = { nome: String -> PEDACO.matchEntire(nome)?.let { (it.groupValues[1].toLongOrNull() ?: 0) > BuildConfig.VERSION_CODE } == true }
        temporarios.listar().filter { !continua(it) && (contexto.versaoDoApk(temporarios.resolver(it)) ?: 0) <= BuildConfig.VERSION_CODE }
            .forEach { temporarios.apagar(it) }
        baixada()?.let { _estado.value = EstadoAtualizacao.Pronta(nomeDaVersao(it)) }
    }

    private fun nomeDaVersao(apk: File) = contexto.packageManager.getPackageArchiveInfo(apk.path, 0)?.versionName.orEmpty()

    private fun nomeDoArquivo(versionCode: Long) = "bornal-$versionCode.apk"

    fun concluir(novo: EstadoAtualizacao) {
        ajustes.falhaAtualizacao = null
        _estado.value = novo
    }

    fun falhou(falha: Falha) {
        ajustes.falhaAtualizacao = falha.name
        _estado.value = EstadoAtualizacao.Falhou(falha)
        Avisos.falha(contexto, falha)
    }

    /** O sistema quer um toque da pessoa: a tela Início mostra o botão, mesmo sem notificação. */
    fun aguardarToque() {
        baixada()?.let { _estado.value = EstadoAtualizacao.Pronta(nomeDaVersao(it)) }
    }

    /** O sistema esperou o app ficar livre e desistiu: tenta de novo mais tarde, sem tratar como erro. */
    fun adiar() {
        aguardarToque()
        tentarInstalarDepois(minutos = 60)
    }

    private companion object {
        const val MARCA = "BornalAtualiza"
        const val DIARIO = "atualizar-diario"
        const val AO_ABRIR = "atualizar-ao-abrir"
        const val INSTALAR = "atualizar-instalar"
        const val LIMITE_MANIFESTO = 1 shl 18
        val PEDACO = Regex("bornal-(\\d+)\\.apk\\.parcial")
    }
}

class TrabalhoAtualizar(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val servicos = applicationContext.servicos
        var avisado = 0L
        // Em pane, a bateria vale mais que uma versão nova; ela também não seria instalada.
        return if (servicos.pane.estado.value.ligado || servicos.atualizador.executar(pedida = false, { isStopped }) { versao, parte ->
                val agora = System.nanoTime()
                if (avisado == 0L || agora - avisado > 1_000_000_000L) {
                    avisado = agora
                    // Só aparece se houver o que baixar. Com o app fechado o Android pode negar: o download segue em partes.
                    runCatching { setForegroundAsync(aviso(versao, parte)) }
                }
            }
        ) Result.success() else if (runAttemptCount < 5) Result.retry() else Result.failure()
    }

    private fun aviso(versao: String, parte: Float) = ForegroundInfo(
        Avisos.ID_ATUALIZANDO, Avisos.tarefa(applicationContext, applicationContext.getString(R.string.atualizacao_baixando, versao), parte),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )
}

class TrabalhoInstalar(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        applicationContext.servicos.atualizador.instalarBaixada(pedida = false)
        return Result.success()
    }
}
