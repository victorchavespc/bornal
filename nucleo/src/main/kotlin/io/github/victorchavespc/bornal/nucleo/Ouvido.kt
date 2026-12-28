package io.github.victorchavespc.bornal.nucleo

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer
import java.nio.channels.FileChannel

/**
 * O pacote do ditado: um arquivo só, com as quatro peças do reconhecedor de fala (som, ouvido, escrita e lista de sílabas).
 *
 * Formato, tudo em ordem de rede: marca, número de peças, e para cada uma o nome (1 byte de tamanho e as letras), o começo (8 bytes) e o tamanho (8).
 * Depois, as peças. O começo conta do início do arquivo. Quem monta é scripts/ditado/montar.py.
 */
object PacoteDeDitado {
    const val EXTENSAO = ".ditado"
    const val CAMINHO = "${ModelosDeIa.PASTA}/ditado$EXTENSAO"
    const val SOM = "som"; const val OUVIDO = "ouvido"; const val ESCRITA = "escrita"; const val SILABAS = "silabas"
    private val MARCA = "BORNALO1".toByteArray()

    /** O pacote que esta versão do app baixa. Remontou? Troque a versão, o tamanho e a soma, que scripts/ci/ditado.sh confere. */
    val ATUAL = Pacote(
        "ia/ditado", "Ditado do Bornal", TipoItem.IA, "1", "https://github.com/victorchavespc/bornal/releases/download/ditado/parakeet-ultra-1$EXTENSAO", 411_420_374, CAMINHO,
        sha256 = "7dcd13f757429d0ba2d4321aa570fc3bec560ac56a5f1349abbef0cd320e4207",
    )

    fun ehDitado(dados: Bytes): Boolean = dados.tamanho > MARCA.size && ByteArray(MARCA.size).also { dados.ler(0, it, 0, it.size) }.contentEquals(MARCA)

    /** As peças, direto do arquivo, sem copiar para a memória do app. Arquivo cortado ou mexido é recusado inteiro. */
    fun abrir(canal: FileChannel): Map<String, ByteBuffer> {
        val dados = BytesDeArquivo(canal)
        if (!ehDitado(dados)) throw IOException("Não é um pacote de ditado")
        val lista = ByteBuffer.wrap(ByteArray(minOf(LISTA.toLong(), dados.tamanho).toInt()).also { dados.ler(0, it, 0, it.size) }).position(MARCA.size)
        try {
            val pecas = List(lista.getInt().also { if (it !in 1..9) throw IOException("Pacote de ditado estragado") }) {
                val nome = ByteArray(lista.get().toInt()).also(lista::get).decodeToString()
                Triple(nome, lista.getLong(), lista.getLong())
            }
            return pecas.associate { (nome, comeco, tamanho) ->
                if (comeco < lista.position() || tamanho !in 1..Int.MAX_VALUE.toLong() || comeco > dados.tamanho - tamanho) throw IOException("Pacote de ditado estragado")
                nome to canal.map(FileChannel.MapMode.READ_ONLY, comeco, tamanho)
            }.also { if (!it.keys.containsAll(listOf(SOM, OUVIDO, ESCRITA, SILABAS))) throw IOException("Pacote de ditado incompleto") }
        } catch (erro: java.nio.BufferUnderflowException) { throw IOException("Pacote de ditado estragado", erro) }
    }

    private const val LISTA = 4096
}

/**
 * Escreve o que foi falado, com um modelo feito só para isso (Parakeet Ultra), inteiro no celular.
 * O Gemma conversa bem, mas, ouvindo, troca palavras por outras que combinam com a frase. Este escreve o som que ouviu.
 */
class Ouvido(pecas: Map<String, ByteBuffer>, fios: Int = 4) : AutoCloseable {
    private val motor = OrtEnvironment.getEnvironment()
    private val silabas: Array<String>
    private val vazio: Int
    private val abertas = ArrayList<AutoCloseable>()
    private val som: OrtSession
    private val ouvido: OrtSession
    private val escrita: OrtSession

    init {
        val letras = pecas.getValue(PacoteDeDitado.SILABAS)
        // Cada linha: a sílaba, um espaço e o número dela. A última é o "nada foi dito".
        silabas = ByteArray(letras.remaining()).also { letras.duplicate().get(it) }.decodeToString().trimEnd('\n').split('\n').map { it.substringBeforeLast(' ') }.toTypedArray()
        vazio = silabas.size - 1
        try {
            som = abrir(pecas.getValue(PacoteDeDitado.SOM), 1)
            ouvido = abrir(pecas.getValue(PacoteDeDitado.OUVIDO), fios)
            escrita = abrir(pecas.getValue(PacoteDeDitado.ESCRITA), 1)
        } catch (erro: Throwable) { close(); throw erro }
    }

    private fun abrir(peca: ByteBuffer, fios: Int): OrtSession = OrtSession.SessionOptions().use { jeito ->
        jeito.setIntraOpNumThreads(fios)
        // Esperar rodando gastaria bateria entre uma frase e outra.
        jeito.addConfigEntry("session.intra_op.allow_spinning", "0")
        motor.createSession(peca, jeito).also(abertas::add)
    }

    /** [fala]: 16 mil amostras por segundo, um canal, até 30 segundos. [idioma]: "pt-BR", "es"... [seguir] falso larga no meio. */
    fun escrever(fala: ShortArray, idioma: String = "pt-BR", seguir: () -> Boolean = { true }): String {
        if (fala.size < MINIMO) return ""
        val proibidas = proibidas(idioma)
        val amostras = FloatArray(fala.size) { fala[it] / 32768f }
        val (quadros, tempos) = ouvir(amostras)
        if (tempos == 0 || !seguir()) return ""
        return semSobra(escrever(quadros, tempos, proibidas, seguir).joinToString("") { silabas[it] }.replace('▁', ' ').trim(), idioma)
    }

    /** O som vira [LARGURA] números para cada 80 milésimos. */
    private fun ouvir(amostras: FloatArray): Pair<FloatArray, Int> =
        OnnxTensor.createTensor(motor, FloatBuffer.wrap(amostras), longArrayOf(1, amostras.size.toLong())).use { ondas ->
            OnnxTensor.createTensor(motor, LongBuffer.wrap(longArrayOf(amostras.size.toLong())), longArrayOf(1)).use { quantas ->
                som.run(mapOf("waveforms" to ondas, "waveforms_lens" to quantas)).use { desenho ->
                    ouvido.run(mapOf("audio_signal" to desenho.get("features").get() as OnnxTensor, "length" to desenho.get("features_lens").get() as OnnxTensor)).use { saida ->
                        val tempos = (saida.get("encoded_lengths").get() as OnnxTensor).longBuffer.get(0).toInt()
                        val numeros = (saida.get("outputs").get() as OnnxTensor).floatBuffer
                        // Vem deitado: um número de cada tempo por vez. Aqui fica de pé, um tempo inteiro atrás do outro.
                        val largo = numeros.remaining() / LARGURA
                        val pe = FloatArray(tempos * LARGURA)
                        for (n in 0 until LARGURA) for (t in 0 until tempos) pe[t * LARGURA + n] = numeros.get(n * largo + t)
                        pe to tempos
                    }
                }
            }
        }

    /** Anda pelo som escolhendo a sílaba mais provável. O próprio modelo diz quantos tempos pular depois de cada uma. */
    private fun escrever(quadros: FloatArray, tempos: Int, proibidas: BooleanArray, seguir: () -> Boolean): List<Int> {
        val escritas = ArrayList<Int>()
        val quadro = numeros(LARGURA); val antes1 = numeros(MEMORIA); val antes2 = numeros(MEMORIA)
        val ultima = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asIntBuffer()
        val pontos = FloatArray(silabas.size + SALTOS)
        ultima.put(0, vazio)
        // Os espaços são os mesmos o tempo todo: muda só o que está escrito neles.
        val entradas = mapOf(
            "encoder_outputs" to OnnxTensor.createTensor(motor, quadro, longArrayOf(1, LARGURA.toLong(), 1)),
            "targets" to OnnxTensor.createTensor(motor, ultima, longArrayOf(1, 1)),
            "target_length" to OnnxTensor.createTensor(motor, IntBuffer.wrap(intArrayOf(1)), longArrayOf(1)),
            "input_states_1" to OnnxTensor.createTensor(motor, antes1, longArrayOf(2, 1, MEMORIA / 2L)),
            "input_states_2" to OnnxTensor.createTensor(motor, antes2, longArrayOf(2, 1, MEMORIA / 2L)),
        )
        try {
            var tempo = 0; var seguidas = 0
            while (tempo < tempos && seguir()) {
                quadro.clear().put(quadros, tempo * LARGURA, LARGURA)
                escrita.run(entradas, SAIDAS).use { saida ->
                    (saida.get("outputs").get() as OnnxTensor).floatBuffer.get(pontos)
                    var melhor = vazio
                    for (i in 0 until vazio) if (pontos[i] > pontos[melhor] && !proibidas[i]) melhor = i
                    var salto = 0
                    for (i in 1 until SALTOS) if (pontos[silabas.size + i] > pontos[silabas.size + salto]) salto = i
                    if (melhor != vazio) {
                        escritas += melhor; ultima.put(0, melhor); seguidas++
                        antes1.clear().put((saida.get("output_states_1").get() as OnnxTensor).floatBuffer)
                        antes2.clear().put((saida.get("output_states_2").get() as OnnxTensor).floatBuffer)
                    }
                    if (salto == 0 && (melhor == vazio || seguidas >= POR_TEMPO)) salto = 1
                    if (salto > 0) seguidas = 0
                    tempo += salto
                }
            }
        } finally { entradas.values.forEach { it.close() } }
        return escritas
    }

    private fun numeros(quantos: Int): FloatBuffer = ByteBuffer.allocateDirect(quantos * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private var alfabeto = ""
    private var doAlfabeto = BooleanArray(0)

    /** O modelo sabe três alfabetos e, numa palavra curta, pode errar o idioma: "sim" não vira letra russa. */
    private fun proibidas(idioma: String): BooleanArray {
        val letras = when (idioma.substringBefore('-').lowercase()) { "ru", "uk", "bg" -> Character.UnicodeScript.CYRILLIC; "el" -> Character.UnicodeScript.GREEK; else -> Character.UnicodeScript.LATIN }
        if (alfabeto != letras.name) {
            doAlfabeto = BooleanArray(silabas.size) { i -> (silabas[i].startsWith("<") && silabas[i].endsWith(">")) || silabas[i].any { it.isLetter() && Character.UnicodeScript.of(it.code) != letras } }
            alfabeto = letras.name
        }
        return doAlfabeto
    }

    override fun close() { abertas.asReversed().forEach { runCatching { it.close() } }; abertas.clear() }

    companion object {
        /** Os idiomas em que o modelo foi treinado. Nos outros, quem escreve é a IA. */
        private val IDIOMAS = setOf("pt", "en", "es", "fr", "it", "de", "nl", "pl", "ru", "uk", "bg", "cs", "da", "el", "et", "fi", "hr", "hu", "lt", "lv", "mt", "ro", "sk", "sl", "sv")
        fun atende(idioma: String) = idioma.substringBefore('-').lowercase() in IDIOMAS

        /** No silêncio depois da frase, um estalo pode virar "Uh" ou um artigo solto: isso não foi dito. */
        fun semSobra(texto: String, idioma: String = "pt-BR"): String {
            val semResmungo = if (idioma.startsWith("en")) texto else texto.replace(RESMUNGO, "").replace(Regex(" {2,}"), " ").trim()
            return semResmungo.replace(SOLTA, "")
        }
        private val RESMUNGO = Regex("(?<![\\p{L}\\d])(uh|uhm|mm+|hm+)(?![\\p{L}\\d])[,.]?", RegexOption.IGNORE_CASE)
        private val SOLTA = Regex("(?<=[.?!…])\\s+(uh|um|ah|eh|a|o|e|i|y)[,.]?$", RegexOption.IGNORE_CASE)

        private const val LARGURA = 1024
        private const val MEMORIA = 2 * 640
        /** Depois de cada sílaba: 0 a 4 tempos. */
        private const val SALTOS = 5
        private const val POR_TEMPO = 10
        private const val MINIMO = CorteDeFala.TAXA / 10
        private val SAIDAS = setOf("outputs", "output_states_1", "output_states_2")
    }
}
