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

/**
 * El envío de un recorrido.
 *
 * Con remoteStorage no hay servidor al que mandarlo: el recorrido se escribe como documento
 * en el almacén de la persona (`quemo/actividades/<id>.json`), que es exactamente donde lo
 * busca la app web. Se da por bueno solo con 2xx; un 401/403 significa que el permiso ya no
 * vale y reintentar no arregla nada.
 */
object Api {

    // Queda el camino antiguo (servidor propio) para quien compile con local.properties.
    private const val BASE = BuildConfig.QUEMO_BASE_URL
    private const val TOKEN = BuildConfig.QUEMO_TOKEN

    fun enviar(ctx: Context, actividad: Map<String, Any>): Resultado {
        val cuenta = Cuenta.cargar(ctx)
        val r = if (cuenta != null) {
            aAlmacen(cuenta, actividad)
        } else if (BASE.isNotBlank() && TOKEN.isNotBlank()) {
            alServidor(actividad)
        } else {
            Resultado(false, true, "sin almacén: conecta tu remoteStorage")
        }
        apunta(ctx, if (r.ok) "guardado ✓" else r.motivo)
        if (!r.ok) aviso(ctx, r.motivo)
        return r
    }

    /** Escribe el recorrido en el remoteStorage de la persona. */
    private fun aAlmacen(cuenta: Cuenta.Datos, actividad: Map<String, Any>): Resultado {
        val id = (actividad["id"] as? String)?.ifBlank { null } ?: "burbuja-${System.currentTimeMillis()}"
        val cuerpo = try {
            JSONObject(actividad).put("id", id).toString()
        } catch (e: Exception) {
            return Resultado(false, false, "no se pudo preparar el JSON (${e.javaClass.simpleName})")
        }
        return try {
            val conexion = (URL(Cuenta.urlDocumento(cuenta.href, id)).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 25000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer ${cuenta.token}")
            }
            OutputStreamWriter(conexion.outputStream, "UTF-8").use { it.write(cuerpo) }
            val codigo = conexion.responseCode
            // en un 4xx el flujo bueno es errorStream; leer inputStream lanza excepción
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val respuesta = flujo?.bufferedReader()?.use { it.readText() } ?: ""
            conexion.disconnect()

            when {
                codigo in 200..299 -> Resultado(true, false, "guardado ✓")
                codigo == 401 || codigo == 403 -> Resultado(false, false, "permiso caducado: vuelve a conectar el almacén")
                codigo in 400..499 -> Resultado(false, false, "descartado: HTTP $codigo ${respuesta.take(60)}")
                else -> Resultado(false, true, "HTTP $codigo ${respuesta.take(40)}")
            }
        } catch (e: Exception) {
            Resultado(false, true, "sin red (${e.javaClass.simpleName})")
        }
    }

    /** Camino antiguo: POST al Quémo de casa. Solo si se compiló con URL y token. */
    private fun alServidor(actividad: Map<String, Any>): Resultado {
        val cuerpo = try {
            JSONObject(actividad).toString()
        } catch (e: Exception) {
            return Resultado(false, false, "no se pudo preparar el JSON (${e.javaClass.simpleName})")
        }
        return try {
            val conexion = (URL("$BASE/api/actividad").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("X-Token", TOKEN)
            }
            OutputStreamWriter(conexion.outputStream, "UTF-8").use { it.write(cuerpo) }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val respuesta = flujo?.bufferedReader()?.use { it.readText() } ?: ""
            conexion.disconnect()
            val json = try { JSONObject(respuesta) } catch (_: Exception) { null }
            val ok = json?.optBoolean("ok", false) ?: false
            val error = json?.optString("error", "") ?: ""
            when {
                codigo in 200..299 && ok -> Resultado(true, false, "guardado ✓")
                codigo == 409 -> Resultado(false, true, "HTTP 409 · $error".trim())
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

    /** Una lectura barata del almacén, para saber si el permiso sigue valiendo. */
    fun probar(ctx: Context): String {
        val cuenta = Cuenta.cargar(ctx)
        val texto = if (cuenta == null) {
            "sin almacén: escribe usuario@servidor y dale a Conectar"
        } else {
            try {
                val url = cuenta.href.trimEnd('/') + "/quemo/actividades/"
                val conexion = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("Authorization", "Bearer ${cuenta.token}")
                    setRequestProperty("Accept", "application/ld+json")
                }
                val codigo = conexion.responseCode
                val cuerpo = (if (codigo in 200..299) conexion.inputStream else conexion.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                conexion.disconnect()
                val cuantos = try {
                    JSONObject(cuerpo).optJSONObject("items")?.length() ?: 0
                } catch (_: Exception) { 0 }
                when (codigo) {
                    200 -> "conexión: HTTP 200 · $cuantos recorridos en el almacén"
                    401, 403 -> "conexión: HTTP $codigo · el permiso ya no vale, vuelve a conectar"
                    else -> "conexión: HTTP $codigo ${cuerpo.take(50)}"
                }
            } catch (e: Exception) {
                "conexión: ${e.javaClass.simpleName} (sin red o sin Tailscale)"
            }
        }
        apunta(ctx, texto)
        return texto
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
