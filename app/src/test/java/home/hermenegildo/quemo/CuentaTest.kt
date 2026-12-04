package home.hermenegildo.quemo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que se puede comprobar sin móvil ni red: direcciones, PKCE y URLs del permiso. */
class CuentaTest {

    @Test
    fun direccion_normaliza_y_rechaza_lo_que_no_lo_es() {
        assertEquals("adela@hermenegildo.test", Cuenta.normalizar("  Adela@Hermenegildo.TEST "))
        assertNull(Cuenta.normalizar("adela"))
        assertNull(Cuenta.normalizar("adela@servidor"))          // sin punto: no es un dominio
        assertNull(Cuenta.normalizar("a@b@c.test"))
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
}
