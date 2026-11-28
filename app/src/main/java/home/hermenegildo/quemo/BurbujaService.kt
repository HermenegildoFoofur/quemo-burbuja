package home.hermenegildo.quemo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * La burbuja y el GPS.
 *
 * Un servicio en primer plano que mantiene la notificación (lo que impide que Android mate la
 * lectura de ubicación) y dibuja la ventanita flotante encima de lo que haya, Maps incluido.
 *
 * La ventanita tiene **dos botones**: el grande de empezar/acabar y, **debajo**, el de la
 * modalidad. Al tocar el de modalidad se abre un **abanico de cinco opciones en arco**
 * (a pié · bici · eléctrica alta · media · baja), cada una del tamaño de un dedo con guantes:
 * la pastilla pequeña que había antes no había quien la acertara en marcha.
 */
class BurbujaService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var raiz: FrameLayout
    private lateinit var columna: LinearLayout
    private lateinit var botonGrande: FrameLayout
    private lateinit var texto: TextView
    private lateinit var botonModo: TextView
    private var abanico: FrameLayout? = null
    private lateinit var params: WindowManager.LayoutParams

    private val grabador = Grabador()
    private val mano = Handler(Looper.getMainLooper())
    private var modo = Modo.BICI
    private var abierto = false
    private var xAntes = 0
    private var yAntes = 0

    private var lm: LocationManager? = null
    private var escucha: android.location.LocationListener? = null
    private var arrastrando = false
    private var desdeX = 0f
    private var desdeY = 0f

    companion object {
        const val CANAL = "quemo-grabacion"
        const val AVISO = 41
        const val ACCION_ALTERNAR = "home.hermenegildo.quemo.ALTERNAR"
        const val ACCION_MODO = "home.hermenegildo.quemo.MODO"
        private const val DP_GRANDE = 62
        private const val DP_MODO = 48
        private const val DP_HUECO = 8
        private const val DP_OPCION = 58
        private val ALTO_CERRADA get() = DP_GRANDE + DP_HUECO + DP_MODO
        private const val LADO_ABIERTA = 236
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        crearCanal()
        cargarModo()
        pintar()
        refrescarTodo()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACCION_ALTERNAR -> alternar()
            ACCION_MODO -> if (abierto) cerrarAbanico() else abrirAbanico()
        }
        arrancarPrimerPlano()
        return START_STICKY
    }

    /* ------------------------------------------------------------- pintura */

    private fun pintar() {
        raiz = FrameLayout(this)

        columna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // El grande: empezar / acabar, con el cronómetro dentro.
        botonGrande = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.burbuja_fondo)
            layoutParams = LinearLayout.LayoutParams(dp(DP_GRANDE), dp(DP_GRANDE))
        }
        texto = TextView(this).apply {
            text = "▶"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        botonGrande.addView(texto, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER
        ))

        // Debajo, el de la modalidad: mismo lenguaje que el grande, un poco más pequeño.
        botonModo = TextView(this).apply {
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(0xFF7CC4FF.toInt())
            setBackgroundResource(R.drawable.pastilla_redonda_fondo)
            layoutParams = LinearLayout.LayoutParams(dp(DP_MODO), dp(DP_MODO)).apply {
                topMargin = dp(DP_HUECO)
            }
        }

        columna.addView(botonGrande)
        columna.addView(botonModo)
        raiz.addView(columna, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START
        ))

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(220)
        }

        botonGrande.setOnTouchListener(gesto { alternar() })
        botonModo.setOnTouchListener(gesto { if (abierto) cerrarAbanico() else abrirAbanico() })

        wm.addView(raiz, params)
    }

    /** Arrastrar mueve la ventanita; si no se ha movido, al soltar se pulsa. */
    private fun gesto(alPulsar: () -> Unit) = View.OnTouchListener { _: View, e: MotionEvent ->
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                desdeX = e.rawX; desdeY = e.rawY
                arrastrando = false
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - desdeX
                val dy = e.rawY - desdeY
                if (abs(dx) > 12 || abs(dy) > 12) {
                    arrastrando = true
                    params.x += dx.toInt()
                    params.y += dy.toInt()
                    wm.updateViewLayout(raiz, params)
                    desdeX = e.rawX; desdeY = e.rawY
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (!arrastrando) alPulsar()
                true
            }
            else -> false
        }
    }

    private fun refrescarTodo() {
        texto.text = if (grabador.grabando) {
            val s = ((System.currentTimeMillis() - grabador.inicio) / 1000).toInt()
            String.format("%d:%02d", s / 60, s % 60)
        } else "▶"
        texto.textSize = if (grabador.grabando) 15f else 24f
        texto.setTextColor(if (grabador.grabando) 0xFF111111.toInt() else Color.WHITE)
        botonGrande.setBackgroundResource(
            if (grabador.grabando) R.drawable.burbuja_fondo_lleno else R.drawable.burbuja_fondo
        )
        botonModo.text = "${modo.emoji}\n${modo.corto}"
        arrancarPrimerPlano()
    }

    /* ------------------------------------------------------------- abanico */

    private fun abrirAbanico() {
        if (abierto) return
        abierto = true
        xAntes = params.x
        yAntes = params.y

        val lado = dp(LADO_ABIERTA)
        val sitio = Abanico.ventanaAbierta(params.x, params.y, dp(ALTO_CERRADA), lado)
        val pantalla = resources.displayMetrics
        val acotado = Abanico.acotar(sitio.x, sitio.y, lado, lado, pantalla.widthPixels, pantalla.heightPixels)

        params.width = lado
        params.height = lado
        params.x = acotado.x.roundToInt()
        params.y = acotado.y.roundToInt()
        (columna.layoutParams as FrameLayout.LayoutParams).gravity = Gravity.BOTTOM or Gravity.START
        columna.requestLayout()

        val capa = FrameLayout(this)
        // el abanico gira alrededor del centro del botón de modalidad, pegado abajo a la izquierda
        val cx = dp(DP_GRANDE / 2).toFloat()
        val cy = (lado - dp(DP_MODO / 2)).toFloat()
        val radio = dp(Abanico.RADIO.toInt()).toFloat()
        val sitios = Abanico.sitios(cx, cy, Modo.values().size, radio)
        val lado2 = dp(DP_OPCION)

        Modo.values().forEachIndexed { i, m ->
            capa.addView(opcionDe(m), FrameLayout.LayoutParams(lado2, lado2).apply {
                leftMargin = (sitios[i].x - lado2 / 2f).roundToInt()
                topMargin = (sitios[i].y - lado2 / 2f).roundToInt()
            })
        }

        raiz.addView(capa, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        abanico = capa
        wm.updateViewLayout(raiz, params)
    }

    private fun cerrarAbanico() {
        if (!abierto) return
        abierto = false
        abanico?.let { raiz.removeView(it) }
        abanico = null

        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        params.x = xAntes
        params.y = yAntes
        (columna.layoutParams as FrameLayout.LayoutParams).gravity = Gravity.TOP or Gravity.START
        columna.requestLayout()
        wm.updateViewLayout(raiz, params)
    }

    /** Una opción del abanico: círculo del tamaño de un dedo, emoji grande y nombre debajo. */
    private fun opcionDe(m: Modo): LinearLayout {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(
                if (m == modo) R.drawable.pastilla_redonda_lleno else R.drawable.pastilla_redonda_fondo
            )
            isClickable = true
        }
        caja.addView(TextView(this).apply {
            text = m.emoji
            textSize = 17f
            gravity = Gravity.CENTER
        })
        caja.addView(TextView(this).apply {
            text = m.etiqueta
            textSize = 8.5f
            gravity = Gravity.CENTER
            setTextColor(if (m == modo) 0xFF111111.toInt() else 0xFF7CC4FF.toInt())
        })
        caja.setOnClickListener { elegir(m) }
        return caja
    }

    private fun elegir(m: Modo) {
        modo = m
        getSharedPreferences("quemo", Context.MODE_PRIVATE).edit()
            .putString("modo", m.clave).putString("asistencia", m.asistencia).apply()
        cerrarAbanico()
        refrescarTodo()
    }

    /* --------------------------------------------------------- grabación */

    private fun alternar() {
        if (grabador.grabando) acabar() else empezar()
    }

    private fun empezar() {
        grabador.peso = getSharedPreferences("quemo", Context.MODE_PRIVATE).getFloat("peso", 85f).toDouble()
        grabador.modo = modo.clave
        grabador.asistencia = modo.asistencia
        grabador.empezar()
        escucharGps()
        refrescarTodo()
        mano.post(repintar)
    }

    private fun acabar() {
        mano.removeCallbacks(repintar)
        pararGps()
        grabador.acabar()
        refrescarTodo()
        val carga = grabador.aJson()
        Thread {
            val ok = Api.enviar(this, carga)
            if (!ok) Cola.encolar(this, carga) else Cola.vaciar(this)
        }.start()
    }

    private val repintar = object : Runnable {
        override fun run() {
            refrescarTodo()
            if (grabador.grabando) mano.postDelayed(this, 1000)
        }
    }

    /* --------------------------------------------------------------- GPS */

    private fun escucharGps() {
        val gestor = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm = gestor
        val oyente = object : android.location.LocationListener {
            override fun onLocationChanged(loc: Location) {
                // cuenta el reloj al recibir el punto, no la marca del GPS (llega atrasada)
                grabador.anadir(loc.latitude, loc.longitude, System.currentTimeMillis(), loc.accuracy)
            }
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
            @Deprecated("Compatibilidad")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        }
        escucha = oyente
        try {
            gestor.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, oyente, Looper.getMainLooper())
        } catch (_: SecurityException) {
            // sin permiso no hay GPS: el recorrido saldrá a cero y se verá en el aviso
        }
    }

    private fun pararGps() {
        try { escucha?.let { lm?.removeUpdates(it) } } catch (_: Exception) { /* ya no estaba */ }
        escucha = null
    }

    /* ----------------------------------------------------------- modalidad */

    private fun cargarModo() {
        val p = getSharedPreferences("quemo", Context.MODE_PRIVATE)
        modo = Modo.de(
            p.getString("modo", "convencional") ?: "convencional",
            p.getString("asistencia", "media") ?: "media",
        )
    }

    /* ------------------------------------------------------- primer plano */

    private fun crearCanal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(CANAL, "Grabación de Quémo", NotificationManager.IMPORTANCE_LOW)
            canal.description = "Mantiene el GPS vivo mientras grabas"
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(canal)
        }
    }

    private fun arrancarPrimerPlano() {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val alternarPi = PendingIntent.getService(
            this, 1, Intent(this, BurbujaService::class.java).setAction(ACCION_ALTERNAR),
            PendingIntent.FLAG_IMMUTABLE
        )
        val modoPi = PendingIntent.getService(
            this, 2, Intent(this, BurbujaService::class.java).setAction(ACCION_MODO),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CANAL)
            .setContentTitle(if (grabador.grabando) "Grabando · ${modo.corto}" else "Burbuja lista")
            .setContentText(if (grabador.grabando) "Toca para acabar" else "Toca para empezar")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(abrir)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (grabador.grabando) "Acabar" else "Empezar", alternarPi).build())
            .addAction(Notification.Action.Builder(null, "Modalidad", modoPi).build())
            .build()
        startForeground(AVISO, n)
    }

    override fun onDestroy() {
        mano.removeCallbacks(repintar)
        pararGps()
        try { wm.removeView(raiz) } catch (_: Exception) { /* ya no estaba */ }
        super.onDestroy()
    }
}
