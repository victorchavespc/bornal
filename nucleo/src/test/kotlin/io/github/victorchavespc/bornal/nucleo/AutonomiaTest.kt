package io.github.victorchavespc.bornal.nucleo

import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AutonomiaTest {
    private val hora = 3_600_000L
    private val fuso = ZoneId.of("America/Bahia")
    private val guias = File(System.getProperty("bornal.guias"))
    private val roteiro = RoteiroDaPane.ler(File(guias.parentFile, "pane.txt").readText())

    private fun em(dia: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, dia, h, m).atZone(fuso).toInstant().toEpochMilli()

    @Test fun ofereceSoDepoisDeHorasSemInternet() {
        val falta = em(10, 8)
        assertEquals("com internet não há falta", 0, Pane.semInternetDesde(falta, true, false, falta + hora))
        assertEquals("primeira conferência sem internet", falta, Pane.semInternetDesde(0, false, false, falta))
        assertEquals("a falta é a mesma", falta, Pane.semInternetDesde(falta, false, false, falta + 9 * hora))
        assertEquals("modo avião é escolha", 0, Pane.semInternetDesde(falta, false, true, falta + 9 * hora))
        assertEquals("relógio voltou", falta - hora, Pane.semInternetDesde(falta, false, false, falta - hora))
        assertEquals("app parado por meses", falta + 90 * 24 * hora, Pane.semInternetDesde(falta, false, false, falta + 90 * 24 * hora))
        assertFalse(Pane.oferecer(falta, falta + 2 * hora)); assertTrue(Pane.oferecer(falta, falta + 3 * hora)); assertFalse(Pane.oferecer(0, falta))
    }

    @Test fun ensaioTrancaAInternet() {
        Conexao.trancada = true
        try {
            assertThrows(java.io.IOException::class.java) { Conexao().baixar("https://localhost:1/nada", 10) }.let { assertTrue(it.message, "ensaio" in it.message.orEmpty()) }
        } finally {
            Conexao.trancada = false
        }
    }

    @Test fun cadaPassoDaPaneSaiDeUmGuiaComFonte() {
        assertEquals(listOf(0, 4, 12, 24, 48, 72), roteiro.map { it.hora })
        val porId = guias.walk().filter { it.extension == "txt" }.associate { it.nameWithoutExtension to Guia.ler(it.nameWithoutExtension, Tema.entries.first { t -> t.pasta == it.parentFile.name }, it.readText()) }
        roteiro.flatMap { it.passos }.forEach { passo ->
            val guia = porId[passo.guia]
            assertTrue("guia ${passo.guia} não existe", guia != null)
            assertTrue("não está em ${passo.guia}: ${passo.texto}", guia!!.secoes.any { passo.texto in it.passos || passo.texto in it.itens })
        }
        val ids = roteiro.flatMap { it.passos }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertThrows(IllegalArgumentException::class.java) { RoteiroDaPane.ler("4 | Depois\nqualquer coisa") }
        assertThrows(IllegalArgumentException::class.java) { RoteiroDaPane.ler("4 | Depois\n0 | Antes") }
    }

    @Test fun etapaAcompanhaORelogio() {
        val desde = em(10, 9)
        assertEquals(0, RoteiroDaPane.atual(roteiro, desde, desde))
        assertEquals(0, RoteiroDaPane.atual(roteiro, desde, desde - hora))
        assertEquals(1, RoteiroDaPane.atual(roteiro, desde, desde + 5 * hora))
        assertEquals(5, RoteiroDaPane.atual(roteiro, desde, desde + 200 * hora))
    }

    @Test fun lembreteNaoAcordaNinguem() {
        // Ligado às 9 h: as 4 h caem às 13 h, as 12 h às 21 h, e as outras sempre às 9 h.
        assertEquals(mapOf(1 to em(10, 13), 2 to em(10, 21), 3 to em(11, 9), 4 to em(12, 9), 5 to em(13, 9)), RoteiroDaPane.lembretes(roteiro, em(10, 9), em(10, 9), fuso))
        // Ligado às 20 h: 4 h depois é meia-noite e 12 h depois são 8 h. O da meia-noite espera as 6 h.
        val noite = RoteiroDaPane.lembretes(roteiro, em(10, 20), em(10, 20), fuso)
        assertEquals(em(11, 6), noite[1])
        assertEquals(em(11, 8), noite[2])
        // O segundo e o terceiro dia cairiam às 23 h: esperam a manhã seguinte.
        val tarde = RoteiroDaPane.lembretes(roteiro, em(10, 23), em(10, 23), fuso)
        assertEquals(em(12, 6), tarde[3])
        // Dois na mesma hora viram um, o mais adiantado.
        assertEquals(tarde.values.size, tarde.values.toSet().size)
        assertTrue("o que já passou não toca", RoteiroDaPane.lembretes(roteiro, em(1, 9), em(10, 9), fuso).isEmpty())
    }

    @Test fun bateriaPeloGastoDeVerdade() {
        fun m(minutos: Int, carga: Double, tomada: Boolean = false) = Energia.Medida(em(10, 8) + minutos * 60_000L, carga, tomada)
        assertNull(Energia.horasQueRestam(emptyList()))
        assertNull("cedo demais", Energia.horasQueRestam(listOf(m(0, 100.0), m(20, 99.0))))
        assertEquals(45.0, Energia.horasQueRestam(listOf(m(0, 100.0), m(60, 98.0), m(300, 90.0)))!!, 0.001)
        assertNull("na tomada", Energia.horasQueRestam(listOf(m(0, 100.0), m(300, 90.0), m(310, 91.0, true))))
        assertEquals("só vale depois que saiu da tomada", 80.0, Energia.horasQueRestam(listOf(m(0, 50.0), m(60, 82.0, true), m(120, 82.0), m(240, 80.0)))!!, 0.001)
        assertEquals("medidor se corrigiu para cima", 79.0, Energia.horasQueRestam(listOf(m(0, 60.0), m(60, 80.0), m(120, 79.0)))!!, 0.001)
        assertNull("sem gasto não há conta", Energia.horasQueRestam(listOf(m(0, 80.0), m(300, 80.0))))
        assertEquals("nunca promete mais que 30 dias", 720.0, Energia.horasQueRestam(listOf(m(0, 80.0), m(300, 79.99)))!!, 0.001)
        // As primeiras horas de uso pesado não contam para sempre.
        assertEquals(60.0, Energia.horasQueRestam(listOf(m(0, 100.0), m(60, 66.0), m(420, 60.0)))!!, 0.001)
    }

    @Test fun medidasSobrevivemAoFecharOApp() {
        val duas = listOf(Energia.Medida(5, 99.5, false), Energia.Medida(9, 98.25, true))
        assertEquals(duas, Energia.ler(Energia.escrever(duas)))
        assertEquals(emptyList<Energia.Medida>(), Energia.ler("lixo;1,2;,,;a,b,c"))
        val na = Energia.juntar(duas, Energia.Medida(20, 90.0, true))
        assertEquals("a tomada apaga o passado", 1, na.size)
        assertEquals(2, Energia.juntar(na, Energia.Medida(30, 89.0, false)).size)
    }

    @Test fun notaDeProntidao() {
        assertEquals(100, Prontidao.avaliar(Preparo.entries.associateWith { 1.0 }).nota)
        assertEquals(0, Prontidao.avaliar(Preparo.entries.associateWith { 0.0 }).nota)
        val quase = Prontidao.avaliar(Preparo.entries.associateWith { if (it == Preparo.VOZ) 0.0 else 1.0 })
        assertTrue("só chega a 100 com tudo", quase.nota in 90..99)
        assertEquals(listOf(Preparo.VOZ), quase.falta.map { it.preparo })
        val meio = Prontidao.avaliar(mapOf(Preparo.AGUA to 0.9, Preparo.FICHA to 0.0, Preparo.PASTA to 1.0))
        assertEquals("o que mais pesa vem antes", listOf(Preparo.FICHA, Preparo.AGUA), meio.falta.map { it.preparo })
        assertEquals("o que não existe no aparelho não tira nota", 100, Prontidao.avaliar(mapOf(Preparo.AGUA to 1.0)).nota)
    }

    private fun item(caminho: String, tipo: TipoItem, versao: String, pacote: String = "", nome: String = caminho) = ItemIndice(caminho, tipo, versao, nome, 1, "a".repeat(64), pacote)
    private fun pacote(id: String, versao: String, tipo: TipoItem = TipoItem.BIBLIOTECA) = Pacote(id, id, tipo, versao, "https://exemplo.invalid/$id-$versao", 1, "biblioteca/$id-$versao.zim")

    @Test fun guardiaoTrocaSoOQueEnvelheceu() {
        val hoje = java.time.LocalDate.of(2026, 12, 24).toEpochDay()
        val indice = Indice(
            itens = listOf(
                item("biblioteca/medicina.zim", TipoItem.BIBLIOTECA, "2026-08", "medicina"), item("biblioteca/viagem.zim", TipoItem.BIBLIOTECA, "2026-11", "viagem"),
                item("biblioteca/meu.zim", TipoItem.BIBLIOTECA, "2020-01"), item("ia/modelo.litertlm", TipoItem.IA, "aaa", "ia/modelo"),
                item("biblioteca/codigo/git-git.zip", TipoItem.CODIGO, "2026-06-01", "codigo/git-git", "git/git"), item("biblioteca/codigo/novo-novo.zip", TipoItem.CODIGO, "2026-12-01", "codigo/novo-novo", "novo/novo"),
            ),
        )
        val oferta = listOf(pacote("medicina", "2026-10"), pacote("medicina", "2026-12"), pacote("viagem", "2026-11"), pacote("enciclopedia", "2026-12"), pacote("ia/modelo", "bbb", TipoItem.IA))
        val novos = Guarda.paraAtualizar(indice, oferta, hoje)
        assertEquals(listOf("medicina" to "2026-12", "ia/modelo" to "bbb", "codigo/git-git" to "2026-12-24"), novos.map { it.id to it.versao })
        assertTrue(Guarda.paraAtualizar(indice, emptyList(), hoje).none { it.tipo != TipoItem.CODIGO })
    }

    @Test fun quemTemOAntigoRecebeOSubstituto() {
        val indice = Indice(itens = listOf(item("ia/velho.litertlm", TipoItem.IA, "9", "ia/velho"), item("ia/outro.litertlm", TipoItem.IA, "1", "ia/outro")))
        val novo = pacote("ia/novo", "1", TipoItem.IA).copy(substitui = listOf("ia/velho"))
        assertEquals(listOf("ia/novo"), Guarda.paraAtualizar(indice, listOf(novo), 0).map { it.id })
        assertTrue("Já tem o novo", Guarda.paraAtualizar(indice.com(item("ia/novo.litertlm", TipoItem.IA, "1", "ia/novo")), listOf(novo), 0).isEmpty())
        assertTrue("Quem nunca teve o antigo não recebe nada", Guarda.paraAtualizar(Indice(), listOf(novo), 0).isEmpty())
    }

    @Test fun guardiaoRepoeOQueTemDeOnde() {
        val problemas = listOf(Problema(item("biblioteca/medicina.zim", TipoItem.BIBLIOTECA, "2026-08", "medicina"), Defeito.CONTEUDO), Problema(item("biblioteca/meu.pdf", TipoItem.DOCUMENTO, "2026-01-01"), Defeito.AUSENTE))
        assertEquals(listOf("medicina"), Guarda.paraRepor(problemas, listOf(pacote("medicina", "2026-08"))).map { it.id })
        assertTrue(Guarda.paraRepor(problemas, emptyList()).isEmpty())
    }

    @Test fun releCadaArquivoUmaVezPorMes() {
        val dia = 24 * hora
        val agora = 1_000 * dia
        val indice = Indice(itens = listOf("a", "b", "c", "d").map { item(it, TipoItem.MAPA, "1") })
        assertEquals(listOf("b", "d", "c"), Guarda.paraReler(indice, mapOf("a" to agora - dia, "c" to agora - 31 * dia, "d" to agora - 40 * dia), agora).map { it.caminho })
        assertEquals("relógio adiantado não impede a conferência", listOf("a"), Guarda.paraReler(Indice(itens = indice.itens.take(1)), mapOf("a" to agora + dia), agora).map { it.caminho })
    }
}
