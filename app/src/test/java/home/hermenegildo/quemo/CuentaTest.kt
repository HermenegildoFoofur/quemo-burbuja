package home.hermenegildo.quemo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que se puede comprobar sin móvil ni red: direcciones, PKCE, URLs y la lista de almacenes. */
class CuentaTest {

    @Test
    fun direccion_normaliza_y_rechaza_lo_que_no_lo_es() {
        assertEquals("adela@hermenegildo.test", Cuenta.normalizar("  Adela@Hermenegildo.TEST "))
        assertNull(Cuenta.normalizar("adela"))
        assertNull(Cuenta.normalizar("adela@servidor"))          // sin punto: no es un dominio
        assertNull(Cuenta.normalizar("a@b@c.test"))
    }

    @Test
    fun la_url_del_indice_cuelga_de_quemo() {
        assertEquals("https://casa.test/storage/adela/quemo/indice.json", Cuenta.urlIndice("https://casa.test/storage/adela/"))
        assertEquals("https://casa.test/storage/adela/quemo/indice.json", Cuenta.urlIndice("https://casa.test/storage/adela"))
    }

    @Test
    fun pkce_va_en_base64url_y_el_reto_es_el_sha256() {
        val v = Cuenta.verifier()
        assertEquals(43, v.length)                                // 32 bytes sin relleno
        assertTrue("solo caracteres de base64url", Regex("^[A-Za-z0-9_-]+$").matches(v))

        // vector conocido: sha256("abc") en base64url
        assertEquals("ungWv48Bz-pBQUDeXa4iI7ADYaOWF3qctBD_YfIAFa0", Cuenta.reto("abc"))
        assertTrue(Cuenta.verifier() != v)                        // cada intento, uno nuevo
    }

    @Test
    fun la_url_del_permiso_lleva_lo_que_pide_la_spec() {
        val url = Cuenta.urlAutorizar(
            "https://casa.test/remotemongo/oauth/adela?algo=1",
            "RETO", "ESTADO",
        )
        assertTrue(url.startsWith("https://casa.test/remotemongo/oauth/adela?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("code_challenge=RETO"))
        assertTrue(url.contains("state=ESTADO"))
        assertTrue(url.contains("redirect_uri=quemo%3A%2F%2Foauth"))
        assertTrue(url.contains("scope=quemo%3Arw"))
        assertTrue("no arrastra la consulta vieja", !url.contains("algo=1"))
    }

    @Test
    fun el_canje_va_al_token_del_mismo_servidor() {
        assertEquals(
            "https://casa.test/remotemongo/oauth/token",
            Cuenta.urlToken("https://casa.test/remotemongo/oauth/adela"),
        )
    }

    @Test
    fun el_recorrido_se_escribe_en_la_carpeta_de_la_app() {
        assertEquals(
            "https://casa.test/remotemongo/storage/adela/quemo/actividades/burbuja-1.json",
            Cuenta.urlDocumento("https://casa.test/remotemongo/storage/adela/", "burbuja-1"),
        )
    }

    /* ------------------------------------------------- varios almacenes guardados */

    @Test
    fun se_pueden_guardar_varios_almacenes_y_cambiar_entre_ellos() {
        var json = ""
        json = Cuenta.guardarEnLista(json, Cuenta.Datos("ana@uno.test", "https://uno.test/storage/ana/", "tA"))
        json = Cuenta.guardarEnLista(json, Cuenta.Datos("bea@dos.test", "https://dos.test/storage/bea", "tB"))

        val lista = Cuenta.leerLista(json)
        assertEquals(2, lista.size)
        assertEquals("ana@uno.test", lista[0].dir)
        // la barra final del almacén se quita al guardar
        assertEquals("https://uno.test/storage/ana", lista[0].href)

        // volver a conectar el mismo almacén lo actualiza, no lo duplica
        json = Cuenta.guardarEnLista(json, Cuenta.Datos("ana@uno.test", "https://uno.test/storage/ana", "tA2"))
        assertEquals(2, Cuenta.leerLista(json).size)
        assertEquals("tA2", Cuenta.leerLista(json).first { it.dir == "ana@uno.test" }.token)

        // olvidar uno deja el otro
        json = Cuenta.quitarDeLista(json, "bea@dos.test")
        assertEquals(listOf("ana@uno.test"), Cuenta.leerLista(json).map { it.dir })
    }

    @Test
    fun una_lista_rota_o_vacia_no_rompe_nada() {
        assertEquals(0, Cuenta.leerLista("").size)
        assertEquals(0, Cuenta.leerLista("{no es json").size)
        assertEquals(0, Cuenta.leerLista("[{\"dir\":\"\",\"href\":\"\",\"token\":\"\"}]").size)
    }
}
