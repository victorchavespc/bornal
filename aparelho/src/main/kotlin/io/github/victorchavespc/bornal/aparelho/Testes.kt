package io.github.victorchavespc.bornal.aparelho

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import io.github.victorchavespc.bornal.nucleo.Carta
import io.github.victorchavespc.bornal.nucleo.Encontro
import io.github.victorchavespc.bornal.nucleo.Envelope
import io.github.victorchavespc.bornal.nucleo.Especie
import io.github.victorchavespc.bornal.nucleo.Identidade
import io.github.victorchavespc.bornal.nucleo.Lugar
import io.github.victorchavespc.bornal.nucleo.Malote
import io.github.victorchavespc.bornal.nucleo.Ponto
import io.github.victorchavespc.bornal.nucleo.PortaDeConversa
import io.github.victorchavespc.bornal.nucleo.Recebida
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Cada classe é chamada separadamente por scripts/ci/emulador.sh, na ordem certa e com as permissões certas. */

/** O JUnit recusa a prova que devolve alguma coisa, e `ver` devolve o que achou. Aqui a última linha pode ser qualquer uma. */
private fun prova(passos: Robo.() -> Unit) = Robo().passos()

@RunWith(AndroidJUnit4::class)
class SemPermissao {
    @Test fun seguePelaAreaPropria() = prova {
        abrir(sozinho = false)
        ver("Acabou a luz.")
        fotografar("00-apresentacao-1")
        tocar("Acender o lampião")
        ver("continua aceso")
        listOf("Um passo por vez", "O mapa acha o caminho", "Pergunte qualquer coisa", "O que vai dentro", "Encha antes de precisar").forEachIndexed { i, folha ->
            tocar("Continuar")
            ver(folha)
            if (i == 1) { tocarNoIcone("Hospital"); ver("Caminho até o hospital") }
            if (i == 2) { tocar("Quanta água guardar por pessoa?"); ver("12 litros") }
            fotografar("00-apresentacao-${i + 2}")
        }
        tocar("Começar")
        aceitarRiscos(vemAgora = true)
        ver("Liberar a pasta Bornal")
        fotografar("01-preparar")
        tocar("Continuar sem liberar tudo")
        ver("Pasta única desativada")
        fotografar("02-sem-pasta")
        abrir()
        assertFalse("voltou a insistir na permissão", haNaTela("Liberar a pasta Bornal"))
    }
}

@RunWith(AndroidJUnit4::class)
class PercorreTelas {
    @Test fun todasAsTelas() = prova {
        abrir()
        ver("Arquivos conferidos")
        fotografar("03-inicio")

        tocar("Ferramentas")
        tocar("Notas")
        ver("Nenhuma nota ainda")
        fotografar("04-notas-vazio")
        tocar("Nova nota")
        escrever(0, "Rascunho")
        fotografar("05-nota")
        tocar("Salvar")
        tocar("Rascunho")
        tocar("Apagar")
        ver("Apagar esta nota?")
        confirmar("Apagar")
        ver("Nenhuma nota ainda")
        voltar()
        tocar("Kit")

        tocar("Ajustes")
        ver("/storage/emulated/0/Bornal")
        fotografar("06-ajustes")
        tocar("Riscos e responsabilidade")
        ver("Isto não é atendimento médico")
        fotografar("06-riscos")
        voltar()
        tocar("Copiar tudo")
        ver("Conecte o pendrive")
        fotografar("07-copiar")
        voltar()
        tocar("Teste de velocidade")
        tocar("Começar")
        assertTrue("o teste de velocidade não terminou", aparelho.wait(Until.hasObject(By.pkg(PACOTE).text("Enviar resultado")), 120_000))
        fotografar("08-velocidade")
        // O resultado contou os quadros da tela.
        ver("Tela a ")
        voltar()
        // Os motores de voz de verdade respondem, com ou sem voz em português instalada.
        tocar("Voz")
        ver("Ritmo")
        tocar("Devagar")
        ver("Baixar mais vozes")
        fotografar("08-voz")
        voltar()
        tocar("Remover tudo")
        ver("Não dá para desfazer")
        fotografar("09-remover")
        cancelar()
        voltar()
        ver("Arquivos conferidos")
        Unit
    }
}

/** Em avião: cada função da Fase 1 abre, e SOCORRO chega à RCP em até 3 toques. */
@RunWith(AndroidJUnit4::class)
class KitSemInternet {
    @Test fun socorroEFerramentas() = prova {
        abrir()
        tocar("SOCORRO")
        fotografar("20-socorro")
        tocar("RCP: não respira")
        ver("Adulto")
        fotografar("21-rcp")
        voltar()
        tocar("Engasgou")
        ver("Passo 1 de")
        fotografar("22-passos")
        tocar("Próximo")
        ver("Passo 2 de")
        // Tocar no lado muda o passo; o volume, não.
        tocarEm(0.12f, 0.5f)
        ver("Passo 1 de")
        tocarEm(0.88f, 0.5f)
        ver("Passo 2 de")
        apertarVolume(mais = true)
        apertarVolume(mais = false)
        ver("Passo 2 de")
        voltar()
        voltar()
        tocar("Ferramentas")
        FERRAMENTAS.forEachIndexed { i, nome ->
            tocar(nome)
            verTela(nome)
            // O emulador está em inglês, e o app não.
            if (nome == "Emergência em outros países") ver("Afeganistão")
            // Em coreano, um sinal invisível mantém cada palavra inteira: a foto mostra se este Android o esconde mesmo.
            if (nome == "Frases de emergência") { tocar("Idioma: Espanhol"); tocar("Coreano"); tocar("Mostrar"); assertTrue("a frase não abriu", aparelho.wait(Until.gone(By.pkg(PACOTE).text("Mostrar")), 10_000)); fotografar("29-frase-em-coreano"); voltar(); verTela(nome) }
            fotografar("%d-%s".format(30 + i, nome.lowercase().replace(Regex("[^a-z]+"), "-")))
            voltar()
            ver("Ferramentas")
        }
    }

    private companion object {
        val FERRAMENTAS = listOf(
            "RCP", "Emergência em outros países", "Frases de emergência", "Respiração guiada", "Lanterna", "Apito", "Código Morse", "Bússola", "Sol e lua", "Mapa do céu",
            "Tratamento de água", "Distância do raio", "Barômetro", "Nível e altura", "Precipitação nuclear", "Conversor de unidades", "Farol", "Passar adiante", "Ficha médica", "Plano de família", "Mantimentos",
            "Paciência", "Sudoku", "Xadrez", "Damas",
        )
    }
}

/** Com a tela no tamanho de um tablet, que emulador.sh põe antes: abas ao lado, e a lista e o guia juntos, também depois de girar. */
@RunWith(AndroidJUnit4::class)
class EmTablet {
    /** O texto pode sair da tela entre achar e medir, quando o guia do lado está trocando. */
    private fun Robo.meio(texto: String): Point {
        repeat(5) { runCatching { return ver(texto).visibleCenter }.onFailure { if (it !is StaleObjectException) throw it }; aparelho.waitForIdle() }
        return ver(texto).visibleCenter
    }

    @Test fun deitadoEEmPe() = prova {
        abrir()
        ver("Buscar em tudo")
        assertTrue("os guias não estão ao lado de SOCORRO", meio("Primeiros socorros").x > aparelho.displayWidth / 2 && meio("SOCORRO").x < aparelho.displayWidth / 2)
        assertTrue("as abas não estão na lateral", meio("Ferramentas").x < aparelho.displayWidth / 8 && meio("Biblioteca").x < aparelho.displayWidth / 8)
        fotografar("80-tablet-inicio")
        tocar("Primeiros socorros")
        verTela("Primeiros socorros")
        // A lista rola sozinha, sem mexer no guia aberto ao lado.
        // Só a ponta dele no rodapé não conta: ali é a faixa de gestos do Android, e o robô não toca.
        fun aVista() = try { aparelho.findObject(By.pkg(PACOTE).text("Queimadura"))?.let { it.visibleBounds.bottom < aparelho.displayHeight * 9 / 10 } == true } catch (_: StaleObjectException) { false }
        repeat(16) { if (!aVista()) { aparelho.swipe(aparelho.displayWidth / 6, aparelho.displayHeight * 3 / 4, aparelho.displayWidth / 6, aparelho.displayHeight / 3, 40); aparelho.waitForIdle() } }
        assertTrue("o guia rolou junto com a lista", meio("Boca torta").x > aparelho.displayWidth / 3)
        tocar("Queimadura")
        assertTrue("o guia não abriu ao lado da lista", meio("Não faça").x > aparelho.displayWidth / 2)
        assertTrue("a lista saiu da tela", aparelho.findObjects(By.pkg(PACOTE).text("Queimadura")).any { it.visibleCenter.x < aparelho.displayWidth / 3 })
        fotografar("81-tablet-assunto")
        voltar()
        verInicio()
        tocar("SOCORRO")
        assertTrue("os telefones não estão ao lado das situações", meio("RCP: não respira").x > meio("Bombeiros").x)
        fotografar("82-tablet-socorro")
        tocar("Engasgou")
        ver("Passo 1 de")
        fotografar("83-tablet-passos")
        voltar()
        voltar()
        for ((i, aba) in listOf("Biblioteca", "Mapa", "Perguntar", "Ferramentas").withIndex()) { tocar(aba); verInicio(); fotografar("%d-tablet-%s".format(84 + i, aba.lowercase())) }
        tocar("Kit")
        aparelho.executeShellCommand("wm size 1600x2560")
        ver("Buscar em tudo")
        assertTrue("em pé, os guias vão para baixo de SOCORRO", aparelho.wait(Until.hasObject(By.pkg(PACOTE).text("Primeiros socorros")), 10_000) && meio("Primeiros socorros").y > meio("SOCORRO").y)
        fotografar("88-tablet-em-pe")
    }
}

/** O mesmo passeio em qualquer versão. Quem lê a conta dos quadros é emulador.sh, para comparar a nova com a anterior na mesma máquina. */
@RunWith(AndroidJUnit4::class)
class Passeia {
    @Test fun pelasAbas() = prova {
        abrir()
        ver("SOCORRO")
        SystemClock.sleep(3_000)
        aparelho.executeShellCommand("dumpsys gfxinfo $PACOTE reset")
        repeat(2) {
            for (aba in listOf("Ferramentas", "Biblioteca", "Kit")) {
                tocar(aba)
                medirQuadros(aba) { for (paraBaixo in listOf(true, true, false, false)) rolar(paraBaixo) }
            }
            tocar("SOCORRO")
            ver("Engasgou")
            voltar()
        }
        dizerMedidas()
    }
}

/** Com as animações ligadas: o cartão do assunto vira a tela dele, segue para um guia e, na volta, está de novo no lugar. */
@RunWith(AndroidJUnit4::class)
class AbreAssunto {
    @Test fun idaEVolta() = prova {
        abrir()
        val papel = corAoLado("Abrigo e fogo")
        tocar("Abrigo e fogo")
        verTela("Abrigo e fogo")
        fotografar("23-assunto")
        tocar("Fazer fogo")
        ver("Montar")
        voltar()
        verTela("Dormir no frio")
        voltar()
        verInicio()
        // Perto do alto da tela o cartão clareia um pouco, e um fio de rolagem já muda a leitura: vale a mesma cor com folga, longe da do fundo.
        val depois = corAoLado("Abrigo e fogo")
        assertTrue("o cartão não voltou ao lugar: era ${Integer.toHexString(papel)}, veio ${Integer.toHexString(depois)}", depois.parece(papel))
        fotografar("24-de-volta")

        // Guia salvo aparece no Início, abre dali e sai de lá quando a pessoa tira.
        tocar("Abrigo e fogo")
        tocar("Fazer fogo")
        tocar("Salvar no Início")
        voltar()
        voltar()
        ver("Guias salvos")
        fotografar("25-guias-salvos")
        tocar("Fazer fogo")
        tocar("Tirar do Início")
        voltar()
        verInicio()
        assertFalse("o guia tirado continuou no Início", haNaTela("Guias salvos"))
    }
}

/** O widget é desenhado pela tela inicial, em outro programa, que só aceita parte das peças do Android: só ali se vê se ele abre. */
@RunWith(AndroidJUnit4::class)
class PoeWidget {
    @Test fun naTelaInicial() = prova {
        abrir()
        tocar("Ajustes")
        tocar("Pôr o widget na tela inicial")
        porOWidget()
        fotografar("26-widget")
        noEscuro { verNoWidget("Lanterna"); fotografar("27-widget-escuro") }
        verNoWidget("Socorro")
        tocarNoIcone("Socorro")
        ver("RCP: não respira")
        fotografar("28-socorro-pelo-widget")
        voltar()
        verNoWidget("Bornal")
        tocarNoIcone("Bornal")
        // Como no ícone do app: volta para onde a pessoa estava.
        ver("Pôr o widget na tela inicial")
        Unit
    }
}

/** "Fulano parou", o aviso do Android por cima de tudo: com ele na tela o robô não vê o app, e tem de dispensá-lo sozinho. Quem cai aqui é o Ajustes do Android. */
@RunWith(AndroidJUnit4::class)
class DispensaAviso {
    @Test fun deOutroPrograma() = prova {
        val aviso = By.res("android", "aerr_close")
        abrir()
        ver("Ferramentas")
        // Sem isto, do Android 10 ao 17 o aviso só vem quando o programa cai de novo em pouco tempo (AppErrors.java). Em "secure", este nome não vale.
        aparelho.executeShellCommand("settings put global $AVISAR_LOGO 1")
        try {
            // Aberto por cima do Bornal, e não atrás dele: lá o Android pode congelar o programa, e congelado ele não cai.
            aparelho.executeShellCommand("am start -W -a android.settings.SETTINGS")
            val processo = aparelho.executeShellCommand("pidof com.android.settings").trim().substringBefore(' ')
            assertTrue("o Ajustes do Android não abriu", processo.isNotEmpty())
            aparelho.executeShellCommand("am crash $processo")
            assertTrue("o aviso do Android não apareceu: assim a prova não prova nada", aparelho.wait(Until.hasObject(aviso), 30_000))
            fotografar("29-aviso-do-android")
            ver("Ferramentas")
            assertFalse("o robô viu o app sem dispensar o aviso", aparelho.hasObject(aviso))
            // Não basta ver: o toque também tem de chegar ao app.
            tocar("Ferramentas")
            ver("Emergência em outros países")
            fotografar("29-aviso-dispensado")
        } finally {
            aparelho.executeShellCommand("settings delete global $AVISAR_LOGO")
        }
    }

    private companion object { const val AVISAR_LOGO = "show_first_crash_dialog" }
}

/** Os livros com um leitor de tela ligado, como quem não enxerga usa: cada página tem de se mostrar por ter sido conferida, e não porque o prazo acabou. */
@RunWith(AndroidJUnit4::class)
class LivroNoLeitorDeTela {
    @Test fun todaPaginaChegaConferida() = LeitorDeProva.comEleLigado {
        Robo().run {
            val antes = registro().size
            repeat(2) {
                encerrar()
                abrir()
                ver("Arquivos conferidos")
                tocar("Biblioteca")
                tocar("Livro de prova")
                repeat(ABERTURAS) {
                    tocar("Abrir a página inicial")
                    LeitorDeProva.ouvir("Ferva a água.")
                    voltar()
                }
            }
            val paginas = registro().drop(antes)
            assertTrue("Só ${paginas.size} páginas no registro", paginas.size >= 2 * ABERTURAS)
            assertEquals("Páginas mostradas sem conferir", emptyList<String>(), paginas.filterNot { it.endsWith("lista conferida: true") })
        }
    }

    private fun Robo.registro() = aparelho.executeShellCommand("logcat -d -v raw -s BornalLeitor:I").lines().filter { it.startsWith("Página mostrada") }

    private companion object { const val ABERTURAS = 12 }
}

/** O "voltar" dado logo depois de fechar a pergunta do link de fora volta uma página, sempre. Só repetindo se vê: o registro de teclas do Android diz quem ficou com ele. */
@RunWith(AndroidJUnit4::class)
class VoltaNoLivro {
    @Test fun voltarDepoisDaPerguntaNuncaSePerde() = prova {
        abrir()
        ver("Arquivos conferidos")
        tocar("Biblioteca")
        tocar("Livro de prova")
        tocar("Abrir a página inicial")
        val perdidos = (1..20).filter {
            tocar("Ir ao abrigo")
            tocar("Link de fora")
            ver("https://example.com/fora")
            cancelar()
            voltar()
            val voltou = apareceu("Ferva a água.")
            if (!voltou) { anotarTeclas("voltar $it"); voltar(); ver("Ferva a água.") }
            !voltou
        }
        assertEquals("Vezes em que o voltar se perdeu", emptyList<Int>(), perdidos)
    }
}

/** Livro, PDF e projeto de prova, que emulador.sh põe na pasta como a pessoa faria pelo gerenciador de arquivos. */
@RunWith(AndroidJUnit4::class)
class LeBiblioteca {
    @Test fun livroPdfEProjeto() = prova {
        abrir()
        ver("Arquivos conferidos")
        // Busca única: guia primeiro, livro e documento depois.
        escrever(0, "cascav")
        tocar("cascavel")
        verLegivel("Serpente com chocalho.")
        fotografar("60-achado-no-livro")
        voltar()
        escrever(0, "")

        tocar("Biblioteca")
        fotografar("61-biblioteca")
        tocar("Livro de prova")
        fotografar("62-livro")
        tocar("Abrir a página inicial")
        ver("Ferva a água.")
        fotografar("63-pagina")
        tocar("Marcar a página")
        tocar("Tirar a marca")
        tocar("Procurar na página")
        escrever(0, "ferva")
        ver("1 de 1")
        fecharProcura("Procurar na página")
        tocar("Ir ao abrigo")
        ver("Folhas secas.")
        verPagina(PAPEL_DE_DIA, TINTA_DE_DIA)
        fotografar("64-pagina-de-dia")
        // Com o livro aberto, a noite chega: a página troca junto, e o modo escuro que ela mesma traz não se mete.
        noEscuro {
            ver("Folhas secas.")
            verPagina(PAPEL_DA_NOITE, TINTA_DA_NOITE)
            fotografar("64-pagina-a-noite")
        }
        ver("Folhas secas.")
        verPagina(PAPEL_DE_DIA, TINTA_DE_DIA)
        tocar("Link de fora")
        ver("https://example.com/fora")
        cancelar()
        voltar()
        ver("Ferva a água.")
        // Seguir um link com a procura aberta a fecha, e o "voltar" já volta a página.
        tocar("Procurar na página")
        escrever(0, "ferva")
        ver("1 de 1")
        esperarABarraSubir()
        tocar("Ir ao abrigo")
        ver("Folhas secas.")
        verProcuraFechada("Procurar na página")
        voltar()
        ver("Ferva a água.")
        voltar()
        semSairParaARede()
        voltar()

        tocar("manual.pdf")
        ver("Página 1 de 2")
        verFolha()
        fotografar("65-pdf")
        // Antes do Android 15, o sistema não lê o que está escrito no PDF: o app não oferece o que não sabe fazer.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            tocar("Procurar no PDF")
            escrever(0, "gerador")
            ver("1 página com este texto")
            verPalavraNoPdf("65-pdf-achado")
            fecharProcura("Procurar no PDF")
        } else {
            assertFalse("há um botão de procura que não funciona", haNaTela("Procurar no PDF"))
        }
        voltar()
        tocar("projeto.zip")
        tocar("fonte")
        tocar("principal.c")
        ver("bornal_prova")
        fotografar("66-codigo")
        voltar()
        voltar()
        escrever(0, "bornal_prova")
        ver("principal.c")
        fotografar("67-busca-no-codigo")
        voltar()
        tocar("Espaço e discos")
        ver("Livro de prova")
        fotografar("68-espaco")
        voltar()
        Unit
    }

    /**
     * No Android 15, a página às vezes chegava sem texto para o leitor de tela: uma vez em cada quatro quando ela vinha por um apelido, uma em cada dez quando vinha direto.
     * Só repetindo muito se vê, com o app recém-aberto e com ele já quente.
     */
    @Test fun paginaInicialSempreChega() = prova {
        repeat(3) {
            encerrar()
            abrir()
            ver("Arquivos conferidos")
            tocar("Biblioteca")
            tocar("Livro de prova")
            repeat(12) {
                tocar("Abrir a página inicial")
                ver("Ferva a água.")
                voltar()
            }
        }
        voltar()
        Unit
    }

    /** Sem código nenhum, como a Wikipédia e quase todo livro do catálogo: a página vai até o pé da tela, e a última linha para acima da barra de gestos. */
    @Test fun livroDeWiki() = prova {
        abrir()
        ver("Arquivos conferidos")
        tocar("Biblioteca")
        tocar("Wiki de prova")
        tocar("Abrir a página inicial")
        ver("Linha 1 do artigo.")
        verLetrasNoPe(TINTA_DE_DIA)
        fotografar("64-wiki")
        verFimDaPagina("Fim da página.")
        fotografar("64-wiki-no-fim")
        voltar()
        voltar()
        Unit
    }

    private companion object {
        // Do tema do app, em Tema.kt.
        val PAPEL_DE_DIA = Color.rgb(0xF6, 0xF0, 0xE3)
        val TINTA_DE_DIA = Color.rgb(0x1B, 0x1D, 0x17)
        val PAPEL_DA_NOITE = Color.rgb(0, 0, 0)
        val TINTA_DA_NOITE = Color.rgb(0xF3, 0xEE, 0xDF)
    }

    private fun Robo.semSairParaARede() {
        val chegadas = AtomicInteger()
        ServerSocket(38917, 50, InetAddress.getByName("127.0.0.1")).use { porta ->
            thread(isDaemon = true) { runCatching { while (true) porta.accept().use { chegadas.incrementAndGet() } } }
            // O vigia funciona? Sem isto, zero não provaria nada.
            Socket("127.0.0.1", 38917).close()
            SystemClock.sleep(500)
            assertEquals(1, chegadas.get())
            escrever(0, "red")
            tocar("Rede")
            // O navegador embutido que vem no Android 10 não deixa tirar voz e vídeo da página: nele o app não roda código nenhum.
            ver(if (Build.VERSION.SDK_INT > Build.VERSION_CODES.Q) "Tentativas feitas" else "Código parado")
            SystemClock.sleep(8_000)
            fotografar("64-tentou-sair")
            assertEquals("uma página do livro saiu para a rede", 1, chegadas.get())
        }
        voltar()
    }
}

/** Um cartão de memória de mentira, feito pelo próprio Android. O livro passa para ele, abre de lá, sai com ele e volta com ele. */
@RunWith(AndroidJUnit4::class)
class UsaCartao {
    @Test fun passaTiraEPoeDeVolta() = prova {
        val volume = InstrumentationRegistry.getArguments().getString("volume")!!
        val noCartao = InstrumentationRegistry.getArguments().getString("pasta")!! + "/biblioteca/prova.zim"
        val noCelular = "/storage/emulated/0/Bornal/biblioteca/prova.zim"
        abrir()
        ver("Arquivos conferidos")
        tocar("Biblioteca")
        tocar("Espaço e discos")
        ver("Cartão de memória")
        // Como o app vem, com "No celular" marcado, passar um arquivo ao cartão também tem de valer.
        tocarNoQueComeca("Passar tudo para o cartão")
        verArquivo(noCartao, true)
        verEm("Passar tudo para o celular", 60_000)
        tocarNoQueComeca("Passar tudo para o celular")
        verArquivo(noCelular, true)
        verEm("Passar tudo para o cartão", 60_000)
        tocar("No cartão")
        tocarNoQueComeca("Passar tudo para o cartão")
        verArquivo(noCartao, true)
        verArquivo(noCelular, false)
        verEm("Passar tudo para o celular", 60_000)
        fotografar("69-cartao")
        voltar()
        tocar("Livro de prova")
        tocar("Abrir a página inicial")
        ver("Ferva a água.")
        voltar()
        voltar()
        // Com o livro aberto há pouco e o app na tela, o cartão sai.
        mudarOCartao(volume, por = false)
        abrir()
        tocar("Biblioteca")
        tocar("Espaço e discos")
        ver("O cartão não está no celular")
        fotografar("69-cartao-fora")
        mudarOCartao(volume, por = true)
        verEm("Passar tudo para o celular", 60_000)
        tocar("No celular")
        tocarNoQueComeca("Passar tudo para o celular")
        verArquivo(noCelular, true)
        verArquivo(noCartao, false)
        voltar()
        tocar("Livro de prova")
        tocar("Abrir a página inicial")
        ver("Ferva a água.")
        voltar()
        voltar()
        Unit
    }
}

/** Só com o que vem no APK: o mapa-múndi aparece e a tela diz o que falta. */
@RunWith(AndroidJUnit4::class)
class AbreMapa {
    @Test fun mundo() = prova {
        abrir()
        tocar("Mapa")
        ver("Falta o mapa do seu estado")
        verMundo()
        fotografar("80-mundo")
        tocar("Baixar mapas")
        fotografar("81-baixar-sem-internet")
        ver("Tentar de novo")
        Unit
    }
}

/** Com os pacotes da Bahia na pasta e o GPS do emulador em Itaberaba: busca, soro, hospital mais perto e caminho até ele. */
@RunWith(AndroidJUnit4::class)
class UsaMapa {
    @Test fun ateOHospital() = prova {
        abrir()
        ver("Arquivos conferidos")
        tocar("Mapa")
        // O mapa que acabou de chegar já aparece, sem procurar no Brasil inteiro.
        verMapaDesenhado()
        fotografar("82-mapa-no-estado")
        Log.i("Medida", "de volta à aba, o mapa reapareceu em ${sairEVoltarAoMapa("Kit", "82-mapa-de-volta")} ms")
        escrever(0, "Itaberaba")
        ver("Cidade")
        fotografar("82-busca-de-lugar")
        escrever(0, "")
        tocar("Soro antiveneno")
        tocar("Lista dos mais perto")
        tocar("Usar minha posição")
        permitir()
        ver("A partir de onde você está")
        ver("Atende:")
        fotografar("83-soro")
        voltar()
        tocar("Soro antiveneno")
        tocar("Hospital")
        tocar("Lista dos mais perto")
        ver("A partir de onde você está")
        tocar("Ir até lá")
        // Cada meio usa outra regra do roteador: um pode falhar sozinho.
        for (meio in listOf("De bicicleta", "De carro", "A pé")) irDe(meio)
        verCaminhoInteiro()
        fotografar("84-caminho")
        tocar("Passo a passo")
        ver("Depois de")
        fotografar("84-passo-a-passo")
        voltar()
        // A volta sai do hospital: ver o caminho pode, ser guiado de longe não.
        tocarNoIcone("Inverter a ida e a volta")
        ver("Ponto de partida")
        ver("Você não está no começo")
        verCaminhoInteiro()
        fotografar("84-volta")
        tocarNoIcone("Inverter a ida e a volta")
        ver("Saindo de onde estou")
        tocar("Começar")
        permitir()
        ver("Chegada às")
        verMapaDesenhado()
        // A seta fica parada na tela, e o mapa corre por baixo dela.
        assertNotNull("o mapa não prendeu a pessoa na tela", aparelho.wait(Until.findObject(By.pkg(PACOTE).desc("Você está aqui")), 30_000))
        fotografar("85-navegando")
        val paradaEm = andando(CAMINHO, 5f) {
            fun seta() = aparelho.findObject(By.pkg(PACOTE).desc("Você está aqui"))?.visibleBounds
            val parada = checkNotNull(seta()) { "a seta sumiu do mapa" }
            // As ruas são as de verdade: depois de cada esquina, a instrução é a da próxima.
            for ((rua, foto) in listOf("Rua Itacira" to "85-na-avenida", "Avenida Brigadeiro Eduardo Gomes" to "85-na-rua-itacira")) {
                assertTrue("não passou da esquina: falta $rua", aparelho.wait(Until.hasObject(By.pkg(PACOTE).textContains(rua)), 60_000))
                Log.i("Medida", "navegando: o mapa mudou ${contarPassosDoMapa(4_000)} vezes em 4 segundos, com 4 leituras do GPS")
                fotografar(foto)
                assertEquals("a seta saiu do lugar", parada, seta())
            }
            tocar("Parar")
        }
        // Sem guia, o mapa volta a ficar deitado e com o norte para cima.
        verMapaDesenhado()
        verMapaDeitado(paradaEm)
        fotografar("86-depois-de-parar")
    }

    private companion object {
        /** Do centro de Itaberaba, pela BA-046 e pela Avenida Lençóis Barbosa, até o meio da Rua Itacira. */
        val CAMINHO = listOf(Lugar(-12.527600, -40.307004), Lugar(-12.528217, -40.307222), Lugar(-12.528109, -40.307588), Lugar(-12.529372, -40.308813))
    }
}

/** Na rede Wi-Fi do emulador. Depois disto, emulador.sh visita a página de fora, com a tela apagada. */
@RunWith(AndroidJUnit4::class)
class LigaFarol {
    @Test fun naRedeAtual() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Farol")
        assertTrue("o app não viu a rede Wi-Fi", aparelho.wait(Until.gone(By.pkg(PACOTE).textContains("Nenhuma rede local agora")), 20_000))
        tocar("Ligar na rede Wi-Fi atual")
        permitir()
        ver("Aponte a câmera")
        fotografar("70-farol")
    }
}

/** O recado deixado pela página aparece no app; o próprio aparelho se visita como se fosse outro Bornal; e o Farol desliga. */
@RunWith(AndroidJUnit4::class)
class UsaFarol {
    @Test fun muralReceberEDesligar() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Farol")
        tocar("Mural de recados")
        ver("Recado de prova")
        fotografar("71-mural")
        voltar()
        voltar()
        tocar("Passar adiante")
        tocar("Receber de outro Bornal")
        escrever(0, "127.0.0.1:8080")
        tocar("Abrir")
        ver("Livro de prova")
        ver("Já está neste celular")
        fotografar("72-receber")
        voltar()
        voltar()
        voltar()
        tocar("Farol")
        tocar("Desligar o Farol")
        ver("Ligar na rede Wi-Fi atual")
        Unit
    }
}

/** Outra pessoa, com o mesmo núcleo do app, do outro lado: sala aberta, contato por código, mensagem cifrada e recibo. */
@RunWith(AndroidJUnit4::class)
class UsaConversa {
    private val bia = Identidade.nova()
    private val malote = Malote { SystemClock.elapsedRealtime() }
    private val cartas = Collections.synchronizedList(mutableListOf<Recebida>())
    private var ultimoErro: Throwable? = null

    /** Um encontro, como dois celulares que se acham na mesma rede. */
    private fun encontrar() = runCatching {
        Socket("127.0.0.1", PortaDeConversa.PORTAS.first).use {
            it.soTimeout = 5_000
            Encontro(malote, 4242, aoReceber = { envelope, _ -> (envelope.para(bia) ?: envelope.naSala())?.let(cartas::add) }).conversar(it.getInputStream(), it.getOutputStream(), chamei = true)
        }
    }.onFailure { ultimoErro = it }

    private fun esperar(oQue: String, qual: (Carta) -> Boolean): Recebida {
        val fim = SystemClock.uptimeMillis() + 30_000
        while (SystemClock.uptimeMillis() < fim) {
            cartas.toList().firstOrNull { qual(it.carta) }?.let { return it }
            encontrar(); SystemClock.sleep(500)
        }
        throw AssertionError("Não chegou à outra pessoa: $oQue", ultimoErro)
    }

    @Test fun comOutraPessoa() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Conversa por perto")
        ver("Desligada: nada é enviado nem recebido.")
        assertTrue("a porta estava aberta com a conversa desligada", runCatching { Socket("127.0.0.1", PortaDeConversa.PORTAS.first).close() }.isFailure)
        escrever(0, "Ana")
        tocar("Ligar a conversa")
        permitirTudo()
        ver("Conversa por perto ligada")
        fotografar("73-conversa")

        malote.guardar(Envelope.paraTodos(bia, Carta(Especie.TEXTO, System.currentTimeMillis(), "Bia", "Água na praça")), minha = true)
        encontrar()
        tocar("Sala aberta")
        ver("Água na praça")
        escrever(0, "Obrigada pelo aviso")
        tocar("Mandar")
        assertEquals("Ana", esperar("a mensagem da sala") { it.texto == "Obrigada pelo aviso" }.carta.nome)
        fotografar("74-sala")
        voltar()

        tocar("Ler código de alguém")
        // A tela de onde se vem também tem um campo, o do nome.
        ver("Ou cole o código aqui")
        escrever(0, bia.cartao.paraQr("Bia"))
        tocar("Usar este código")
        ver("Nenhuma mensagem ainda.")
        escrever(0, "Onde você está?")
        tocar("Mandar")
        val ana = esperar("a mensagem particular") { it.texto == "Onde você está?" }.de
        malote.guardar(Envelope.particular(bia, ana, Carta(Especie.TEXTO, System.currentTimeMillis(), "Bia", "No abrigo da escola", Ponto(-12.97, -38.51, 9, System.currentTimeMillis()))), minha = true)
        encontrar()
        ver("No abrigo da escola")
        ver("Ver no mapa")
        esperar("o recibo") { it.especie == Especie.RECIBO }
        fotografar("75-particular")
        voltar()

        // A câmera do emulador é falsa: aqui só se prova que abrir o leitor não derruba o app.
        tocar("Ler código de alguém")
        if (haNaTela("Usar a câmera")) { tocar("Usar a câmera"); permitirTudo() }
        SystemClock.sleep(4_000)
        ver("Ou cole o código aqui")
        fotografar("76-ler-codigo")
        voltar()

        tocar("Meu código")
        ver("Seus números, para conferir de longe:")
        ver(ana.codigo)
        voltar()
        tocar("Desligar a conversa")
        ver("Desligada: nada é enviado nem recebido.")
        voltar()

        tocar("Socorro por Bluetooth")
        // Em modo avião o Bluetooth costuma ficar desligado: a tela tem de oferecer só o que o rádio permite agora.
        ver(when (bluetoothLigado()) { null -> "Este aparelho não tem o Bluetooth necessário"; false -> "Ligar o Bluetooth"; true -> "Pedir socorro por Bluetooth" })
        fotografar("77-sinal")
        voltar()
        tocar("Etiqueta NFC da ficha")
        ver("Quem encostar o celular na etiqueta")
        fotografar("78-etiqueta")

        // A posição que ela mandou, no mapa.
        abrir()
        tocar("Ferramentas")
        tocar("Conversa por perto")
        tocar("Bia")
        tocar("Ver no mapa")
        SystemClock.sleep(5_000)
        fotografar("79-bia-no-mapa")
        Unit
    }
}

/** Modo Pane, Ensaio e Guardião, com os livros, o mapa e o modelo que os outros testes deixaram na pasta. */
@RunWith(AndroidJUnit4::class)
class UsaPreparo {
    @Test fun paneEnsaioEGuardiao() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Modo Pane")
        ver("O que muda")
        tocar("Ligar o Modo Pane")
        permitir()
        ver("Modo Pane ligado")
        ver("Saia do perigo")
        fotografar("86-pane")
        tocar("Saia do perigo: fogo, água, fio, gás, parede rachada.")
        abrir()
        // O modo e o passo feito sobrevivem ao app reaberto.
        tocar("Modo Pane ligado")
        tocar("Desligar o Modo Pane")
        ver("O que muda")
        voltar()

        tocar("Ferramentas")
        tocar("Ensaio de pane")
        tocar("Começar o ensaio")
        verEm("Funciona sem internet", 400_000)
        fotografar("87-ensaio")
        // Estes têm de funcionar em qualquer aparelho com os arquivos no lugar; o resto depende do emulador.
        for (prova in listOf("Guias e triagem", "Livros", "Arquivos do kit", "Mapa", "Busca de lugares", "Cálculo de rota", "Resposta da IA", "Ficha, plano e notas", "Nada usou a internet")) verPronto(prova)
        fotografar("88-ensaio-fim")
        voltar()

        tocar("Guardião do kit")
        ver("de 100")
        fotografar("89-guardiao")
        tocar("Conferir tudo agora")
        verEm("Última conferência", 200_000)
        ver("Nenhum arquivo faltando ou estragado.")
        fotografar("90-guardiao-fim")
        Unit
    }
}

/** O cofre com um PDF escolhido pela tela do próprio Android, e a cópia de segurança que vai e volta. */
@RunWith(AndroidJUnit4::class)
class UsaCofre {
    private val nome = "Apolice de prova.pdf"

    @Test fun guardaMostraCopiaETraz() = prova {
        val original = porNosDownloads(nome) { saida ->
            PdfDocument().run {
                val folha = startPage(PdfDocument.PageInfo.Builder(300, 400, 1).create())
                folha.canvas.drawText("Apólice 123", 40f, 80f, Paint().apply { textSize = 24f })
                finishPage(folha); writeTo(saida); close()
            }
        }
        try {
            abrir()
            tocar("Ferramentas")
            tocar("Cofre de documentos")
            escrever(0, SENHA); escrever(1, SENHA)
            tocar("Criar o cofre")
            ver("O cofre está vazio.")
            tocar("Adicionar arquivos")
            escolherNoAndroid(nome)
            ver("1 documento guardado.")
            tocar(nome)
            ver("Página 1 de 1")
            tocar("Mudar o nome")
            escrever(0, "Apólice da casa")
            tocar("Salvar")
            ver("Apólice da casa")
            voltar()

            tocar("Salvar cópia em arquivo")
            salvarNoAndroid()
            verNaHora("Cópia feita e conferida", 60_000)
            tocar("Fechar o cofre")
            escrever(0, "senha errada")
            tocar("Abrir")
            ver("Esta senha não abre o cofre.")
            escrever(0, SENHA)
            tocar("Abrir")
            tocar("Apólice da casa")
            tocar("Apagar documento")
            tocar("Apagar")
            ver("O cofre está vazio.")
            tocar("Trazer cópia de segurança")
            escrever(0, SENHA)
            tocar("Trazer")
            escolherNoAndroid("Bornal-cofre-")
            verNaHora("1 documento novo no cofre.", 60_000)
            tocar("Apólice da casa")
            ver("Página 1 de 1")
            verEscondida("91-cofre")
        } finally {
            // A cópia do cofre é apagada por emulador.sh.
            original()
        }
    }
}

@RunWith(AndroidJUnit4::class)
class CriaDados {
    @Test fun notaESenha() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Notas")
        tocar("Nova nota")
        escrever(0, NOTA)
        tocar("Salvar")
        ver(NOTA)
        voltar()
        tocar("Kit")
        tocar("Ajustes")
        tocar("Escolher senha")
        escrever(0, SENHA)
        escrever(1, SENHA)
        tocar("Guardar senha")
        ver("Última cópia")
        Unit
    }
}

@RunWith(AndroidJUnit4::class)
class ConfereDados {
    @Test fun depoisDeAtualizar() = prova {
        abrir()
        ver("Novidades da versão")
        ver("Arquivos conferidos")
        fotografar("10-depois-de-atualizar")
        tocar("Fechar")
        tocar("Ferramentas")
        tocar("Notas")
        ver(NOTA)
        voltar()
        tocar("Kit")
        tocar("Ajustes")
        ver("Última cópia")
        Unit
    }
}

/** Depois de desinstalar e instalar de novo: a pasta ficou, e a senha abre os dados. */
@RunWith(AndroidJUnit4::class)
class RestauraDados {
    @Test fun comASenha() = prova {
        abrir()
        ver("Encontrei seus dados pessoais")
        // O primeiro campo da tela é a busca.
        escrever(1, SENHA)
        tocar("Abrir")
        fotografar("11-restaurar")
        tocar("Ferramentas")
        tocar("Notas")
        ver(NOTA)
        Unit
    }
}

/** Android 10 e 11 sempre pedem confirmação: a pessoa toca no app e depois no aviso do sistema. */
@RunWith(AndroidJUnit4::class)
class ConfirmaAtualizacao {
    @Test fun comUmToque() = prova {
        abrir()
        tocar("Atualizar agora")
        val instalar = By.res("android:id/button1")
        assertTrue("o sistema não pediu a confirmação", aparelho.wait(Until.hasObject(instalar), 30_000))
        fotografar("12-confirmar")
        aparelho.findObject(instalar).click()
        aparelho.waitForIdle()
        Unit
    }
}

/** Pede um mapa e a versão nova, perde a internet, fecha o app e apaga a tela. Quem devolve a internet e confere se tudo chega é emulador.sh. */
@RunWith(AndroidJUnit4::class)
class PedeDownloadEFecha {
    @Test fun eGuardaOCelular() = prova {
        abrir()
        tocar("Ajustes")
        // Sem a busca automática, só o pedido da pessoa pode trazer a versão nova. A internet só chega depois disso.
        desligar("Atualizar sozinho")
        ligarAInternet()
        voltar()
        tocar("Mapa")
        tocar("Baixar mapas")
        // Sem rolar: a lista chega de repente, e o robô, já rolando, passaria do título dela.
        verNaHora("Escolha o estado", 90_000)
        tocar("Espírito Santo")
        comecarABaixar("Baixar ruas, lugares", "ruas-es")
        cortarAInternet()
        // Do Android 13 em diante, o app pede para mostrar o andamento nos avisos.
        permitir()
        fotografar("97-baixando-mapa")
        voltar()
        tocar("Kit")
        tocar("Ajustes")
        tocar("Procurar agora")
        ver("Sem internet agora")
        fotografar("98-sem-internet")
        fecharEApagarATela()
    }
}

/** Fecha o app e apaga a tela com um download grande no meio. O resto dele chega sem ninguém olhando. */
@RunWith(AndroidJUnit4::class)
class FechaBaixando {
    @Test fun eGuardaOCelular() = prova {
        abrir()
        tocar("Mapa")
        tocar("Baixar mapas")
        verNaHora("Espírito Santo", 90_000)
        ver("Outros estados")
        tocar("Minas Gerais")
        comecarABaixar("Baixar ruas, lugares", "ruas-mg")
        fecharEApagarATela()
    }
}

/** O pacote de verdade, da Release "voz": baixa, passa a ser a voz em uso, dá a amostra e lê um passo de SOCORRO. */
@RunWith(AndroidJUnit4::class)
class BaixaVoz {
    @Test fun eOuveUmPasso() = prova {
        abrir()
        tocar("Ajustes")
        tocar("Voz")
        ver("Companheira é a voz do Bornal")
        fotografar("96-voz-antes")
        comecarABaixar("Baixar (", "voz-natural", "ia", pequeno = true)
        permitir()
        verEm("Apagar (", 300_000)
        ver("Em uso")
        fotografar("96-voz-em-uso")
        tocar("Companheira")
        ouvirGravacao()
        voltar()
        voltar()
        tocar("SOCORRO")
        tocar("Engasgou")
        ver("Passo 1 de")
        tocar("Próximo")
        ouvirGravacao()
        ver("Passo 2 de")
        fotografar("96-voz-no-passo")
    }
}

/**
 * O ditado baixado de verdade abre o motor no Android e ouve. O emulador não tem som: o certo é escrever nada e dizer que não ouviu.
 * Se o motor não abrisse, o aviso seria outro.
 */
@RunWith(AndroidJUnit4::class)
class BaixaDitado {
    @Test fun eAbreOMicrofone() = prova {
        abrir()
        tocar("Perguntar")
        tocar("Modelos de IA")
        ver("Baixe o ditado do Bornal")
        fotografar("97-ditado-antes")
        comecarABaixar("Baixar (411", "ditado", "ia", pequeno = true)
        permitir()
        verEm("Apagar o ditado", 420_000)
        fotografar("97-ditado-guardado")
        voltar()
        tocarNoIcone("Perguntar por voz")
        permitir()
        verEm("Pode falar", 60_000)
        fotografar("97-ditado-ouvindo")
        verEm("Não ouvi nada", 180_000)
        fotografar("97-ditado-silencio")
    }
}

/** O reconhecedor baixado de verdade abre no Android, olha uma foto de mamona e avisa que ela mata. A foto é posta na galeria pelo emulador.sh. */
@RunWith(AndroidJUnit4::class)
class BaixaPlantas {
    @Test fun eConheceAMamona() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Que planta é esta?")
        ver("Baixe o reconhecedor de plantas")
        fotografar("99-planta-antes")
        comecarABaixar("Baixar (3", "plantas", "ia", pequeno = true)
        permitir()
        verEm("Antes da primeira foto", 420_000)
        fotografar("99-planta-aceite")
        tocar("Entendi")
        ver("Foto engana")
        tocar("Escolher uma foto")
        escolherAFoto()
        fotografar("99-planta-enquadrar")
        tocar("Ver que planta é")
        verEm("venenosa", 240_000)
        fotografar("99-planta-veneno")
        ver("0800")
        ver("Ricinus communis")
        fotografar("99-planta-nome")
        tocar("Outra planta")
        ver("Fotografe de perto")
    }
}

/** O papel de verdade: a impressão do Android abre com a folha do Bornal e salva o PDF, com margem e texto. */
@RunWith(AndroidJUnit4::class)
class Imprime {
    @Test fun oGuiaEOAssuntoInteiro() = prova {
        abrir()
        tocar("Abrigo e fogo")
        tocar("Fazer fogo")
        ver("Montar")
        irAoFim()
        tocar("Imprimir ou salvar em PDF")
        val doGuia = salvarEmPdf("Fazer fogo", "31-papel-guia")
        assertTrue("$doGuia folhas", doGuia in 1..4)
        voltar()
        verTela("Abrigo e fogo")
        irAoFim()
        tocar("Imprimir este assunto inteiro")
        val doAssunto = salvarEmPdf("Abrigo e fogo", "32-papel-assunto")
        assertTrue("$doAssunto folhas", doAssunto > doGuia + 4)
    }

    @Test fun oPlanoEmBranco() = prova {
        abrir()
        tocar("Ferramentas")
        tocar("Plano de família")
        tocar("Imprimir ou salvar em PDF")
        assertEquals(1, salvarEmPdf("Plano de família", "33-papel-plano"))
        ver("Começar o plano")
    }
}

/** Um modelo minúsculo, que emulador.sh põe em ia/: prova que a biblioteca da IA abre, escreve e solta a memória. O que ele escreve não presta, e a conferência tem de barrar. */
@RunWith(AndroidJUnit4::class)
class UsaIa {
    @Test fun perguntaTraduzEMede() = prova {
        abrir()
        ver("Arquivos conferidos")
        tocar("Perguntar")
        tocar("Modelos de IA")
        fotografar("95-modelos")
        verEm("Rodando n", 120_000)
        tocar("Medir a velocidade")
        verEm("Primeira palavra em", 180_000)
        fotografar("96-velocidade-da-ia")
        voltar()

        escrever(0, "Fui picado por jararaca, o que faço?")
        tocarNoIcone("Perguntar")
        ver("Primeiro, siga o guia")
        verEm("Nova conversa", 180_000)
        fotografar("97-resposta")
        verRespostaSoDosGuias()
        tocar("Abrir: Picada de jararaca")
        ver("Passo 1 de")
        voltar()
        // A conversa continua lá, e o histórico guarda a pergunta.
        ver("Nova conversa")
        tocar("Histórico de perguntas")
        ver("Só neste celular, cifrado")
        ver("Fui picado por jararaca")
        voltar()
        tocar("Nova conversa")

        // Assunto que não está em guia nenhum: a IA responde de memória, e a tela diz isso.
        escrever(0, "Quem foi Lampião?")
        tocarNoIcone("Perguntar")
        verEm("Nova conversa", 180_000)
        // O modelo minúsculo pode não escrever palavra nenhuma: aí a tela diz isso.
        if (!haNaTela("A IA não respondeu")) { ver("de memória"); verAcima("Resposta da IA", 120_000) }
        fotografar("97b-conversa-livre")
        tocar("Nova conversa")

        tocar("Traduzir")
        escrever(0, "Onde fica o hospital?")
        tocarNoBotao("Traduzir")
        verEm("Ouvir a tradução", 180_000)
        fotografar("98-traducao")
        Unit
    }
}

/** Não reprova nada: deixa folhas de fotos para quem mexeu nas passagens olhar. Só roda quando pedida, com `[so telas mapas camera_lenta]`. */
@RunWith(AndroidJUnit4::class)
class FilmaPassagens {
    @Test fun emCameraLenta() = prova {
        abrir()
        filmar("90-kit-mapa") { tocarJa("Mapa") }
        filmar("91-mapa-baixar") { tocarJa("Baixar mapas") }
        filmar("92-baixar-mapa") { voltarJa() }
        filmar("93-mapa-ferramentas") { tocarJa("Ferramentas") }
        filmar("94-ferramentas-mapa") { tocarJa("Mapa") }
        filmar("95-mapa-kit") { tocarJa("Kit") }
        filmar("96-kit-ajustes") { tocarJa("Ajustes") }
        filmar("97-aparencia") { tocarJa("Escura") }
        filmar("98-ajustes-kit") { voltarJa() }
        filmar("99-kit-socorro") { tocarJa("SOCORRO") }
        filmar("99-socorro-kit") { voltarJa() }
        Unit
    }
}
