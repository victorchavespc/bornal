package io.github.victorchavespc.bornal.nucleo

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * As cartas que este celular carrega, dele e dos outros, até chegarem a quem precisa ou o prazo acabar.
 *
 * O prazo conta pela idade que a carta traz, somada de celular em celular, e não pela data: relógio errado não perde nem eterniza carta.
 * [relogio] só anda para a frente, em milissegundos; na prática, o tempo desde que o aparelho ligou.
 */
class Malote(private val relogio: () -> Long) {
    /** [entregue]: já passou deste celular para outro. */
    class Item internal constructor(val envelope: Envelope, val minha: Boolean, internal val idade: Long, internal val chegou: Long, entregue: Boolean) {
        var entregue = entregue
            internal set
    }

    private val itens = LinkedHashMap<String, Item>()

    private class Visto(val quando: Long, val vence: Long)

    /** Números já vistos: sem isto, a carta apagada ou vencida voltaria no encontro seguinte. */
    private val vistos = LinkedHashMap<String, Visto>()
    private var peso = 0L

    private fun Item.idadeAgora() = idade + (relogio() - chegou).coerceAtLeast(0)

    /** Falso se já passou por aqui, se venceu ou se não há lugar. */
    @Synchronized fun guardar(envelope: Envelope, idade: Long = 0, minha: Boolean = false): Boolean {
        faxina()
        if (envelope.id in vistos || idade < 0 || idade >= envelope.vida) return false
        recusar(envelope, idade)
        itens[envelope.id] = Item(envelope, minha, idade, relogio(), false)
        peso += envelope.bytes.size
        while (itens.size > MAIS_ITENS || peso > MAIOR_PESO) tirar(sobra() ?: break)
        return envelope.id in itens
    }

    /** Fica conhecida sem ser carregada: o vizinho não a oferece de novo. */
    @Synchronized fun recusar(envelope: Envelope, idade: Long) { vistos.putIfAbsent(envelope.id, Visto(relogio(), relogio() - idade + envelope.vida)) }

    /** Quem mais ocupa cede primeiro, e cede a carta mais antiga. As próprias nunca cedem. */
    private fun sobra(): Item? = itens.values.filterNot { it.minha }.groupBy { it.envelope.autor?.id.orEmpty() }.values.maxByOrNull { it.size }?.maxByOrNull { it.idadeAgora() }

    private fun tirar(item: Item) {
        if (itens.remove(item.envelope.id) != null) peso -= item.envelope.bytes.size
    }

    private fun faxina() {
        itens.values.filter { it.idadeAgora() >= it.envelope.vida }.forEach(::tirar)
        val limite = relogio() - LEMBRAR
        vistos.entries.removeIf { it.value.quando < limite && it.key !in itens }
        val excesso = vistos.size - MAIS_VISTOS
        if (excesso > 0) vistos.keys.filter { it !in itens }.take(excesso).forEach(vistos::remove)
    }

    /** Da mais nova para a mais velha: num encontro curto, passa primeiro o que é recente. */
    @Synchronized fun todos(): List<Item> { faxina(); return itens.values.sortedBy { it.idadeAgora() } }

    @Synchronized fun idade(item: Item): Long = item.idadeAgora()

    @Synchronized fun tem(id: String): Boolean { faxina(); return id in itens }

    @Synchronized fun conhece(id: String) = id in vistos

    /** Tudo o que não precisa vir de fora: o que carrega e o que já recusou ou apagou e ainda corre por aí. */
    @Synchronized fun conhecidos(): Set<String> {
        faxina()
        val agora = relogio()
        return vistos.entries.filter { it.value.vence > agora }.takeLast(MAIS_CONHECIDOS).mapTo(LinkedHashSet()) { it.key }
    }

    /** Some daqui e não volta. Não alcança quem já recebeu. */
    @Synchronized fun apagar(id: String) { itens[id]?.let(::tirar) }

    @Synchronized fun apagarSe(condicao: (Item) -> Boolean) = itens.values.filter(condicao).forEach(::tirar)

    @Synchronized internal fun marcarEntregues(ids: Collection<String>) = ids.forEach { itens[it]?.entregue = true }

    /** Igual em dois celulares que conhecem as mesmas cartas: aí não há o que trocar. */
    fun resumo(): Long {
        // Soma sem ordem: cada número já é um resumo bem espalhado.
        return conhecidos().fold(0L) { soma, id -> soma + id.take(16).toULong(16).toLong() }
    }

    /** [agora]: a hora do relógio de parede, para contar o tempo que o app passar fechado. */
    @Synchronized fun paraBytes(agora: Long): ByteArray {
        faxina()
        val saida = ByteArrayOutputStream()
        DataOutputStream(saida).run {
            writeByte(FORMATO); writeLong(agora)
            writeInt(itens.size)
            itens.values.forEach { writeBoolean(it.minha); writeBoolean(it.entregue); writeLong(it.idadeAgora()); writeShort(it.envelope.bytes.size); write(it.envelope.bytes) }
            writeInt(vistos.size)
            vistos.forEach { (id, visto) -> writeUTF(id); writeLong(relogio() - visto.quando); writeLong(visto.vence - relogio()) }
        }
        return saida.toByteArray()
    }

    /** Lança [IOException] se os bytes estiverem estragados. */
    @Synchronized fun ler(bytes: ByteArray, agora: Long) {
        DataInputStream(ByteArrayInputStream(bytes)).run {
            if (readByte().toInt() != FORMATO) throw IOException("Formato desconhecido")
            // Relógio atrasado: conta como se nada tivesse passado.
            val fechado = (agora - readLong()).coerceAtLeast(0)
            repeat(readInt()) {
                val minha = readBoolean(); val entregue = readBoolean(); val idade = readLong() + fechado
                val envelope = Envelope.ler(ByteArray(readUnsignedShort()).also(::readFully)) ?: return@repeat
                if (idade < envelope.vida && envelope.id !in itens) { itens[envelope.id] = Item(envelope, minha, idade, relogio(), entregue); peso += envelope.bytes.size }
            }
            repeat(readInt()) { val id = readUTF(); val ha = readLong(); val falta = readLong(); vistos.putIfAbsent(id, Visto(relogio() - ha - fechado, relogio() + falta - fechado)) }
        }
        faxina()
    }

    companion object {
        const val MAIS_ITENS = 2_000
        const val MAIOR_PESO = 2_500_000L
        const val MAIS_CONHECIDOS = 4_000
        private const val MAIS_VISTOS = 20_000
        private const val LEMBRAR = 6 * 24 * Envelope.HORA
        private const val FORMATO = 1
    }
}
