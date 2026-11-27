package home.hermenegildo.quemo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * La pantalla que se ve una vez: pedir los permisos y arrancar la burbuja.
 *
 * Tres cosas distintas, y hay que concederlas todas:
 *  1. ubicación (y «todo el tiempo», para que siga con la pantalla apagada);
 *  2. notificaciones (el aviso del servicio, Android 13+);
 *  3. dibujar encima de otras apps — es lo que permite la burbuja y se concede en un ajuste
 *     del sistema, no con un diálogo normal.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var estado: TextView
    private lateinit var boton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        val titulo = TextView(this).apply {
            text = "Burbuja de Quémo"
            textSize = 22f
        }
        estado = TextView(this).apply {
            textSize = 15f
            setPadding(0, 32, 0, 32)
        }
        boton = Button(this).apply {
            text = "Conceder permisos"
            setOnClickListener { pedir() }
        }
        raiz.addView(titulo)
        raiz.addView(estado)
        raiz.addView(boton)
        setContentView(raiz)
        pintarEstado()
        // y al abrir, se reintenta lo que quedó sin enviar
        Thread { Cola.vaciar(this) }.start()
    }

    override fun onResume() {
        super.onResume()
        pintarEstado()
    }

    private fun todoConcedido(): Boolean {
        val fina = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val encima = Settings.canDrawOverlays(this)
        val notis = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return fina && encima && notis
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
            val n = Cola.pendientes(this@MainActivity)
            append("\n"); append(if (n == 0) "Sin recorridos pendientes" else "$n recorrido(s) esperando red")
        }
        boton.text = if (todoConcedido()) "Poner la burbuja" else "Conceder permisos"
        boton.setOnClickListener { if (todoConcedido()) arrancar() else pedir() }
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
        if (faltan.isNotEmpty()) {
            requestPermissions(faltan.toTypedArray(), 1)
        }
        // «todo el tiempo» se pide después (Android 11+ no lo da junto con el de primer plano)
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
