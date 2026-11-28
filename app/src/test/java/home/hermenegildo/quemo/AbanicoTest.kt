package home.hermenegildo.quemo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * El abanico de modalidades y su traducción al servicio, sin Android.
 *
 * Lo que se fija aquí: las cinco opciones son las que pidió la dueña (a pié, bici, eléctrica
 * alta, media y baja), cada una cae en un sitio distinto del arco a la distancia pedida, y al
 * abrir la ventana el botón que se ha tocado no se mueve de debajo del dedo.
 */
class AbanicoTest {

    @Test
    fun `las cinco modalidades son las pedidas y se traducen al servicio`() {
        assertEquals(
            listOf("a pié", "bici", "alta", "media", "baja"),
            Modo.values().map { it.etiqueta },
        )
        assertEquals("andando", Modo.ANDANDO.clave)
        assertEquals("convencional", Modo.BICI.clave)
        assertEquals("electrica", Modo.ELECTRICA_ALTA.clave)
        assertEquals("alta", Modo.ELECTRICA_ALTA.asistencia)
        assertEquals("media", Modo.ELECTRICA_MEDIA.asistencia)
        assertEquals("baja", Modo.ELECTRICA_BAJA.asistencia)
    }

    @Test
    fun `lo que manda la web se entiende al volver`() {
        assertEquals(Modo.ANDANDO, Modo.de("andando", "media"))
        assertEquals(Modo.BICI, Modo.de("convencional", "media"))
        assertEquals(Modo.BICI, Modo.de("montana", "media"))   // la bici de montaña es «bici»
        assertEquals(Modo.ELECTRICA_ALTA, Modo.de("electrica", "alta"))
        assertEquals(Modo.ELECTRICA_BAJA, Modo.de("electrica", "baja"))
        assertEquals(Modo.ELECTRICA_MEDIA, Modo.de("electrica", ""))
    }

    @Test
    fun `el abanico son cinco sitios en arco a la misma distancia`() {
        val cx = 31f
        val cy = 212f
        val radio = 110f
        val sitios = Abanico.sitios(cx, cy, 5, radio)
        assertEquals(5, sitios.size)

        sitios.forEach { s ->
            assertEquals(radio, hypot(s.x - cx, s.y - cy), 0.5f)
        }
        // el primero arriba (por encima del botón) y el último a la derecha y más bajo
        assertTrue("a pié va arriba", sitios.first().y < cy - radio + 5)
        assertTrue("eléctrica baja a la derecha", sitios.last().x > cx + radio * 0.9f)
        // y van bajando de izquierda a derecha, sin cruzarse
        val xs = sitios.map { it.x }
        assertEquals(xs.sorted(), xs)
        // y bajando: el de arriba es el primero y el último queda más abajo
        val ys = sitios.map { it.y }
        assertEquals(ys.sorted(), ys)
    }

    @Test
    fun `al abrir la ventana el botón de modalidad no se mueve`() {
        val x = 40
        val y = 900
        val cerrada = 118
        val abierta = 236
        val s = Abanico.ventanaAbierta(x, y, cerrada, abierta)
        // la columna está pegada abajo: la base sigue en el mismo sitio
        assertEquals((y + cerrada).toFloat(), s.y + abierta, 0.01f)
        assertEquals(x.toFloat(), s.x, 0.01f)
    }

    @Test
    fun `la ventana no se sale de la pantalla`() {
        val s = Abanico.acotar(x = -30f, y = 1900f, ancho = 236, alto = 236, pantallaAncho = 1080, pantallaAlto = 2000)
        assertEquals(0f, s.x, 0.01f)
        assertEquals((2000 - 236).toFloat(), s.y, 0.01f)
    }
}
