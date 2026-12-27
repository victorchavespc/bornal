package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocucaoTest {
    private fun ouve(escrito: String, falado: String) = assertEquals(falado, Locucao.porExtenso(escrito))

    @Test fun telefoneSaiNumeroPorNumero() {
        ouve("Não respira: ligue 192 e comprima o peito.", "Não respira: ligue um nove dois e comprima o peito.")
        ouve("Chame os bombeiros (193).", "Chame os bombeiros, um nove três.")
        ouve("Ligue 0800 722 6001.", "Ligue zero oito zero zero, sete dois dois, seis zero zero um.")
        ouve("Ligue 190, 192 ou 193", "Ligue um nove zero, um nove dois ou um nove três")
        ouve("Disque 100", "Disque um zero zero")
    }

    @Test fun quantidadeContinuaQuantidade() {
        ouve("De 150 a 180 ml, 5 vezes.", "De 150 a 180 mililitros, 5 vezes.")
        ouve("parte dessa solução em 100 partes de água", "parte dessa solução em 100 partes de água")
        ouve("de 100 a 120 por minuto", "de 100 a 120 por minuto")
        ouve("Forno a 180 graus", "Forno a 180 graus")
    }

    @Test fun medidaPorExtenso() {
        ouve("Afunde 5 cm.", "Afunde 5 centímetros."); ouve("Junte 1 kg de sal", "Junte 1 quilo de sal"); ouve("cerca de 1,5 L", "cerca de 1,5 litro")
        ouve("Vento de 60 km/h", "Vento de 60 quilômetros por hora"); ouve("Febre de 39 °C", "Febre de 39 graus"); ouve("lona de 3 x 4 m", "lona de 3 por 4 metros")
        ouve("500 mg de 6 em 6 horas", "500 miligramas de 6 em 6 horas")
    }

    @Test fun passoSiglaEParenteses() {
        ouve("1. Veja se é seguro chegar perto.", "Passo 1. Veja se é seguro chegar perto.")
        ouve("Peça um desfibrilador (DEA) e comece a RCP.", "Peça um desfibrilador, dê é á e comece a erre cê pê.")
    }

    @Test fun pausaNoFimDaFraseEDaLinha() {
        val trechos = Locucao.de("1. Deite a pessoa. Ligue 192.\nGuarde 1.500 litros. Troque a cada 6 meses.")
        assertEquals(listOf("Passo 1. Deite a pessoa.", "Ligue um nove dois.", "Guarde 1.500 litros.", "Troque a cada 6 meses."), trechos.map { it.texto })
        assertTrue(trechos[1].pausa > trechos[0].pausa && trechos[0].pausa > 0); assertEquals(0, trechos.last().pausa)
        assertEquals(emptyList<Locucao.Trecho>(), Locucao.de(" \n- \n"))
    }
}
