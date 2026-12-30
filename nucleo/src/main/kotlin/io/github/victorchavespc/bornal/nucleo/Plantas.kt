package io.github.victorchavespc.bornal.nucleo

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** O pacote que reconhece plantas: o modelo que olha a foto, a lista das espécies do Brasil e o que se sabe do veneno delas. */
object PacoteDePlantas {
    const val EXTENSAO = ".plantas"
    const val CAMINHO = "${ModelosDeIa.PASTA}/plantas$EXTENSAO"
    const val OLHO = "olho"; const val VETORES = "vetores"; const val ESPECIES = "especies"; const val VENENOS = "venenos"
    private val formato = PacoteDePecas("BORNALP1", "plantas", listOf(OLHO, VETORES, ESPECIES, VENENOS))

    /** Montado e publicado por scripts/ci/plantas.sh, que diz o nome, o tamanho e a soma. */
    val ATUAL = Pacote(
        "ia/plantas", "Reconhecedor de plantas", TipoItem.IA, "1", "https://github.com/victorchavespc/bornal/releases/download/plantas/brasil-070b3fe2$EXTENSAO", 355_544_756, CAMINHO,
        sha256 = "070b3fe214b7f9e0b868ee07050c7bcc9ef7afad5df1ad92f05c890af70c715f",
    )

    fun ehPlantas(dados: Bytes): Boolean = formato.ehDeste(dados)
    fun abrir(canal: FileChannel): Map<String, ByteBuffer> = formato.abrir(canal)
}

/** O que a fonte oficial diz do veneno. [gravidade]: 3 pode matar, 2 faz passar mal, 1 irrita ou só faz mal em quantidade. */
data class Veneno(val gravidade: Int, val partes: String, val efeito: String, val fonte: String)

data class Planta(val nome: String, val familia: String, val populares: List<String>, val veneno: Veneno?) {
    val genero: String get() = nome.substringBefore(' ')
}

/** [chance]: de 0 a 1, conferida em fotos de plantas do Brasil que o modelo nunca viu. */
class Parecida(val planta: Planta, val chance: Float)

/** O que saiu das fotos. Nunca diz que uma planta é de comer. */
class PlantaVista(val oQue: OQue, val parecidas: List<Parecida>, val genero: Pair<String, Float>?, val familia: Pair<String, Float>?, val venenosas: List<Parecida>, val parente: Planta?) {
    enum class OQue { PLANTA, COGUMELO, BICHO, OUTRA_COISA }

    /** Até onde dá para dizer o nome. Abaixo disto, a resposta seria chute. */
    enum class Ate { ESPECIE, GENERO, FAMILIA, NADA }

    val ate: Ate get() = when {
        oQue != OQue.PLANTA -> Ate.NADA
        (parecidas.firstOrNull()?.chance ?: 0f) >= DIZ_A_ESPECIE -> Ate.ESPECIE
        (genero?.second ?: 0f) >= DIZ_O_GRUPO -> Ate.GENERO
        (familia?.second ?: 0f) >= DIZ_O_GRUPO -> Ate.FAMILIA
        else -> Ate.NADA
    }

    /** Nas fotos de prova: com 0,9 ou mais, acertou 98 em 100; de 0,7 a 0,9, 80 em 100. */
    val quaseCerta: Boolean get() = (parecidas.firstOrNull()?.chance ?: 0f) >= QUASE_CERTA

    companion object {
        const val DIZ_A_ESPECIE = 0.7f
        const val DIZ_O_GRUPO = 0.8f
        const val QUASE_CERTA = 0.9f
    }
}

/** A parte sem modelo: compara o vetor da foto com o de cada espécie. */
class ListaDePlantas(pecas: Map<String, ByteBuffer>) {
    private val linhas: Int
    private val largura: Int
    private val escala: FloatArray
    private val dono: IntArray
    private val numeros: ByteBuffer
    private val plantas: List<Planta>
    private val comum: FloatArray
    private val generos: List<String>
    private val doGenero: IntArray
    private val familias: List<String>
    private val daFamilia: IntArray

    init {
        try {
            val venenos = pecas.linhas(PacoteDePlantas.VENENOS).map { l -> l.split('\t').let { Veneno(it[0].toInt(), it[1], it[2], it[3]) } }
            val vistas = ArrayList<Int>()
            plantas = pecas.linhas(PacoteDePlantas.ESPECIES).map { l ->
                val (nome, familia, quantas, populares, veneno) = l.split('\t')
                vistas += quantas.toInt()
                Planta(nome, familia, populares.split(';').filter(String::isNotEmpty), veneno.toIntOrNull()?.let(venenos::get))
            }
            // O que se vê muito no Brasil tem mais chance de ser o que está na foto.
            comum = FloatArray(plantas.size) { PESO_DO_COMUM * ln(vistas[it] + 1f) }
            generos = plantas.map(Planta::genero).distinct(); val g = generos.withIndex().associate { it.value to it.index }
            doGenero = IntArray(plantas.size) { g.getValue(plantas[it].genero) }
            familias = plantas.map(Planta::familia).distinct(); val f = familias.withIndex().associate { it.value to it.index }
            daFamilia = IntArray(plantas.size) { f.getValue(plantas[it].familia) }
            val tabela = pecas.getValue(PacoteDePlantas.VETORES).duplicate()
            linhas = tabela.getInt(); largura = tabela.getInt()
            if (linhas !in 1..500_000 || largura !in 1..4096 || tabela.remaining().toLong() != linhas * (8L + largura)) throw IOException("Pacote de plantas estragado")
            escala = FloatArray(linhas) { tabela.getFloat() }
            dono = IntArray(linhas) { tabela.getInt().also { d -> if (d !in BICHO until plantas.size) throw IOException("Pacote de plantas estragado") } }
            numeros = tabela.slice()
        } catch (erro: RuntimeException) { throw IOException("Pacote de plantas estragado", erro) }
    }

    val tamanho: Int get() = plantas.size

    /** [vistas]: um vetor para cada olhada nas fotos da mesma planta. Mais fotos, mais acerto. */
    fun reconhecer(vistas: List<FloatArray>): PlantaVista {
        require(vistas.isNotEmpty() && vistas.all { it.size == largura })
        val foto = FloatArray(largura) { n -> vistas.sumOf { it[n].toDouble() }.toFloat() }
        val tamanho = sqrt(foto.sumOf { it.toDouble() * it }).toFloat()
        for (n in foto.indices) foto[n] /= tamanho
        val pontos = FloatArray(plantas.size) { -1f }
        var fungo = -1f; var bicho = -1f
        val linha = ByteArray(largura); val todos = numeros.duplicate()
        for (l in 0 until linhas) {
            todos.get(linha)
            var soma = 0f
            for (n in linha.indices) soma += foto[n] * linha[n]
            val quanto = soma * escala[l]
            when (val d = dono[l]) { FUNGO -> if (quanto > fungo) fungo = quanto; BICHO -> if (quanto > bicho) bicho = quanto; else -> if (quanto > pontos[d]) pontos[d] = quanto }
        }
        val planta = pontos.max()
        val outro = maxOf(fungo, bicho)
        val oQue = when {
            planta >= PISO && planta - outro >= -FOLGA -> PlantaVista.OQue.PLANTA
            outro < PISO -> PlantaVista.OQue.OUTRA_COISA
            fungo >= bicho -> PlantaVista.OQue.COGUMELO
            else -> PlantaVista.OQue.BICHO
        }
        if (oQue != PlantaVista.OQue.PLANTA) return PlantaVista(oQue, emptyList(), null, null, emptyList(), null)
        val notas = FloatArray(plantas.size) { FORCA * pontos[it] + comum[it] }
        val maior = notas.max(); val chance = DoubleArray(plantas.size) { exp((notas[it] - maior).toDouble()) }; val total = chance.sum()
        for (i in chance.indices) chance[i] /= total
        val ordem = chance.indices.filter { chance[it] >= MOSTRA }.sortedByDescending { chance[it] }
        fun maisProvavel(nomes: List<String>, de: IntArray) = DoubleArray(nomes.size).also { s -> chance.indices.forEach { s[de[it]] += chance[it] } }.let { s -> s.indices.maxBy { s[it] }.let { nomes[it] to s[it].toFloat() } }
        val perigosas = if (chance.indices.sumOf { if (plantas[it].veneno != null) chance[it] else 0.0 } < AVISA) emptyList() else ordem.filter { plantas[it].veneno != null }.ifEmpty { listOf(chance.indices.filter { plantas[it].veneno != null }.maxBy { chance[it] }) }
        val primeira = plantas[ordem.first()]
        // Do mesmo gênero de uma venenosa: a fonte não fala desta, e isso não é licença para comer.
        val parente = if (primeira.veneno != null) null else plantas.filter { it.genero == primeira.genero && (it.veneno?.gravidade ?: 0) >= 2 }.maxByOrNull { it.veneno!!.gravidade }
        return PlantaVista(oQue, ordem.take(QUANTAS).map { Parecida(plantas[it], chance[it].toFloat()) }, maisProvavel(generos, doGenero), maisProvavel(familias, daFamilia), perigosas.take(QUANTAS).map { Parecida(plantas[it], chance[it].toFloat()) }, parente)
    }

    private fun Map<String, ByteBuffer>.linhas(peca: String) = getValue(peca).duplicate().let { b -> ByteArray(b.remaining()).also(b::get) }.decodeToString().trimEnd('\n').split('\n')

    private companion object {
        const val FUNGO = -1
        const val BICHO = -2
        /** Medidos em 1.389 fotos de plantas do Brasil, 80 de cogumelo, 20 de bicho e 59 de outras coisas: scripts/plantas/LEIA.md. */
        const val FORCA = 100f
        const val PESO_DO_COMUM = 0.75f
        const val PISO = 0.67f
        const val FOLGA = 0.04f
        /** Soma das chances de todas as venenosas a partir da qual o aviso aparece. */
        const val AVISA = 0.05
        const val MOSTRA = 0.02
        const val QUANTAS = 5
    }
}

/** O modelo que olha a foto (BioCLIP 2, só a parte da imagem), inteiro no celular. */
class OlhoDePlantas(pecas: Map<String, ByteBuffer>, fios: Int = 4) : AutoCloseable {
    private val motor = OrtEnvironment.getEnvironment()
    private val lista = ListaDePlantas(pecas)
    private val olho: OrtSession = OrtSession.SessionOptions().use { jeito ->
        jeito.setIntraOpNumThreads(fios)
        // Esperar rodando gastaria bateria entre uma foto e outra.
        jeito.addConfigEntry("session.intra_op.allow_spinning", "0")
        motor.createSession(pecas.getValue(PacoteDePlantas.OLHO), jeito)
    }

    /** [seguir] falso larga no meio e devolve nulo. */
    fun reconhecer(fotos: List<FotoDePlanta>, seguir: () -> Boolean = { true }): PlantaVista? {
        val vistas = ArrayList<FloatArray>()
        for (foto in fotos) for (olhada in foto.olhadas()) { if (!seguir()) return null; vistas += ver(olhada) }
        return lista.reconhecer(vistas)
    }

    private fun ver(olhada: FloatArray): FloatArray =
        OnnxTensor.createTensor(motor, FloatBuffer.wrap(olhada), longArrayOf(1, 3, FotoDePlanta.LADO.toLong(), FotoDePlanta.LADO.toLong())).use { imagem ->
            olho.run(mapOf("imagem" to imagem)).use { saida -> (saida.get("vetor").get() as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also(b::get) } }
        }

    override fun close() = olho.close()
}

/** Uma foto já aberta, em pontos ARGB, e o quadrado que a pessoa enquadrou nela. */
class FotoDePlanta(private val pontos: IntArray, private val largura: Int, private val altura: Int, private val x: Int, private val y: Int, private val lado: Int) {
    init { require(pontos.size == largura * altura && lado >= 1 && x >= 0 && y >= 0 && x + lado <= largura && y + lado <= altura) { "Quadro fora da foto" } }

    /** Duas olhadas: o que foi enquadrado e, espremido, o que há em volta. Juntas, acertam 3 em 100 a mais que uma. */
    fun olhadas(): List<FloatArray> {
        val sobra = (lado * EM_VOLTA / 2).roundToInt()
        val x0 = maxOf(0, x - sobra); val y0 = maxOf(0, y - sobra); val x1 = minOf(largura, x + lado + sobra); val y1 = minOf(altura, y + lado + sobra)
        val quadro = reduzir(x, y, lado, lado)
        return if (x1 - x0 == lado && y1 - y0 == lado) listOf(quadro) else listOf(quadro, reduzir(x0, y0, x1 - x0, y1 - y0))
    }

    /** Encolhe como o modelo aprendeu a ver: bicúbica, com a média do que fica de fora. As contas são as da biblioteca Pillow, usada no treino. */
    internal fun reduzir(x0: Int, y0: Int, larga: Int, alta: Int): FloatArray {
        val deitado = Pesos(larga); val emPe = Pesos(alta)
        val meio = Array(CORES) { IntArray(LADO * alta) }
        for (l in 0 until alta) {
            val base = (y0 + l) * largura + x0
            for (c in 0 until LADO) {
                var r = 0f; var g = 0f; var b = 0f; val comeco = deitado.comeco[c]; val pesos = deitado.pesos[c]
                for (k in pesos.indices) { val p = pontos[base + comeco + k]; val peso = pesos[k]; r += (p shr 16 and 255) * peso; g += (p shr 8 and 255) * peso; b += (p and 255) * peso }
                val aqui = l * LADO + c
                meio[0][aqui] = cor(r); meio[1][aqui] = cor(g); meio[2][aqui] = cor(b)
            }
        }
        val saida = FloatArray(CORES * LADO * LADO)
        for (n in 0 until CORES) for (l in 0 until LADO) for (c in 0 until LADO) {
            var soma = 0f; val comeco = emPe.comeco[l]; val pesos = emPe.pesos[l]
            for (k in pesos.indices) soma += meio[n][(comeco + k) * LADO + c] * pesos[k]
            saida[(n * LADO + l) * LADO + c] = (cor(soma) / 255f - MEDIA[n]) / DESVIO[n]
        }
        return saida
    }

    private fun cor(valor: Float) = valor.roundToInt().coerceIn(0, 255)

    private class Pesos(de: Int) {
        val comeco = IntArray(LADO)
        val pesos: Array<FloatArray>
        init {
            val passo = de.toDouble() / LADO; val largo = maxOf(passo, 1.0); val alcance = 2 * largo
            pesos = Array(LADO) { i ->
                val centro = (i + 0.5) * passo
                val primeiro = (centro - alcance + 0.5).toInt().coerceAtLeast(0); val fim = (centro + alcance + 0.5).toInt().coerceAtMost(de)
                comeco[i] = primeiro
                val crus = DoubleArray(fim - primeiro) { bicubica((primeiro + it - centro + 0.5) / largo) }; val soma = crus.sum()
                FloatArray(crus.size) { (crus[it] / soma).toFloat() }
            }
        }
        private fun bicubica(distancia: Double): Double { val d = abs(distancia); return when { d < 1 -> (1.5 * d - 2.5) * d * d + 1; d < 2 -> ((-0.5 * d + 2.5) * d - 4) * d + 2; else -> 0.0 } }
    }

    companion object {
        const val LADO = 224
        private const val CORES = 3
        private const val EM_VOLTA = 0.35f
        private val MEDIA = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
        private val DESVIO = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)
    }
}
