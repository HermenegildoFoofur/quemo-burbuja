package home.hermenegildo.quemo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Recorridos que no pudieron enviarse (sin cobertura en mitad del monte, típicamente).
 *
 * Se guardan como ficheros JSON numerados en el directorio privado de la app, y se reintentan
 * al acabar el siguiente recorrido y al abrir la app. Nada se pierde y no hace falta base de
 * datos para tres o cuatro ficheros al mes.
 */
object Cola {

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, "pendientes").apply { if (!exists()) mkdirs() }

    fun encolar(ctx: Context, actividad: Map<String, Any>) {
        val n = System.currentTimeMillis()
        File(dir(ctx), "rec-$n.json").writeText(JSONObject(actividad).toString())
    }

    /** Reintenta todo lo pendiente, de lo más viejo a lo más nuevo. */
    fun vaciar(ctx: Context) {
        val ficheros = dir(ctx).listFiles()?.sortedBy { it.name } ?: return
        for (f in ficheros) {
            val ok = try {
                val json = JSONObject(f.readText())
                Api.enviar(ctx, json.aMapa())
            } catch (_: Exception) {
                false
            }
            if (ok) f.delete() else return    // se para al primer fallo: el orden importa
        }
    }

    fun pendientes(ctx: Context): Int = dir(ctx).listFiles()?.size ?: 0

    /** JSONObject → Map anidado, que es lo que come `Api.enviar`. */
    private fun JSONObject.aMapa(): Map<String, Any> = keys().asSequence().associateWith { k -> convertir(get(k)) }

    private fun convertir(v: Any?): Any = when (v) {
        is JSONObject -> v.aMapa()
        is JSONArray -> (0 until v.length()).map { convertir(v.get(it)) }
        else -> v ?: ""
    }
}
