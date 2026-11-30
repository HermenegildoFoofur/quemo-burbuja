package home.hermenegildo.quemo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Recorridos que no pudieron enviarse. Se guardan como ficheros JSON numerados y se reintentan
 * al acabar el siguiente recorrido y al abrir la app.
 *
 * Un recorrido que el servicio rechaza por su contenido (400: sin km o sin minutos) **no queda
 * en la cola para siempre**: se descarta y se dice por qué. Solo se reintenta lo que puede
 * mejorar solo: falta de red, 5xx y el 409 de «sin peso».
 */
object Cola {

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, "pendientes").apply { if (!exists()) mkdirs() }

    fun encolar(ctx: Context, actividad: Map<String, Any>) {
        File(dir(ctx), "rec-${System.currentTimeMillis()}.json")
            .writeText(JSONObject(actividad).toString())
    }

    /** Reintenta lo pendiente, de lo más viejo a lo más nuevo. */
    fun vaciar(ctx: Context) {
        val ficheros = dir(ctx).listFiles()?.sortedBy { it.name } ?: return
        for (f in ficheros) {
            val r = try {
                Api.enviar(ctx, JSONObject(f.readText()).aMapa())
            } catch (_: Exception) {
                Resultado(false, false, "descartado: fichero ilegible")
            }
            when {
                r.ok -> f.delete()
                r.reintentar -> return     // el orden importa: se para al primer fallo de red
                else -> f.delete()         // no hay nada que reintentar: fuera y a otra cosa
            }
        }
    }

    fun pendientes(ctx: Context): Int = dir(ctx).listFiles()?.size ?: 0

    private fun JSONObject.aMapa(): Map<String, Any> =
        keys().asSequence().associateWith { k -> convertir(get(k)) }

    private fun convertir(v: Any?): Any = when (v) {
        is JSONObject -> v.aMapa()
        is JSONArray -> (0 until v.length()).map { convertir(v.get(it)) }
        else -> v ?: ""
    }
}
