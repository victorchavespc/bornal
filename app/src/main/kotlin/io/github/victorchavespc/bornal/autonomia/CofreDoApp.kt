package io.github.victorchavespc.bornal.autonomia

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.util.Base64
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.edit
import io.github.victorchavespc.bornal.Presenca
import io.github.victorchavespc.bornal.R
import io.github.victorchavespc.bornal.nucleo.CofreDeDocumentos
import io.github.victorchavespc.bornal.nucleo.DocumentoGuardado
import io.github.victorchavespc.bornal.nucleo.Ocupacao
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.nucleo.SenhaOuArquivoInvalido
import io.github.victorchavespc.bornal.nucleo.lerAte
import io.github.victorchavespc.bornal.pasta.Armazenamento
import io.github.victorchavespc.bornal.pasta.Disco
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.time.LocalDate
import javax.crypto.Cipher

/** O cofre no app: abre com a senha ou com a digital, fecha sozinho e nunca deixa um documento aberto no armazenamento. */
class CofreDoApp(
    private val contexto: Context, private val escopo: CoroutineScope, private val armazenamento: Armazenamento, private val presenca: Presenca,
    private val digital: ChaveDaDigital = ChaveDaDigitalNoAparelho(contexto),
) {
    sealed interface Estado {
        data object Lendo : Estado
        data object SemCofre : Estado
        data class Fechado(val comDigital: Boolean, val senhaErrada: Boolean = false) : Estado
        /** [comDigital]: a digital já abre este cofre. [podeDigital]: o aparelho tem digital ou rosto cadastrado. [outros]: cofres vindos de outro aparelho, à espera da senha deles. */
        data class Aberto(val documentos: List<DocumentoGuardado>, val comDigital: Boolean, val podeDigital: Boolean, val outros: Int) : Estado
    }

    /** O que está sendo feito, com a parte pronta de 0 a 1; nulo com nada. */
    data class Trabalho(@param:StringRes val nome: Int, val parte: Float? = null)

    /** Como terminou o último trabalho. */
    data class Recado(/** Frase, ou contagem quando há [quantos]. */ val texto: Int, val quantos: Int? = null, val falhou: Boolean = false)

    private val guardado = contexto.getSharedPreferences("cofre", Context.MODE_PRIVATE)
    private val trava = Mutex()
    @Volatile private var aberto: CofreDeDocumentos? = null
    private val _estado = MutableStateFlow<Estado>(Estado.Lendo)
    val estado: StateFlow<Estado> = _estado
    private val _trabalho = MutableStateFlow<Trabalho?>(null)
    val trabalho: StateFlow<Trabalho?> = _trabalho
    private val _recado = MutableStateFlow<Recado?>(null)
    val recado: StateFlow<Recado?> = _recado

    init {
        // Se o app caiu bem na hora de abrir um documento, a cópia sem senha sai assim que ele volta.
        try { temporarios().run { raiz.list()?.forEach(::apagar) } } catch (erro: IOException) { Log.w("BornalCofre", "Sobrou um temporário", erro) }
    }

    fun lido() { _recado.value = null }

    /** Olha a pasta: um cofre pode chegar com ela, de outro celular ou de uma instalação antiga. */
    suspend fun reler() = fazer { mostrar() }

    private suspend fun raiz() = armazenamento.pasta().arquivos

    private suspend fun mostrar(senhaErrada: Boolean = false) {
        val raiz = raiz()
        val cofres = CofreDeDocumentos.achar(raiz)
        val este = aberto?.takeIf { it.pasta in cofres }
        aberto = este
        _estado.value = when {
            este != null -> Estado.Aberto(este.listar(), temDigital(este.pasta), digital.disponivel(), cofres.size - 1)
            cofres.isEmpty() -> Estado.SemCofre
            else -> Estado.Fechado(temDigital(principal(cofres)), senhaErrada)
        }
    }

    /** O cofre que este aparelho já usava; numa instalação nova, o primeiro da pasta. */
    private fun principal(cofres: List<String>) = guardado.getString(PASTA, null)?.takeIf { it in cofres } ?: cofres.first()

    private fun temDigital(pasta: String) = guardado.getString(PASTA_DA_DIGITAL, null) == pasta && guardado.contains(CHAVE) && digital.disponivel()

    // Abrir e fechar

    suspend fun criar(senha: String) = fazer(R.string.cofre_abrindo) {
        // Um cofre que acabou de chegar com a pasta não ganha um irmão: a tela passa a pedir a senha dele.
        if (CofreDeDocumentos.achar(raiz()).isNotEmpty()) mostrar() else abrirEste(CofreDeDocumentos.criar(raiz(), senha.toCharArray()))
    }

    suspend fun abrirComSenha(senha: String) = fazer(R.string.cofre_abrindo) {
        val cofres = CofreDeDocumentos.achar(raiz())
        // Dois cofres na pasta podem ter senhas diferentes: a senha escolhe qual abre.
        val achado = (listOf(principal(cofres)) + cofres).distinct().firstNotNullOfOrNull { pasta ->
            try { CofreDeDocumentos.comSenha(raiz(), pasta, senha.toCharArray()) } catch (_: SenhaOuArquivoInvalido) { null }
        }
        if (achado != null) abrirEste(achado) else mostrar(senhaErrada = true)
    }

    /** A cifra que a digital vai destravar, ou nulo se ela não vale mais e só a senha abre. */
    suspend fun cifraParaAbrir(): Cipher? = withContext(Dispatchers.IO) {
        val iv = guardado.getString(IV, null)?.bytes()
        val cifra = iv?.let(digital::paraAbrir)
        if (cifra == null) { esquecerDigital(); reler() }
        cifra
    }

    suspend fun abrirComDigital(cifra: Cipher) = fazer(R.string.cofre_abrindo) {
        val pasta = guardado.getString(PASTA_DA_DIGITAL, null)
        val chave = try { guardado.getString(CHAVE, null)?.let { cifra.doFinal(it.bytes()) } } catch (_: GeneralSecurityException) { null }
        if (pasta == null || chave == null) { esquecerDigital(); mostrar() } else abrirEste(CofreDeDocumentos.comChave(raiz(), pasta, chave))
    }

    private suspend fun abrirEste(cofre: CofreDeDocumentos) { aberto = cofre; guardado.edit { putString(PASTA, cofre.pasta) }; mostrar() }

    fun fechar() {
        aberto = null
        guarda?.cancel(); guarda = null
        escopo.launch { reler() }
    }

    suspend fun cifraParaGuardar(): Cipher = withContext(Dispatchers.IO) { digital.paraGuardar() }

    suspend fun ligarDigital(cifra: Cipher) = fazer {
        val cofre = aberto ?: return@fazer
        val fechada = cifra.doFinal(cofre.chave)
        guardado.edit { putString(CHAVE, fechada.texto()); putString(IV, cifra.iv.texto()); putString(PASTA_DA_DIGITAL, cofre.pasta) }
        mostrar()
    }

    suspend fun desligarDigital() = fazer { esquecerDigital(); mostrar() }

    private fun esquecerDigital() { digital.esquecer(); guardado.edit { remove(CHAVE); remove(IV); remove(PASTA_DA_DIGITAL) } }

    suspend fun trocarSenha(senha: String) = fazer(R.string.cofre_abrindo) { aberto?.trocarSenha(senha.toCharArray()); _recado.value = Recado(R.string.cofre_senha_trocada) }

    // Fechar sozinho

    private var guarda: Job? = null
    private var saiuEm = 0L
    private var folga = FOLGA

    /** A pessoa vai escolher um arquivo ou tirar uma foto em outro app: o cofre espera mais por ela. */
    fun vaiVoltar() { folga = FOLGA_LONGA }

    fun saiuDaTela() {
        if (aberto == null) return
        saiuEm = SystemClock.elapsedRealtime()
        guarda = escopo.launch { delay(folga); trabalho.first { it == null }; fechar() }
    }

    fun voltouParaATela() {
        guarda?.cancel(); guarda = null
        // Com o celular dormindo, a espera acima para no meio: aqui se confere o relógio.
        if (aberto != null && saiuEm > 0 && SystemClock.elapsedRealtime() - saiuEm > folga && _trabalho.value == null) fechar()
        saiuEm = 0; folga = FOLGA
    }

    // Documentos

    suspend fun guardar(origens: List<Uri>, nome: (Uri) -> String) = fazer(R.string.cofre_guardando) {
        val cofre = aberto ?: return@fazer jaFechou()
        for ((i, uri) in origens.withIndex()) {
            _trabalho.value = Trabalho(R.string.cofre_guardando, i.toFloat() / origens.size)
            entrada(uri).use { cofre.guardar(nome(uri), contexto.contentResolver.getType(uri) ?: QUALQUER, System.currentTimeMillis(), it) }
        }
        _recado.value = Recado(R.plurals.cofre_guardado, origens.size)
        mostrar()
    }

    suspend fun renomear(id: String, nome: String) = fazer(R.string.cofre_guardando) { aberto?.renomear(id, nome); mostrar() }
    suspend fun apagar(id: String) = fazer { aberto?.apagar(id); mostrar() }

    /** O documento inteiro na memória, ou nulo se não abre ou é grande demais para isso. */
    suspend fun ler(id: String): ByteArray? = withContext(Dispatchers.IO) { tentar { aberto?.abrir(id)?.use { it.lerAte(MAIOR_NA_MEMORIA) } } }

    /** Para o leitor de PDF, que só aceita arquivo. */
    suspend fun arquivoParaLer(id: String): ParcelFileDescriptor? = withContext(Dispatchers.IO) { tentar { aberto?.abrir(id)?.use(::semRastro) } }

    /** Um arquivo que nunca aparece em pasta nenhuma e some quando é fechado. */
    private fun semRastro(conteudo: InputStream): ParcelFileDescriptor {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val memoria = Os.memfd_create("documento", 0)
            try {
                // Sem fechar a saída: ela é dona do mesmo arquivo que o leitor vai usar.
                conteudo.copyTo(FileOutputStream(memoria))
                Os.lseek(memoria, 0, OsConstants.SEEK_SET)
                return ParcelFileDescriptor.dup(memoria)
            } finally {
                Os.close(memoria)
            }
        }
        // No Android 10, o arquivo perde o nome assim que é aberto: ninguém mais o acha, e o espaço volta quando o leitor fecha.
        val temporarios = temporarios()
        try {
            temporarios.gravar(TEMPORARIO) { conteudo.copyTo(it) }
            return ParcelFileDescriptor.open(temporarios.resolver(TEMPORARIO), ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            temporarios.apagar(TEMPORARIO)
        }
    }

    private fun temporarios() = RaizSegura(File(contexto.cacheDir, "cofre").apply { mkdirs() })

    /** Só quando a pessoa pede: grava o documento sem proteção no lugar que ela escolheu. */
    suspend fun salvarAberto(id: String, destino: Uri) = fazer(R.string.cofre_guardando) {
        aberto?.abrir(id)?.use { conteudo -> saida(destino).use { conteudo.copyTo(it) } }
        _recado.value = Recado(R.string.cofre_salvo_aberto)
    }

    // Cópia de segurança

    fun nomeDaCopia() = "Bornal-cofre-${LocalDate.now()}.zip"

    suspend fun copiar(destino: Uri) = copiar({ saida(destino) }, { entrada(destino) })

    suspend fun copiar(disco: Disco) {
        val raiz = RaizSegura(File(disco.raiz))
        // Se já há cópia de hoje no disco, a nova não apaga a outra antes de estar conferida.
        val nome = nomeDaCopia()
        copiar({ raiz.acrescentar(nome, desdeOComeco = true) }, { raiz.abrir(nome + RaizSegura.SUFIXO_PARCIAL) }) { raiz.concluirParcial(nome) }
        withContext(Dispatchers.IO) { tentar { raiz.apagarParcial(nome) } }
    }

    private suspend fun copiar(gravar: () -> OutputStream, ler: () -> InputStream, concluir: () -> Unit = {}) = fazer(R.string.cofre_copiando) {
        val cofre = aberto ?: return@fazer jaFechou()
        presenca.ocupar(Ocupacao.COPIA)
        try {
            val quantos = cofre.copiar(gravar(), contexto.getString(R.string.cofre_leia_me)) { _trabalho.value = Trabalho(R.string.cofre_copiando, it) }
            _trabalho.value = Trabalho(R.string.cofre_conferindo)
            if (ler().use(cofre::conferirCopia) != quantos) throw IOException("A cópia não confere")
            concluir()
            guardado.edit { putLong(COPIADO, System.currentTimeMillis()) }
            _recado.value = Recado(R.plurals.cofre_copiado, quantos)
        } finally {
            presenca.liberar(Ocupacao.COPIA)
        }
    }

    /** Instante da última cópia de segurança; zero se nunca. */
    val copiadoEm get() = guardado.getLong(COPIADO, 0)

    /** Traz os documentos de uma cópia. Sem cofre neste aparelho, cria um com a mesma senha. */
    suspend fun trazer(copia: Uri, senha: String) = fazer(R.string.cofre_trazendo) {
        val novo = aberto == null && CofreDeDocumentos.achar(raiz()).isEmpty()
        val cofre = aberto ?: if (novo) CofreDeDocumentos.criar(raiz(), senha.toCharArray()) else return@fazer jaFechou()
        try {
            val quantos = entrada(copia).use { cofre.trazer(it, senha.toCharArray()) }
            _recado.value = Recado(R.plurals.cofre_trazido, quantos)
            if (novo) abrirEste(cofre)
        } catch (_: SenhaOuArquivoInvalido) {
            _recado.value = Recado(R.string.cofre_senha_da_copia, falhou = true)
        } finally {
            // O cofre criado para uma cópia que não abriu não pode ficar no caminho do próximo.
            if (novo && cofre.listar().isEmpty()) { raiz().apagar(cofre.pasta); aberto = null }
            mostrar()
        }
    }

    /** Junta a este o cofre que veio de outro aparelho com a pasta. */
    suspend fun juntar(senha: String) = fazer(R.string.cofre_trazendo) {
        val cofre = aberto ?: return@fazer
        val outros = CofreDeDocumentos.achar(raiz()).filter { it != cofre.pasta }
        val abertos = outros.mapNotNull { pasta -> try { CofreDeDocumentos.comSenha(raiz(), pasta, senha.toCharArray()) } catch (_: SenhaOuArquivoInvalido) { null } }
        _recado.value = if (abertos.isEmpty()) Recado(R.string.cofre_senha_da_copia, falhou = true) else Recado(R.plurals.cofre_trazido, abertos.sumOf(cofre::trazer))
        mostrar()
    }

    // Miúdos

    /** A escolha do arquivo demorou mais que a espera do cofre. */
    private fun jaFechou() { _recado.value = Recado(R.string.cofre_ja_fechou, falhou = true) }

    private fun entrada(uri: Uri): InputStream = contexto.contentResolver.openInputStream(uri) ?: throw IOException("Arquivo indisponível")
    private fun saida(uri: Uri): OutputStream = contexto.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Destino indisponível")

    /** Um trabalho de cada vez, fora da tela, que termina mesmo se a pessoa sair dela. */
    private suspend fun fazer(@StringRes nome: Int? = null, tarefa: suspend () -> Unit) = escopo.launch(Dispatchers.IO) {
        trava.withLock {
            if (nome != null) _trabalho.value = Trabalho(nome)
            try {
                if (tentar { tarefa() } == null) _recado.value = Recado(R.string.cofre_falhou, falhou = true)
            } finally {
                if (nome != null) { _trabalho.value = null; armazenamento.medir() }
            }
        }
    }.join()

    private inline fun <T> tentar(tarefa: () -> T): T? = try {
        tarefa()
    } catch (erro: IOException) {
        Log.w(MARCA, "Cofre: não deu", erro); null
    } catch (erro: SecurityException) {
        // O outro app retirou a permissão do arquivo escolhido.
        Log.w(MARCA, "Cofre: sem acesso", erro); null
    }

    private fun ByteArray.texto() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.bytes() = Base64.decode(this, Base64.NO_WRAP)

    companion object {
        const val SENHA_MINIMA = 8
        const val QUALQUER = "application/octet-stream"
        private const val MARCA = "BornalCofre"
        private const val MAIOR_NA_MEMORIA = 64 shl 20
        private const val FOLGA = 60_000L
        private const val FOLGA_LONGA = 5 * 60_000L
        private const val TEMPORARIO = "documento"
        private const val PASTA = "pasta"
        private const val PASTA_DA_DIGITAL = "pasta_da_digital"
        private const val CHAVE = "chave"
        private const val IV = "iv"
        private const val COPIADO = "copiado_em"
    }
}
