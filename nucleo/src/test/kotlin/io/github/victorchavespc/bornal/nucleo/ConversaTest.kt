package io.github.victorchavespc.bornal.nucleo

import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversaTest {
    private val ana = Identidade.nova()
    private val bia = Identidade.nova()
    private val caio = Identidade.nova()
    private fun texto(t: String) = Carta(Especie.TEXTO, 1_000, "Ana", t)

    @Test fun identidadeVoltaDoSegredo() {
        val volta = Identidade.ler(ana.segredo)
        assertEquals(ana.cartao, volta.cartao)
        assertEquals("oi", Envelope.particular(bia, ana.cartao, texto("oi")).para(volta)?.carta?.texto)
        assertNotEquals(ana.cartao.id, bia.cartao.id)
        assertTrue(ana.cartao.codigo, Regex("\\d{4}( \\d{4}){3}").matches(ana.cartao.codigo))
        assertThrows(Exception::class.java) { Identidade.ler(ana.segredo.dropLast(8)) }
    }

    @Test fun contatoPeloCodigo() {
        val (cartao, nome) = Cartao.lerQr(ana.cartao.paraQr("Ana: a do 3º andar"))!!
        assertEquals(ana.cartao, cartao)
        assertEquals("Ana: a do 3º andar", nome)
        assertEquals(ana.cartao, Cartao.lerQr("  ${ana.cartao.paraQr("")}\n")?.first)
        for (ruim in listOf("", "BORNAL1:", "BORNAL1:abc:Ana", "https://exemplo.com", ana.cartao.paraTexto(), "BORNAL1:" + "A".repeat(4_000))) assertNull(ruim, Cartao.lerQr(ruim))
    }

    @Test fun salaAbertaTemAutorConferido() {
        val envelope = Envelope.paraTodos(ana, texto("Tem água no posto"))
        val lido = Envelope.ler(envelope.bytes)!!
        assertEquals(envelope.id, lido.id)
        assertEquals(ana.cartao, lido.naSala()!!.de)
        assertEquals("Tem água no posto", lido.naSala()!!.carta.texto)
        assertNull("aberta não é particular", lido.para(bia))
        // Trocar qualquer byte derruba a assinatura. Mudar o tipo para particular só faz uma carta que ninguém abre.
        for (onde in envelope.bytes.indices) {
            val mexido = Envelope.ler(envelope.bytes.copyOf().also { it[onde] = (it[onde] + 1).toByte() })
            if (onde != 1) assertNull("byte $onde", mexido)
            assertNull("byte $onde", mexido?.naSala())
            for (alguem in listOf(ana, bia, caio)) assertNull("byte $onde", mexido?.para(alguem))
        }
    }

    @Test fun particularSoAbreParaQuemEDono() {
        val envelope = Envelope.particular(ana, bia.cartao, texto("Chego às 18h"))
        val levado = Envelope.ler(envelope.bytes)!!
        assertNull("quem carrega não lê", levado.para(caio))
        assertNull("nem quem mandou", levado.para(ana))
        assertNull("nem se sabe de quem é", levado.autor)
        assertNull(levado.naSala())
        val recebida = levado.para(bia)!!
        assertEquals(ana.cartao, recebida.de)
        assertEquals("Chego às 18h", recebida.carta.texto)
        for (onde in 1 until envelope.bytes.size) {
            val mexido = Envelope.ler(envelope.bytes.copyOf().also { it[onde] = (it[onde] + 1).toByte() })
            assertNull("byte $onde", mexido?.para(bia))
        }
        assertFalse("o texto não passa à vista", String(envelope.bytes, Charsets.ISO_8859_1).contains("Chego"))
        assertFalse("nem as chaves de quem mandou", envelope.bytes.paraHex().contains(ana.cartao.chaves.copyOf(16).paraHex()))
    }

    @Test fun tamanhoNaoContaOQueFoiDito() {
        assertEquals(Envelope.particular(ana, bia.cartao, texto("sim")).bytes.size, Envelope.particular(ana, bia.cartao, texto("não posso agora")).bytes.size)
    }

    @Test fun cartaChegaLimpaECabeSempre() {
        val suja = Carta(Especie.TEXTO, 1, "A\nna\u202E", "x".repeat(900), Ponto(200.0, 0.0, null, 1), List(200) { "ab" })
        val limpa = Envelope.particular(ana, bia.cartao, suja).para(bia)!!.carta
        assertEquals("Ana", limpa.nome)
        assertEquals(Carta.MAIOR_TEXTO, limpa.texto.length)
        assertNull(limpa.ponto)
        assertEquals(Carta.MAIS_RECIBOS, limpa.chegaram.size)
        for (letra in listOf("\"", "\n", "語", "😀")) {
            val cheia = Carta(Especie.TEXTO, 1, letra.repeat(40), "a" + letra.repeat(500) + "a", Ponto(-12.345678, -40.123456, 9_999, Long.MAX_VALUE), List(Carta.MAIS_RECIBOS) { "0".repeat(20) })
            assertNotNull(letra, Envelope.ler(Envelope.particular(ana, bia.cartao, cheia).bytes))
            assertNotNull(letra, Envelope.ler(Envelope.paraTodos(ana, cheia).bytes))
        }
    }

    private class Tempo(var agora: Long = 5_000) { fun andar(horas: Double) { agora += (horas * Envelope.HORA).toLong() } }

    @Test fun prazoContaAIdadeSomada() {
        val tempo = Tempo()
        val malote = Malote { tempo.agora }
        val carta = Envelope.paraTodos(ana, texto("um"))
        assertTrue(malote.guardar(carta, idade = 71 * Envelope.HORA))
        assertFalse("repetida", malote.guardar(carta))
        tempo.andar(0.5)
        assertTrue(malote.tem(carta.id))
        tempo.andar(0.6)
        assertFalse("passou de 3 dias", malote.tem(carta.id))
        assertFalse("não volta do vizinho com idade menor", malote.guardar(carta, idade = 70 * Envelope.HORA))
        assertFalse(malote.guardar(Envelope.paraTodos(ana, texto("dois"), horas = 2), idade = 2 * Envelope.HORA))
        assertFalse("idade negativa", malote.guardar(Envelope.paraTodos(ana, texto("três")), idade = -1))
    }

    @Test fun maloteGuardadoContinuaContando() {
        val tempo = Tempo()
        val malote = Malote { tempo.agora }
        val curta = Envelope.paraTodos(ana, texto("curta"), horas = 3)
        val longa = Envelope.particular(ana, bia.cartao, texto("longa"))
        val apagada = Envelope.paraTodos(bia, texto("apagada"))
        listOf(curta, longa, apagada).forEach { malote.guardar(it, minha = it === longa) }
        malote.apagar(apagada.id)
        val bytes = malote.paraBytes(agora = 1_000_000)
        val outroRelogio = Tempo(50)
        val volta = Malote { outroRelogio.agora }.apply { ler(bytes, agora = 1_000_000 + 4 * Envelope.HORA) }
        assertEquals(listOf(longa.id), volta.todos().map { it.envelope.id })
        assertTrue(volta.todos().single().minha)
        assertFalse("apagada não volta", volta.guardar(apagada))
        // Relógio de parede que voltou no tempo não envelhece nem rejuvenesce nada.
        assertEquals(2, Malote { outroRelogio.agora }.apply { ler(bytes, agora = 0) }.todos().size)
        assertThrows(IOException::class.java) { Malote { 0 }.ler(bytes.copyOf(60), 0) }
    }

    @Test fun quemEncheOMaloteCedePrimeiro() {
        val malote = Malote { 0 }
        val minha = Envelope.paraTodos(ana, texto("minha"))
        val daBia = Envelope.paraTodos(bia, texto("da Bia"))
        malote.guardar(minha, minha = true, idade = 100); malote.guardar(daBia, idade = 100)
        repeat(Malote.MAIS_ITENS + 30) { malote.guardar(Envelope.paraTodos(caio, texto("$it")), idade = 1) }
        assertEquals(Malote.MAIS_ITENS, malote.todos().size)
        assertTrue(malote.tem(minha.id)); assertTrue(malote.tem(daBia.id))
    }

    /** Dois malotes ligados por uma conexão de verdade. */
    private fun encontrar(a: Encontro, b: Encontro): Pair<Encontro.Resultado, Encontro.Resultado> {
        val fim = CompletableFuture<Encontro.Resultado>()
        val porta = PortaDeConversa({ it.isLoopbackAddress }) { tomada -> runCatching { b.conversar(tomada.getInputStream(), tomada.getOutputStream(), false) }.fold(fim::complete, fim::completeExceptionally) }
        val numero = porta.ligar(18_091..18_099)
        try {
            val meu = Socket(InetAddress.getLoopbackAddress(), numero).use { it.soTimeout = 10_000; a.conversar(it.getInputStream(), it.getOutputStream(), true) }
            return meu to fim.get(10, TimeUnit.SECONDS)
        } finally {
            porta.desligar()
        }
    }

    @Test fun cartaPassaDeCelularEmCelular() {
        val tempo = Tempo()
        val (deAna, deCaio, deBia) = List(3) { Malote { tempo.agora } }
        val particular = Envelope.particular(ana, bia.cartao, texto("Estou na escola"))
        val aviso = Envelope.paraTodos(ana, texto("Ponte caiu"))
        deAna.guardar(particular, minha = true); deAna.guardar(aviso, minha = true)
        val doCaio = Envelope.paraTodos(caio, texto("Tenho rádio"))
        deCaio.guardar(doCaio, minha = true)
        val (daAna, doOutro) = encontrar(Encontro(deAna, 1), Encontro(deCaio, 2))
        assertEquals(Encontro.Resultado(2, recebidas = 1, enviadas = 2), daAna)
        assertEquals(Encontro.Resultado(1, recebidas = 2, enviadas = 1), doOutro)
        assertTrue(deAna.todos().filter { it.minha }.all { it.entregue })
        assertEquals(deAna.resumo(), deCaio.resumo())
        // Ana vai embora. Horas depois, Caio encontra Bia.
        tempo.andar(20.0)
        val lidas = mutableListOf<String>()
        val (_, daBia) = encontrar(Encontro(deCaio, 2), Encontro(deBia, 3) { carta, _ -> carta.para(bia)?.let { lidas += it.carta.texto } })
        assertEquals(3, daBia.recebidas)
        assertEquals(listOf("Estou na escola"), lidas)
        assertEquals("a idade segue junto", 20 * Envelope.HORA, deBia.idade(deBia.todos().first { it.envelope.id == particular.id }))
        // Sem novidade, ninguém manda lista nenhuma.
        assertEquals(Encontro.Resultado(3, 0, 0), encontrar(Encontro(deCaio, 2), Encontro(deBia, 3)).first)
    }

    @Test fun muitasCartasNosDoisSentidosNaoTravam() {
        val a = Malote { 0 }; val b = Malote { 0 }
        repeat(600) { a.guardar(Envelope.paraTodos(ana, texto("a$it " + "x".repeat(400)))); b.guardar(Envelope.paraTodos(bia, texto("b$it " + "y".repeat(400)))) }
        val (um, dois) = encontrar(Encontro(a, 1), Encontro(b, 2))
        assertEquals(600, um.recebidas); assertEquals(600, dois.recebidas)
        assertEquals(1_200, a.todos().size); assertEquals(a.resumo(), b.resumo())
    }

    @Test fun bloqueadoNaoEntra() {
        val a = Malote { 0 }; val b = Malote { 0 }
        a.guardar(Envelope.paraTodos(ana, texto("de Ana"))); a.guardar(Envelope.paraTodos(caio, texto("de Caio")))
        encontrar(Encontro(a, 1), Encontro(b, 2, aceitar = { it.autor != caio.cartao }))
        assertEquals(listOf("de Ana"), b.todos().mapNotNull { it.envelope.naSala()?.carta?.texto })
        // Recusada ou apagada, a carta não é oferecida de novo a cada encontro.
        assertEquals(a.resumo(), b.resumo())
        b.todos().forEach { b.apagar(it.envelope.id) }
        assertEquals(Encontro.Resultado(1, 0, 0), encontrar(Encontro(b, 2), Encontro(a, 1)).first)
        val depois = Malote { 0 }.apply { ler(b.paraBytes(0), 0) }
        assertEquals(a.resumo(), depois.resumo())
    }

    @Test fun quemFalaErradoNaoDerrubaNemEntra() {
        val mao = Malote { 0 }
        fun tentar(oQue: DataOutputStream.() -> Unit) {
            val porta = PortaDeConversa({ true }) { t -> Encontro(mao, 2).conversar(t.getInputStream(), t.getOutputStream(), false) }
            val numero = porta.ligar(18_101..18_109)
            try {
                Socket(InetAddress.getLoopbackAddress(), numero).use { t ->
                    t.soTimeout = 5_000
                    runCatching { DataOutputStream(t.getOutputStream()).run { oQue(); flush() }; t.shutdownOutput(); t.getInputStream().readBytes() }
                }
            } finally {
                porta.desligar()
            }
            assertEquals(0, mao.todos().size)
        }
        val ola = "BORNAL-CONVERSA-1".toByteArray()
        val falsa = Envelope.paraTodos(ana, texto("falsa")).bytes.also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        val boa = Envelope.paraTodos(ana, texto("não prometida"))
        tentar { writeBytes("GET / HTTP/1.1\r\n\r\n") }
        tentar { write(ola); writeInt(1); writeLong(9); writeShort(65_535) }
        tentar { write(ola); writeInt(1); writeLong(9); writeShort(1); write(ByteArray(10)); writeShort(60_000); writeInt(0) }
        tentar { write(ola); writeInt(1); writeLong(9); writeShort(1); write(sha256(falsa).copyOf(10)); writeShort(falsa.size); writeInt(0); write(falsa); writeShort(0) }
        tentar { write(ola); writeInt(1); writeLong(9); writeShort(1); write(ByteArray(10)); writeShort(boa.bytes.size); writeInt(0); write(boa.bytes); writeShort(0) }
        // O próprio aparelho, achado por outro endereço.
        val erro = assertThrows(ExecutionException::class.java) { encontrarConsigo(mao) }
        assertTrue(erro.cause is IOException)
    }

    private fun encontrarConsigo(malote: Malote) {
        val fim = CompletableFuture<Unit>()
        val porta = PortaDeConversa({ true }) { t -> runCatching { Encontro(malote, 7).conversar(t.getInputStream(), t.getOutputStream(), false) ; Unit }.fold(fim::complete, fim::completeExceptionally) }
        val numero = porta.ligar(18_111..18_119)
        try {
            Socket(InetAddress.getLoopbackAddress(), numero).use { runCatching { Encontro(malote, 7).conversar(it.getInputStream(), it.getOutputStream(), true) } }
            fim.get(10, TimeUnit.SECONDS)
        } finally {
            porta.desligar()
        }
    }

    @Test fun anuncioCabeNoBluetooth() {
        val anuncio = Anuncio(0xC081, Anuncio.resumir(-1234567890123L), -5)
        assertTrue(anuncio.paraBytes().size <= 13)
        assertEquals(anuncio, Anuncio.ler(anuncio.paraBytes()))
        for (ruim in listOf(null, ByteArray(0), ByteArray(13), byteArrayOf(9) + ByteArray(12))) { assertNull(Anuncio.ler(ruim)); assertNull(SinalDeSocorro.ler(ruim)) }
    }

    @Test fun sinalDeSocorroLevaPosicaoEBateria() {
        val sinal = SinalDeSocorro(0xABCDEF, 37, -12.527411, -40.307099, erro = 12, idade = 3)
        assertEquals(SinalDeSocorro.TAMANHO, sinal.paraBytes().size)
        val lido = SinalDeSocorro.ler(sinal.paraBytes())!!
        assertEquals(sinal.numero, lido.numero); assertEquals(37, lido.bateria); assertEquals(15, lido.erro); assertEquals(3, lido.idade)
        assertTrue("erro da posição abaixo de 3 metros", Lugar(sinal.latitude!!, sinal.longitude!!).metrosAte(Lugar(lido.latitude!!, lido.longitude!!)) < 3)
        val sem = SinalDeSocorro.ler(SinalDeSocorro(5, null).paraBytes())!!
        assertNull(sem.latitude); assertNull(sem.bateria); assertNull(sem.erro)
        for ((la, lo) in listOf(90.0 to 180.0, -90.0 to -180.0, 0.0 to 0.0)) SinalDeSocorro.ler(SinalDeSocorro(1, 100, la, lo, 99_999, 9_999).paraBytes())!!.let {
            assertEquals(la, it.latitude!!, 1e-4); assertEquals(lo, it.longitude!!, 1e-4); assertEquals(255, it.idade); assertEquals(254 * 5, it.erro)
        }
    }

    @Test fun aproximacaoIgnoraPulos() {
        val busca = Aproximacao()
        var agora = 0L
        fun ouvir(forca: Int, vezes: Int) = (1..vezes).map { agora += 400; busca.medir(if (it % 5 == 0) -110 else forca + it % 3 - 1, agora) }.last()
        assertEquals(Aproximacao.Rumo.IGUAL, ouvir(-90, 24).rumo)
        assertEquals(Aproximacao.Distancia.MUITO_LONGE, ouvir(-90, 5).distancia)
        assertEquals(Aproximacao.Rumo.CHEGANDO, ouvir(-72, 12).rumo)
        assertEquals(Aproximacao.Distancia.PERTO, ouvir(-62, 24).distancia)
        assertEquals(Aproximacao.Distancia.MUITO_PERTO, ouvir(-45, 24).distancia)
        assertEquals(Aproximacao.Rumo.AFASTANDO, ouvir(-80, 12).rumo)
    }

    @Test fun etiquetaGuardaOMaisImportante() {
        val partes = listOf("FICHA MÉDICA", "Ana Souza", "Sangue O+", "Alergia: dipirona e penicilina", "", "Remédio: losartana  50 mg", "Observações: usa óculos")
        assertEquals("FICHA MÉDICA\nAna Souza\nSangue O+\nAlergia: dipirona e penicilina\nRemédio: losartana 50 mg\nObservações: usa óculos", Etiqueta.montar(partes, 868))
        for (cabe in 0..200) Etiqueta.montar(partes, cabe).let { assertTrue("$cabe", it.toByteArray().size <= cabe); assertFalse(it.endsWith("\n")) }
        assertEquals("FICHA MÉDICA\nAna Souza\nSangue O+\nAlergia: dipiron…", Etiqueta.montar(partes, 53))
    }
}
