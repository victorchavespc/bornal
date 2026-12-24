package io.github.victorchavespc.bornal.ia

import io.github.victorchavespc.bornal.nucleo.Passagem
import io.github.victorchavespc.bornal.nucleo.PedidoDaIa
import io.github.victorchavespc.bornal.nucleo.Procedencia
import java.io.IOException

/** Quanto a IA demora neste celular: segundos até a primeira palavra e palavras por segundo depois dela. */
data class Medida(val primeira: Double, val porSegundo: Double)

/** Mede com um pedido do tamanho dos de verdade, sempre o mesmo, para comparar um celular ou um modelo com outro. */
suspend fun Ia.medir(relogio: () -> Long = System::nanoTime): Medida {
    val trecho = "Guarde 2 litros de água por pessoa por dia para beber. Guarde mais 2 litros por pessoa por dia para cozinhar e para a higiene. Use garrafas limpas, com tampa, longe do sol. Troque a água a cada 6 meses. "
    val trechos = List(TRECHOS) { Passagem(Procedencia.DeGuia("medida", it), "Água guardada, parte ${it + 1}", trecho.repeat(REPETICOES)) }
    val inicio = relogio()
    var primeira = 0L
    val texto = StringBuilder()
    responder(Tarefa(PedidoDaIa.REGRAS, PedidoDaIa.montar("Como guardar água em casa? Responda em 8 linhas.", trechos), limite = LIMITE)).collect { pedaco ->
        if (primeira == 0L && pedaco.isNotBlank()) primeira = relogio()
        texto.append(pedaco)
    }
    val fim = relogio()
    val palavras = texto.split(Regex("\\s+")).count(String::isNotBlank)
    if (primeira == 0L || palavras < 2) throw IOException("A IA não escreveu nada")
    return Medida((primeira - inicio) / 1e9, (palavras - 1) / ((fim - primeira).coerceAtLeast(1) / 1e9))
}

private const val TRECHOS = 4
private const val REPETICOES = 7
private const val LIMITE = 160
