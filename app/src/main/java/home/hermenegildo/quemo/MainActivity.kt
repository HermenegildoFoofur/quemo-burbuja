package home.hermenegildo.quemo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * La pantalla que se ve una vez: pedir los permisos y arrancar la burbuja.
 *
 * Además lleva **diagnóstico**, que es lo que faltaba cuando la usuaria decía «no veo los
 * recorridos»: el último intento de envío con su código, cuántos quedan en cola y dos botones
 * para probar la conexión y reintentar a mano.
 *
 * Permisos que hacen falta, y son tres cosas distintas:
 *  1. ubicación (y «todo el tiempo», para que siga con la pantalla apagada);
 *  2. notificaciones (el aviso con las modalidades, Android 13+);
 *  3. dibujar encima de otras apps — se concede en un ajuste del sistema, no con un diálogo.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var estado: TextView
    private lateinit var diagnostico: TextView
    private lateinit var boton: Button
    private lateinit var campoCuenta: EditText
    private lateinit var estadoCuenta: TextView
    private lateinit var botonCuenta: Button
    private lateinit var cajaCuentas: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        raiz.addView(TextView(this).apply {
            text = "Burbuja de Quémo"
            textSize = 22f
        })
        // la versión, bien visible: con varias APK repartidas, saber cuál está puesta es lo primero
        raiz.addView(TextView(this).apply {
            text = "versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
            textSize = 13f
            setPadding(0, 4, 0, 0)
        })
        // --- almacén: la dirección de remoteStorage y el permiso ---
        raiz.addView(TextView(this).apply {
            text = "Tus almacenes de recorridos"
            textSize = 17f
            setPadding(0, 24, 0, 4)
        })
        estadoCuenta = TextView(this).apply { textSize = 14f; setPadding(0, 0, 0, 8) }
        raiz.addView(estadoCuenta)
        // un renglón por almacén guardado: se toca para usarlo, ✕ para olvidarlo
        cajaCuentas = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        raiz.addView(cajaCuentas)
        campoCuenta = EditText(this).apply {
            hint = "usuario@servidor"
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
        }
        raiz.addView(campoCuenta)
        botonCuenta = Button(this).apply {
            text = "Conectar almacén"
            setOnClickListener {
                val escrito = campoCuenta.text.toString()
                botonCuenta.isEnabled = false
                Thread {
                    val texto = try { Cuenta.autorizar(this@MainActivity, escrito) }
                    catch (e: Exception) { "no pude: ${e.message ?: e.javaClass.simpleName}" }
                    runOnUiThread { estadoCuenta.text = texto; botonCuenta.isEnabled = true }
                }.start()
            }
        }
        raiz.addView(botonCuenta)

        estado = TextView(this).apply { textSize = 15f; setPadding(0, 28, 0, 20) }
        raiz.addView(estado)

        boton = Button(this).apply {
            text = "Conceder permisos"
            setOnClickListener { pedir() }
        }
        raiz.addView(boton)

        raiz.addView(Button(this).apply {
            text = "Probar la conexión con Quémo"
            setOnClickListener { Thread { Api.probar(this@MainActivity); runOnUiThread { pintarEstado() } }.start() }
        })
        raiz.addView(Button(this).apply {
            text = "Reenviar los pendientes"
            setOnClickListener {
                Thread {
                    Cola.vaciar(this@MainActivity)
                    runOnUiThread { pintarEstado() }
                }.start()
            }
        })

        diagnostico = TextView(this).apply { textSize = 13f; setPadding(0, 24, 0, 8) }
        raiz.addView(ScrollView(this).apply { addView(diagnostico) })

        setContentView(raiz)
        atenderVuelta(intent)
        pintarEstado()
        Thread { Cola.vaciar(this) }.start()
        // ¿quedó un recorrido a medias? (el móvil cerró la app mientras grababas)
        preguntarSiSeguir()
    }

    /**
     * Si hay una copia de un recorrido sin acabar, se pregunta antes de nada: seguir donde se
     * quedó o tirarla. La copia la escribe el servicio cada 30 s mientras graba.
     */
    private fun preguntarSiSeguir() {
        val i = Guardado.leer(this) ?: return
        val km = String.format(java.util.Locale.getDefault(), "%.2f", i.km)
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Hay un recorrido sin acabar")
            .setMessage("Del ${hora(i.inicio)} · $km km · ${i.minutos()} min\n\n¿Lo continúo o lo dejo?")
            .setPositiveButton("Continuar") { _, _ ->
                startForegroundService(
                    Intent(this, BurbujaService::class.java)
                        .setAction(BurbujaService.ACCION_CONTINUAR)
                )
                pintarEstado()
            }
            .setNegativeButton("Dejarlo") { _, _ ->
                Guardado.borrar(this)
                pintarEstado()
            }
            .setCancelable(false)
            .show()
    }

    /** Vuelta del permiso: el navegador devuelve la app por quemo://oauth?code=… */
    private fun atenderVuelta(intent: Intent?) {
        val datos = intent?.data ?: return
        if (datos.scheme != "quemo" || datos.host != "oauth") return
        Thread {
            val texto = try { Cuenta.recibir(this, datos) }
            catch (e: Exception) { "no pude terminar el permiso: ${e.message ?: e.javaClass.simpleName}" }
            runOnUiThread {
                estadoCuenta.text = texto
                pintarEstado()
                pintarCuentas()
                Toast.makeText(this, texto, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        atenderVuelta(intent)
    }

    private fun hora(ms: Long): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))

    override fun onResume() {
        super.onResume()
        pintarEstado()
        pintarCuentas()
    }

    private fun todoConcedido(): Boolean {
        val fina = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val encima = Settings.canDrawOverlays(this)
        val notis = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return fina && encima && notis
    }

    /** La lista de almacenes: el que está en uso, marcado; los demás, a un toque. */
    private fun pintarCuentas() {
        val todas = Cuenta.lista(this)
        val activa = Cuenta.activa(this)
        cajaCuentas.removeAllViews()
        estadoCuenta.text = if (todas.isEmpty()) {
            "ninguno todavía: escribe la dirección y dale a Añadir"
        } else {
            "en uso: ${activa.ifBlank { todas.first().dir }}"
        }
        for (c in todas) {
            val fila = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 6, 0, 6)
            }
            val elegir = Button(this).apply {
                text = if (c.dir == activa) "✓ ${c.dir}" else c.dir
                textSize = 13f
                setOnClickListener {
                    Cuenta.cambiar(this@MainActivity, c.dir)
                    pintarCuentas()
                    Toast.makeText(this@MainActivity, "Ahora guardo en ${c.dir}", Toast.LENGTH_SHORT).show()
                }
            }
            fila.addView(elegir, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            fila.addView(Button(this).apply {
                text = "✕"
                textSize = 13f
                setOnClickListener {
                    Cuenta.olvidar(this@MainActivity, c.dir)
                    pintarCuentas()
                }
            })
            cajaCuentas.addView(fila)
        }
    }

    private fun pintarEstado() {
        val fina = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val fondo = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        val encima = Settings.canDrawOverlays(this)
        estado.text = buildString {
            append(if (fina) "✓" else "·"); append(" ubicación\n")
            append(if (fondo) "✓" else "·"); append(" ubicación todo el rato (pantalla apagada)\n")
            append(if (encima) "✓" else "·"); append(" dibujar encima de otras apps\n")
        }
        botonCuenta.text = "Añadir almacén"
        pintarCuentas()
        boton.text = if (todoConcedido()) "Poner la burbuja" else "Conceder permisos"
        boton.setOnClickListener { if (todoConcedido()) arrancar() else pedir() }

        val n = Cola.pendientes(this)
        val ult = Api.ultimo(this).ifBlank { "todavía no se ha enviado nada" }
        diagnostico.text = buildString {
            append("Recorrido en curso guardado: "); append(if (Guardado.hay(this@MainActivity)) "sí" else "no"); append("\n")
            append("Recorridos esperando: "); append(n); append("\n")
            append("Último intento: "); append(ult); append("\n\n")
            append("Almacén: "); append(Cuenta.estado(this@MainActivity))
            append("\nRecorridos van a: quemo/actividades/<id>.json")
        }
    }

    private fun pedir() {
        val faltan = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            faltan += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            faltan += Manifest.permission.POST_NOTIFICATIONS
        }
        if (faltan.isNotEmpty()) requestPermissions(faltan.toTypedArray(), 1)

        // «todo el tiempo» va aparte (Android 11+ no lo da junto con el de primer plano)
        if (Build.VERSION.SDK_INT >= 29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            Toast.makeText(this, "Activa «Permitir encima de otras apps»", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(codigo: Int, permisos: Array<out String>, resultados: IntArray) {
        super.onRequestPermissionsResult(codigo, permisos, resultados)
        pintarEstado()
        if (todoConcedido()) arrancar()
    }

    private fun arrancar() {
        startForegroundService(Intent(this, BurbujaService::class.java))
        Toast.makeText(this, "Ya puedes irte a Google Maps", Toast.LENGTH_SHORT).show()
        finish()
    }
}
