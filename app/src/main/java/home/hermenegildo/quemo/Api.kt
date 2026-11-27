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
            val url = URL("$BASE/actividad")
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
            conexion.disconnect()
            if (codigo in 200..299) true else {
                aviso(ctx, "Quémo contestó $codigo: se guarda para reintentar")
                codigo >= 500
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
