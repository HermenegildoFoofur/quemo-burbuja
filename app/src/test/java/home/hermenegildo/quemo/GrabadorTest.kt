package home.hermenegildo.quemo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Las cuentas de la burbuja, sin Android. Los mismos casos que tiene la web de Quémo:
 * una racha a velocidad conocida da su velocidad, una parada no sube la media, un salto
 * imposible no suma y un hueco de minutos no cuenta como intervalo.
 */
class GrabadorTest {

    private fun rueda(g: Grabador, lat: Double, metros: Double, n: Int, dtMs: Long, desde: Long): Pair<Double, Long> {
        var la = lat
        var t = desde
        for (i in 0 until n) {
            la += metros / 111_320.0
            t += dtMs
            g.anadir(la, -0.3763, t)
        }
        return la to t
    }

    @Test
    fun `rodando a 20 kmh la media es 20`() {
        val g = Grabador(modo = "bici", peso = 85.0)
        g.empezar(0)
        val (_, t) = rueda(g, 39.47, 5.55, 60, 1000, 0)     // 5,55 m/s = 20 km/h
        g.acabar(t)
        assertEquals(20.0, g.mediaKmh(), 1.0)
    }

    @Test
    fun `parada con ruido del GPS no sube la media`() {
        val g = Grabador(modo = "bici", peso = 85.0)
        g.empezar(0)
        val (lat, t) = rueda(g, 39.47, 5.55, 30, 1000, 0)
        val antes = g.mediaKmh()
        var tt = t
        for (i in 0 until 60) {                       // un minuto quieta, ±1 m de baile
            tt += 1000
            g.anadir(lat + ((i % 3 - 1) * 0.000009), -0.3763, tt)
        }
        g.acabar(tt)
        val despues = g.mediaKmh()
        assertTrue("no sube: $antes → $despues", despues <= antes + 1.0)
    }

    @Test
    fun `un salto imposible no suma distancia`() {
        val g = Grabador(modo = "bici", peso = 85.0)
        g.empezar(0)
        val (lat, t) = rueda(g, 39.47, 4.5, 30, 1000, 0)
        g.anadir(lat + 0.025, -0.3763, t + 1000)      // 2,8 km en un segundo
        g.acabar(t + 1000)
        assertTrue("km creíbles: ${g.km}", g.km < 0.2)
    }

    @Test
    fun `un hueco de minutos no da velocidad`() {
        val g = Grabador(modo = "bici", peso = 85.0)
        g.empezar(0)
        val (lat, t) = rueda(g, 39.47, 5.0, 10, 1000, 0)
        g.anadir(lat + 0.001, -0.3763, t + 5 * 60_000)   // 5 minutos sin señal
        assertTrue("la aguja no se dispara: ${g.velActual}", g.velActual < 25)
    }

    @Test
    fun `las kcal de una parada usan el MET de estar de pie`() {
        val kcal = Calorias.kcalIntervalo("montana", "media", 0.0, 60.0, 85.0)
        assertEquals(1.3 * 85.0 / 60.0, kcal, 0.01)
    }
}
