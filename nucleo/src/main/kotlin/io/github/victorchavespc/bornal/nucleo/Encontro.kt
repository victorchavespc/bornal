package io.github.victorchavespc.bornal.nucleo

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Dois celulares igualam os malotes, por Wi-Fi ou Bluetooth: cada um diz o que tem e manda o que falta ao outro.
 * Falam um de cada vez, para nunca ficarem os dois esperando.
 *
 * [aceitar] recusa cartas de quem a pessoa bloqueou. [aoReceber] é chamado a cada carta nova, já guardada.
 */
class Encontro(private val malote: Malote, private val numero: Int, private val aceitar: (Envelope) -> Boolean = { true }, private val aoReceber: (Envelope, idade: Long) -> Unit = { _, _ -> }) {
    /** [outro]: número do aparelho com quem se falou. */
    data class Resultado(val outro: Int, val recebidas: Int, val enviadas: Int)

    /** Lança [IOException] se a conexão cair ou se o outro lado não falar a mesma língua. O que já chegou fica. */
    fun conversar(entrada: InputStream, saida: OutputStream, chamei: Boolean): Resultado {
        val ouvir = DataInputStream(BufferedInputStream(entrada, 1 shl 13))
        val falar = DataOutputStream(BufferedOutputStream(saida, 1 shl 13))
        val meuResumo = malote.resumo()
        if (chamei) saudar(falar, meuResumo)
        val (outro, resumoDele) = ouvirSaudacao(ouvir)
        if (outro == numero) throw IOException("É este mesmo aparelho")
        if (!chamei) saudar(falar, meuResumo)
        if (resumoDele == meuResumo) return Resultado(outro, 0, 0)
        val meus = malote.todos()
        if (chamei) listar(falar, malote.conhecidos())
        val dele = ouvirLista(ouvir)
        if (!chamei) listar(falar, malote.conhecidos())
        val vao = meus.filter { it.envelope.id !in dele }
        return if (chamei) {
            enviar(falar, vao)
            val recebidas = receber(ouvir, dele)
            // A resposta só vem depois de o outro ler tudo: serve de recibo.
            malote.marcarEntregues(vao.map { it.envelope.id })
            falar.writeByte(FIM); falar.flush()
            Resultado(outro, recebidas, vao.size)
        } else {
            val recebidas = receber(ouvir, dele)
            enviar(falar, vao)
            if (ouvir.readByte().toInt() != FIM) throw IOException("Despedida desconhecida")
            malote.marcarEntregues(vao.map { it.envelope.id })
            Resultado(outro, recebidas, vao.size)
        }
    }

    private fun saudar(falar: DataOutputStream, resumo: Long) {
        falar.write(MARCA); falar.writeInt(numero); falar.writeLong(resumo); falar.flush()
    }

    private fun ouvirSaudacao(ouvir: DataInputStream): Pair<Int, Long> {
        if (!ByteArray(MARCA.size).also(ouvir::readFully).contentEquals(MARCA)) throw IOException("Não é outro Bornal")
        return ouvir.readInt() to ouvir.readLong()
    }

    private fun listar(falar: DataOutputStream, ids: Set<String>) {
        falar.writeShort(ids.size)
        ids.forEach { falar.write(it.deHexa()) }
        falar.flush()
    }

    private fun ouvirLista(ouvir: DataInputStream): Set<String> {
        val quantos = ouvir.readUnsignedShort()
        if (quantos > MAIS_NA_LISTA) throw IOException("Lista grande demais")
        val um = ByteArray(Envelope.TAMANHO_ID)
        return HashSet<String>(quantos * 2).apply { repeat(quantos) { ouvir.readFully(um); add(um.paraHex()) } }
    }

    private fun enviar(falar: DataOutputStream, vao: List<Malote.Item>) {
        for (item in vao) {
            falar.writeShort(item.envelope.bytes.size)
            falar.writeInt((malote.idade(item) / 1_000).toInt())
            falar.write(item.envelope.bytes)
        }
        falar.writeShort(0); falar.flush()
    }

    private fun receber(ouvir: DataInputStream, prometidos: Set<String>): Int {
        var novas = 0
        var quantas = 0
        while (true) {
            val tamanho = ouvir.readUnsignedShort()
            if (tamanho == 0) return novas
            if (tamanho > Envelope.MAIOR || ++quantas > prometidos.size) throw IOException("Mais do que o prometido")
            val idade = ouvir.readInt() * 1_000L
            val envelope = Envelope.ler(ByteArray(tamanho).also(ouvir::readFully)) ?: continue
            if (envelope.id !in prometidos || malote.conhece(envelope.id) || idade < 0) continue
            if (!aceitar(envelope)) { malote.recusar(envelope, idade); continue }
            if (malote.guardar(envelope, idade)) { novas++; aoReceber(envelope, idade) }
        }
    }

    private companion object {
        val MARCA = "BORNAL-CONVERSA-1".toByteArray()
        const val FIM = 1
        const val MAIS_NA_LISTA = Malote.MAIS_CONHECIDOS
    }
}

internal fun String.deHexa(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
