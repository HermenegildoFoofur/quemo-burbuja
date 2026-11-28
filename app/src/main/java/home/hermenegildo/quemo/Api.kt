package home.hermenegildo.quemo

import android.content.Context
import android.widget.Toast
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/** Un POST a Quémo. Sin librerías: la app no necesita nada más. */
object Api {

    private const val BASE = BuildConfig.QUEMO_BASE_URL
    private const val TOKEN = BuildConfig.QUEMO_TOKEN

    /**
     * Manda el recorrido. Devuelve true si el servicio lo aceptó (2xx), false si hay que
     * reintentarlo más tarde (sin red, 5xx). Un 4xx es un fallo del que no se sale
     * reintentando —token mal, cuerpo mal formado— y se avisa.
     */
    fun enviar(ctx: Context, actividad: Map<String, Any>): Boolean {
        return try {
            val cuerpo = JSONObject(actividad).toString()
            // OJO: la ruta es /api/actividad. Con /actividad el servicio responde la página web
            // con un 200 y el recorrido se daba por guardado sin guardarse: se perdió una salida
            // entera. Y por eso, además, se comprueba el CUERPO: un 200 no basta.
            val url = URL("$BASE/api/actividad")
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

            // tiene que ser un JSON con ok:true; si llega HTML, la petición no llegó a su sitio
            val guardado = try {
                JSONObject(respuesta).optBoolean("ok", false)
            } catch (_: Exception) { false }

            if (codigo in 200..299 && guardado) true else {
                aviso(ctx, if (codigo in 200..299) "Quémo no guardó el recorrido: se reintentará"
                          else "Quémo contestó $codigo: se guarda para reintentar")
                false
            }
        } catch (e: Exception) {
            aviso(ctx, "Sin red: el recorrido queda guardado y se reintenta")
            false
        }
    }

    private fun aviso(ctx: Context, texto: String) {
        android.os.Handler(ctx.mainLooper).post { Toast.makeText(ctx, texto, Toast.LENGTH_LONG).show() }
    }
}
