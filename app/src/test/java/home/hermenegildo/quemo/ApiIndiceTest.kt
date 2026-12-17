package home.hermenegildo.quemo

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El índice que la burbuja mantiene al día: es lo que la web lee para saber qué recorridos hay. */
class ApiIndiceTest {

    @Test
    fun sin_indice_previo_se_empieza_uno() {
        val nuevo = JSONObject(Api.indiceCon(null, "burbuja-1", "2026-12-14T21:00:00.000Z"))
        assertEquals(1, nuevo.getInt("v"))
        val items = nuevo.getJSONArray("items")
        assertEquals(1, items.length())
        assertEquals("burbuja-1", items.getJSONObject(0).getString("id"))
    }

    @Test
    fun el_nuevo_va_delante_y_los_viejos_se_quedan() {
        val antes = JSONObject()
            .put("v", 1)
            .put("items", org.json.JSONArray().put(JSONObject().put("id", "burbuja-1").put("inicio", "2026-12-13T10:00:00.000Z")))
            .toString()
        val nuevo = JSONObject(Api.indiceCon(antes, "burbuja-2", "2026-12-14T21:00:00.000Z"))
        val items = nuevo.getJSONArray("items")
        assertEquals(2, items.length())
        assertEquals("burbuja-2", items.getJSONObject(0).getString("id"))
        assertEquals("burbuja-1", items.getJSONObject(1).getString("id"))
    }

    @Test
    fun el_mismo_id_no_se_repite() {
        val antes = JSONObject()
            .put("items", org.json.JSONArray().put(JSONObject().put("id", "burbuja-7").put("inicio", "2026-12-01T00:00:00.000Z")))
            .toString()
        val nuevo = JSONObject(Api.indiceCon(antes, "burbuja-7", "2026-12-14T00:00:00.000Z"))
        val items = nuevo.getJSONArray("items")
        assertEquals(1, items.length())
        assertEquals("2026-12-14T00:00:00.000Z", items.getJSONObject(0).getString("inicio"))
    }

    @Test
    fun un_indice_roto_se_rehace_con_este_recorrido() {
        val nuevo = JSONObject(Api.indiceCon("esto no es json", "burbuja-9", "2026-12-14T00:00:00.000Z"))
        assertEquals(1, nuevo.getJSONArray("items").length())
        assertTrue(nuevo.toString().contains("burbuja-9"))
    }
}
