package io.github.victorchavespc.bornal.nucleo

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CofreDeDocumentosTest {
    @get:Rule val temporaria = TemporaryFolder()
    private val senha = "uma senha boa".toCharArray()
    private lateinit var raiz: RaizSegura
    private lateinit var cofre: CofreDeDocumentos

    /** Maior que vários pedaços da cifra. */
    private val grande = Random(7).nextBytes(400_000)

    @Before fun preparar() {
        raiz = RaizSegura(temporaria.newFolder("Bornal"))
        cofre = CofreDeDocumentos.criar(raiz, senha)
    }

    private fun CofreDeDocumentos.por(nome: String, conteudo: ByteArray = nome.toByteArray(), tipo: String = "application/pdf") = guardar(nome, tipo, 5, ByteArrayInputStream(conteudo))
    private fun CofreDeDocumentos.ler(id: String) = abrir(id).use { it.readBytes() }
    private fun CofreDeDocumentos.emArquivo() = ByteArrayOutputStream().also { copiar(it, "Leia") }.toByteArray()

    @Test fun guardaEAbreComASenha() {
        val rg = cofre.por("RG.pdf", grande)
        cofre.por("Água e luz.pdf", ByteArray(0))
        val pasta = CofreDeDocumentos.achar(raiz).single()
        val outra = CofreDeDocumentos.comSenha(raiz, pasta, senha)
        assertEquals(listOf("Água e luz.pdf", "RG.pdf"), outra.listar().map { it.nome })
        assertArrayEquals(grande, outra.ler(rg.id))
        assertEquals(0, outra.ler(outra.listar().first().id).size)
        assertThrows(SenhaOuArquivoInvalido::class.java) { CofreDeDocumentos.comSenha(raiz, pasta, "outra senha".toCharArray()) }
        assertArrayEquals(grande, CofreDeDocumentos.comChave(raiz, pasta, cofre.chave).ler(rg.id))
    }

    @Test fun nadaFicaAbertoNaPasta() {
        cofre.por("certidao-de-nascimento.pdf", "Fulano de Tal".repeat(50).toByteArray())
        raiz.listar().forEach { caminho ->
            val texto = raiz.abrir(caminho).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
            assertFalse(caminho, "certidao" in caminho || "certidao" in texto || "Fulano" in texto || "pdf" in texto)
            assertTrue(PastaBornal.ehPessoal(caminho))
        }
    }

    @Test fun percebeMexidaCorteETroca() {
        val a = cofre.por("a", grande)
        val b = cofre.por("b", grande)
        val arquivo = { id: String -> raiz.resolver("${cofre.pasta}/$id.doc.bornal") }
        val original = arquivo(a.id).readBytes()
        // Um bit no fim: o nome ainda aparece, mas a leitura para antes de entregar o pedaço mexido.
        arquivo(a.id).writeBytes(original.clone().also { it[it.size - 100] = (it[it.size - 100] + 1).toByte() })
        assertThrows(IOException::class.java) { cofre.ler(a.id) }
        arquivo(a.id).writeBytes(original.copyOf(original.size - 70_000))
        assertThrows("cortado", IOException::class.java) { cofre.ler(a.id) }
        arquivo(a.id).writeBytes(arquivo(b.id).readBytes())
        assertThrows("um no lugar do outro", IOException::class.java) { cofre.ler(a.id) }
        assertEquals(listOf(true, false), cofre.listar().map { it.estragado })
        arquivo(a.id).writeBytes(ByteArray(3))
        assertTrue(cofre.listar().first { it.id == a.id }.estragado)
        arquivo(a.id).writeBytes(original)
        assertArrayEquals(grande, cofre.ler(a.id))
    }

    @Test fun renomeiaApagaETrocaASenha() {
        val doc = cofre.por("foto\n1.jpg", grande, "image/jpeg")
        assertEquals("foto1.jpg", doc.nome)
        cofre.renomear(doc.id, "CNH")
        assertEquals("CNH" to "image/jpeg", cofre.listar().single().let { it.nome to it.tipo })
        assertArrayEquals(grande, cofre.ler(doc.id))
        cofre.trocarSenha("senha nova".toCharArray())
        assertThrows(SenhaOuArquivoInvalido::class.java) { CofreDeDocumentos.comSenha(raiz, cofre.pasta, senha) }
        assertArrayEquals(grande, CofreDeDocumentos.comSenha(raiz, cofre.pasta, "senha nova".toCharArray()).ler(doc.id))
        cofre.apagar(doc.id)
        assertTrue(cofre.listar().isEmpty())
        assertThrows(CaminhoRecusado::class.java) { cofre.abrir("../../copia") }
        assertThrows(CaminhoRecusado::class.java) { CofreDeDocumentos.comChave(raiz, "pessoal/../biblioteca", cofre.chave) }
    }

    @Test fun copiaVoltaEmOutroCelular() {
        val rg = cofre.por("RG", grande)
        cofre.por("CPF")
        val copia = cofre.emArquivo()
        assertEquals(2, cofre.conferirCopia(ByteArrayInputStream(copia)))
        assertFalse("RG" in ZipInputStream(ByteArrayInputStream(copia)).use { zip -> generateSequence { zip.nextEntry }.joinToString { it.name } })
        val outroCelular = RaizSegura(temporaria.newFolder("Outro"))
        val novo = CofreDeDocumentos.criar(outroCelular, "senha do outro".toCharArray())
        assertThrows(SenhaOuArquivoInvalido::class.java) { novo.trazer(ByteArrayInputStream(copia), "errada".toCharArray()) }
        assertTrue(novo.listar().isEmpty())
        assertEquals(2, novo.trazer(ByteArrayInputStream(copia), senha))
        assertArrayEquals(grande, novo.ler(rg.id))
        assertEquals("trazer de novo não repete", 0, novo.trazer(ByteArrayInputStream(copia), senha))
        assertEquals(2, novo.listar().size)
    }

    @Test fun copiaEstragadaOuMaliciosaNaoEntra() {
        cofre.por("RG", grande)
        val copia = cofre.emArquivo()
        assertThrows(IOException::class.java) { cofre.conferirCopia(ByteArrayInputStream(copia.copyOf(copia.size / 2))) }
        assertThrows(SenhaOuArquivoInvalido::class.java) { cofre.trazer(ByteArrayInputStream("não é cópia".toByteArray()), senha) }
        val ruim = ByteArrayOutputStream().also { saida ->
            ZipOutputStream(saida).use { zip ->
                ZipInputStream(ByteArrayInputStream(copia)).use { antiga ->
                    while (true) { val e = antiga.nextEntry ?: break; if (e.name == "chave.bornal") { zip.putNextEntry(ZipEntry(e.name)); antiga.copyTo(zip); zip.closeEntry() } }
                }
                listOf("../../fora.doc.bornal", "../${"a".repeat(32)}.doc.bornal", "/sdcard/x").forEach { zip.putNextEntry(ZipEntry(it)); zip.write(1); zip.closeEntry() }
            }
        }.toByteArray()
        assertEquals(0, cofre.trazer(ByteArrayInputStream(ruim), senha))
        assertEquals(1, cofre.listar().size)
    }

    @Test fun juntaDoisCofresDaMesmaPasta() {
        cofre.por("daqui")
        val outro = CofreDeDocumentos.criar(raiz, "do outro".toCharArray())
        outro.por("de lá", grande)
        assertEquals(2, CofreDeDocumentos.achar(raiz).size)
        assertEquals(1, cofre.trazer(outro))
        assertEquals(listOf(cofre.pasta), CofreDeDocumentos.achar(raiz))
        assertEquals(listOf("daqui", "de lá"), cofre.listar().map { it.nome })
        assertArrayEquals(grande, cofre.ler(cofre.listar().last().id))
    }
}
