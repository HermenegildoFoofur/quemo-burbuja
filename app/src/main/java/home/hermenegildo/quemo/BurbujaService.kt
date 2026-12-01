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
 * El diseño es el de la app de Quémo, no una versión propia: círculos de 56 dp con el icono
 * encima y el nombre debajo en pequeño, borde fino, y el elegido en verde. El botón de
 * modalidad va **debajo** del de empezar y el abanico abre desde la esquina **inferior
 * derecha**: las opciones suben desde arriba del botón y acaban a su izquierda, el mismo
 * cuarto de círculo que usa la web (radio 104 px), girado 90°.
 */
class BurbujaService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var raiz: FrameLayout
    private lateinit var columna: LinearLayout
    private lateinit var botonGrande: FrameLayout
    private lateinit var texto: TextView
    private lateinit var botonModo: LinearLayout
    private lateinit var iconoModo: TextView
    private lateinit var nombreModo: TextView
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
    private var oculto = false
    private var desdeX = 0f
    private var desdeY = 0f

    companion object {
        const val CANAL = "quemo-grabacion"
        const val AVISO = 41
        const val ACCION_ALTERNAR = "home.hermenegildo.quemo.ALTERNAR"
        const val ACCION_MODO = "home.hermenegildo.quemo.MODO"
        const val ACCION_CERRAR = "home.hermenegildo.quemo.CERRAR"
        const val ACCION_CONTINUAR = "home.hermenegildo.quemo.CONTINUAR"
        const val ACCION_OCULTAR = "home.hermenegildo.quemo.OCULTAR"
        private const val CADA_RESPALDO_MS = 30_000L

        // Las mismas medidas que la web: 56 px de burbuja y 104 px de radio de abanico.
        private const val DP_GRANDE = 62
        private const val DP_MODO = 56
        private const val DP_OPCION = 56
        private const val DP_HUECO = 8
        // al abrir: la ventana crece a la derecha y hacia abajo, como la app
        // Con 228 de alto la opción de abajo (a pié) quedaba cortada: su centro cae a
        // 98 + 104 = 202 y mide 56, así que necesita 230. Se deja aire para el borde y la
        // sombra: 252 de alto y 184 de ancho (la de la derecha acaba en 163).
        private const val ANCHO_ABIERTA = 184
        private const val ALTO_ABIERTA = 252
        private val ALTO_CERRADA get() = DP_GRANDE + DP_HUECO + DP_MODO

        // El verde de la app
        private const val EXITO = 0xFF35C878.toInt()
        private const val TENUE = 0xFF9A9A9E.toInt()
        private const val TEXTO = 0xFFF2F2F7.toInt()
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
            ACCION_CERRAR -> cerrar()
            ACCION_CONTINUAR -> continuarGuardado()
            ACCION_OCULTAR -> if (oculto) sacar() else esconder()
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

        // Debajo, el de la modalidad: igual que #btn-modo de la web (panel oscuro, borde verde).
        val modoCaja = circulo(
            emoji = modo.emoji,
            etiqueta = modo.corto,
            fondo = R.drawable.pastilla_modo_fondo,
            colorEtiqueta = EXITO,
            tamano = DP_MODO,
        )
        botonModo = modoCaja.first
        iconoModo = modoCaja.second
        nombreModo = modoCaja.third
        botonModo.layoutParams = LinearLayout.LayoutParams(dp(DP_MODO), dp(DP_MODO)).apply {
            topMargin = dp(DP_HUECO)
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

    /**
     * Un círculo como los de la app: icono grande arriba y el nombre debajo en pequeño.
     * Devuelve también las dos etiquetas para poder cambiarlas sin volver a crearlo.
     */
    private fun circulo(
        emoji: String,
        etiqueta: String,
        fondo: Int,
        colorEtiqueta: Int,
        tamano: Int,
    ): Triple<LinearLayout, TextView, TextView> {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundResource(fondo)
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(dp(tamano), dp(tamano))
        }
        val ic = TextView(this).apply {
            text = emoji
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(TEXTO)
        }
        val nom = TextView(this).apply {
            text = etiqueta
            textSize = 8.5f
            gravity = Gravity.CENTER
            setTextColor(colorEtiqueta)
            includeFontPadding = false
        }
        caja.addView(ic)
        caja.addView(nom)
        return Triple(caja, ic, nom)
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
                if (arrastrando) imantar()
                else if (oculto) sacar()
                else alPulsar()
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
        iconoModo.text = modo.emoji
        nombreModo.text = modo.corto
        arrancarPrimerPlano()
    }

    /* ------------------------------------------------------------- abanico */

    private fun abrirAbanico() {
        if (abierto) return
        abierto = true
        xAntes = params.x
        yAntes = params.y

        val ancho = dp(ANCHO_ABIERTA)
        val alto = dp(ALTO_ABIERTA)
        val sitio = Abanico.ventanaAbierta(params.x, params.y)
        val pantalla = resources.displayMetrics
        val acotado = Abanico.acotar(sitio.x, sitio.y, ancho, alto, pantalla.widthPixels, pantalla.heightPixels)

        params.width = ancho
        params.height = alto
        params.x = acotado.x.roundToInt()
        params.y = acotado.y.roundToInt()
        // la columna se queda arriba a la izquierda: el abanico crece hacia abajo y derecha
        (columna.layoutParams as FrameLayout.LayoutParams).gravity = Gravity.TOP or Gravity.START
        columna.requestLayout()

        val capa = FrameLayout(this)
        // el arco sale del centro del botón de modalidad, que va debajo del de empezar
        val cx = (dp(DP_GRANDE / 2)).toFloat()
        val cy = (dp(ALTO_CERRADA) - dp(DP_MODO / 2)).toFloat()
        val sitios = Abanico.sitios(cx, cy, resources.displayMetrics.density)
        val lado2 = dp(DP_OPCION)

        Modo.EN_ABANICO.forEachIndexed { i, m ->
            val (caja, _, _) = circulo(
                emoji = m.emoji,
                etiqueta = m.etiqueta,
                fondo = if (m == modo) R.drawable.opcion_fondo_elegida else R.drawable.opcion_fondo,
                colorEtiqueta = if (m == modo) EXITO else TENUE,
                tamano = DP_OPCION,
            )
            caja.setOnClickListener { elegir(m) }
            capa.addView(caja, FrameLayout.LayoutParams(lado2, lado2).apply {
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

    private fun elegir(m: Modo) {
        modo = m
        getSharedPreferences("quemo", Context.MODE_PRIVATE).edit()
            .putString("modo", m.clave).putString("asistencia", m.asistencia).apply()
        cerrarAbanico()
        refrescarTodo()
    }

    /* --------------------------------------------------------------- borde */

    /** Al soltarla: si queda cerca de un lado se esconde, asomando para poder sacarla. */
    private fun imantar() {
        val pantalla = resources.displayMetrics.widthPixels
        val iman = (pantalla / 4).coerceAtLeast(dp(Borde.IMAN))
        val q = Borde.alSoltar(params.x, dp(DP_GRANDE), pantalla, dp(Borde.ASOMO), iman)
        params.x = q.x
        oculto = q.oculto
        wm.updateViewLayout(raiz, params)
    }

    /**
     * Esconderla desde la notificación: al lado más cercano, dejando asomar un trozo.
     * Es la vía que no depende del gesto (arrastrar al borde), por si el arrastre no se coge.
     */
    private fun esconder() {
        val pantalla = resources.displayMetrics.widthPixels
        val ancho = dp(DP_GRANDE)
        val centro = params.x + ancho / 2
        val asomo = dp(Borde.ASOMO)
        params.x = if (centro < pantalla / 2) -ancho + asomo else pantalla - asomo
        oculto = true
        wm.updateViewLayout(raiz, params)
        arrancarPrimerPlano()
    }

    /** Tocarla escondida la saca entera, sin empezar ni acabar nada. */
    private fun sacar() {
        params.x = Borde.alMostrar(params.x, dp(DP_GRANDE), resources.displayMetrics.widthPixels)
        oculto = false
        wm.updateViewLayout(raiz, params)
        arrancarPrimerPlano()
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
        mano.removeCallbacks(respaldar)
        Guardado.borrar(this)
        pararGps()
        grabador.acabar()
        refrescarTodo()
        val carga = grabador.aJson()
        Thread {
            val r = Api.enviar(this, carga)
            if (r.reintentar) Cola.encolar(this, carga)
            if (r.ok) Cola.vaciar(this)
        }.start()
    }

    /**
     * Cerrar la burbuja desde la notificación: si estaba grabando se guarda el recorrido y
     * después se apaga el servicio (se le da un par de segundos al envío).
     */
    private fun cerrar() {
        val estaba = grabador.grabando
        if (estaba) acabar()
        mano.postDelayed({
            try { wm.removeView(raiz) } catch (_: Exception) { /* ya no estaba */ }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }, if (estaba) 2500 else 0)
    }

    /**
     * Copia del recorrido en curso cada 30 s. Si el móvil mata el servicio, al abrir la app se
     * ofrece seguir con lo grabado en vez de perderlo.
     */
    private val respaldar = object : Runnable {
        override fun run() {
            if (!grabador.grabando) return
            Guardado.guardar(this@BurbujaService, grabador.instantanea())
            mano.postDelayed(this, CADA_RESPALDO_MS)
        }
    }

    /** Sigue un recorrido que quedó guardado (el móvil cerró la app a mitad). */
    private fun continuarGuardado() {
        val i = Guardado.leer(this) ?: return
        grabador.reanudar(i)
        modo = Modo.de(i.modo, i.asistencia)
        escucharGps()
        refrescarTodo()
        arrancarPrimerPlano()
        mano.post(repintar)
        mano.post(respaldar)
        aviso("Sigo el recorrido donde lo dejaste")
    }

    private fun aviso(texto: String) {
        android.widget.Toast.makeText(this, texto, android.widget.Toast.LENGTH_LONG).show()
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
        val ocultarPi = PendingIntent.getService(
            this, 3,
            Intent(this, BurbujaService::class.java).setAction(ACCION_OCULTAR),
            PendingIntent.FLAG_IMMUTABLE
        )
        val cerrarPi = PendingIntent.getService(
            this, 2, Intent(this, BurbujaService::class.java).setAction(ACCION_CERRAR),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CANAL)
            .setContentTitle(if (grabador.grabando) "Grabando · ${modo.corto}" else "Burbuja lista")
            .setContentText(if (grabador.grabando) "Toca para acabar" else "Toca para empezar")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(abrir)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (grabador.grabando) "Acabar" else "Empezar", alternarPi).build())
            .addAction(Notification.Action.Builder(null, if (oculto) "Mostrar burbuja" else "Ocultar burbuja", ocultarPi).build())
            .addAction(Notification.Action.Builder(null, "Cerrar", cerrarPi).build())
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
