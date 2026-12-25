package io.github.victorchavespc.bornal.nucleo

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Quando oferecer o Modo Pane. Tempos em milissegundos. */
object Pane {
    private const val HORA = 3_600_000L

    /** Tempo sem internet de verdade até o app oferecer o modo de economia. */
    const val ESPERA = 3 * HORA

    /** Falta maior que esta é relógio errado ou app parado por meses: não prova pane nenhuma. */
    private const val EXAGERO = 60 * 24 * HORA

    /**
     * Instante em que a internet foi vista faltando pela primeira vez, sem ter voltado depois; zero se ela não falta. [antes] é a resposta da conferência anterior.
     * Conta da primeira falta vista, e não da última internet vista: um celular que dormiu a noite inteira acorda alguns segundos sem rede.
     * Com o modo avião ligado, a falta é escolha da pessoa.
     */
    fun semInternetDesde(antes: Long, temInternet: Boolean, modoAviao: Boolean, agora: Long): Long = when {
        temInternet || modoAviao -> 0
        antes > 0 && agora - antes in 0..EXAGERO -> antes
        else -> agora
    }

    fun oferecer(semInternetDesde: Long, agora: Long): Boolean = semInternetDesde > 0 && agora - semInternetDesde >= ESPERA
}

/** Um passo do Modo Pane: o texto é, palavra por palavra, o de um passo do [guia], que traz a fonte. */
data class PassoDaPane(val guia: String, val texto: String) {
    /** Marca que a tela guarda quando o passo é feito. */
    val id: String get() = "$guia:${texto.hashCode()}"
}

data class EtapaDaPane(val hora: Int, val titulo: String, val passos: List<PassoDaPane>)

/** As primeiras 72 horas, em etapas com lembrete. */
object RoteiroDaPane {
    private val ETAPA = Regex("""^(\d+) \| (.+)$""")
    private val PASSO = Regex("""^- [a-z-]+/([a-z0-9-]+) \| (.+)$""")

    fun ler(texto: String): List<EtapaDaPane> {
        val etapas = mutableListOf<EtapaDaPane>()
        texto.lines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { linha ->
            val etapa = ETAPA.matchEntire(linha)
            val passo = PASSO.matchEntire(linha)
            when {
                etapa != null -> etapas += EtapaDaPane(etapa.groupValues[1].toInt(), etapa.groupValues[2], emptyList())
                passo != null && etapas.isNotEmpty() -> etapas[etapas.lastIndex] = etapas.last().let { it.copy(passos = it.passos + PassoDaPane(passo.groupValues[1], passo.groupValues[2])) }
                else -> throw IllegalArgumentException("Linha do roteiro que não se entende: $linha")
            }
        }
        require(etapas.isNotEmpty() && etapas.all { it.passos.isNotEmpty() } && etapas.zipWithNext().all { (a, b) -> a.hora < b.hora }) { "Roteiro malformado" }
        return etapas
    }

    /** A etapa em que se está, pelo tempo desde que o modo foi ligado. */
    fun atual(etapas: List<EtapaDaPane>, desde: Long, agora: Long): Int {
        val horas = (agora - desde).coerceAtLeast(0) / 3_600_000
        return etapas.indexOfLast { it.hora <= horas }.coerceAtLeast(0)
    }

    /**
     * Hora do lembrete de cada etapa que ainda não começou. Nenhum toca entre 22 h e 6 h: dormir também é sobreviver, e o lembrete espera a manhã.
     * Dois que caírem na mesma manhã viram um só, o da etapa mais adiantada, porque a tela mostra todas.
     */
    fun lembretes(etapas: List<EtapaDaPane>, desde: Long, agora: Long, fuso: ZoneId): Map<Int, Long> = etapas.indices
        .filter { etapas[it].hora > 0 }
        .map { it to deDia(Instant.ofEpochMilli(desde).plus(Duration.ofHours(etapas[it].hora.toLong())), fuso).toEpochMilli() }
        .filter { (_, quando) -> quando > agora }
        .groupBy { it.second }.values.associate { it.last() }

    private fun deDia(quando: Instant, fuso: ZoneId): Instant {
        val local = quando.atZone(fuso)
        return when {
            local.toLocalTime() >= DORMIR -> local.toLocalDate().plusDays(1).atTime(ACORDAR).atZone(fuso).toInstant()
            local.toLocalTime() < ACORDAR -> local.toLocalDate().atTime(ACORDAR).atZone(fuso).toInstant()
            else -> quando
        }
    }

    private val DORMIR = LocalTime.of(22, 0)
    private val ACORDAR = LocalTime.of(6, 0)
}

/** Quanto a bateria ainda dura, pelo que ela gastou de verdade desde que saiu da tomada. */
object Energia {
    /** [carga] na unidade que o aparelho der (microampère-hora ou porcentagem): só a proporção importa. */
    data class Medida(val instante: Long, val carga: Double, val carregando: Boolean)

    private const val HORA = 3_600_000.0

    /** Menos que isto é cedo demais para uma conta honesta. */
    const val MINIMO = 30 * 60_000L

    /** O gasto muda com o uso: valem as últimas horas, não o dia inteiro. */
    private const val JANELA = 6 * 3_600_000L
    private const val MAXIMO_DE_HORAS = 30 * 24.0

    /** Horas até acabar, ou nulo se estiver carregando ou ainda não der para saber. */
    fun horasQueRestam(medidas: List<Medida>): Double? {
        val ultima = medidas.lastOrNull()?.takeIf { !it.carregando } ?: return null
        val desdeATomada = medidas.takeLastWhile { !it.carregando }
        // Carga que sobe sem tomada é o medidor se corrigindo: a conta recomeça dali.
        var inicio = 0
        desdeATomada.zipWithNext().forEachIndexed { i, (a, b) -> if (b.carga > a.carga || b.instante < a.instante) inicio = i + 1 }
        val uteis = desdeATomada.drop(inicio).filter { ultima.instante - it.instante <= JANELA }
        val primeira = uteis.firstOrNull() ?: return null
        val tempo = ultima.instante - primeira.instante
        val gasto = primeira.carga - ultima.carga
        if (tempo < MINIMO || gasto <= 0 || ultima.carga <= 0) return null
        return (ultima.carga / (gasto / (tempo / HORA))).coerceAtMost(MAXIMO_DE_HORAS)
    }

    /** Junta a medida nova e joga fora o que não serve mais. */
    fun juntar(medidas: List<Medida>, nova: Medida): List<Medida> =
        if (nova.carregando) listOf(nova) else (medidas.filter { nova.instante - it.instante in 0..2 * JANELA } + nova).takeLast(100)

    fun escrever(medidas: List<Medida>) = medidas.joinToString(";") { "${it.instante},${it.carga},${if (it.carregando) 1 else 0}" }
    fun ler(texto: String): List<Medida> = texto.split(";").mapNotNull { uma ->
        val partes = uma.split(",").takeIf { it.size == 3 } ?: return@mapNotNull null
        Medida(partes[0].toLongOrNull() ?: return@mapNotNull null, partes[1].toDoubleOrNull() ?: return@mapNotNull null, partes[2] == "1")
    }
}
