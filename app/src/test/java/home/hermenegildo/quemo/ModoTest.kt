package home.hermenegildo.quemo

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Las cinco modalidades, sus botones de la notificación y la traducción al servicio.
 * La geometría del abanico desapareció con el abanico: ahora la elección vive en la
 * notificación, y lo que hay que fijar es que el botón `i` sea exactamente uno de los cinco.
 */
class ModoTest {

    @Test
    fun `las cinco modalidades son las pedidas y se traducen al servicio`() {
        assertEquals(listOf("a pié", "bici", "alta", "media", "baja"), Modo.values().map { it.etiqueta })
        assertEquals("andando", Modo.ANDANDO.clave)
        assertEquals("convencional", Modo.BICI.clave)
        assertEquals("electrica", Modo.ELECTRICA_ALTA.clave)
        assertEquals("alta", Modo.ELECTRICA_ALTA.asistencia)
        assertEquals("media", Modo.ELECTRICA_MEDIA.asistencia)
        assertEquals("baja", Modo.ELECTRICA_BAJA.asistencia)
    }

    @Test
    fun `el abanico tiene cinco opciones y este orden`() {
        assertEquals(listOf("bici", "alta", "media", "baja", "a pié"), Modo.EN_ABANICO.map { it.etiqueta })
        // lo que no se reconoce vuelve a bici, que es lo prudente
        assertEquals(Modo.BICI, Modo.de("loquesea", "media"))
    }

    @Test
    fun `lo que hay guardado del uso anterior se entiende al volver`() {
        assertEquals(Modo.ANDANDO, Modo.de("andando", "media"))
        assertEquals(Modo.BICI, Modo.de("convencional", "media"))
        assertEquals(Modo.BICI, Modo.de("montana", "media"))
        assertEquals(Modo.ELECTRICA_ALTA, Modo.de("electrica", "alta"))
        assertEquals(Modo.ELECTRICA_BAJA, Modo.de("electrica", "baja"))
        assertEquals(Modo.ELECTRICA_MEDIA, Modo.de("electrica", ""))
    }
}
