package home.hermenegildo.quemo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La burbuja que se esconde en un lado. Tres casos y una promesa: escondida, al tocarla sale
 * entera y no empieza ni acaba ningún recorrido.
 */
class BordeTest {

    private val ancho = 62
    private val pantalla = 1080

    @Test
    fun `cerca del borde izquierdo se esconde asomando`() {
        val q = Borde.alSoltar(x = 10, ancho = ancho, pantalla = pantalla)
        assertTrue(q.oculto)
        assertTrue("deja ver un trozo", q.x + ancho >= Borde.ASOMO - 30)
        assertTrue("y está fuera de la pantalla por la izquierda", q.x < 0)
    }

    @Test
    fun `cerca del derecho se esconde por la derecha`() {
        val q = Borde.alSoltar(x = pantalla - ancho - 8, ancho = ancho, pantalla = pantalla)
        assertTrue(q.oculto)
        assertEquals(pantalla - Borde.ASOMO, q.x)
    }

    @Test
    fun `en mitad de la pantalla se queda donde la dejas`() {
        val q = Borde.alSoltar(x = 400, ancho = ancho, pantalla = pantalla)
        assertFalse(q.oculto)
        assertEquals(400, q.x)
    }

    @Test
    fun `al tocarla estando escondida sale entera del lado del que venia`() {
        assertEquals(0, Borde.alMostrar(x = -36, ancho = ancho, pantalla = pantalla))
        assertEquals(pantalla - ancho, Borde.alMostrar(x = pantalla - Borde.ASOMO, ancho = ancho, pantalla = pantalla))
    }

    @Test
    fun `nunca se queda fuera por la derecha`() {
        val q = Borde.alSoltar(x = 5000, ancho = ancho, pantalla = pantalla)
        assertTrue(q.oculto)   // muy a la derecha: se esconde
        assertEquals(pantalla - Borde.ASOMO, q.x)
    }
}
