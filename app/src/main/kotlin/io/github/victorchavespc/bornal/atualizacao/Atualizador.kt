package io.github.victorchavespc.bornal.atualizacao

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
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
import io.github.victorchavespc.bornal.nucleo.Avaliacao
import io.github.victorchavespc.bornal.nucleo.ManifestoVersao
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.RegrasAtualizacao
import io.github.victorchavespc.bornal.pasta.versaoDoApk
import io.github.victorchavespc.bornal.servicos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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

    /** @param pedida a pessoa tocou em "Atualizar agora": instala mesmo com o app na tela. */
    suspend fun executar(pedida: Boolean): Boolean = withContext(Dispatchers.IO) {
        trava.withLock {
            try {
                _estado.value = EstadoAtualizacao.Consultando
                val manifesto = consultar()
                ajustes.ultimaConsulta = System.currentTimeMillis()
                when (val resultado = RegrasAtualizacao.avaliar(manifesto, BuildConfig.VERSION_CODE.toLong(), Build.VERSION.SDK_INT)) {
                    Avaliacao.EmDia -> concluir(EstadoAtualizacao.EmDia)
                    is Avaliacao.Recusar -> throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, resultado.motivo)
                    is Avaliacao.Baixar -> {
                        baixar(manifesto)
                        _estado.value = EstadoAtualizacao.Pronta(manifesto.versionName)
                        instalarSePuder(pedida)
                    }
                }
                true
            } catch (erro: ErroDeAtualizacao) {
                Log.w(MARCA, erro.message, erro)
                falhou(erro.falha)
                true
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

    private fun consultar(): ManifestoVersao = conectar(RegrasAtualizacao.ENDERECO_MANIFESTO) { conexao ->
        val texto = conexao.inputStream.use { entrada -> entrada.lerAte(LIMITE_MANIFESTO).toString(Charsets.UTF_8) }
        runCatching { ManifestoVersao.ler(texto) }.getOrElse { throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, "versao.json ilegível") }
    }

    private fun baixar(manifesto: ManifestoVersao) {
        val nome = nomeDoArquivo(manifesto.versionCode)
        if (temporarios.existe(nome) && temporarios.sha256(nome) == manifesto.sha256) return
        temporarios.raiz.mkdirs()
        if (temporarios.raiz.usableSpace < manifesto.tamanho * 3) throw ErroDeAtualizacao(Falha.SEM_ESPACO, "Pouco espaço")
        val gravado = conectar(manifesto.url) { conexao ->
            temporarios.gravar(nome) { saida ->
                conexao.inputStream.use { entrada ->
                    val bloco = ByteArray(1 shl 16)
                    var total = 0L
                    while (true) {
                        val lidos = entrada.read(bloco)
                        if (lidos < 0) break
                        total += lidos
                        if (total > manifesto.tamanho) throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, "Arquivo maior que o anunciado")
                        saida.write(bloco, 0, lidos)
                        _estado.value = EstadoAtualizacao.Baixando(manifesto.versionName, total.toFloat() / manifesto.tamanho)
                    }
                }
            }
        }
        if (gravado.tamanho != manifesto.tamanho || gravado.sha256 != manifesto.sha256) {
            temporarios.apagar(nome)
            throw ErroDeAtualizacao(Falha.ARQUIVO_INVALIDO, "SHA-256 não confere")
        }
    }

    /** O arquivo tem de ser do Bornal, mais novo e assinado com a mesma chave do app instalado. */
    private fun conferirAssinatura(apk: File) {
        val gerente = contexto.packageManager
        val marca = PackageManager.GET_SIGNING_CERTIFICATES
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
        temporarios.listar().filter { (contexto.versaoDoApk(temporarios.resolver(it)) ?: 0) <= BuildConfig.VERSION_CODE }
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

    private fun <T> conectar(endereco: String, usar: (HttpURLConnection) -> T): T {
        val conexao = URL(endereco).openConnection() as HttpURLConnection
        conexao.connectTimeout = 15_000
        conexao.readTimeout = 30_000
        conexao.setRequestProperty("User-Agent", "Bornal")
        try {
            if (conexao.responseCode != 200) throw IOException("Resposta ${conexao.responseCode}")
            // Os desvios do GitHub continuam em HTTPS; qualquer outra coisa é recusada.
            if (conexao.url.protocol != "https") throw IOException("Conexão sem proteção")
            return usar(conexao)
        } finally {
            conexao.disconnect()
        }
    }

    private companion object {
        const val MARCA = "BornalAtualiza"
        const val DIARIO = "atualizar-diario"
        const val AO_ABRIR = "atualizar-ao-abrir"
        const val INSTALAR = "atualizar-instalar"
        const val LIMITE_MANIFESTO = 1 shl 18
    }
}

private fun java.io.InputStream.lerAte(limite: Int): ByteArray {
    val saida = java.io.ByteArrayOutputStream()
    val bloco = ByteArray(8192)
    while (true) {
        val lidos = read(bloco)
        if (lidos < 0) return saida.toByteArray()
        saida.write(bloco, 0, lidos)
        if (saida.size() > limite) throw IOException("Resposta grande demais")
    }
}

class TrabalhoAtualizar(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result =
        if (applicationContext.servicos.atualizador.executar(pedida = false)) Result.success()
        else if (runAttemptCount < 5) Result.retry() else Result.failure()
}

class TrabalhoInstalar(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        applicationContext.servicos.atualizador.instalarBaixada(pedida = false)
        return Result.success()
    }
}
