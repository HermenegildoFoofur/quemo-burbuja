package home.hermenegildo.quemo

import android.content.Context
import android.widget.Toast
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lo que pasó con un envío, para poder decidir si se reintenta o se descarta. */
data class Resultado(val ok: Boolean, val reintentar: Boolean, val motivo: String)

/** Un POST a Quémo. Sin librerías: la app no necesita nada más. */
object Api {

    private const val BASE = BuildConfig.QUEMO_BASE_URL
    private const val TOKEN = BuildConfig.QUEMO_TOKEN

    /**
     * Manda el recorrido. Solo se da por bueno si el servicio contesta 2xx **y** un JSON con
     * `ok: true`: con `/actividad` (sin `/api`) el servidor devolvía la página web con un 200 y
     * el recorrido se perdía. Un 200 no basta.
     */
    fun enviar(ctx: Context, actividad: Map<String, Any>): Resultado {
        val cuerpo = try {
            JSONObject(actividad).toString()
        } catch (e: Exception) {
            return Resultado(false, false, "no se pudo preparar el JSON (${e.javaClass.simpleName})")
        }
        val r = intenta("$BASE/api/actividad", cuerpo)
        apunta(ctx, if (r.ok) "guardado ✓" else r.motivo)
        if (!r.ok) aviso(ctx, r.motivo)
        return r
    }

    /** Un intento contra la API. Devuelve si se guardó y, si no, si tiene sentido reintentar. */
    private fun intenta(direccion: String, cuerpo: String): Resultado {
        return try {
            val conexion = (URL(direccion).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("X-Token", TOKEN)
            }
            OutputStreamWriter(conexion.outputStream, "UTF-8").use { it.write(cuerpo) }

            val codigo = conexion.responseCode
            // OJO: en un 4xx el flujo bueno es errorStream; leer inputStream lanza
            // FileNotFoundException y eso se leía como «sin red» (y no lo era).
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val respuesta = flujo?.bufferedReader()?.use { it.readText() } ?: ""
            conexion.disconnect()

            val json = try { JSONObject(respuesta) } catch (_: Exception) { null }
            val ok = json?.optBoolean("ok", false) ?: false
            val error = json?.optString("error", "") ?: ""
            val detalle = json?.optString("detalle", "") ?: ""

            when {
                codigo in 200..299 && ok -> Resultado(true, false, "guardado ✓")
                // 4xx (salvo 409 «sin peso»): el cuerpo no sirve, reintentarlo no arregla nada
                codigo == 409 -> Resultado(false, true, "HTTP 409 · $error $detalle".trim())
                codigo in 400..499 -> Resultado(false, false, "descartado: HTTP $codigo · $error")
                else -> Resultado(false, true, "HTTP $codigo · ${error.ifBlank { respuesta.take(40) }}")
            }
        } catch (e: Exception) {
            Resultado(false, true, "sin red (${e.javaClass.simpleName})")
        }
    }

    /** Qué pasó en el último intento, para verlo en la app sin cables ni logs. */
    fun ultimo(ctx: Context): String =
        ctx.getSharedPreferences("quemo", Context.MODE_PRIVATE).getString("ultimoEnvio", "") ?: ""

    /** Una petición barata de solo lectura, para saber si el servidor se alcanza. */
    fun probar(ctx: Context): String {
        return try {
            val conexion = (URL("$BASE/api/peso").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("X-Token", TOKEN)
            }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val cuerpo = flujo?.bufferedReader()?.use { it.readText() } ?: ""
            conexion.disconnect()
            val texto = "conexión: HTTP $codigo ${cuerpo.take(60)}"
            apunta(ctx, texto)
            texto
        } catch (e: Exception) {
            val texto = "conexión: ${e.javaClass.simpleName} (sin red o sin Tailscale)"
            apunta(ctx, texto)
            texto
        }
    }

    private fun apunta(ctx: Context, texto: String) {
        val hora = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
        ctx.getSharedPreferences("quemo", Context.MODE_PRIVATE).edit()
            .putString("ultimoEnvio", "$hora · $texto").apply()
    }

    private fun aviso(ctx: Context, texto: String) {
        android.os.Handler(ctx.mainLooper).post { Toast.makeText(ctx, texto, Toast.LENGTH_LONG).show() }
    }
}
