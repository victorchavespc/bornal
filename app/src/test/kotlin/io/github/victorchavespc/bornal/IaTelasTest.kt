package io.github.victorchavespc.bornal

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.victorchavespc.bornal.biblioteca.Baixa
import io.github.victorchavespc.bornal.biblioteca.Situacao
import io.github.victorchavespc.bornal.dados.FonteCitada
import io.github.victorchavespc.bornal.dados.Guardado
import io.github.victorchavespc.bornal.dados.PerguntaFeita
import io.github.victorchavespc.bornal.ia.Conversa
import io.github.victorchavespc.bornal.ia.EstadoDaIa
import io.github.victorchavespc.bornal.ia.Medida
import io.github.victorchavespc.bornal.ia.Modelo
import io.github.victorchavespc.bornal.ia.Modo
import io.github.victorchavespc.bornal.ia.Passo
import io.github.victorchavespc.bornal.nucleo.Guia
import io.github.victorchavespc.bornal.nucleo.LeituraDeFoto
import io.github.victorchavespc.bornal.nucleo.LinhaConferida
import io.github.victorchavespc.bornal.nucleo.LinhaLivre
import io.github.victorchavespc.bornal.nucleo.ModelosDeIa
import io.github.victorchavespc.bornal.nucleo.PacoteDeDitado
import io.github.victorchavespc.bornal.nucleo.Passagem
import io.github.victorchavespc.bornal.nucleo.Procedencia
import io.github.victorchavespc.bornal.nucleo.RespostaConferida
import io.github.victorchavespc.bornal.nucleo.Tema
import io.github.victorchavespc.bornal.nucleo.Tradutor
import io.github.victorchavespc.bornal.nucleo.emTexto
import io.github.victorchavespc.bornal.ui.AcoesFoto
import io.github.victorchavespc.bornal.ui.AcoesModelos
import io.github.victorchavespc.bornal.ui.AcoesPerguntar
import io.github.victorchavespc.bornal.ui.AcoesTradutor
import io.github.victorchavespc.bornal.ui.Aparencia
import io.github.victorchavespc.bornal.ui.DadosFoto
import io.github.victorchavespc.bornal.ui.DadosModelos
import io.github.victorchavespc.bornal.ui.DadosPerguntar
import io.github.victorchavespc.bornal.ui.DadosTradutor
import io.github.victorchavespc.bornal.ui.EstadoDoMicrofone
import io.github.victorchavespc.bornal.ui.PacoteNaTela
import io.github.victorchavespc.bornal.ui.TelaFoto
import io.github.victorchavespc.bornal.ui.TelaHistorico
import io.github.victorchavespc.bornal.ui.TelaModelos
import io.github.victorchavespc.bornal.ui.TelaPerguntar
import io.github.victorchavespc.bornal.ui.TelaTradutor
import io.github.victorchavespc.bornal.ui.rota
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "pt-rBR-w384dp-h1300dp-450dpi")
class IaTelasTest {
    private val regra = createComposeRule()
    @get:Rule val vitrine = Vitrine(regra)

    private fun mostrar(aparencia: Aparencia = Aparencia.AUTOMATICA, fonte: Float = 1f, tela: @Composable () -> Unit) = vitrine.mostrar(aparencia, fonte, tela)

    private fun fotografar(nome: String) = regra.onRoot().captureRoboImage("build/telas/ia-$nome.png")
    private fun aparece(texto: String) = regra.onAllNodesWithText(texto, substring = true).onFirst().performScrollTo().assertIsDisplayed()
    private fun naoAparece(texto: String) = assertTrue(texto, regra.onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isEmpty())

    private val e4b = Modelo("ia/gemma-4-e4b.litertlm", "Gemma 4 E4B", ModelosDeIa.E4B.tamanho, ModelosDeIa.E4B.id)
    private val pronta = EstadoDaIa.Pronta(e4b, Modo.PLACA_COM_RASCUNHO)
    private val jararaca = File("src/main/assets/guias/brasil/jararaca.txt").let { Guia.ler("jararaca", Tema.BRASIL, it.readText()) }
    private val trechos = listOf(
        Passagem(Procedencia.DeGuia("jararaca", 1), "Picada de jararaca: O que fazer", "Lave o local com água e sabão. Mantenha a pessoa deitada."),
        Passagem(Procedencia.DeLivro("biblioteca/m.zim", "Jararaca"), "Medicina, da Wikipédia: Jararaca", "Um texto."),
        Passagem(Procedencia.DeDocumento("biblioteca/documentos/manual.pdf", 11), "manual.pdf", "Outro texto."),
    )
    private val respondida = Conversa(
        3, "Meu irmão foi picado por jararaca, e agora?", passo = Passo.PRONTA, emergencia = jararaca, trechos = trechos, falaDepoisDoGuia = true,
        resposta = RespostaConferida(listOf(LinhaConferida("Lave o local com água e sabão.", listOf(1)), LinhaConferida("Mantenha a pessoa deitada.", listOf(1, 3)), LinhaConferida("Tome 1 comprimido de 500 mg.", listOf(2), "Tome 1 comprimido de 500 mg a cada 6 horas.")), cortadas = 2),
    )

    @Test fun inicioSemModeloOfereceBaixar() {
        var baixou = ""; var pergunta = ""
        mostrar { TelaPerguntar(DadosPerguntar(EstadoDaIa.SemModelo, microfone = EstadoDoMicrofone.FECHADO), AcoesPerguntar(baixar = { baixou = it.id }, perguntar = { pergunta = it })) }
        fotografar("sem-modelo")
        regra.onNodeWithText("Baixar Gemma 4 E4B", substring = true).performClick(); assertEquals(ModelosDeIa.E4B.id, baixou)
        regra.onNodeWithText("Como achar o sul de noite?").performScrollTo().performClick(); assertEquals("Como achar o sul de noite?", pergunta)
        regra.onNodeWithContentDescription("Perguntar por voz").assertIsDisplayed()
    }

    /** A tela só diz "pode falar" com o microfone aberto, e enviar continua à mão com o texto se formando. */
    @Test fun ditando() {
        var estado by mutableStateOf(EstadoDoMicrofone.PREPARANDO); var pergunta = ""; var parou = 0
        mostrar(Aparencia.ESCURA) { TelaPerguntar(DadosPerguntar(pronta, texto = if (estado == EstadoDoMicrofone.OUVINDO) "Quanta água guardar para quatro" else "", microfone = estado, forca = { 0.8f }), AcoesPerguntar(perguntar = { pergunta = it }, ouvir = { parou++ })) }
        fotografar("ditado-abrindo")
        regra.onNodeWithText("Abrindo o microfone. Espere.").assertIsDisplayed(); regra.onNodeWithText("Pode falar", substring = true).assertDoesNotExist()
        estado = EstadoDoMicrofone.OUVINDO; regra.waitForIdle()
        fotografar("ditado")
        regra.onNodeWithText("Pode falar. Pausas não atrapalham.").assertIsDisplayed()
        regra.onNodeWithContentDescription("Parar de ouvir").performClick(); assertEquals(1, parou)
        regra.onNodeWithContentDescription("Perguntar").performClick(); assertEquals("Quanta água guardar para quatro", pergunta)
    }

    @Test fun baixandoOModelo() {
        mostrar(Aparencia.ESCURA) { TelaPerguntar(DadosPerguntar(EstadoDaIa.SemModelo, baixa = Baixa(ModelosDeIa.E4B, Situacao.BAIXANDO, 1_200_000_000)), AcoesPerguntar()) }
        fotografar("baixando")
        naoAparece("Falta baixar a IA")
        // Sem reconhecimento de fala no aparelho, o microfone não aparece.
        assertTrue(regra.onAllNodesWithContentDescription("Perguntar por voz").fetchSemanticsNodes().isEmpty())
    }

    @Test fun guiaVemAntesEONumeroAbreAFonte() {
        val abertas = mutableListOf<String>(); var guia = ""; var numero = ""
        mostrar { TelaPerguntar(DadosPerguntar(pronta, respondida, lendo = false), AcoesPerguntar(abrirFonte = { abertas += it.rota() }, seguirGuia = { guia = it.id }, ligar = { numero = it })) }
        fotografar("resposta")
        val guiaEm = regra.onNodeWithText("Primeiro, siga o guia").fetchSemanticsNode().positionInRoot.y
        assertTrue(guiaEm < regra.onNodeWithText("Resposta da IA").fetchSemanticsNode().positionInRoot.y)
        regra.onNodeWithText("Abrir: ${jararaca.titulo}").performClick(); assertEquals("jararaca", guia)
        regra.onNodeWithText("192", substring = true).performClick(); assertEquals("192", numero)
        regra.onNodeWithContentDescription("Abrir a fonte 2").performScrollTo().performClick()
        regra.onNodeWithContentDescription("Abrir a fonte 3").performScrollTo().performClick()
        regra.onAllNodesWithContentDescription("Abrir a fonte 1").onFirst().performScrollTo().performClick()
        assertEquals(listOf("leitor?livro=biblioteca%2Fm.zim&pagina=Jararaca", "arquivo?arquivo=biblioteca%2Fdocumentos%2Fmanual.pdf&dentro=&lugar=12", "guia/jararaca?parte=1"), abertas)
        aparece("a cada 6 horas"); aparece("2 frases da IA ficaram de fora"); naoAparece("revisado"); aparece("Documento seu, página 12")
    }

    @Test fun pensandoMostraOGuiaNaHora() {
        mostrar(Aparencia.SOL_FORTE, fonte = 1.6f) { TelaPerguntar(DadosPerguntar(pronta, respondida.copy(passo = Passo.PENSANDO, resposta = RespostaConferida(listOf(LinhaConferida("Lave o local com água e sabão.", listOf(1)))))), AcoesPerguntar()) }
        // O círculo que gira não deixa a tela parar.
        regra.mainClock.autoAdvance = false
        fotografar("pensando")
        aparece("Lendo 3 trechos"); aparece("Parar"); naoAparece("Nova conversa")
    }

    @Test fun semRespostaDizIssoEMostraParecidos() {
        mostrar { TelaPerguntar(DadosPerguntar(pronta, Conversa(1, "Como tirar mancha de vinho?", passo = Passo.PRONTA)), AcoesPerguntar()) }
        aparece("Não encontrei isso na biblioteca."); naoAparece("Fontes"); naoAparece("Trechos mais parecidos"); naoAparece("Resposta da IA")
        fotografar("nada")
    }

    private val pao = listOf(
        LinhaLivre("Dá para assar na panela, com fogo baixo e tampa."), LinhaLivre("Você precisa de:", LinhaLivre.Jeito.TITULO),
        LinhaLivre("500 g de **farinha** de trigo", LinhaLivre.Jeito.ITEM, "•"), LinhaLivre("Fermento: 10 g do seco", LinhaLivre.Jeito.ITEM, "•"),
        LinhaLivre("Como fazer:", LinhaLivre.Jeito.TITULO), LinhaLivre("**Misture** e sove por 10 minutos.", LinhaLivre.Jeito.ITEM, "1."),
        LinhaLivre("Se faltar gás, use o fogão de tijolo, com a chama longe da parede.", LinhaLivre.Jeito.ITEM, "2.", listOf(1)),
        LinhaLivre("Azia depois? Tome 1 comprimido de antiácido.", alerta = LinhaLivre.Alerta.DOSE), LinhaLivre("Dúvida: ligue 0800 000 0000.", alerta = LinhaLivre.Alerta.TELEFONE),
    )
    private val livre = Conversa(5, "Como fazer pão sem forno?", passo = Passo.PRONTA, trechos = trechos, livre = pao, solta = true)

    @Test fun conversaLivreMostraListaFonteEAvisos() {
        var fonte = ""; var falou = 0; var nova = 0
        val antes = Conversa(4, "Quanto rende 1 kg de farinha?", passo = Passo.PRONTA, livre = listOf(LinhaLivre("Uns 26 pães franceses.")), solta = true)
        mostrar { TelaPerguntar(DadosPerguntar(pronta, livre.copy(antes = listOf(antes)), lendo = false), AcoesPerguntar(abrirFonte = { fonte = it.rota() }, ler = { falou++ }, nova = { nova++ })) }
        fotografar("livre")
        aparece("500 g de farinha de trigo"); aparece("Dose de memória"); aparece("Número de memória"); aparece("Linha sem número é o que a IA sabe de memória"); regra.onNodeWithText("Continue a conversa").assertIsDisplayed()
        naoAparece("**"); naoAparece("Não encontrei isso"); naoAparece("Ver o que mais a IA sabe"); naoAparece("Uns 26 pães")
        regra.onAllNodesWithContentDescription("Abrir a fonte 1").onFirst().performScrollTo().performClick(); assertEquals("guia/jararaca?parte=1", fonte)
        regra.onNodeWithText("Quanto rende 1 kg de farinha?").performScrollTo().performClick(); aparece("Uns 26 pães")
        fotografar("livre-antes")
        regra.onNodeWithText("Nova conversa").performScrollTo().performClick(); assertEquals(1, nova)
    }

    @Test fun conversaLivreEscrevendo() {
        mostrar(Aparencia.ESCURA) { TelaPerguntar(DadosPerguntar(pronta, livre.copy(passo = Passo.PENSANDO, livre = pao.take(4))), AcoesPerguntar()) }
        // O círculo que gira não deixa a tela parar.
        regra.mainClock.autoAdvance = false
        aparece("Escrevendo."); aparece("Parar"); naoAparece("Nova conversa"); naoAparece("Lendo 3 trechos"); fotografar("livre-escrevendo")
    }

    /** A dose que contradiz o guia não está na tela; no lugar dela, só o aviso. */
    @Test fun doseRetiradaDeixaSoOAviso() {
        val linhas = listOf(LinhaLivre("Febre se trata com paracetamol, conforme o peso."), LinhaLivre("", alerta = LinhaLivre.Alerta.DOSE_ERRADA), LinhaLivre("Pese a criança antes.", LinhaLivre.Jeito.ITEM, "•"))
        mostrar(Aparencia.ESCURA) { TelaPerguntar(DadosPerguntar(pronta, livre.copy(pergunta = "Remédio para febre?", livre = linhas)), AcoesPerguntar()) }
        aparece("Tirei daqui uma dose que não bate com os guias. Veja a dose certa no guia ou na bula."); fotografar("livre-dose-retirada")
    }

    @Test fun conversaLivrePensando() {
        mostrar { TelaPerguntar(DadosPerguntar(pronta, livre.copy(passo = Passo.PENSANDO, livre = emptyList())), AcoesPerguntar()) }
        regra.mainClock.autoAdvance = false
        aparece("Pensando."); naoAparece("Lendo 3 trechos"); naoAparece("Resposta da IA")
    }

    /** O guia e a resposta conferida ficam no lugar; o que a IA sabe entra embaixo, com nome próprio, e só quando a pessoa pede. */
    @Test fun depoisDoGuiaAPessoaPodePedirOResto() {
        var pediu = 0; var dados by mutableStateOf(DadosPerguntar(pronta, respondida))
        mostrar(Aparencia.ESCURA) { TelaPerguntar(dados, AcoesPerguntar(soltar = { pediu++ })) }
        regra.onNodeWithText("Ver o que mais a IA sabe").performScrollTo().performClick(); assertEquals(1, pediu)
        dados = dados.copy(conversa = respondida.copy(solta = true, livre = pao.take(1))); regra.waitForIdle()
        naoAparece("Ver o que mais a IA sabe"); aparece("Primeiro, siga o guia"); aparece("Resposta da IA"); aparece("O que mais a IA sabe")
        fotografar("emergencia-e-livre")
        dados = dados.copy(conversa = respondida.copy(pergunta = "Quero morrer")); regra.waitForIdle(); naoAparece("Ver o que mais a IA sabe")
        dados = dados.copy(conversa = respondida.copy(falaDepoisDoGuia = false)); regra.waitForIdle(); naoAparece("Ver o que mais a IA sabe"); aparece("Primeiro, siga o guia")
    }

    @Test fun oQueSoAInternetSabeEhDitoAssim() {
        mostrar { TelaPerguntar(DadosPerguntar(pronta, Conversa(1, "Qual a temperatura de Uberlândia hoje?", passo = Passo.PRONTA, solta = true, livre = listOf(LinhaLivre("Em dezembro, costuma ficar entre 19 e 29 graus.")))), AcoesPerguntar()) }
        aparece("só a internet sabe"); aparece("costuma ficar entre 19 e 29 graus"); aparece("Confira o que for importante"); naoAparece("Não encontrei isso")
        fotografar("muda-todo-dia")
    }

    @Test fun ditandoPelaIa() {
        mostrar { TelaPerguntar(DadosPerguntar(pronta, null, microfone = EstadoDoMicrofone.OUVINDO_PELA_IA, forca = { 0.6f }), AcoesPerguntar()) }
        fotografar("ditado-pela-ia")
        regra.onNodeWithText("O texto aparece quando você faz uma pausa", substring = true).assertIsDisplayed(); regra.onNodeWithContentDescription("Parar de ouvir").assertIsDisplayed()
    }

    @Test fun semIaMostraOsTrechos() {
        mostrar(Aparencia.ESCURA) { TelaPerguntar(DadosPerguntar(EstadoDaIa.Descansando(EstadoDaIa.Motivo.BATERIA), respondida.copy(passo = Passo.SEM_IA, resposta = RespostaConferida(emptyList()))), AcoesPerguntar()) }
        fotografar("sem-ia")
        aparece("Bateria em 15% ou menos"); aparece("O que achei na biblioteca"); aparece("Mantenha a pessoa deitada"); aparece("Primeiro, siga o guia"); naoAparece("revisado")
    }

    /** O trecho de um guia sai como no guia: passo com número, e o que não fazer sem hífen e em cartão de alerta. */
    @Test fun trechoDeGuiaSaiComoNoGuia() {
        val partes = jararaca.secoes.withIndex().filter { (_, s) -> s.passos.isNotEmpty() || s.titulo.startsWith("Não") }.map { (i, s) -> Passagem(Procedencia.DeGuia("jararaca", i), "${jararaca.titulo}: ${s.titulo}", s.emTexto()) }
        assertTrue("faltam os dois tipos de seção: ${partes.map { it.titulo }}", partes.any { it.texto.startsWith("1. ") } && partes.any { it.texto.startsWith("- ") })
        mostrar { TelaPerguntar(DadosPerguntar(EstadoDaIa.Descansando(EstadoDaIa.Motivo.QUENTE), Conversa(4, "Picada de jararaca", passo = Passo.SEM_IA, trechos = partes)), AcoesPerguntar()) }
        fotografar("trechos-do-guia")
        naoAparece("- "); naoAparece("1. ")
        aparece(jararaca.secoes.first { it.titulo.startsWith("Não") }.itens.first())
    }

    @Test fun historico() {
        val apagadas = mutableListOf<String>(); var aberta = ""
        val feitas = listOf(
            Guardado("a", PerguntaFeita(respondida.pergunta, "jararaca", respondida.resposta.linhas, listOf(FonteCitada(1, trechos[0].de, trechos[0].titulo))), 1_766_600_000_000),
            Guardado("b", PerguntaFeita("Como tirar mancha de vinho?"), 1_766_500_000_000),
            Guardado("c", PerguntaFeita("Como fazer pão sem forno?", fontes = listOf(FonteCitada(1, trechos[1].de, trechos[1].titulo)), livre = pao), 1_766_400_000_000),
        )
        mostrar { TelaHistorico(feitas, {}, { aberta = it.rota() }, {}, { apagadas += it }) }
        regra.onNodeWithText(respondida.pergunta).performClick()
        fotografar("historico")
        regra.onAllNodesWithContentDescription("Abrir a fonte 1").onFirst().performClick(); assertEquals("guia/jararaca?parte=1", aberta)
        regra.onNodeWithText("Como fazer pão sem forno?").performScrollTo().performClick(); aparece("500 g de farinha de trigo"); aparece("Dose de memória")
        regra.onNodeWithText("Apagar todo o histórico").performScrollTo().performClick(); assertTrue(apagadas.isEmpty())
        regra.onAllNodesWithText("Apagar").onFirst().assertExists()
        regra.onNodeWithText("Apagar todas as perguntas", substring = true).assertIsDisplayed()
    }

    @Test fun modelos() {
        val deFora = Modelo("ia/outro.litertlm", "outro.litertlm", 900_000_000, "")
        var usado = ""; var baixado = ""; var apagou = false
        mostrar {
            TelaModelos(
                DadosModelos(listOf(e4b, deFora), e4b, 11_900_000_000, ModelosDeIa.E4B, 90_000_000_000, pronta, medida = Medida(1.84, 14.2), semPlaca = true, ditado = PacoteNaTela(PacoteDeDitado.ATUAL, true)),
                AcoesModelos(usar = { usado = it.caminho }, baixar = { baixado = it.id }, apagarDitado = { apagou = true }),
            )
        }
        fotografar("modelos")
        aparece("Recomendado para este celular"); aparece("Primeira palavra em 1,8 segundos. Depois, 14,2 palavras por segundo."); aparece("Não passou pelos testes do Bornal"); aparece("Tentar a placa de vídeo de novo")
        regra.onNodeWithText("Usar este", substring = true).performScrollTo().performClick(); assertEquals("ia/outro.litertlm", usado)
        // As que não estão no celular vêm depois, da mais leve à mais forte.
        aparece("Outras IAs"); regra.onAllNodesWithText("Baixar (", substring = true).assertCountEquals(ModelosDeIa.LEQUE.size - 1)
        regra.onAllNodesWithText("Baixar (", substring = true).onFirst().performScrollTo().performClick(); assertEquals(ModelosDeIa.LEQUE.first().pacote.id, baixado)
        ModelosDeIa.LEQUE.filter { it.celular > 12 }.forEach { aparece("Pede celular de ${it.celular} GB") }
        regra.onNodeWithText("Apagar o ditado", substring = true).performScrollTo().performClick()
        regra.onAllNodesWithText("Apagar").onLast().performClick(); assertTrue(apagou)
        regra.onAllNodesWithText("Apagar").onFirst().performScrollTo().performClick()
        regra.onNodeWithText("Apagar Gemma 4 E4B do celular?", substring = true).assertIsDisplayed()
    }

    /** Quem ainda não tem IA vê uma oferta de cada vez; quem tem, vê a do ditado, e ela some quando ele chega. */
    @Test fun ofereceODitado() {
        val falta = PacoteNaTela(PacoteDeDitado.ATUAL, false); var pedido: String? = null
        var dados by mutableStateOf(DadosPerguntar(EstadoDaIa.SemModelo, null, ditado = falta))
        mostrar { TelaPerguntar(dados, AcoesPerguntar(baixar = { pedido = it.id })) }
        naoAparece("Baixe o ditado do Bornal")
        dados = dados.copy(ia = pronta); regra.waitForIdle(); aparece("Baixe o ditado do Bornal")
        regra.onNodeWithText("Baixar (", substring = true).performScrollTo().performClick(); assertEquals("ia/ditado", pedido)
        fotografar("oferta-de-ditado")
        dados = dados.copy(ditado = falta.copy(baixa = Baixa(PacoteDeDitado.ATUAL, Situacao.BAIXANDO, 90_000_000))); regra.waitForIdle(); aparece("Ditado do Bornal"); naoAparece("Baixe o ditado")
        dados = dados.copy(ditado = null); regra.waitForIdle(); naoAparece("Ditado do Bornal")
    }

    /** A IA que fechou o app explica por quê, e só tenta de novo se a pessoa pedir. */
    @Test fun iaPesadaDemaisExplicaEEsperaAPessoa() {
        var tentou = 0; var tela by mutableStateOf(0)
        mostrar {
            if (tela == 0) TelaPerguntar(DadosPerguntar(EstadoDaIa.Pesada, null), AcoesPerguntar(tentar = { tentou++ }))
            else TelaModelos(DadosModelos(listOf(e4b), e4b, 5_600_000_000, ModelosDeIa.para(5_600_000_000), 90_000_000_000, EstadoDaIa.Pesada), AcoesModelos(tentarPlaca = { tentou++ }))
        }
        fotografar("pesada")
        aparece("Esta IA fechou o app"); regra.onNodeWithText("Tentar de novo").performScrollTo().performClick(); assertEquals(1, tentou)
        tela = 1; regra.waitForIdle(); aparece("Esta IA fechou o app"); regra.onNodeWithText("Tentar de novo").performScrollTo().performClick(); assertEquals(2, tentou); naoAparece("Medir a velocidade")
    }

    @Test fun poucoEspacoEPoucaMemoria() {
        mostrar(Aparencia.ESCURA) { TelaModelos(DadosModelos(emptyList(), null, 2_800_000_000, ModelosDeIa.para(2_800_000_000), 700_000_000, EstadoDaIa.SemModelo, erro = R.string.modelos_nao_serve), AcoesModelos()) }
        fotografar("modelos-apertado")
        aparece("pouca memória para a IA"); aparece("Falta espaço"); aparece("não é um modelo .litertlm"); naoAparece("Baixar ("); naoAparece("Medir a velocidade")
    }

    @Test fun tradutor() {
        var trocou = false; var mostrou = false
        val dados = DadosTradutor(pronta, Tradutor.Idioma.PORTUGUES, Tradutor.Idioma.ESPANHOL, "Tome 2 comprimidos às 8 horas.", "Tome 3 comprimidos a las 8.", microfone = EstadoDoMicrofone.FECHADO, numerosDiferentes = true, semVoz = true)
        mostrar { TelaTradutor(dados, AcoesTradutor(trocar = { trocou = true }, mostrar = { mostrou = true })) }
        fotografar("tradutor")
        aparece("Confira os números"); aparece("não tem voz sem internet neste idioma"); aparece("pode errar")
        regra.onNodeWithContentDescription("Trocar os idiomas").performScrollTo().performClick(); assertTrue(trocou)
        regra.onNodeWithText("Mostrar").performScrollTo().performClick(); assertTrue(mostrou)
    }

    @Test fun tradutorSemModeloLevaAsFrasesProntas() {
        var frases = false
        mostrar { TelaTradutor(DadosTradutor(EstadoDaIa.SemModelo, Tradutor.Idioma.PORTUGUES, Tradutor.Idioma.INGLES), AcoesTradutor(frases = { frases = true })) }
        naoAparece("Texto para traduzir")
        regra.onNodeWithText("Frases de emergência").performClick(); assertTrue(frases)
    }

    private val rotulo = Bitmap.createBitmap(900, 500, Bitmap.Config.ARGB_8888).also { imagem ->
        Canvas(imagem).apply { drawColor(android.graphics.Color.WHITE); drawText("DIPIRONA 500 mg", 60f, 260f, Paint().apply { textSize = 90f }) }
    }.asImageBitmap()

    @Test fun fotoDeRotulo() {
        var texto = ""
        mostrar { TelaFoto(DadosFoto(pronta, rotulo, lida = LeituraDeFoto.Lida("DIPIRONA\n500 mg", false), voz = false), AcoesFoto(traduzir = { texto = it })) }
        fotografar("foto")
        aparece("Confira no papel")
        regra.onNodeWithText("Traduzir este texto").performScrollTo().performClick(); assertEquals("DIPIRONA\n500 mg", texto)
    }

    @Test fun comIaLeveQuemRespondeEOGuia() {
        var soltou = false
        mostrar { TelaPerguntar(DadosPerguntar(pronta, Conversa(6, "Quantas gotas de água sanitária por litro?", passo = Passo.DO_GUIA, trechos = trechos)), AcoesPerguntar(soltar = { soltou = true })) }
        fotografar("do-guia")
        aparece("Isto está nos guias"); aparece("O que achei na biblioteca"); naoAparece("Não encontrei isso")
        regra.onNodeWithText("Perguntar à IA assim mesmo").performScrollTo().performClick(); assertTrue(soltou)
    }

    @Test fun iaQueSoEntendeTextoDizQueNaoLeFotos() {
        var abriu = false
        mostrar { TelaFoto(DadosFoto(pronta.copy(ve = false)), AcoesFoto(modelos = { abriu = true })) }
        fotografar("foto-ia-cega")
        aparece("Esta IA não lê fotos"); naoAparece("Tirar uma foto")
        regra.onNodeWithText("Modelos de IA").performScrollTo().performClick(); assertTrue(abriu)
    }

    @Test fun fotoDePlantaRecusaELevaAoTelefone() {
        val numeros = mutableListOf<String>()
        mostrar(Aparencia.ESCURA) { TelaFoto(DadosFoto(pronta, rotulo, lida = LeituraDeFoto.Lida("", true)), AcoesFoto(ligar = { numeros += it })) }
        fotografar("foto-recusa")
        aparece("Não reconheço isto por foto"); naoAparece("O que está escrito"); naoAparece("Traduzir este texto")
        regra.onAllNodesWithText("192 SAMU", substring = true).onFirst().performScrollTo().performClick()
        regra.onNodeWithText("Disque-Intoxicação: 0800\u00A0722\u00A06001").performScrollTo().performClick()
        assertEquals(listOf("192", "0800 722 6001"), numeros)
    }
}
