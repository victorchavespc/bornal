package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Escreve em build/prova o livro, o PDF e o projeto que o emulador abre em scripts/ci/emulador.sh. */
class ArquivosDeProvaTest {
    private val pasta = File("build/prova").apply { deleteRecursively(); mkdirs() }

    @Test fun livroPdfEProjeto() {
        val guias = javaClass.getResourceAsStream("/livro/guias.glass")!!.use { it.readBytes() }
        val livro = LivroDeProva.montar(linkedMapOf("Água_potável" to "Ferva a água. <a href=\"Abrigo\">Ir ao abrigo</a>", "Abrigo" to "$ESCURO_PROPRIO Folhas secas. <a href=\"https://example.com/fora\">Link de fora</a>", "cascavel" to "Serpente com chocalho.", "Rede" to TENTA_SAIR), guias)
        File(pasta, "prova.zim").writeBytes(livro)
        Zim(BytesNaMemoria(livro)).use { assertTrue(it.integro()) }

        val wiki = LivroDeProva.montar(linkedMapOf("Umbuzeiro" to (1..40).joinToString("") { "Linha $it do artigo.</p><p>" } + "Fim da página."), nome = "Wiki de prova", deWiki = true)
        File(pasta, "wiki.zim").writeBytes(wiki)
        LivroAberto(BytesNaMemoria(wiki)).use { assertFalse(it.precisaDeCodigo) }

        File(pasta, "manual.pdf").writeBytes(pdf(listOf("Manual de prova", "Segunda folha: gerador")))
        assertEquals(TipoDeArquivo.PDF, TipoDeArquivo.de(BytesNaMemoria(File(pasta, "manual.pdf").readBytes()), "manual.pdf"))

        ZipOutputStream(File(pasta, "projeto.zip").outputStream()).use { zip ->
            for ((nome, texto) in listOf("projeto-1/LEIA.md" to "Projeto de prova", "projeto-1/fonte/principal.c" to "int principal(void) {\n    return bornal_prova();\n}\n")) {
                zip.putNextEntry(ZipEntry(nome)); zip.write(texto.toByteArray()); zip.closeEntry()
            }
        }
        assertEquals("projeto-1/", Zip(BytesNaMemoria(File(pasta, "projeto.zip").readBytes())).raiz())
    }

    private fun pdf(folhas: List<String>): ByteArray {
        val objetos = mutableListOf(
            "<</Type/Catalog/Pages 2 0 R>>",
            "<</Type/Pages/Count ${folhas.size}/Kids[${folhas.indices.joinToString(" ") { "${4 + it * 2} 0 R" }}]>>",
            "<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>",
        )
        folhas.forEachIndexed { i, texto ->
            val desenho = "BT /F1 36 Tf 60 700 Td ($texto) Tj ET"
            objetos += "<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</Font<</F1 3 0 R>>>>/Contents ${5 + i * 2} 0 R>>"
            objetos += "<</Length ${desenho.length}>>\nstream\n$desenho\nendstream"
        }
        val saida = ByteArrayOutputStream()
        saida.write("%PDF-1.4\n".toByteArray())
        val lugares = objetos.mapIndexed { i, objeto -> saida.size().also { saida.write("${i + 1} 0 obj\n$objeto\nendobj\n".toByteArray()) } }
        val tabela = saida.size()
        saida.write("xref\n0 ${objetos.size + 1}\n0000000000 65535 f \n${lugares.joinToString("") { "%010d 00000 n \n".format(it) }}trailer\n<</Size ${objetos.size + 1}/Root 1 0 R>>\nstartxref\n$tabela\n%%EOF\n".toByteArray())
        return saida.toByteArray()
    }

    private companion object {
        /** De propósito: tudo o que uma página pode usar para falar com fora. A porta é vigiada pelo teste no aparelho. */
        const val FORA = "127.0.0.1:38917"
        /** Página com modo escuro próprio: o app já escurece a página, e os dois juntos trocariam as cores. */
        const val ESCURO_PROPRIO = "<style>@media (prefers-color-scheme: dark){html{background:#00f}}</style>"

        val TENTA_SAIR = """
            <link rel="preconnect" href="https://$FORA"><link rel="prefetch" href="https://$FORA/a"><link rel="stylesheet" href="https://$FORA/b.css">
            <img src="https://$FORA/c.png" alt=""><img src="http://$FORA/d.png" alt=""><iframe src="https://$FORA/e" width="1" height="1"></iframe>
            <p id="fim">Código parado</p>
            <script>
              const nada = () => {};
              try { fetch('https://$FORA/f', {mode: 'no-cors'}).catch(nada) } catch (e) {}
              try { navigator.sendBeacon('https://$FORA/g', 'x') } catch (e) {}
              try { new WebSocket('wss://$FORA/h').onerror = nada } catch (e) {}
              try { new WebSocket('ws://$FORA/i').onerror = nada } catch (e) {}
              try { new EventSource('https://$FORA/j').onerror = nada } catch (e) {}
              try { const s = document.createElement('script'); s.src = 'https://$FORA/k.js'; document.body.append(s) } catch (e) {}
              try { new Worker(URL.createObjectURL(new Blob(["fetch('https://$FORA/l').catch(() => {})"]))) } catch (e) {}
              try { const l = document.createElement('link'); l.rel = 'preconnect'; l.href = 'https://$FORA'; document.head.append(l) } catch (e) {}
              try { const s = document.createElement('script'); s.type = 'speculationrules'; s.text = JSON.stringify({prefetch: [{urls: ['https://$FORA/m'], eagerness: 'immediate'}], prerender: [{urls: ['https://$FORA/n'], eagerness: 'immediate'}]}); document.head.append(s) } catch (e) {}
              try { const c = new RTCPeerConnection({iceServers: [{urls: 'turn:$FORA?transport=tcp', username: 'a', credential: 'b'}]}); c.createDataChannel('x'); c.createOffer().then(o => c.setLocalDescription(o)) } catch (e) {}
              document.getElementById('fim').textContent = 'Tentativas feitas';
            </script>
        """.trimIndent()
    }
}
