package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DosesTest {
    private val guias = Caso.guias()
    private val doses = Doses(guias)

    private fun certa(linha: String, pergunta: String = "", assunto: String = "") = assertFalse("$linha ($pergunta)", doses.contradiz(linha, pergunta, assunto))
    private fun errada(linha: String, pergunta: String = "", assunto: String = "") = assertTrue("$linha ($pergunta)", doses.contradiz(linha, pergunta, assunto))

    @Test fun doseDoGuiaPassa() {
        certa("Paracetamol, adulto: 500 mg a 1 grama, até 4 vezes por dia."); certa("Adulto pode tomar 750 mg de paracetamol a cada 6 horas."); certa("Não passe de 4 g de paracetamol por dia, no adulto.")
        certa("Paracetamol: 15 mg por quilo, até 4 vezes por dia.", "dose de paracetamol para criança"); certa("Paracetamol: de 10 a 15 mg/kg.", "dose de paracetamol para criança")
        certa("A dose é de 150 mg de paracetamol.", "Qual a dose de paracetamol para uma criança de 10 kg?"); certa("São 150 mg por vez.", "Qual a dose de paracetamol para uma criança de 10 kg?")
        certa("No máximo 600 mg por dia.", "Qual a dose de paracetamol para uma criança de 10 kg?")
        certa("Pneumonia: amoxicilina 1 g de 8 em 8 horas, por 5 dias.", "dose de amoxicilina para adulto"); certa("Mordida: amoxicilina com clavulanato 500/125 mg de 8 em 8 horas.", "dose de amoxicilina para adulto")
        certa("Ibuprofeno de 200 a 400 mg, com comida.", "sou adulto"); certa("AAS: 300 mg mastigados."); certa("Amoxicilina: 500 mg.", "criança de 12 kg")
    }

    @Test fun doseQueContradizOGuiaNaoPassa() {
        errada("Para uma criança de 10 kg, a dose de paracetamol é de 375 mg, a cada 12 horas.", "Qual a dose de paracetamol para uma criança de 10 kg?")
        errada("A dose é de 500 mg.", "Qual a dose de paracetamol para uma criança de 10 kg?"); errada("Dê 250 mg de paracetamol para a criança.", "febre em criança"); errada("Paracetamol: 50 mg por quilo.", "criança com febre")
        errada("Adulto: 2 g de 6 em 6 horas.", "quanto paracetamol posso tomar", "Paracetamol:"); errada("Tome 800 mg.", "sou adulto, posso tomar ibuprofeno?")
        errada("Amoxicilina: 750 mg.", "criança de 12 kg"); errada("Amoxicilina 2 g de uma vez.", "sou adulto com pneumonia")
    }

    /** O que nenhum guia diz não dá para conferir: a tela só avisa. Comida e concentração não são dose. */
    @Test fun oQueOGuiaNaoTrazNaoSeJulga() {
        certa("Ivermectina: 200 mcg por quilo, dose única."); certa("Use 500 g de farinha e 10 g de sal."); certa("Dê 40 gotas.", "dose de paracetamol"); certa("Xarope de amoxicilina de 400 mg em 5 ml.", "criança"); certa("Beba 2 litros de água.")
    }

    /** Todas as linhas de dose dos próprios guias passam na régua feita com elas. */
    @Test fun osGuiasNaoSeContradizem() {
        val erradas = guias.flatMap { g -> g.secoes.flatMap { s -> s.emTexto().lines().filter { doses.contradiz(it, s.titulo, s.titulo) }.map { "${g.id}: ${s.titulo}: $it" } } }
        assertEquals(erradas.joinToString("\n"), 0, erradas.size)
    }

    /** Dose sem dono serve para qualquer um: a de adulto num guia novo já liberou 500 mg para uma criança de 10 kg. */
    @Test fun todaDoseDizParaQuemE() {
        val soltas = guias.flatMap { g -> g.secoes.flatMap { s -> s.emTexto().lines().filter { Doses.remediosEm(s.titulo + " " + it).isNotEmpty() && Doses.temDose(it) && !PARA_QUEM.containsMatchIn((s.titulo + " " + it).semAcento()) }.map { "${g.id}: ${s.titulo}: $it" } } }
        assertEquals(soltas.joinToString("\n"), 0, soltas.size)
    }
    private val PARA_QUEM = Regex("\\b(adulto|crianca|bebe|recem.nascido|gravida|gestante|kg|quilos?|anos|mes|meses)s?\\b")

    @Test fun naConversaADoseErradaViraAviso() {
        val leitor = LeitorLivre(emptyList(), "Qual a dose de paracetamol para uma criança de 10 kg?", doses)
        val lidas = leitor.ler("Para criança:\n- Dê 375 mg a cada 12 horas.\n- Ou 500 mg de 8 em 8 horas.\n- São 150 mg por vez.\nPese a criança.")
        assertEquals(listOf(null, LinhaLivre.Alerta.DOSE_ERRADA, LinhaLivre.Alerta.DOSE, null), lidas.map { it.alerta }); assertEquals("", lidas[1].texto)
        val aoVivo = LivreAoVivo(LeitorLivre(emptyList(), "remédio para febre", doses)); aoVivo.juntar("**Paracetamol, adulto:**\n")
        assertEquals("a última linha, ainda sendo escrita, lembra do título", LinhaLivre.Alerta.DOSE_ERRADA, aoVivo.juntar("3 g de uma vez").last().alerta)
    }

    @Test fun perguntaDeUmRemedioNaoLevaADoseDeOutro() {
        val busca = BuscaDeTrechos(guias)
        val pergunta = "Qual a dose de paracetamol para uma criança de 10 kg?"
        (busca.trechosDosGuias(pergunta) + busca.relacionados(pergunta)).let { t -> assertTrue(t.any { "15 mg por quilo" in it.texto }); assertTrue(t.map { it.titulo }.toString(), t.none { "amoxicilina" in it.inteiro.lowercase() && "250 mg" in it.texto }) }
        busca.relacionados("Qual a dose de amoxicilina para um adulto?").let { t -> assertTrue(t.any { "amoxicilina 1 g" in it.texto }) }
        busca.relacionados("Dose de amoxicilina para criança de 12 kg").let { t -> assertTrue(t.map { it.titulo }.toString(), t.any { it.titulo.endsWith("amoxicilina de 12 em 12 horas") } && t.none { "cefalexina de 12" in it.titulo }) }
    }
}
