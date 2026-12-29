package io.github.victorchavespc.bornal.pasta

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Faxina
import io.github.victorchavespc.bornal.nucleo.Indice
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.TipoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class EstadoPasta(
    val pasta: PastaBornal,
    /** Falso quando a permissão foi negada e os arquivos ficam na área interna do app. */
    val pastaUnica: Boolean,
    val tamanhoTotal: Long,
    val porTipo: Map<TipoItem, Long>,
    val problemas: Int,
    /** Faz parte do estado: trocar um pacote por outro do mesmo tamanho também é mudança. */
    val indice: Indice = Indice(),
    /** Muda quando entra, sai ou troca de nome qualquer arquivo. Um que acabou de ser gravado só troca de nome: o tamanho da pasta é o mesmo. */
    val marca: Int = 0,
)

/** Decide onde fica a pasta Bornal e a mantém pronta. Todo acesso a arquivo parte de [EstadoPasta.pasta]. */
class Armazenamento(private val contexto: Context) {
    private val trava = Mutex()
    private val _estado = MutableStateFlow<EstadoPasta?>(null)
    val estado: StateFlow<EstadoPasta?> = _estado

    suspend fun pasta(): PastaBornal = estado.filterNotNull().first().pasta

    fun permitido(): Boolean =
        // Sem armazenamento montado, o sistema lança erro em vez de responder: conta como não liberado.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        else contexto.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** Refaz tudo: escolhe o lugar, cria a estrutura, traz o que estava na área interna e confere o índice. */
    suspend fun reavaliar() = withContext(Dispatchers.IO) {
        trava.withLock {
            val compartilhada = permitido()
            val pasta = if (compartilhada) abrirCompartilhada() else null
            val escolhida = pasta ?: PastaBornal(areaPropria()).also { preparar(it) }
            runCatching { guardarInstalador(escolhida) }.onFailure { Log.w(MARCA, "Instalador não copiado", it) }
            publicar(escolhida, pasta != null)
        }
    }

    suspend fun livre(): Long = withContext(Dispatchers.IO) { pasta().arquivos.raiz.usableSpace }

    suspend fun medir() = withContext(Dispatchers.IO) {
        trava.withLock { _estado.value?.let { publicar(it.pasta, it.pastaUnica) } }
    }

    private fun publicar(pasta: PastaBornal, unica: Boolean) {
        val indice = pasta.lerIndice()
        _estado.value = EstadoPasta(
            pasta = pasta,
            pastaUnica = unica,
            tamanhoTotal = pasta.arquivos.tamanhoTotal(),
            porTipo = indice.tamanhoPorTipo(),
            problemas = pasta.conferir(completo = false).size,
            indice = indice,
            marca = pasta.arquivos.listar().hashCode(),
        )
    }

    private fun abrirCompartilhada(): PastaBornal? = try {
        val pasta = PastaBornal(File(raizCompartilhada(), PastaBornal.NOME))
        preparar(pasta)
        trazerDaAreaPropria(pasta)
        pasta
    } catch (erro: IOException) {
        Log.w(MARCA, "Pasta compartilhada indisponível", erro)
        null
    }

    private fun preparar(pasta: PastaBornal) = pasta.preparar(contexto.getString(R.string.leia_me))

    @Suppress("DEPRECATION")
    private fun raizCompartilhada(): File = Environment.getExternalStorageDirectory()

    private fun areaPropria() = File(contexto.filesDir, PastaBornal.NOME)

    /** Permissão dada depois: move para a pasta única o que estava na área interna, sem trocar o que já existe lá. */
    private fun trazerDaAreaPropria(destino: PastaBornal) {
        if (!areaPropria().isDirectory) return
        val origem = PastaBornal(areaPropria())
        val indiceDeOrigem = origem.lerIndice()
        origem.arquivos.listar().filterNot { it in GERADOS || it.endsWith(".parcial") }.forEach { caminho ->
            val alvo = if (destino.arquivos.existe(caminho)) nomeLivre(destino, caminho) else caminho
            if (alvo != null) {
                origem.arquivos.abrir(caminho).use { entrada -> destino.arquivos.gravar(alvo) { entrada.copyTo(it) } }
                indiceDeOrigem.itens.firstOrNull { it.caminho == caminho }?.let {
                    destino.gravarIndice(destino.lerIndice().com(it.copy(caminho = alvo)))
                }
            }
            origem.arquivos.apagar(caminho)
        }
        origem.arquivos.apagarTudo()
    }

    /** Dado pessoal repetido é guardado com outro nome; o resto já está na pasta e não precisa vir. */
    private fun nomeLivre(destino: PastaBornal, caminho: String): String? =
        if (!PastaBornal.ehPessoal(caminho)) null
        else (1..999).map { "$caminho.$it" }.first { !destino.arquivos.existe(it) }

    /** Mantém na pasta o APK da versão instalada, para levar a outro aparelho sem internet. */
    private fun guardarInstalador(pasta: PastaBornal) {
        val atual = pasta.lerIndice().itens.firstOrNull { it.caminho == PastaBornal.INSTALADOR }
        val apk = File(contexto.applicationInfo.sourceDir)
        val versao = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        if (pasta.arquivos.existe(PastaBornal.INSTALADOR)) {
            if (atual?.versao == versao && pasta.arquivos.tamanho(PastaBornal.INSTALADOR) == apk.length()) return
            // A pasta pode ter vindo de um aparelho com versão mais nova: essa não é trocada por uma antiga.
            val guardada = contexto.versaoDoApk(pasta.arquivos.resolver(PastaBornal.INSTALADOR))
            if (guardada != null && guardada > BuildConfig.VERSION_CODE) return
        }
        apk.inputStream().use { entrada -> pasta.arquivos.gravar(PastaBornal.INSTALADOR) { entrada.copyTo(it) } }
        pasta.registrar(PastaBornal.INSTALADOR, TipoItem.APP, versao, contexto.getString(R.string.app_nome))
    }

    /** Põe no índice um arquivo já conferido. A versão antiga, se houver, só sai depois disso. */
    suspend fun incluir(item: ItemIndice) = withContext(Dispatchers.IO) {
        trava.withLock {
            val atual = estado.value ?: return@withLock
            val pasta = atual.pasta
            val antigos = pasta.lerIndice().itens.filter { item.pacote.isNotEmpty() && it.pacote == item.pacote && it.caminho != item.caminho }
            // O antigo só sai do índice depois de apagado: se o celular desligar no meio, a limpeza da próxima abertura termina.
            pasta.gravarIndice(pasta.lerIndice().com(item))
            tirar(pasta, antigos)
            publicar(pasta, atual.pastaUnica)
        }
    }

    private fun tirar(pasta: PastaBornal, itens: List<ItemIndice>) {
        if (itens.isEmpty()) return
        itens.forEach { pasta.arquivos.apagar(it.caminho) }
        pasta.gravarIndice(itens.fold(pasta.lerIndice()) { indice, item -> indice.sem(item.caminho) })
    }

    /** Apaga o que [Faxina] aponta e devolve quantos bytes voltaram. [naFila]: caminhos que um download ainda espera. */
    suspend fun limpar(conhecidos: List<Pacote>, naFila: () -> Set<String>, agora: Long): Long = withContext(Dispatchers.IO) {
        trava.withLock {
            val atual = estado.value ?: return@withLock 0
            val arquivos = atual.pasta.arquivos
            val sobras = Faxina.sobras(atual.pasta, conhecidos, naFila(), agora)
            if (sobras.itens.isEmpty() && sobras.pedacos.isEmpty()) return@withLock 0
            val liberado = (sobras.itens.map { it.caminho } + sobras.pedacos).sumOf(arquivos::tamanho)
            tirar(atual.pasta, sobras.itens)
            sobras.pedacos.forEach(arquivos::apagar)
            publicar(atual.pasta, atual.pastaUnica)
            liberado
        }
    }

    /** Apaga um arquivo da pasta e do índice. */
    suspend fun apagar(caminho: String) = withContext(Dispatchers.IO) {
        trava.withLock {
            val atual = estado.value ?: return@withLock
            atual.pasta.gravarIndice(atual.pasta.lerIndice().sem(caminho))
            atual.pasta.arquivos.apagar(caminho)
            publicar(atual.pasta, atual.pastaUnica)
        }
    }

    suspend fun removerTudo(): Boolean = withContext(Dispatchers.IO) {
        trava.withLock { pasta().arquivos.apagarTudo() }
    }

    companion object {
        private const val MARCA = "BornalPasta"
        private val GERADOS = setOf(PastaBornal.INDICE, PastaBornal.LEIA_ME, PastaBornal.SEM_GALERIA, PastaBornal.INSTALADOR)

        /** Telas do sistema que liberam a pasta, da mais direta para a mais geral. */
        @RequiresApi(Build.VERSION_CODES.R)
        fun telasDePermissao(contexto: Context): List<Intent> = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "package:${contexto.packageName}".toUri()),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )
    }
}

/** Número da versão de um arquivo APK, ou nulo se ele não for do Bornal. */
fun Context.versaoDoApk(arquivo: File): Long? =
    packageManager.getPackageArchiveInfo(arquivo.path, 0)?.takeIf { it.packageName == packageName }?.longVersionCode
