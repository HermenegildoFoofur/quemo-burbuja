package home.hermenegildo.quemo

/**
 * Las cinco formas de moverse y el abanico que las enseña.
 *
 * Sin nada de Android: así la geometría del abanico (dónde cae cada opción) se puede probar
 * con JUnit en vez de a ojo en el móvil, que es donde no hay quien depure.
 */
enum class Modo(val clave: String, val asistencia: String, val emoji: String, val etiqueta: String) {
    ANDANDO("andando", "media", "🚶", "a pié"),
    BICI("convencional", "media", "🚲", "bici"),
    ELECTRICA_ALTA("electrica", "alta", "⚡", "alta"),
    ELECTRICA_MEDIA("electrica", "media", "⚡", "media"),
    ELECTRICA_BAJA("electrica", "baja", "⚡", "baja");

    /** Lo que se ve en el botón cerrado: «⚡ alta» o «a pié». */
    val corto: String get() = if (this == BICI) "bici" else if (this == ANDANDO) "a pié" else "el. $etiqueta"

    companion object {
        fun de(modo: String, asistencia: String): Modo = when (modo) {
            "andando" -> ANDANDO
            "electrica" -> when (asistencia) {
                "alta" -> ELECTRICA_ALTA
                "baja" -> ELECTRICA_BAJA
                else -> ELECTRICA_MEDIA
            }
            else -> BICI     // "convencional" y también "montana": la bici de siempre
        }
    }
}

/** Un sitio en la ventana flotante, en píxeles. */
data class Sitio(val x: Float, val y: Float)

object Abanico {
    const val RADIO = 110f          // a qué distancia del botón caen las opciones (dp)
    private const val DESDE = 92f   // grados: casi recto hacia arriba
    private const val HASTA = 14f   // y casi recto hacia la derecha

    /**
     * Los cinco sitios del abanico, en arco, alrededor del botón de modalidad.
     * El primero (a pié) va arriba y el último (eléctrica baja) a la derecha, que es como se
     * lee: de lo más lento a lo más rápido.
     */
    fun sitios(cx: Float, cy: Float, n: Int = Modo.values().size, radio: Float = RADIO): List<Sitio> {
        if (n <= 0) return emptyList()
        return (0 until n).map { i ->
            val a = Math.toRadians(
                if (n == 1) (DESDE + HASTA) / 2.0
                else (DESDE - (DESDE - HASTA) * i / (n - 1)).toDouble()
            )
            Sitio(cx + (radio * Math.cos(a)).toFloat(), cy - (radio * Math.sin(a)).toFloat())
        }
    }

    /**
     * Dónde poner la ventana para que el botón de modalidad no se mueva al abrir el abanico.
     * La columna está pegada abajo a la izquierda de la ventana, así que al crecer la ventana
     * hacia arriba y hacia la derecha hay que subir `y` lo que crece.
     */
    fun ventanaAbierta(x: Int, y: Int, altoCerrada: Int, altoAbierta: Int): Sitio =
        Sitio(x.toFloat(), (y + altoCerrada - altoAbierta).toFloat())

    /** Y que no se salga de la pantalla: si se pasa por abajo o por la derecha, se mete. */
    fun acotar(x: Float, y: Float, ancho: Int, alto: Int, pantallaAncho: Int, pantallaAlto: Int): Sitio {
        val mx = (pantallaAncho - ancho).coerceAtLeast(0).toFloat()
        val my = (pantallaAlto - alto).coerceAtLeast(0).toFloat()
        return Sitio(x.coerceIn(0f, mx), y.coerceIn(0f, my))
    }
}
