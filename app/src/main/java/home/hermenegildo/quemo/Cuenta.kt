package home.hermenegildo.quemo

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * El almacén remoteStorage de la persona: dirección `usuario@servidor`, permiso y token.
 *
 * El permiso se pide una vez y sin teclear contraseñas en la app: se abre el navegador en el
 * servidor de la persona, ella da el permiso, y el servidor devuelve la app por `quemo://oauth`
 * con un código. El código se canjea aquí mismo por el token (PKCE, como manda la spec).
 */
object Cuenta {

    /** La vuelta del permiso. Tiene que coincidir con el intent-filter del manifiesto. */
    const val VUELTA = "quemo://oauth"

    private const val PREFS = "cuenta"
    private const val CLIENTE = "quemo-burbuja"
    private const val PERMISO = "quemo:rw"     // la carpeta de la app dentro del almacén

    data class Datos(val dir: String, val href: String, val token: String)

    /* ------------------------------------------------------------ lo guardado */

    fun cargar(ctx: Context): Datos? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dir = p.getString("dir", "").orEmpty()
        val href = (p.getString("href", "").orEmpty()).trimEnd('/')
        val token = p.getString("token", "").orEmpty()
        return if (dir.isNotBlank() && href.isNotBlank() && token.isNotBlank()) Datos(dir, href, token) else null
    }

    fun olvidar(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Texto corto para enseñar en la app. */
    fun estado(ctx: Context): String {
        val d = cargar(ctx) ?: return "sin almacén conectado"
        return "almacén: ${d.dir}"
    }

    /* --------------------------------------------------------- piezas sueltas */

    /** «Adela@Servidor.org » -> «adela@servidor.org». Null si no tiene forma de dirección. */
    fun normalizar(dir: String): String? {
        val d = dir.trim().lowercase()
        return if (Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(d)) d else null
    }

    /** Verificador PKCE: 32 bytes al azar en base64url, sin relleno. */
    fun verifier(): String {
        val azar = ByteArray(32)
        SecureRandom().nextBytes(azar)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(azar)
    }

    /** El reto que se manda al servidor: SHA-256 del verificador, en base64url. */
    fun reto(verifier: String): String {
        val resumen = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(resumen)
    }

    private fun codifica(x: String): String = URLEncoder.encode(x, "UTF-8")

    /** La dirección a la que se manda a la persona para que dé el permiso. */
    fun urlAutorizar(auth: String, reto: String, estado: String): String {
        val base = auth.substringBefore('?')
        return base + "?" +
            "redirect_uri=" + codifica(VUELTA) +
            "&scope=" + codifica(PERMISO) +
            "&client_id=" + codifica(CLIENTE) +
            "&response_type=code" +
            "&code_challenge_method=S256" +
            "&code_challenge=" + codifica(reto) +
            "&state=" + codifica(estado)
    }

    /** El canje del código: /oauth/token del mismo servidor. */
    fun urlToken(auth: String): String = auth.substringBefore('?').replace(Regex("/oauth/[^/]+/?$"), "/oauth/token")

    /** Dónde vive un recorrido dentro del almacén. */
    fun urlDocumento(href: String, id: String): String =
        href.trimEnd('/') + "/quemo/actividades/" + codifica(id) + ".json"

    /* -------------------------------------------------------- permiso (OAuth) */

    /** Pregunta al servidor dónde están su almacén y su página de permisos (webfinger). */
    fun descubre(dir: String): Pair<String, String> {
        val host = dir.substringAfter('@')
        val url = "https://$host/.well-known/webfinger?resource=" + codifica("acct:$dir")
        val conexion = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
        }
        val codigo = conexion.responseCode
        val cuerpo = (if (codigo in 200..299) conexion.inputStream else conexion.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        conexion.disconnect()
        if (codigo !in 200..299) throw IllegalStateException("webfinger HTTP $codigo")

        val enlaces = JSONObject(cuerpo).optJSONArray("links") ?: throw IllegalStateException("el servidor no anuncia remoteStorage")
        var href = ""
        var auth = ""
        for (i in 0 until enlaces.length()) {
            val e = enlaces.optJSONObject(i) ?: continue
            val rel = e.optString("rel", "")
            if (rel == "remoteStorage") href = e.optString("href", "")
            else if (rel.contains("remotestorage", ignoreCase = true)) auth = e.optString("href", "")
        }
        if (href.isBlank()) throw IllegalStateException("esa dirección no anuncia remoteStorage")
        val limpio = href.trimEnd('/')
        if (auth.isBlank()) auth = limpio.replace(Regex("/storage/[^/]+/?$"), "/oauth/" + dir.substringBefore('@'))
        return limpio to auth
    }

    /**
     * Abre el navegador para dar el permiso. Devuelve el texto que se enseña mientras tanto.
     * El estado y el verificador se apuntan para comprobarlos cuando vuelva.
     */
    fun autorizar(ctx: Context, direccion: String): String {
        val dir = normalizar(direccion) ?: return "Escribe la dirección como usuario@servidor"
        val (href, auth) = descubre(dir)
        val verificador = verifier()
        val estado = System.currentTimeMillis().toString(36) + SecureRandom().nextInt(1 shl 20).toString(36)

        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("pendiente", dir)
            .putString("href", href)
            .putString("auth", auth)
            .putString("verifier", verificador)
            .putString("estado", estado)
            .apply()

        val destino = Intent(Intent.ACTION_VIEW, Uri.parse(urlAutorizar(auth, reto(verificador), estado)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(destino)
        return "Te llevo a ${dir} para que des el permiso…"
    }

    /** Vuelta del permiso: se canjea el código por el token y se guarda. */
    fun recibir(ctx: Context, uri: Uri): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val codigo = uri.getQueryParameter("code") ?: return "la vuelta no traía código"
        val venia = uri.getQueryParameter("state").orEmpty()
        val esperado = p.getString("estado", "").orEmpty()
        if (esperado.isNotEmpty() && venia.isNotEmpty() && venia != esperado) return "la vuelta no es de este intento"
        val verificador = p.getString("verifier", "").orEmpty()
        val auth = p.getString("auth", "").orEmpty()
        val dir = p.getString("pendiente", "").orEmpty()
        if (verificador.isEmpty() || auth.isEmpty() || dir.isEmpty()) return "no hay un permiso a medias que completar"

        val cuerpo = "grant_type=authorization_code" +
            "&code=" + codifica(codigo) +
            "&code_verifier=" + codifica(verificador) +
            "&client_id=" + codifica(CLIENTE) +
            "&redirect_uri=" + codifica(VUELTA)

        val conexion = (URL(urlToken(auth)).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        OutputStreamWriter(conexion.outputStream, "UTF-8").use { it.write(cuerpo) }
        val codigoHttp = conexion.responseCode
        val respuesta = (if (codigoHttp in 200..299) conexion.inputStream else conexion.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        conexion.disconnect()

        val token = try { JSONObject(respuesta).optString("access_token", "") } catch (_: Exception) { "" }
        if (token.isBlank()) return "el servidor no dio permiso (HTTP $codigoHttp)"

        val href = (p.getString("href", "").orEmpty()).trimEnd('/')
        p.edit()
            .putString("dir", dir)
            .putString("href", href)
            .putString("token", token)
            .remove("pendiente").remove("verifier").remove("estado").remove("auth")
            .apply()
        return "permiso guardado: $dir"
    }
}
