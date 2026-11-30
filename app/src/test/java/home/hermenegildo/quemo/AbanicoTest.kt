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
    fun `el abanico son cinco sitios en el mismo cuarto de circulo que la app`() {
        val cx = 31f
        val cy = 90f
        val sitios = Abanico.sitios(cx, cy)
        assertEquals(5, sitios.size)

        // el radio de la app: 104 px (el punto de en medio queda en 103,2: el cuarto de
        // círculo de la web no es exacto y se copia tal cual, no se "corrige")
        sitios.forEach { s -> assertEquals(104f, hypot(s.x - cx, s.y - cy), 1f) }

        // el primero a la DERECHA del botón y el último justo DEBAJO: igual que la app
        assertEquals(cx + 104f, sitios.first().x, 0.01f)
        assertEquals(cy, sitios.first().y, 0.01f)
        assertEquals(cx, sitios.last().x, 0.01f)
        assertEquals(cy + 104f, sitios.last().y, 0.01f)
        // y todos abren hacia abajo y a la derecha: ni uno por encima ni a la izquierda
        sitios.forEach { s ->
            assertTrue("no sube por encima del botón", s.y >= cy - 0.01f)
            assertTrue("no se va a la izquierda", s.x >= cx - 0.01f)
        }
    }

    @Test
    fun `las cinco opciones caben en la ventana abierta`() {
        // esto es lo que fallaba: la de abajo (a pié) se cortaba
        assertTrue("alguna opción se sale de la ventana", Abanico.cabenTodas())
    }

    @Test
    fun `la ventana crece hacia abajo y a la derecha, sin mover el boton`() {
        val s = Abanico.ventanaAbierta(40, 900)
        assertEquals(40f, s.x, 0.01f)
        assertEquals(900f, s.y, 0.01f)
    }

    @Test
    fun `las burbujas quedan a la separacion de la app`() {
        // En la app los círculos de 56 px quedan a 40,8 px entre centros: se tocan un poco,
        // a propósito, para que el arco no se abra tanto que no llegue el pulgar. Se replica
        // tal cual; lo que no puede pasar es que dos opciones caigan en el mismo sitio.
        val sitios = Abanico.sitios(200f, 210f)
        for (i in sitios.indices) for (j in i + 1 until sitios.size) {
            val d = hypot(sitios[i].x - sitios[j].x, sitios[i].y - sitios[j].y)
            assertTrue("las burbujas $i y $j están pegadas de más ($d)", d >= 40f)
        }
    }

    @Test
    fun `el abanico se ordena como en la app`() {
        assertEquals(
            listOf("bici", "alta", "media", "baja", "a pié"),
            Modo.EN_ABANICO.map { it.etiqueta },
        )
    }

    @Test
    fun `la ventana no se sale de la pantalla`() {
        val s = Abanico.acotar(x = -30f, y = 1900f, ancho = 236, alto = 236, pantallaAncho = 1080, pantallaAlto = 2000)
        assertEquals(0f, s.x, 0.01f)
        assertEquals((2000 - 236).toFloat(), s.y, 0.01f)
    }
}
