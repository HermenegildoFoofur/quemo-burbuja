package home.hermenegildo.quemo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Copia del recorrido en curso en el disco del móvil, cada medio minuto.
 *
 * Sirve para dos cosas: que un cierre del servicio (batería, fabricante peleón, reinicio) no se
 * lleve la salida entera, y poder ofrecer «¿sigues con el recorrido?» al volver a abrir la app.
 */
data class Instantanea(
    val modo: String,
    val asistencia: String,
    val inicio: Long,
    val km: Double,
    val peso: Double,
    val tiempoMovimiento: Long,
    val kmMovimiento: Double,
    val kcal: Double,
    val puntos: List<Punto>,
) {
    fun minutos(): Int = (((System.currentTimeMillis() - inicio) / 60000.0)).toInt().coerceAtLeast(0)
}

object Guardado {

    private fun fichero(ctx: Context) = File(ctx.filesDir, "enCurso.json")

    fun hay(ctx: Context): Boolean = fichero(ctx).exists()

    fun borrar(ctx: Context) { fichero(ctx).delete() }

    fun guardar(ctx: Context, i: Instantanea) {
        val puntos = JSONArray()
        // los últimos 6000 puntos bastan: a un punto por segundo son casi dos horas
        i.puntos.takeLast(6000).forEach { p ->
            puntos.put(JSONObject().put("lat", p.lat).put("lon", p.lon).put("t", p.t)
                .put("acc", p.acc.toDouble()).put("v", p.v))
        }
        val json = JSONObject()
            .put("modo", i.modo).put("asistencia", i.asistencia)
            .put("inicio", i.inicio).put("km", i.km).put("peso", i.peso)
            .put("tiempoMovimiento", i.tiempoMovimiento).put("kmMovimiento", i.kmMovimiento)
            .put("kcal", i.kcal).put("puntos", puntos)
        fichero(ctx).writeText(json.toString())
    }

    fun leer(ctx: Context): Instantanea? {
        return try {
            val f = fichero(ctx)
            if (!f.exists()) return null
            val j = JSONObject(f.readText())
            val puntos = mutableListOf<Punto>()
            val arr = j.optJSONArray("puntos") ?: JSONArray()
            for (k in 0 until arr.length()) {
                val p = arr.getJSONObject(k)
                puntos += Punto(
                    lat = p.getDouble("lat"), lon = p.getDouble("lon"),
                    t = p.getLong("t"), acc = p.optDouble("acc", 10.0).toFloat(),
                    v = p.optDouble("v", 0.0),
                )
            }
            Instantanea(
                modo = j.optString("modo", "convencional"),
                asistencia = j.optString("asistencia", "media"),
                inicio = j.optLong("inicio", 0L),
                km = j.optDouble("km", 0.0),
                peso = j.optDouble("peso", 85.0),
                tiempoMovimiento = j.optLong("tiempoMovimiento", 0L),
                kmMovimiento = j.optDouble("kmMovimiento", 0.0),
                kcal = j.optDouble("kcal", 0.0),
                puntos = puntos,
            )
        } catch (_: Exception) {
            null
        }
    }
}
