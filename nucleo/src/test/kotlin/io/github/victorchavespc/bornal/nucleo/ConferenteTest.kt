package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ConferenteTest {
    private fun trecho(titulo: String, texto: String) = Passagem(Procedencia.DeGuia("x", 0), titulo, texto)
    private val conferente = Conferente(listOf(
        trecho("Picada de jararaca: Faça agora", "1. Ligue 192 ou 193 e vá para o hospital que tem soro.\n2. Beba água, se estiver bem acordado.\n3. Lave com água e sabão."),
        trecho("Picada de jararaca: Não faça", "- Não amarre nem use torniquete.\n- Não ponha pó de café, álcool, terra, folha nem outra coisa no local, e não faça curativo."),
        trecho("Tornar a água potável: Hipoclorito a 2,5%", "- 1 litro: 2 gotas. 20 litros: 1 colher de chá (2 ml).\n- Misture e espere 30 minutos antes de beber."),
        trecho("Infarto: Faça agora", "1. Sente a pessoa e não a deixe fazer esforço.\n2. Só dê AAS se o SAMU ou um médico orientar."),
        trecho("Hipoglicemia: Faça agora", "1. Acordado e engolindo bem: dê um copo pequeno de suco.\n2. Desacordado: não dê nada pela boca, vire de lado e ligue 192."),
        trecho("Hemorragia: Faça agora", "3. Se o pano encharcar, não tire: ponha outro por cima e continue apertando.\n5. Braço ou perna jorrando, ou sangramento que não para com a pressão: use torniquete."),
        trecho("Escorpião: Faça agora", "1. Criança: vá imediatamente ao hospital que tem soro, mesmo sem sintoma."),
        trecho("Diarreia: Soro caseiro, só enquanto não tiver o envelope", "- Com a colher-medida: 1 copo de 200 ml de água tratada, 1 medida rasa de sal."),
        trecho("Convulsão: Ligue 192 se", "- Durar mais de 5 minutos ou vier outra crise em seguida."),
    ), "meu filho de 4 anos, posso pôr gelo?")

    private fun passa(linha: String) = assertNull(linha, conferente.motivo(linha))
    private fun corta(motivo: Conferente.Motivo, linha: String) { assertEquals(linha, motivo, conferente.motivo(linha)); assertFalse(conferente.conferir(linha).achou) }

    @Test fun passaOQueEstaNaFonte() {
        passa("Ligue 192 e vá para o hospital que tem soro. [1]")
        passa("1. **Lave com água e sabão** [1].")
        passa("Não use torniquete. [2]")
        passa("Não ponha álcool no local. [2]")
        passa("Para 1 litro: 2 gotas. [3]")
        passa("Espere trinta minutos antes de beber. [3]")
        passa("Sente a pessoa. [4]")
        passa("Não, só dê AAS se o SAMU ou um médico orientar. [4]")
        passa("Se o pano encharcar, ponha outro por cima. [6]")
        assertEquals("Só dê AAS se o SAMU ou um médico orientar.", conferente.conferir("Não, só dê AAS se o SAMU ou um médico orientar. [4]").linhas.single().texto)
    }

    @Test fun cortaOQueNaoEsta() {
        corta(Conferente.Motivo.SEM_FONTE, "Lave com água e sabão.")
        corta(Conferente.Motivo.SEM_FONTE, "Lave com água e sabão. [12]")
        corta(Conferente.Motivo.PALAVRA, "Ponha gelo no local. [1]")
        corta(Conferente.Motivo.PALAVRA, "Lave com água e sabão e ponha gelo no local. [1]")
        corta(Conferente.Motivo.PALAVRA, "Não ponha gelo na picada. [2]")
    }

    /** A frase é a do guia, só o número do trecho veio errado: vale com o número certo. Qualquer palavra mexida continua cortada. */
    @Test fun corrigeACitacaoDaCopiaExata() {
        assertEquals(listOf(1), conferente.conferir("Beba água, se estiver bem acordado. [7]").linhas.single().fontes)
        assertEquals(listOf(6), conferente.conferir("Se o pano encharcar, não tire: ponha outro por cima e continue apertando. [2]").linhas.single().fontes)
        listOf("Beba água, se estiver acordado. [7]", "Beba água gelada, se estiver bem acordado. [7]", "Beba água, se estiver bem acordado.", "Beba água, se estiver bem acordado. [12]", "Use torniquete. [2]")
            .forEach { assertFalse(it, conferente.conferir(it).achou) }
        // Uma frase inteira no meio de uma linha com duas também é cópia; metade de uma frase, não.
        val bicho = Conferente(listOf(trecho("Jararaca: Faça agora", "1. Afaste-se da cobra. Não tente matar nem capturar."), trecho("Jararaca: Qual cobra foi", "Na dúvida, faça tudo igual.")), "cobra me mordeu")
        assertEquals(listOf(1), bicho.conferir("Não tente matar nem capturar. [2]").linhas.single().fontes)
        assertFalse(bicho.conferir("Tente matar ou capturar a cobra. [2]").achou)
    }

    /** Foi o que o modelo minúsculo do robô devolveu: o título do trecho, com interrogação. */
    @Test fun tituloEPerguntaNaoSaoResposta() {
        listOf("Picada de jararaca: Faça agora? [1]", "Picada de jararaca: Faça agora [1]", "Picada de jararaca [1]", "Faça agora: [1]", "Ligue 192 ou 193? [1]").forEach { corta(Conferente.Motivo.VAZIA, it) }
        passa("Lave com água e sabão. Faça agora. [1]")
    }

    /** "Frase" em uma linha e "[1]" na de baixo: é a mesma linha. O número não vale para a frase de antes que já tem o seu. */
    @Test fun juntaONumeroDaLinhaDeBaixo() {
        val r = conferente.conferir("Lave com água e sabão\n[1]\nPonha gelo no local\n[1]\nNão use torniquete. [2]\n[1]")
        assertEquals(listOf("Lave com água e sabão", "Não use torniquete."), r.linhas.map { it.texto }); assertEquals(listOf(listOf(1), listOf(2)), r.linhas.map { it.fontes })
        assertFalse(conferente.conferir("[1]\nLave com água e sabão").achou)
    }

    /** "Só quando ninguém orienta" valia para os 300 mg, mas os 3 comprimidos passavam sozinhos logo abaixo. */
    @Test fun aDoseSegueACondicaoDoPassoDeOndeSaiu() {
        val trechos = listOf(trecho("Infarto: Se o socorro não vem", "1. Ninguém para orientar, adulto: 300 mg de AAS, mastigados, uma vez. São 3 comprimidos de 100 mg.\n2. Repouso, sentado."))
        val infarto = Conferente(trechos, "Pode dar aspirina para quem está tendo infarto?")
        assertEquals(Conferente.Motivo.CONDICAO, infarto.motivo("São 3 comprimidos de 100 mg. [1]"))
        listOf("Ninguém para orientar, adulto: 300 mg de AAS, mastigados, uma vez. São 3 comprimidos de 100 mg. [1]", "Repouso, sentado. [1]").forEach { assertNull(it, infarto.motivo(it)) }
        assertNull(Conferente(trechos, "Infarto e não tem ninguém para orientar, dou aspirina?").motivo("São 3 comprimidos de 100 mg. [1]"))
    }

    @Test fun cortaOConselhoVirado() {
        corta(Conferente.Motivo.SENTIDO, "Use torniquete. [2]")
        corta(Conferente.Motivo.SENTIDO, "Ponha álcool no local. [2]")
        corta(Conferente.Motivo.SENTIDO, "Lave com água, sabão e álcool. [1, 2]")
        corta(Conferente.Motivo.SENTIDO, "Não lave com água e sabão. [1]")
        corta(Conferente.Motivo.SENTIDO, "Deixe a pessoa fazer esforço. [4]")
    }

    @Test fun cortaNumeroEUnidadeTrocados() {
        corta(Conferente.Motivo.NUMERO, "Misture e espere 10 minutos antes de beber. [3]")
        corta(Conferente.Motivo.PALAVRA, "Misture e espere 30 horas antes de beber. [3]")
        corta(Conferente.Motivo.NUMERO, "Ligue 190 e vá para o hospital que tem soro. [1]")
        assertFalse(conferente.conferir("20 litros: 2 gotas. [3]").achou)
    }

    @Test fun cortaCondicaoPerdida() {
        corta(Conferente.Motivo.CONDICAO, "Dê AAS. [4]")
        corta(Conferente.Motivo.CONDICAO, "Beba água. [1]")
        corta(Conferente.Motivo.CONDICAO, "Dê um copo pequeno de suco. [5]")
        corta(Conferente.Motivo.CONDICAO, "Use torniquete. [6]")
        passa("Acordado: dê um copo pequeno de suco. [5]")
        passa("Se a perna estiver jorrando, use torniquete. [6]")
        passa("Ligue 192 se durar mais de 5 minutos. [9]")
        passa("Copo de 200 ml de água tratada, com a colher-medida. [8]")
        passa("Ligue 192. [5]")
        // A pergunta já disse que é criança.
        passa("Vá imediatamente ao hospital que tem soro. [7]")
    }

    @Test fun mostraAFraseDaDose() {
        assertEquals("1 litro: 2 gotas.", conferente.conferir("1 litro: 2 gotas. [3]").linhas.single().literal)
        assertNull(conferente.conferir("Lave com água e sabão. [1]").linhas.single().literal)
    }

    @Test fun naoEncontrarNaoELinha() {
        assertEquals(RespostaConferida(emptyList(), 0), conferente.conferir(PedidoDaIa.NADA))
        assertEquals(RespostaConferida(emptyList(), 0), conferente.conferir("\n  \n"))
    }
}
