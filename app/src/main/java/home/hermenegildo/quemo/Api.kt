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

/** Un POST a Quémo. Sin librerías: la app no necesita nada más. */
object Api {

    private const val BASE = BuildConfig.QUEMO_BASE_URL
    private const val TOKEN = BuildConfig.QUEMO_TOKEN

    /**
     * Por dónde se puede llegar al servicio, en orden: primero la dirección de Tailscale (que
     * vale desde cualquier sitio) y después la de casa por la red local (http). El móvil de la
     * dueña pasa días sin Tailscale conectado: con una sola dirección, todo lo grabado se
     * quedaba en la cola sin que se notara.
     */
    private val DIRECCIONES = listOf(
        BASE to "$BASE/api/actividad",
        "http://192.168.0.103:8782" to "http://192.168.0.103:8782/api/actividad",
    )

    /**
     * Manda el recorrido. Devuelve true solo si el servicio contesta 2xx **y** un JSON con
     * `ok: true`: con `/actividad` (sin `/api`) el servidor devolvía la página web con un 200,
     * la app lo daba por guardado y el recorrido se perdía. Un 200 no basta.
     */
    fun enviar(ctx: Context, actividad: Map<String, Any>): Boolean {
        var ultimoFallo = ""
        for ((nombre, direccion) in DIRECCIONES) {
            val (ok, motivo) = intenta(ctx, direccion, JSONObject(actividad).toString())
            if (ok) { apunta(ctx, "guardado ✓ por $nombre"); return true }
            ultimoFallo = motivo
        }
        apunta(ctx, ultimoFallo)
        aviso(ctx, "No se pudo guardar: $ultimoFallo")
        return false
    }

    /** Un intento contra una dirección. Devuelve si se guardó y, si no, por qué. */
    private fun intenta(ctx: Context, direccion: String, cuerpo: String): Pair<Boolean, String> {
        return try {
            val url = URL(direccion)
            val conexion = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("X-Token", TOKEN)
            }
            OutputStreamWriter(conexion.outputStream, "UTF-8").use { it.write(cuerpo) }
            val codigo = conexion.responseCode
            val respuesta = conexion.inputStream?.bufferedReader()?.use { it.readText() } ?: ""
            conexion.disconnect()

            val ok = try { JSONObject(respuesta).optBoolean("ok", false) } catch (_: Exception) { false }

            if (codigo in 200..299 && ok) true to ""
            else false to "HTTP $codigo ${respuesta.take(40)}"
        } catch (e: Exception) {
            false to "sin red (${e.javaClass.simpleName})"
        }
    }

    /** Qué pasó en el último intento, para poder verlo en la app sin cables ni logs. */
    fun ultimo(ctx: Context): String =
        ctx.getSharedPreferences("quemo", Context.MODE_PRIVATE).getString("ultimoEnvio", "") ?: ""

    /** Una petición barata de solo lectura, para saber si el servidor se alcanza. */
    fun probar(ctx: Context): String {
        return try {
            val url = URL("$BASE/api/peso")
            val conexion = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("X-Token", TOKEN)
            }
            val codigo = conexion.responseCode
            conexion.disconnect()
            val texto = "conexión: HTTP $codigo"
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
