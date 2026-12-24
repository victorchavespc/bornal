package io.github.victorchavespc.bornal.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanciaTest {
    private val itaberaba = Lugar(-12.5268, -40.3080)
    private val salvador = Lugar(-12.9714, -38.5014)

    @Test fun distanciaERumo() {
        // Conferido com a fórmula de Vincenty no elipsoide: 202,3 km. A esfera erra menos de 0,5%.
        assertEquals(202_000.0, itaberaba.metrosAte(salvador), 1_500.0)
        assertEquals(104.0, itaberaba.rumoAte(salvador), 1.0)
        assertEquals(0.0, itaberaba.metrosAte(itaberaba), 0.0)
        val adiante = itaberaba.aFrente(5_000.0, 90.0)
        assertEquals(5_000.0, itaberaba.metrosAte(adiante), 0.5)
        assertEquals(90.0, itaberaba.rumoAte(adiante), 0.1)
    }

    @Test fun pontoMaisPertoDoTrecho() {
        val de = itaberaba; val ate = itaberaba.aFrente(1_000.0, 0.0)
        val ao = itaberaba.aFrente(400.0, 0.0).aFrente(30.0, 90.0).noTrecho(de, ate)
        assertEquals(30.0, ao.metros, 0.3)
        assertEquals(0.4, ao.parte, 0.002)
        assertEquals(0.0, itaberaba.aFrente(50.0, 180.0).noTrecho(de, ate).parte, 0.0)
        assertEquals(50.0, itaberaba.aFrente(50.0, 180.0).noTrecho(de, de).metros, 0.3)
    }

    @Test fun viradas() {
        assertEquals(90.0, viradaEntre(350.0, 80.0), 1e-9)
        assertEquals(-20.0, viradaEntre(10.0, 350.0), 1e-9)
    }

    @Test fun textoDaDistancia() {
        assertEquals(listOf("0 m", "45 m", "350 m", "1,0 km", "2,4 km", "38 km", "1.204 km"), listOf(1.0, 44.0, 352.0, 997.0, 2_400.0, 38_200.0, 1_204_000.0).map(::distanciaLegivel))
    }

    @Test fun lerCoordenada() {
        fun perto(texto: String, certo: Lugar = itaberaba, metros: Double = 20.0) {
            val lido = LeituraDeLugar.ler(texto)
            assertNotNull(texto, lido)
            assertTrue("$texto: ${lido!!.metrosAte(certo)} m", lido.metrosAte(certo) < metros)
        }
        for (texto in listOf(
            "-12.5268, -40.3080", "-12.5268 -40.3080", " -12.5268;-40.3080 ", "-12,5268 -40,3080", "-12,5268; -40,3080", "-12,5268, -40,3080",
            "geo:-12.5268,-40.3080", "geo:-12.5268,-40.3080?z=17", "12°31'36.5\"S 40°18'28.8\"W", "12° 31,608' S, 40° 18,480' O", "12º31’36,5”s 40º18’28,8”o",
            "https://www.openstreetmap.org/#map=17/-12.5268/-40.3080".replace("/-40", ",-40"), "https://maps.google.com/?q=-12.5268,-40.3080", "https://www.google.com/maps/@-12.5268,-40.3080,17z",
        )) perto(texto)
        // O que o próprio app mostra volta para o mesmo lugar.
        for (ponto in listOf(itaberaba, salvador, Lugar(2.82, -60.67), Lugar(-33.7, -53.4))) {
            perto(ponto.decimal(), ponto, 2.0); perto(ponto.grausMinutosSegundos(), ponto, 3.0); perto(ponto.utm()!!, ponto, 3.0)
        }
        for (texto in listOf("", "rua 12, 40", "rua 7 de setembro", "192", "-95.0, 40.0", "12.5, 200.0", "12°75'S 40°O", "99C 123456 1234567", "hospital 2")) assertNull(texto, LeituraDeLugar.ler(texto))
    }
}
