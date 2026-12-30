package io.github.victorchavespc.bornal.pasta

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import io.github.victorchavespc.bornal.Ajustes
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.Faxina
import io.github.victorchavespc.bornal.nucleo.Indice
import io.github.victorchavespc.bornal.nucleo.ItemIndice
import io.github.victorchavespc.bornal.nucleo.Pacote
import io.github.victorchavespc.bornal.nucleo.PastaBornal
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.TipoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    /** Só o que se pode abrir agora. Faz parte do estado: trocar um pacote por outro do mesmo tamanho também é mudança. */
    val indice: Indice = Indice(),
    /** Muda quando entra, sai ou troca de nome qualquer arquivo. Um que acabou de ser gravado só troca de nome: o tamanho da pasta é o mesmo. */
    val marca: Int = 0,
    /** Os cartões de memória que estão no celular; vazio se não há ou se a pasta única não foi liberada. */
    val cartoes: List<CartaoPresente> = emptyList(),
    /** O que está num cartão que saiu do celular: volta com ele. */
    val fora: List<ItemIndice> = emptyList(),
    /** O cartão escolhido para o que for baixado; nulo é o celular. */
    val guardarNo: String? = null,
)

/** Decide onde fica a pasta Bornal e a mantém pronta. Todo acesso a arquivo parte de [EstadoPasta.pasta]. */
class Armazenamento(private val contexto: Context, private val ajustes: Ajustes = Ajustes(contexto)) {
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

    /** Espaço no lugar para onde vai o que for baixado. */
    suspend fun livre(): Long = withContext(Dispatchers.IO) { pasta().run { arquivos.anexa?.takeIf { noCartao(this) } ?: arquivos }.raiz.usableSpace }

    /** Onde gravar um arquivo que vai chegar: celular ou cartão, pela escolha da pessoa e pelo que cabe. */
    suspend fun destinoDe(caminho: String, tamanho: Long): RaizSegura = withContext(Dispatchers.IO) { pasta().let { it.destinoDe(caminho, tamanho, noCartao(it)) } }

    private fun noCartao(pasta: PastaBornal) = pasta.cartao != null && pasta.cartao?.id == ajustes.cartao

    /** Cartão posto ou tirado com o app aberto. Ao tirar pelos Ajustes do Android, o aviso chega antes, e dá tempo de fechar o que estava aberto nele. */
    fun vigiarCartao(escopo: CoroutineScope) {
        val avisos = IntentFilter().apply {
            listOf(Intent.ACTION_MEDIA_MOUNTED, Intent.ACTION_MEDIA_EJECT, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_REMOVED, Intent.ACTION_MEDIA_BAD_REMOVAL).forEach(::addAction)
            addDataScheme("file")
        }
        val ouvinte = object : BroadcastReceiver() { override fun onReceive(contexto: Context, aviso: Intent) { escopo.launch { medir() } } }
        contexto.registerReceiver(ouvinte, avisos)
    }

    suspend fun medir() = withContext(Dispatchers.IO) {
        trava.withLock { _estado.value?.let { publicar(comOCartaoDeAgora(it.pasta, it.pastaUnica), it.pastaUnica) } }
    }

    private fun cartoes(unica: Boolean) = if (unica) Cartoes.presentes(contexto) else emptyList()

    /** O cartão pode ter entrado ou saído. Vale o escolhido e, sem ele, o que recebeu ou guarda algum arquivo. A pasta só troca se ele mudou: quem a está usando não percebe nada. */
    private fun comOCartaoDeAgora(pasta: PastaBornal, unica: Boolean): PastaBornal {
        val presentes = cartoes(unica).map { it.cartao }
        val cartao = if (presentes.isEmpty()) null else presentes.firstOrNull { it.id == ajustes.cartao } ?: presentes.firstOrNull { it.id == ajustes.cartaoComArquivos } ?: pasta.lerIndice().itens.map { it.cartao }.toSet().let { usados -> presentes.firstOrNull { it.id in usados } }
        if (cartao == pasta.cartao) return pasta
        val semEle = PastaBornal(pasta.arquivos.raiz)
        if (cartao == null) return semEle
        return try { PastaBornal(pasta.arquivos.raiz, cartao).also(::preparar) } catch (erro: IOException) {
            // Cartão protegido contra gravação ou com defeito: o app segue só com o celular.
            Log.w(MARCA, "Cartão indisponível", erro)
            semEle
        }
    }

    /** [id] nulo: o que for baixado fica no celular. O que já está no cartão continua nele, e valendo. */
    suspend fun guardarEm(id: String?) = withContext(Dispatchers.IO) {
        trava.withLock {
            val atual = _estado.value ?: return@withLock
            // O pedaço de download que ficaria lá não continua no celular: recomeça.
            if (id == null) atual.pasta.arquivos.anexa?.let { la -> PastaBornal.NO_CARTAO.flatMap(la::listar).filter { it.endsWith(RaizSegura.SUFIXO_PARCIAL) }.forEach(la::apagar) }
            ajustes.cartao = id
            if (id != null) ajustes.cartaoComArquivos = id else soltarCartaoVazio(atual.pasta)
            publicar(comOCartaoDeAgora(atual.pasta, atual.pastaUnica), atual.pastaUnica)
        }
    }

    /** Cartão sem nenhum arquivo, e que a pessoa não escolheu, volta a ser um cartão qualquer. */
    private fun soltarCartaoVazio(pasta: PastaBornal) {
        val la = pasta.arquivos.anexa ?: return
        if (ajustes.cartao == null && PastaBornal.NO_CARTAO.all { la.listar(it).isEmpty() }) ajustes.cartaoComArquivos = null
    }

    /** O cartão se perdeu ou não volta mais: o que estava nele sai da lista. No próprio cartão, nada muda. */
    suspend fun esquecerCartao() = withContext(Dispatchers.IO) {
        trava.withLock {
            val atual = _estado.value ?: return@withLock
            ajustes.cartao = null; ajustes.cartaoComArquivos = null
            val pasta = comOCartaoDeAgora(atual.pasta, atual.pastaUnica)
            pasta.lerIndice().itens.map { it.cartao }.filter(String::isNotEmpty).toSet().forEach(pasta::esquecerCartao)
            publicar(pasta, atual.pastaUnica)
        }
    }

    /** Passa um arquivo do celular para o cartão, ou de volta. Demora: o resto do app continua usando a pasta enquanto isso. */
    suspend fun mudarDeLugar(caminho: String, paraOCartao: Boolean, cancelar: () -> Boolean, andar: (Float) -> Unit) = withContext(Dispatchers.IO) {
        // Quem deixa os downloads no celular também pode passar um arquivo ao cartão: é aqui que ele entra em uso.
        if (paraOCartao) trava.withLock {
            val atual = _estado.value
            if (atual != null && atual.pasta.cartao == null) {
                ajustes.cartaoComArquivos = cartoes(atual.pastaUnica).firstOrNull()?.cartao?.id
                publicar(comOCartaoDeAgora(atual.pasta, atual.pastaUnica), atual.pastaUnica)
            }
        }
        try { pasta().mudarDeLugar(caminho, paraOCartao, cancelar, andar) } finally { soltarCartaoVazio(pasta()) }
        medir()
    }

    private fun publicar(pasta: PastaBornal, unica: Boolean) {
        val (fora, itens) = pasta.lerIndice().itens.partition(pasta::fora)
        val indice = Indice(itens = itens)
        _estado.value = EstadoPasta(
            pasta = pasta,
            pastaUnica = unica,
            tamanhoTotal = pasta.arquivos.tamanhoTotal(),
            porTipo = indice.tamanhoPorTipo(),
            problemas = pasta.conferir(completo = false).size,
            indice = indice,
            marca = pasta.arquivos.listar().hashCode(),
            cartoes = cartoes(unica),
            fora = fora,
            guardarNo = ajustes.cartao,
        )
    }

    private fun abrirCompartilhada(): PastaBornal? = try {
        val pasta = PastaBornal(File(raizCompartilhada(), PastaBornal.NOME))
        preparar(pasta)
        trazerDaAreaPropria(pasta)
        comOCartaoDeAgora(pasta, true)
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
                    destino.mudarIndice { indice -> indice.com(it.copy(caminho = alvo)) }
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
            pasta.mudarIndice { it.com(item) }
            tirar(pasta, antigos)
            publicar(pasta, atual.pastaUnica)
        }
    }

    private fun tirar(pasta: PastaBornal, itens: List<ItemIndice>) {
        if (itens.isEmpty()) return
        itens.forEach { pasta.arquivos.apagar(it.caminho) }
        pasta.mudarIndice { atual -> itens.fold(atual) { indice, item -> indice.sem(item.caminho) } }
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
            atual.pasta.mudarIndice { it.sem(caminho) }
            atual.pasta.arquivos.apagar(caminho)
            publicar(atual.pasta, atual.pastaUnica)
        }
    }

    suspend fun removerTudo(): Boolean = withContext(Dispatchers.IO) {
        trava.withLock { pasta().apagarTudo() }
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
