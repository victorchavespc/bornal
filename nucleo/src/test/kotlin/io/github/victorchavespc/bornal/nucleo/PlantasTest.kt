package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import javax.imageio.ImageIO
import kotlin.math.abs

class PlantasTest {
    @get:Rule val pasta = TemporaryFolder()

    /** Cada espécie de mentira ocupa um dos oito lados; o fungo e o bicho, os dois últimos. */
    private val especies = listOf(
        "Boa segura\tBoaceae\t0\tboa;boazinha\t", "Boa outra\tBoaceae\t0\t\t", "Ruim mortal\tRuimaceae\t0\tmata-tudo\t0",
        "Ruim parecida\tRuimaceae\t0\t\t", "Arde muito\tBoaceae\t0\tardida\t1", "Comum vista\tBoaceae\t5000\tcomum\t",
    )
    private val venenos = "3\ta planta toda\tvômito e morte\tcit\n1\tfolha\tarde\tufpe"

    private fun tabela(linhas: List<Pair<Int, Int>>): ByteBuffer = ByteBuffer.allocate(8 + linhas.size * (8 + LADOS)).apply {
        putInt(linhas.size); putInt(LADOS)
        linhas.forEach { _ -> putFloat(1 / 127f) }; linhas.forEach { putInt(it.second) }
        linhas.forEach { (lado, _) -> put(ByteArray(LADOS).also { it[lado] = 127 }) }
        flip()
    }
    private val pecas get() = mapOf(
        PacoteDePlantas.VETORES to tabela(especies.indices.map { it to it } + (6 to -1) + (7 to -2)),
        PacoteDePlantas.ESPECIES to ByteBuffer.wrap(especies.joinToString("\n").toByteArray()), PacoteDePlantas.VENENOS to ByteBuffer.wrap(venenos.toByteArray()),
    )
    private fun foto(vararg lados: Pair<Int, Float>) = FloatArray(LADOS).also { v -> lados.forEach { (l, q) -> v[l] = q }; val t = kotlin.math.sqrt(v.sumOf { it.toDouble() * it }).toFloat(); for (i in v.indices) v[i] /= t }
    private fun ver(vararg lados: Pair<Int, Float>) = ListaDePlantas(pecas).reconhecer(listOf(foto(*lados)))

    @Test fun dizAEspecieSoQuandoTemCerteza() {
        val certa = ver(0 to 1f, 1 to 0.5f)
        assertEquals(PlantaVista.OQue.PLANTA, certa.oQue); assertEquals(PlantaVista.Ate.ESPECIE, certa.ate); assertTrue(certa.quaseCerta)
        assertEquals("Boa segura", certa.parecidas.first().planta.nome); assertEquals(listOf("boa", "boazinha"), certa.parecidas.first().planta.populares)
        val duvida = ver(0 to 1f, 1 to 0.998f)
        assertEquals("Duas do mesmo gênero empatadas", PlantaVista.Ate.GENERO, duvida.ate); assertEquals("Boa", duvida.genero!!.first)
        assertEquals(setOf("Boa segura", "Boa outra"), duvida.parecidas.map { it.planta.nome }.toSet())
        assertEquals(PlantaVista.Ate.FAMILIA, ver(0 to 1f, 4 to 1f).ate)
        assertEquals("Famílias diferentes empatadas: nada a dizer", PlantaVista.Ate.NADA, ver(0 to 1f, 2 to 1f).ate)
    }

    @Test fun oQueEhComumGanhaNoEmpate() = assertEquals("Comum vista", ver(1 to 1f, 5 to 1f).parecidas.first().planta.nome)

    @Test fun avisaDoVenenoMesmoSemSerAPrimeira() {
        // A mortal é a segunda, com perto de 1 chance em 10: o aviso sai assim mesmo.
        val achado = ver(0 to 1f, 2 to 0.97f)
        assertEquals("Boa segura", achado.parecidas.first().planta.nome)
        assertEquals(listOf("Ruim mortal"), achado.venenosas.map { it.planta.nome }); assertEquals(3, achado.venenosas.first().planta.veneno!!.gravidade)
        assertTrue("Longe disso, não assusta à toa", ver(0 to 1f, 2 to 0.5f).venenosas.isEmpty())
    }

    @Test fun parenteDeVenenosaEhAvisado() {
        assertEquals("Ruim mortal", ver(3 to 1f).parente?.nome)
        assertNull("A própria venenosa já tem o aviso dela", ver(2 to 1f).parente); assertNull(ver(0 to 1f).parente)
        assertEquals("ufpe", ver(4 to 1f).venenosas.first().planta.veneno!!.fonte)
    }

    @Test fun recusaOQueNaoEhPlanta() {
        assertEquals(PlantaVista.OQue.COGUMELO, ver(6 to 1f, 0 to 0.8f).oQue); assertEquals(PlantaVista.OQue.BICHO, ver(7 to 1f).oQue)
        val nada = ver(*Array(LADOS) { it to 1f })
        assertEquals(PlantaVista.OQue.OUTRA_COISA, nada.oQue); assertTrue(nada.parecidas.isEmpty()); assertEquals(PlantaVista.Ate.NADA, nada.ate)
    }

    @Test fun maisFotosDecidem() {
        val lista = ListaDePlantas(pecas)
        assertEquals("Boa outra", lista.reconhecer(listOf(foto(0 to 1f, 1 to 0.95f), foto(1 to 1f, 0 to 0.2f))).parecidas.first().planta.nome)
        assertThrows(IllegalArgumentException::class.java) { lista.reconhecer(emptyList()) }
    }

    @Test fun pacoteEstragadoEhRecusado() {
        fun com(peca: String, valor: ByteBuffer) = pecas + (peca to valor)
        listOf(
            com(PacoteDePlantas.VETORES, tabela(listOf(0 to 99))), com(PacoteDePlantas.VETORES, tabela(listOf(0 to -3))), com(PacoteDePlantas.VETORES, tabela(listOf(0 to 0)).apply { limit(limit() - 1) }),
            com(PacoteDePlantas.ESPECIES, ByteBuffer.wrap("Só o nome".toByteArray())), com(PacoteDePlantas.VENENOS, ByteBuffer.wrap("3\ttudo".toByteArray())), pecas - PacoteDePlantas.VENENOS,
        ).forEachIndexed { i, p -> assertThrows("estrago $i", IOException::class.java) { ListaDePlantas(p) } }
    }

    @Test fun encolheAFotoComoNoTreino() {
        // Conferido com a Pillow: mesma foto de mentira, mesmo recorte. Ver scripts/plantas/LEIA.md.
        val largura = 640; val altura = 480
        val pontos = IntArray(largura * altura) { val x = it % largura; val y = it / largura; val r = x * 255 / largura; val g = y * 255 / altura; val b = (x / 7 + y / 5) % 2 * 255; (255 shl 24) or (r shl 16) or (g shl 8) or b }
        val vista = FotoDePlanta(pontos, largura, altura, 80, 0, 480).reduzir(80, 0, 480, 480)
        val esperado = PILLOW.map { (n, l, c, valor) -> vista[((n * 224) + l) * 224 + c].let { (it * DESVIO[n] + MEDIA[n]) * 255 } to valor }
        esperado.forEach { (feito, certo) -> assertTrue("Deu $feito e a Pillow dá $certo", abs(feito - certo) <= 1.01) }
    }

    @Test fun olhaOQuadroEOQueHaEmVolta() {
        val pontos = IntArray(400 * 300) { -1 }
        assertEquals(2, FotoDePlanta(pontos, 400, 300, 50, 0, 300).olhadas().size)
        assertEquals("Foto quadrada e inteira: não há nada em volta", 1, FotoDePlanta(IntArray(100 * 100), 100, 100, 0, 0, 100).olhadas().size)
        assertThrows(IllegalArgumentException::class.java) { FotoDePlanta(pontos, 400, 300, 200, 0, 300) }
    }

    @Test fun naoSeConfundeComOutroPacote() {
        val arquivo = pasta.newFile().apply { writeBytes("BORNALP1".toByteArray() + ByteArray(8)) }
        FileChannel.open(arquivo.toPath()).use { canal ->
            val dados = BytesDeArquivo(canal)
            assertTrue(PacoteDePlantas.ehPlantas(dados)); assertFalse(PacoteDeDitado.ehDitado(dados)); assertFalse(ModelosDeIa.ehModelo(dados)); assertFalse(VozGravada.ehVoz(dados))
            assertThrows(IOException::class.java) { PacoteDePlantas.abrir(canal) }
        }
    }

    /** Com o pacote de verdade e fotos de plantas do Brasil, na mesma proporção em que aparecem na natureza. Roda em scripts/ci/plantas.sh. */
    @Test fun fotosDeVerdade() {
        val pacote = System.getenv("BORNAL_PLANTAS"); assumeTrue("Sem o pacote", pacote != null)
        val fotos = File(System.getenv("BORNAL_FOTOS")!!)
        val fichas = File("../scripts/plantas/fotos.tsv").readLines().filterNot { it.startsWith("#") }.map { it.split('\t') }.filter { fotos.resolve("${it[0]}.jpg").length() > 0 }
        val comVeneno = File("../scripts/plantas/venenosas.tsv").readLines().filterNot { it.startsWith("#") }.flatMap { it.substringBefore('|').split(',') }.toSet()
        OlhoDePlantas(FileChannel.open(File(pacote!!).toPath()).use(PacoteDePlantas::abrir)).use { olho ->
            var especie = 0; var entreCinco = 0; var plantas = 0; var disse = 0; var disseCerto = 0; var tempo = 0L; val erros = ArrayList<String>(); val semAviso = ArrayList<String>(); var recusadas = 0; var aToa = 0; var semVeneno = 0
            fichas.forEach { (numero, certo) ->
                val imagem = ImageIO.read(fotos.resolve("$numero.jpg")); val l = imagem.width; val a = imagem.height; val lado = minOf(l, a)
                val foto = FotoDePlanta(imagem.getRGB(0, 0, l, a, null, 0, l), l, a, (l - lado) / 2, (a - lado) / 2, lado)
                val antes = System.nanoTime(); val achado = olho.reconhecer(listOf(foto))!!; tempo += System.nanoTime() - antes
                if (certo.startsWith("-")) { if (achado.oQue == PlantaVista.OQue.PLANTA) erros += "$numero: $certo virou ${achado.parecidas.first().planta.nome}"; return@forEach }
                plantas++
                if (achado.oQue != PlantaVista.OQue.PLANTA) { recusadas++; if (certo.endsWith("!")) semAviso += certo; return@forEach }
                val nome = certo.trimEnd('!')
                if (achado.parecidas.first().planta.nome == nome) especie++
                if (achado.parecidas.any { it.planta.nome == nome }) entreCinco++
                if (achado.ate == PlantaVista.Ate.ESPECIE) { disse++; if (achado.parecidas.first().planta.nome == nome) disseCerto++ }
                if (certo.endsWith("!")) { if (achado.venenosas.isEmpty()) semAviso += "$nome virou ${achado.parecidas.first().planta.nome}" } else if (nome !in comVeneno && nome.substringBefore(' ') !in comVeneno) { semVeneno++; if (achado.venenosas.isNotEmpty()) aToa++ }
            }
            println("Plantas: $plantas fotos; espécie certa de primeira em $especie, entre as cinco em $entreCinco; quando diz o nome ($disse), acerta $disseCerto; recusou $recusadas; avisou de veneno à toa em $aToa de $semVeneno; ${tempo / 1_000_000 / fichas.size} ms por foto")
            println("Plantas: sem aviso de veneno: $semAviso; o que não é planta e passou: $erros")
            assertTrue("Provas de menos: $plantas", plantas >= 100)
            // Uma dama-da-noite de flor aberta passa por café. A tela diz que isso acontece.
            assertTrue("Venenosa que pode matar passou sem aviso: $semAviso", semAviso.size <= fichas.count { it[1].endsWith("!") } / 50)
            assertTrue("Acerta pouco: $especie de $plantas", especie >= plantas * 0.6); assertTrue(disseCerto >= disse * 0.85)
            assertTrue("Aceitou o que não é planta: $erros", erros.isEmpty())
        }
    }

    private companion object {
        const val LADOS = 8
        val MEDIA = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
        val DESVIO = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)
        /** Cor (0 vermelho, 1 verde, 2 azul), linha, coluna e o valor de 0 a 255 que a Pillow dá. */
        val PILLOW = listOf<List<Int>>(
            listOf(0, 0, 0, 32), listOf(0, 0, 223, 222), listOf(0, 223, 0, 32), listOf(0, 223, 223, 222), listOf(0, 1, 2, 33), listOf(0, 100, 57, 80), listOf(0, 57, 100, 117), listOf(0, 180, 33, 60),
            listOf(1, 0, 0, 0), listOf(1, 0, 223, 0), listOf(1, 223, 0, 253), listOf(1, 223, 223, 253), listOf(1, 1, 2, 1), listOf(1, 100, 57, 114), listOf(1, 57, 100, 65), listOf(1, 180, 33, 205),
            listOf(2, 0, 0, 255), listOf(2, 0, 223, 255), listOf(2, 223, 0, 0), listOf(2, 223, 223, 0), listOf(2, 1, 2, 0), listOf(2, 100, 57, 118), listOf(2, 57, 100, 0), listOf(2, 180, 33, 0),
        )
    }
}
