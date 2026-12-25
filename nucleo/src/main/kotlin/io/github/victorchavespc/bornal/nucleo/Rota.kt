package io.github.victorchavespc.bornal.nucleo

import btools.router.FormatJson
import btools.router.OsmNodeNamed
import btools.router.RoutingContext
import btools.router.RoutingEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/** [perfil] é o arquivo de regras do BRouter: que caminhos servem e quanto custa cada um. */
enum class Transporte(val perfil: String) { PE("hiking-mountain"), BICICLETA("trekking"), CARRO("car-vario") }

enum class Manobra {
    SEGUIR, ESQUERDA, LEVE_ESQUERDA, FORTE_ESQUERDA, DIREITA, LEVE_DIREITA, FORTE_DIREITA, MANTER_ESQUERDA, MANTER_DIREITA, RETORNO, ROTATORIA, SAIDA_ESQUERDA, SAIDA_DIREITA, CHEGADA
}

/** [ponto] é a posição na lista de pontos da rota. [saida] só vale na rotatória. */
data class Instrucao(val ponto: Int, val manobra: Manobra, val saida: Int = 0, val rua: String = "")

/** [segundos] desde a saída, um por ponto. */
class RotaPronta(val transporte: Transporte, val pontos: List<Lugar>, val instrucoes: List<Instrucao>, val segundos: FloatArray, val subida: Int) {
    /** Metros percorridos até cada ponto. */
    val metros = DoubleArray(pontos.size).also { for (i in 1 until pontos.size) it[i] = it[i - 1] + pontos[i - 1].metrosAte(pontos[i]) }
    val total get() = metros.last()
    val duracao get() = segundos.last()

    fun comNomes(nome: (Lugar, Double) -> String?): RotaPronta = RotaPronta(transporte, pontos, instrucoes.map { i ->
        // Uns metros depois da curva: em cima dela, a rua antiga e a nova se confundem.
        lugarEm(metros[i.ponto] + 15)?.let { (lugar, rumo) -> nome(lugar, rumo) }?.let { i.copy(rua = it) } ?: i
    }, segundos, subida)

    /** Lugar e direção depois de andar tantos metros. */
    fun lugarEm(andado: Double): Pair<Lugar, Double>? {
        if (andado !in 0.0..total) return null
        val fim = metros.indexOfFirst { it >= andado }.coerceAtLeast(1)
        val trecho = metros[fim] - metros[fim - 1]
        val rumo = pontos[fim - 1].rumoAte(pontos[fim])
        return pontos[fim - 1].aFrente(if (trecho == 0.0) 0.0 else andado - metros[fim - 1], rumo) to rumo
    }
}

/** Voltar pelo mesmo caminho: a trilha gravada vira rota, sem precisar de mapa nem de rua. */
fun Trilha.comoRota(aoContrario: Boolean = true): RotaPronta? {
    val pontos = partes.flatten().map { it.lugar }.let { if (aoContrario) it.reversed() else it }
    if (pontos.size < 2) return null
    var andado = 0.0
    val segundos = FloatArray(pontos.size) { i -> if (i > 0) andado += pontos[i - 1].metrosAte(pontos[i]); (andado / PASSO_A_PE).toFloat() }
    return RotaPronta(Transporte.PE, pontos, listOf(Instrucao(pontos.lastIndex, Manobra.CHEGADA)), segundos, 0)
}

/** 4 km por hora, em metros por segundo. */
private const val PASSO_A_PE = 1.11

/** ERRO: o próprio cálculo quebrou, por defeito ou arquivo estragado. */
enum class FalhaDeRota { FALTA_MAPA, LONGE_DE_CAMINHO, SEM_CAMINHO, MEMORIA, CANCELADA, ERRO }

/** [faltam]: arquivos de rota que a pasta não tem, como "W40_S15". */
class RotaImpossivel(val falha: FalhaDeRota, val faltam: List<String> = emptyList(), detalhe: String? = null) : Exception(detalhe)

/** Calcula rotas no aparelho, com o BRouter. [perfis] traz os arquivos .brf e o lookups.dat; [mapas], os .rd5. */
class Roteirista(private val perfis: File, private val mapas: File, private val memoria: Int = 128) {
    @Volatile private var atual: RoutingEngine? = null

    fun cancelar() { atual?.terminate() }

    /** Demora de menos de um segundo a dezenas deles, conforme a distância. [rumo]: para onde a pessoa já vai, para não mandar voltar. */
    @Synchronized
    fun calcular(de: Lugar, ate: Lugar, transporte: Transporte, rumo: Double? = null): RotaPronta = try {
        contar(de, ate, transporte, rumo)
    } catch (erro: RuntimeException) {
        // Quem procura um hospital precisa de um aviso na tela, e não de um app que fecha.
        throw RotaImpossivel(FalhaDeRota.ERRO, detalhe = erro.toString()).apply { initCause(erro) }
    }

    private fun contar(de: Lugar, ate: Lugar, transporte: Transporte, rumo: Double?): RotaPronta {
        val faltam = quadrosEntre(de, ate).filterNot { File(mapas, "$it.rd5").exists() }
        if (listOf(de, ate).map(::quadro).any { it in faltam }) throw RotaImpossivel(FalhaDeRota.FALTA_MAPA, faltam)
        val regras = RoutingContext().apply {
            localFunction = File(perfis, "${transporte.perfil}.brf").path
            memoryclass = memoria
            // 2: as manobras vêm com saída de rodovia separada de "mantenha-se".
            turnInstructionMode = 2
            if (rumo != null) { startDirection = rumo.roundToInt(); startDirectionValid = true }
        }
        val motor = RoutingEngine(null, null, mapas, mutableListOf(ponto(de, "de"), ponto(ate, "ate")), regras)
        motor.quite = true
        atual = motor
        try {
            motor.doRun(0)
        } finally {
            atual = null
        }
        val erro = motor.errorMessage
        // Erro interno sem mensagem deixa a rota vazia.
        if (erro != null || motor.foundTrack?.nodes.isNullOrEmpty()) throw RotaImpossivel(
            when {
                motor.isTerminated || erro.orEmpty().contains("terminated") || erro.orEmpty().contains("killed") -> FalhaDeRota.CANCELADA
                erro.orEmpty().contains("position not mapped") -> FalhaDeRota.LONGE_DE_CAMINHO
                erro.orEmpty().contains("datafile") -> FalhaDeRota.FALTA_MAPA
                erro.orEmpty().contains("memory", ignoreCase = true) -> FalhaDeRota.MEMORIA
                else -> FalhaDeRota.SEM_CAMINHO
            }, faltam, erro,
        )
        return ler(FormatJson(regras).format(motor.foundTrack), transporte)
    }

    private fun ponto(lugar: Lugar, nome: String) = OsmNodeNamed().apply {
        name = nome
        ilon = ((lugar.longitude + 180) * 1_000_000 + 0.5).toInt()
        ilat = ((lugar.latitude + 90) * 1_000_000 + 0.5).toInt()
    }

    companion object {
        /** Arquivo de rota que cobre o lugar: um quadrado de 5 graus com o nome do canto sudoeste. */
        fun quadro(lugar: Lugar): String {
            val o = floor(lugar.longitude / 5).toInt() * 5; val s = floor(lugar.latitude / 5).toInt() * 5
            return (if (o < 0) "W${-o}" else "E$o") + "_" + (if (s < 0) "S${-s}" else "N$s")
        }

        fun quadrosEntre(de: Lugar, ate: Lugar): List<String> {
            val passos = 200
            return (0..passos).map { quadro(Lugar(de.latitude + (ate.latitude - de.latitude) * it / passos, de.longitude + (ate.longitude - de.longitude) * it / passos)) }.distinct()
        }

        internal fun ler(json: String, transporte: Transporte): RotaPronta {
            val rota = Json.parseToJsonElement(json).jsonObject.getValue("features").jsonArray.first().jsonObject
            val dados = rota.getValue("properties").jsonObject
            val pontos = rota.getValue("geometry").jsonObject.getValue("coordinates").jsonArray.map { it.jsonArray.let { c -> Lugar(c[1].jsonPrimitive.double, c[0].jsonPrimitive.double) } }
            val tempos = dados["times"]?.jsonArray?.map { it.jsonPrimitive.content.toFloat() }.orEmpty()
            val instrucoes = dados["voicehints"]?.jsonArray.orEmpty().mapNotNull(::instrucao) + Instrucao(pontos.lastIndex, Manobra.CHEGADA)
            return RotaPronta(transporte, pontos, instrucoes, FloatArray(pontos.size) { tempos.getOrElse(it) { 0f } }, dados["filtered ascend"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0)
        }

        private fun instrucao(dica: JsonElement): Instrucao? {
            val (ponto, codigo, saida) = dica.jsonArray.take(3).map { it.jsonPrimitive.int }
            val manobra = when (codigo) {
                1 -> Manobra.SEGUIR
                2 -> Manobra.ESQUERDA
                3 -> Manobra.LEVE_ESQUERDA
                4 -> Manobra.FORTE_ESQUERDA
                5 -> Manobra.DIREITA
                6 -> Manobra.LEVE_DIREITA
                7 -> Manobra.FORTE_DIREITA
                8 -> Manobra.MANTER_ESQUERDA
                9 -> Manobra.MANTER_DIREITA
                10, 11, 15 -> Manobra.RETORNO
                13, 14 -> Manobra.ROTATORIA
                17 -> Manobra.SAIDA_ESQUERDA
                18 -> Manobra.SAIDA_DIREITA
                else -> return null
            }
            return Instrucao(ponto, manobra, kotlin.math.abs(saida))
        }
    }
}

/** "1 h 25 min", "8 min": de rota, sem segundos. */
fun duracaoLegivel(segundos: Float): String {
    val minutos = (segundos / 60).roundToInt().coerceAtLeast(1)
    return if (minutos < 60) "$minutos min" else String.format(Locale.ROOT, "%d h %02d min", minutos / 60, minutos % 60)
}
