package home.hermenegildo.quemo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

/**
 * La burbuja y el GPS.
 *
 * Un único servicio en primer plano: mantiene la notificación (que es lo que impide que
 * Android mate la lectura de ubicación) y dibuja la burbuja encima de lo que haya,
 * Google Maps incluido. Al grabar arranca un `LocationListener` propio y le pasa los puntos
 * al `Grabador`, que es quien sabe de cuentas.
 *
 * Vive de dos toques: uno corto empieza o acaba; uno largo cambia de modalidad.
 */
class BurbujaService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var burbuja: FrameLayout
    private lateinit var texto: TextView
    private lateinit var params: WindowManager.LayoutParams
    private val grabador = Grabador()
    private val mano = Handler(Looper.getMainLooper())

    private var lm: LocationManager? = null
    private var escucha: android.location.LocationListener? = null
    private var arrastrando = false
    private var desdeX = 0f
    private var desdeY = 0f
    private var tocadoEn = 0L

    companion object {
        const val CANAL = "quemo-grabacion"
        const val AVISO = 41
        const val ACCION_ALTERNAR = "home.hermenegildo.quemo.ALTERNAR"
        const val ACCION_PARAR_SERVICIO = "home.hermenegildo.quemo.PARAR_SERVICIO"
        private const val LARGO_MS = 600
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        crearCanal()
        pintarBurbuja()
        cargarModalidad()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACCION_ALTERNAR -> alternar()
            ACCION_PARAR_SERVICIO -> { alternar(); stopSelf() }
        }
        arrancarPrimerPlano()
        return START_STICKY
    }

    /* ------------------------------------------------------------- burbuja */

    private fun pintarBurbuja() {
        burbuja = FrameLayout(this)
        burbuja.setBackgroundResource(R.drawable.burbuja_fondo)
        texto = TextView(this).apply {
            text = "▶"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
        }
        burbuja.addView(texto, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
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
            x = 24
            y = 260
        }

        burbuja.setOnTouchListener { v: View, e: MotionEvent ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    desdeX = e.rawX; desdeY = e.rawY
                    tocadoEn = SystemClock.elapsedRealtime()
                    arrastrando = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - desdeX
                    val dy = e.rawY - desdeY
                    if (abs(dx) > 12 || abs(dy) > 12) {
                        arrastrando = true
                        params.x = (params.x + dx.toInt())
                        params.y = (params.y + dy.toInt())
                        wm.updateViewLayout(burbuja, params)
                        desdeX = e.rawX; desdeY = e.rawY
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val mantenido = SystemClock.elapsedRealtime() - tocadoEn
                    if (!arrastrando) {
                        if (mantenido >= LARGO_MS) cambiarModalidad() else alternar()
                    }
                    true
                }
                else -> false
            }
        }
        wm.addView(burbuja, params)
    }

    private fun refrescarTexto() {
        texto.text = if (grabador.grabando) {
            val s = ((System.currentTimeMillis() - grabador.inicio) / 1000).toInt()
            String.format("%d:%02d", s / 60, s % 60)
        } else "▶"
        texto.textSize = if (grabador.grabando) 14f else 22f
    }

    /* --------------------------------------------------------- grabación */

    private fun alternar() {
        if (grabador.grabando) acabar() else empezar()
    }

    private fun empezar() {
        grabador.peso = getSharedPreferences("quemo", Context.MODE_PRIVATE).getFloat("peso", 85f).toDouble()
        grabador.empezar()
        escucharGps()
        refrescarTexto()
        mano.post(repintar)
        arrancarPrimerPlano()
    }

    private fun acabar() {
        mano.removeCallbacks(repintar)
        pararGps()
        grabador.acabar()
        refrescarTexto()
        val carga = grabador.aJson()
        Thread {
            val ok = Api.enviar(this, carga)
            if (!ok) Cola.encolar(this, carga) else Cola.vaciar(this)
        }.start()
    }

    private val repintar = object : Runnable {
        override fun run() {
            refrescarTexto()
            if (grabador.grabando) mano.postDelayed(this, 1000)
        }
    }

    private fun escucharGps() {
        val gestor = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm = gestor
        val oyente = object : android.location.LocationListener {
            override fun onLocationChanged(loc: Location) {
                // el instante que cuenta es el del reloj al recibirlo, no el del GPS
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
            // sin permiso no hay GPS: la actividad saldrá vacía y se verá en el aviso
        }
    }

    private fun pararGps() {
        try {
            escucha?.let { lm?.removeUpdates(it) }
        } catch (_: Exception) { /* ya no estaba */ }
        escucha = null
    }

    /* ----------------------------------------------------------- modalidad */

    private val modalidades = listOf("bici", "montana", "electrica", "andando")

    private fun cargarModalidad() {
        val prefs = getSharedPreferences("quemo", Context.MODE_PRIVATE)
        grabador.modo = prefs.getString("modo", "bici") ?: "bici"
        grabador.asistencia = prefs.getString("asistencia", "media") ?: "media"
    }

    private fun cambiarModalidad() {
        val i = (modalidades.indexOf(grabador.modo) + 1) % modalidades.size
        grabador.modo = modalidades[i]
        getSharedPreferences("quemo", Context.MODE_PRIVATE).edit().putString("modo", grabador.modo).apply()
        texto.text = nombreModo(grabador.modo)
        texto.textSize = 11f
        mano.postDelayed({ if (!grabador.grabando) refrescarTexto() }, 1200)
    }

    private fun nombreModo(m: String) = when (m) {
        "montana" -> "MTB"; "electrica" -> "Eléc"; "andando" -> "A pié"; else -> "Bici"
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
        val n = Notification.Builder(this, CANAL)
            .setContentTitle(if (grabador.grabando) "Grabando recorrido" else "Burbuja lista")
            .setContentText(if (grabador.grabando) "Toca para acabar" else "Toca para empezar")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(abrir)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (grabador.grabando) "Acabar" else "Empezar", alternarPi).build())
            .build()
        startForeground(AVISO, n)
    }

    override fun onDestroy() {
        mano.removeCallbacks(repintar)
        pararGps()
        try { wm.removeView(burbuja) } catch (_: Exception) { /* ya no estaba */ }
        super.onDestroy()
    }
}
