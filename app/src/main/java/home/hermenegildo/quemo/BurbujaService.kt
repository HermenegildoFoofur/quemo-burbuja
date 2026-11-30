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
import android.widget.RemoteViews
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * La burbuja y el GPS.
 *
 * La ventanita flotante es **un solo botón**: empezar o acabar. Todo lo demás vive en la
 * notificación, que es donde se maneja con el móvil en el bolsillo o en el manillar:
 *  · las **cinco modalidades** en una fila (la puesta, en verde),
 *  · y **cerrar la burbuja**, que para el servicio y quita el botón.
 *
 * Antes la modalidad estaba en un abanico sobre la propia burbuja: se comía media pantalla,
 * tapaba los chats de debajo y la última opción se cortaba. Aquí no hay abanico.
 */
class BurbujaService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var boton: FrameLayout
    private lateinit var texto: TextView
    private lateinit var params: WindowManager.LayoutParams

    private val grabador = Grabador()
    private val mano = Handler(Looper.getMainLooper())
    private var modo = Modo.BICI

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
        const val ACCION_CERRAR = "home.hermenegildo.quemo.CERRAR"
        const val EXTRA_INDICE = "indice"
        private const val DP_BOTON = 62

        private const val EXITO = 0xFF35C878.toInt()
        private const val TENUE = 0xFF9A9A9E.toInt()
        private const val TEXTO = 0xFFF2F2F7.toInt()
    }

    private val idsChip = intArrayOf(R.id.c0, R.id.c1, R.id.c2, R.id.c3, R.id.c4)
    private val idsIcono = intArrayOf(R.id.e0, R.id.e1, R.id.e2, R.id.e3, R.id.e4)
    private val idsTexto = intArrayOf(R.id.t0, R.id.t1, R.id.t2, R.id.t3, R.id.t4)

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        crearCanal()
        cargarModo()
        pintarBoton()
        refrescar()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACCION_ALTERNAR -> alternar()
            ACCION_MODO -> elegir(Modo.deIndice(intent.getIntExtra(EXTRA_INDICE, 0)))
            ACCION_CERRAR -> cerrar()
        }
        arrancarPrimerPlano()
        return START_STICKY
    }

    /* --------------------------------------------------------------- botón */

    private fun pintarBoton() {
        boton = FrameLayout(this).apply { setBackgroundResource(R.drawable.burbuja_fondo) }
        texto = TextView(this).apply {
            text = "▶"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        boton.addView(texto, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER
        ))

        params = WindowManager.LayoutParams(
            dp(DP_BOTON),
            dp(DP_BOTON),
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

        // arrastrar mueve; soltar quieto, empieza o acaba
        boton.setOnTouchListener { _: View, e: MotionEvent ->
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
                        wm.updateViewLayout(boton, params)
                        desdeX = e.rawX; desdeY = e.rawY
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!arrastrando) alternar()
                    true
                }
                else -> false
            }
        }
        wm.addView(boton, params)
    }

    private fun refrescar() {
        texto.text = if (grabador.grabando) {
            val s = ((System.currentTimeMillis() - grabador.inicio) / 1000).toInt()
            String.format("%d:%02d", s / 60, s % 60)
        } else "▶"
        texto.textSize = if (grabador.grabando) 15f else 24f
        texto.setTextColor(if (grabador.grabando) 0xFF111111.toInt() else Color.WHITE)
        boton.setBackgroundResource(
            if (grabador.grabando) R.drawable.burbuja_fondo_lleno else R.drawable.burbuja_fondo
        )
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
        refrescar()
        arrancarPrimerPlano()
        mano.post(repintar)
    }

    private fun acabar() {
        mano.removeCallbacks(repintar)
        pararGps()
        grabador.acabar()
        refrescar()
        val carga = grabador.aJson()
        Thread {
            val ok = Api.enviar(this, carga)
            if (!ok) Cola.encolar(this, carga) else Cola.vaciar(this)
        }.start()
        arrancarPrimerPlano()
    }

    /** Cerrar la burbuja: si estaba grabando, se guarda y después se apaga todo. */
    private fun cerrar() {
        val estaba = grabador.grabando
        if (estaba) acabar()
        Thread {
            if (estaba) Thread.sleep(2500)   // deja terminar el envío
            mano.post {
                cortar()
            }
        }.start()
    }

    private fun cortar() {
        try { wm.removeView(boton) } catch (_: Exception) { /* ya no estaba */ }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private val repintar = object : Runnable {
        override fun run() {
            refrescar()
            if (grabador.grabando) mano.postDelayed(this, 1000)
        }
    }

    /* --------------------------------------------------------------- GPS */

    private fun escucharGps() {
        val gestor = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm = gestor
        val oyente = object : android.location.LocationListener {
            override fun onLocationChanged(loc: Location) {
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
        } catch (_: SecurityException) { /* sin permiso no hay GPS */ }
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

    private fun elegir(m: Modo) {
        modo = m
        getSharedPreferences("quemo", Context.MODE_PRIVATE).edit()
            .putString("modo", m.clave).putString("asistencia", m.asistencia).apply()
        if (grabador.grabando) {
            // lo que se elija a mitad se aplica al tramo siguiente de lo que queda
            grabador.modo = m.clave
            grabador.asistencia = m.asistencia
        }
        arrancarPrimerPlano()
    }

    /* ------------------------------------------------------- primer plano */

    private fun crearCanal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(CANAL, "Grabación de Quémo", NotificationManager.IMPORTANCE_DEFAULT)
            canal.description = "Mantiene el GPS vivo y deja elegir la modalidad"
            canal.setSound(null, null)
            canal.enableVibration(false)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(canal)
        }
    }

    private fun arrancarPrimerPlano() {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )

        val rv = RemoteViews(packageName, R.layout.notificacion)
        rv.setTextViewText(
            R.id.titulo,
            if (grabador.grabando) "Grabando · ${modo.emoji} ${modo.corto}" else "Burbuja lista · ${modo.emoji} ${modo.corto}",
        )
        rv.setTextViewText(
            R.id.subtitulo,
            if (grabador.grabando) "Toca el botón redondo para acabar" else "Toca el botón redondo para empezar",
        )

        Modo.EN_FILA.forEachIndexed { i, m ->
            rv.setTextViewText(idsIcono[i], m.emoji)
            rv.setTextViewText(idsTexto[i], m.corto)
            rv.setInt(idsChip[i], "setBackgroundResource",
                if (m == modo) R.drawable.chip_elegido else R.drawable.chip_fondo)
            rv.setTextColor(idsTexto[i], if (m == modo) EXITO else TENUE)
            rv.setTextColor(idsIcono[i], if (m == modo) EXITO else TEXTO)
            // cada botón lleva su índice y su requestCode: así Android no los confunde
            rv.setOnClickPendingIntent(idsChip[i], PendingIntent.getService(
                this, 10 + i,
                Intent(this, BurbujaService::class.java).setAction(ACCION_MODO)
                    .putExtra(EXTRA_INDICE, i),
                PendingIntent.FLAG_IMMUTABLE,
            ))
        }

        rv.setOnClickPendingIntent(R.id.cerrar, PendingIntent.getService(
            this, 20,
            Intent(this, BurbujaService::class.java).setAction(ACCION_CERRAR),
            PendingIntent.FLAG_IMMUTABLE,
        ))

        val n = Notification.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setCustomContentView(rv)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setContentIntent(abrir)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        // el ▁ en la barra de estado, para ver que sigue viva sin abrir la cortinilla
        n.priority = Notification.PRIORITY_LOW
        startForeground(AVISO, n)
    }

    override fun onDestroy() {
        mano.removeCallbacks(repintar)
        pararGps()
        try { wm.removeView(boton) } catch (_: Exception) { /* ya no estaba */ }
        super.onDestroy()
    }
}
