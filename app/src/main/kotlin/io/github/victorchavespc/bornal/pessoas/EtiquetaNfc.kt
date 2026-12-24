package io.github.victorchavespc.bornal.pessoas

import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.util.Log
import io.github.victorchavespc.bornal.nucleo.Etiqueta
import java.io.IOException

/** Etiqueta NFC comum, com um texto que qualquer celular lê. */
object EtiquetaNfc {
    enum class Acao { GRAVAR, LER, LIMPAR }

    sealed interface Resultado {
        /** [texto]: o que ficou na etiqueta. */
        data class Gravada(val texto: String, val coubeTudo: Boolean) : Resultado
        data class Lida(val texto: String) : Resultado
        data object Limpa : Resultado
        data object Vazia : Resultado
        data object Protegida : Resultado
        data object Pequena : Resultado
        data object NaoServe : Resultado
        data object Afastou : Resultado
    }

    /** [partes]: linhas na ordem de importância. Bloqueia enquanto a etiqueta está encostada. */
    fun tratar(etiqueta: Tag, acao: Acao, partes: List<String>): Resultado = try {
        when (acao) {
            Acao.LER -> ler(etiqueta)
            Acao.LIMPAR -> escrever(etiqueta) { NdefMessage(NdefRecord(NdefRecord.TNF_EMPTY, null, null, null)) } ?: Resultado.Limpa
            Acao.GRAVAR -> {
                var texto = ""
                escrever(etiqueta) { cabe -> texto = Etiqueta.montar(partes, cabe - SOBRA); if (texto.isEmpty()) null else NdefMessage(NdefRecord.createTextRecord(IDIOMA, texto)) }
                    ?: Resultado.Gravada(texto, texto == Etiqueta.montar(partes, Int.MAX_VALUE))
            }
        }
    } catch (erro: IOException) {
        Log.i(MARCA, "Etiqueta afastada: ${erro.message}"); Resultado.Afastou
    } catch (erro: FormatException) {
        Log.i(MARCA, "Etiqueta recusada", erro); Resultado.NaoServe
    } catch (erro: SecurityException) {
        // Encostou outra etiqueta no meio do caminho.
        Log.i(MARCA, "Etiqueta trocada: ${erro.message}"); Resultado.Afastou
    }

    private fun ler(etiqueta: Tag): Resultado {
        val ndef = Ndef.get(etiqueta) ?: return if (NdefFormatable.get(etiqueta) != null) Resultado.Vazia else Resultado.NaoServe
        val mensagem = ndef.use { it.connect(); it.ndefMessage } ?: return Resultado.Vazia
        val texto = mensagem.records.mapNotNull(::textoDe).joinToString("\n")
        return if (texto.isBlank()) Resultado.Vazia else Resultado.Lida(texto)
    }

    /** Nulo quando deu certo. [montar] recebe quantos bytes cabem e devolve nulo se nada couber. */
    private fun escrever(etiqueta: Tag, montar: (cabe: Int) -> NdefMessage?): Resultado? {
        val ndef = Ndef.get(etiqueta)
        if (ndef != null) return ndef.use {
            it.connect()
            if (!it.isWritable) return Resultado.Protegida
            val mensagem = montar(it.maxSize) ?: return Resultado.Pequena
            if (mensagem.byteArrayLength > it.maxSize) return Resultado.Pequena
            it.writeNdefMessage(mensagem)
            // Só vale o que a etiqueta devolve.
            if (it.ndefMessage == mensagem) null else Resultado.Afastou
        }
        val virgem = NdefFormatable.get(etiqueta) ?: return Resultado.NaoServe
        return virgem.use {
            it.connect()
            // A etiqueta virgem não diz o tamanho: vale o da menor à venda.
            it.format(montar(MENOR_ETIQUETA) ?: return Resultado.Pequena)
            null
        }
    }

    internal fun textoDe(registro: NdefRecord): String? {
        if (registro.tnf != NdefRecord.TNF_WELL_KNOWN || !registro.type.contentEquals(NdefRecord.RTD_TEXT) || registro.payload.isEmpty()) return registro.toUri()?.toString()
        val estado = registro.payload[0].toInt()
        val idioma = estado and 0x3F
        if (registro.payload.size < 1 + idioma) return null
        return String(registro.payload, 1 + idioma, registro.payload.size - 1 - idioma, if (estado and 0x80 == 0) Charsets.UTF_8 else Charsets.UTF_16)
    }

    private const val MARCA = "BornalNfc"
    private const val IDIOMA = "pt"

    /** Cabeçalho do registro de texto. */
    private const val SOBRA = 10
    private const val MENOR_ETIQUETA = 137
}
