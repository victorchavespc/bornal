package io.github.victorchavespc.bornal.desempenho

import android.content.Context
import android.os.Build
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import io.github.victorchavespc.bornal.BuildConfig
import io.github.victorchavespc.bornal.nucleo.RaizSegura
import io.github.victorchavespc.bornal.pasta.Armazenamento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.random.Random

/** Medidas de um lugar. IA lê em sequência; a busca lê muitos pedaços de 4 KB; o mapa, pedaços de 64 KB. */
data class Medida(val sequencialMBs: Double, val busca4k: Double, val mapa64k: Double, val direto: Boolean)

data class Comparacao(val pasta: Medida, val areaInterna: Medida, val pastaUnica: Boolean) {
    fun texto(uso: String): String = buildString {
        appendLine("Bornal ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appendLine(if (pastaUnica) "Pasta única ativa" else "Pasta única desativada: os dois lugares são internos")
        linha("IA (MB/s)", pasta.sequencialMBs, areaInterna.sequencialMBs)
        linha("Busca (leituras de 4 KB/s)", pasta.busca4k, areaInterna.busca4k)
        linha("Mapa (leituras de 64 KB/s)", pasta.mapa64k, areaInterna.mapa64k)
        append(if (pasta.direto && areaInterna.direto) "Leitura direta do armazenamento" else "Atenção: parte da leitura veio da memória, não do armazenamento")
        if (uso.isNotEmpty()) append("\n").append(uso)
    }

    private fun StringBuilder.linha(nome: String, daPasta: Double, interna: Double) {
        appendLine(String.format(Locale.forLanguageTag("pt-BR"), "%s: pasta %.0f, área interna %.0f (%.0f%%)", nome, daPasta, interna, daPasta / interna * 100))
    }
}

/** Compara a velocidade de leitura da pasta Bornal com a da área interna do app, no mesmo arquivo de prova. */
class TesteVelocidade(private val contexto: Context, private val armazenamento: Armazenamento) {

    suspend fun executar(progresso: (Float) -> Unit): Comparacao = withContext(Dispatchers.IO) {
        val estado = armazenamento.estado.value ?: throw IOException("A pasta ainda não está pronta")
        val interna = RaizSegura(File(contexto.cacheDir, "prova").apply { mkdirs() })
        val medidaPasta = medir(estado.pasta.arquivos, "exportados/$PROVA") { progresso(it / 2) }
        val medidaInterna = medir(interna, PROVA) { progresso(0.5f + it / 2) }
        Comparacao(medidaPasta, medidaInterna, estado.pastaUnica)
    }

    private suspend fun medir(raiz: RaizSegura, nome: String, progresso: (Float) -> Unit): Medida = withContext(Dispatchers.IO) {
        if (raiz.raiz.usableSpace < TAMANHO * 2) throw IOException("Pouco espaço livre para o teste")
        try {
            // Conteúdo sorteado: armazenamentos que comprimem não falseiam o resultado.
            val bloco = Random(1).nextBytes(1 shl 20)
            raiz.gravar(nome) { saida ->
                repeat((TAMANHO shr 20).toInt()) { parte ->
                    ensureActive()
                    bloco[0] = parte.toByte()
                    saida.write(bloco)
                    progresso(0.5f * parte / (TAMANHO shr 20))
                }
            }
            val arquivo = raiz.resolver(nome)
            ler(arquivo) { leitor ->
                val sequencial = leitor.sequencial() / 1e6
                progresso(0.7f)
                val busca = leitor.sorteado(4096)
                progresso(0.85f)
                val mapa = leitor.sorteado(65536)
                progresso(1f)
                Medida(sequencial, busca, mapa, leitor.direto)
            }
        } finally {
            raiz.apagar(nome)
        }
    }

    private fun <T> ler(arquivo: File, usar: (Leitor) -> T): T {
        val direto = runCatching { abrir(arquivo, O_DIRECT) }.getOrNull()?.let { fd ->
            Leitor(fd, direto = true).takeIf { it.funciona() } ?: run { Os.close(fd); null }
        }
        val leitor = direto ?: Leitor(abrir(arquivo, 0), direto = false)
        try {
            return usar(leitor)
        } finally {
            Os.close(leitor.fd)
        }
    }

    private fun abrir(arquivo: File, extra: Int): FileDescriptor = Os.open(arquivo.path, OsConstants.O_RDONLY or extra, 0)

    /** Lê sem passar pela memória do sistema quando [direto]; o buffer precisa começar em múltiplo de 4096. */
    private class Leitor(val fd: FileDescriptor, val direto: Boolean) {
        private val folga = ByteBuffer.allocateDirect(GRANDE + 4096)
        private var inicio = 0

        fun funciona(): Boolean {
            for (tentativa in 0 until 4096 step 8) {
                inicio = tentativa
                try {
                    if (Os.pread(fd, pedaco(4096), 0) == 4096) return true
                } catch (erro: ErrnoException) {
                    if (erro.errno != OsConstants.EINVAL) return false
                }
            }
            return false
        }

        private fun pedaco(tamanho: Int): ByteBuffer = folga.apply { clear(); position(inicio); limit(inicio + tamanho) }.slice()

        fun sequencial(): Double {
            val comeco = System.nanoTime()
            var lidos = 0L
            while (lidos < TAMANHO) {
                val n = Os.pread(fd, pedaco(GRANDE), lidos)
                if (n <= 0) break
                lidos += n
            }
            return lidos / segundos(comeco)
        }

        fun sorteado(tamanho: Int): Double {
            val sorteio = Random(7)
            val comeco = System.nanoTime()
            var leituras = 0
            while (segundos(comeco) < DURACAO) {
                val posicao = sorteio.nextLong(TAMANHO / tamanho) * tamanho
                Os.pread(fd, pedaco(tamanho), posicao)
                leituras++
            }
            return leituras / segundos(comeco)
        }

        private fun segundos(desde: Long) = (System.nanoTime() - desde) / 1e9
    }

    private companion object {
        const val PROVA = "prova-de-velocidade.bin"
        const val TAMANHO = 256L * 1024 * 1024
        const val GRANDE = 1 shl 20
        const val DURACAO = 2.0

        /** O valor muda conforme o processador e não é exposto pelo Android. */
        val O_DIRECT = if (Build.SUPPORTED_ABIS.first().startsWith("arm")) 0x10000 else 0x4000
    }
}
