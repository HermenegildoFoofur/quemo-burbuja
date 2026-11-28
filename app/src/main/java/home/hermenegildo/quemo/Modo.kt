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

    /** Lo que se ve en el botón cerrado: el icono ya dice si es bici o eléctrica. */
    val corto: String get() = etiqueta

    companion object {
        /**
         * El orden del abanico, como en la app: del uso más frecuente al de menos.
         * El primero queda justo encima del botón (a tiro del pulgar) y el último a su
         * izquierda: a pié, que se elige con el móvil ya en el bolsillo.
         */
        val EN_ABANICO = listOf(BICI, ELECTRICA_ALTA, ELECTRICA_MEDIA, ELECTRICA_BAJA, ANDANDO)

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

/**
 * El abanico de modalidades, copiado del de la app de Quémo.
 *
 * La app coloca las 56 px de cada opción en un cuarto de círculo de radio 104:
 * `(104,0) (96,40) (73,73) (40,96) (0,104)`, o sea del lado derecho hacia abajo, con el botón
 * que lo abre en la esquina superior izquierda. Aquí el botón vive en la **esquina inferior
 * derecha**, así que el mismo cuarto de círculo se gira 90°: las opciones suben desde arriba
 * del botón y acaban a su izquierda, sin salirse de la pantalla.
 */
object Abanico {
    /** Los desplazamientos de la app, en el orden en que los pinta. */
    private val CUARTO = listOf(
        Sitio(104f, 0f), Sitio(96f, 40f), Sitio(73f, 73f), Sitio(40f, 96f), Sitio(0f, 104f),
    )

    /**
     * Los cinco sitios, girados para que el arco abra hacia arriba y a la izquierda
     * (botón abajo a la derecha): el primero queda encima y el último a la izquierda.
     */
    fun sitios(cx: Float, cy: Float, escala: Float = 1f): List<Sitio> =
        CUARTO.map { Sitio(cx - it.y * escala, cy - it.x * escala) }

    /**
     * Dónde poner la ventana para que el botón de modalidad no se mueva al abrir el abanico.
     * La columna está pegada abajo a la derecha, así que la ventana crece hacia arriba y a la
     * izquierda: `x` baja lo que crece de ancho e `y` lo que crece de alto.
     */
    fun ventanaAbierta(
        x: Int, y: Int, anchoCerrada: Int, altoCerrada: Int, ladoAbierta: Int,
    ): Sitio = Sitio((x + anchoCerrada - ladoAbierta).toFloat(), (y + altoCerrada - ladoAbierta).toFloat())

    /** Y que no se salga de la pantalla: si se pasa por abajo o por la derecha, se mete. */
    fun acotar(x: Float, y: Float, ancho: Int, alto: Int, pantallaAncho: Int, pantallaAlto: Int): Sitio {
        val mx = (pantallaAncho - ancho).coerceAtLeast(0).toFloat()
        val my = (pantallaAlto - alto).coerceAtLeast(0).toFloat()
        return Sitio(x.coerceIn(0f, mx), y.coerceIn(0f, my))
    }
}
