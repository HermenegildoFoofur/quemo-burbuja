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
 * `(104,0) (96,40) (73,73) (40,96) (0,104)` — del lado derecho hacia abajo — y la ventana
 * crece hacia la derecha y hacia abajo con ellas. Aquí igual, sin girar nada: el botón se queda
 * donde está y el abanico se abre a su derecha y hacia abajo.
 */
object Abanico {
    /** Medidas, en dp. Las mismas que la web (56 px de burbuja) más el hueco del botón grande. */
    const val DP_GRANDE = 62
    const val DP_MODO = 56
    const val DP_HUECO = 8
    const val DP_OPCION = 56
    const val ALTO_CERRADA = DP_GRANDE + DP_HUECO + DP_MODO        // 126

    /**
     * Ventana abierta. Con 228 quedaba cortada la opción de abajo: su centro cae a
     * (ALTO_CERRADA − DP_MODO/2) + 104 = 202 y mide 56, o sea que necesita 230. 252 deja aire
     * para el borde y la sombra. De ancho, la opción de la derecha acaba en 163: 184 va sobrada.
     */
    const val ANCHO_ABIERTA = 184
    const val ALTO_ABIERTA = 252

    /** Los desplazamientos de la app, en el orden en que los pinta. */
    private val CUARTO = listOf(
        Sitio(104f, 0f), Sitio(96f, 40f), Sitio(73f, 73f), Sitio(40f, 96f), Sitio(0f, 104f),
    )

    /**
     * Los cinco sitios, tal cual los pone la app: el primero a la derecha del botón y el
     * último justo debajo, abriendo hacia abajo y a la derecha.
     */
    fun sitios(cx: Float, cy: Float, escala: Float = 1f): List<Sitio> =
        CUARTO.map { Sitio(cx + it.x * escala, cy + it.y * escala) }

    /**
     * Dónde poner la ventana al abrir el abanico. Como el botón se queda pegado arriba a la
     * izquierda y la ventana crece hacia la derecha y hacia abajo, la esquina no se mueve:
     * devuelve el mismo sitio. Existe para que la prueba pueda fijarlo.
     */
    fun ventanaAbierta(x: Int, y: Int): Sitio = Sitio(x.toFloat(), y.toFloat())

    /** ¿Caben las cinco en la ventana abierta? (lo comprueba la prueba, no se confía a ojo) */
    fun cabenTodas(): Boolean {
        val cx = DP_GRANDE / 2f
        val cy = (ALTO_CERRADA - DP_MODO / 2f)
        val r = DP_OPCION / 2f
        return sitios(cx, cy).all { s ->
            s.x - r >= 0 && s.y - r >= 0 && s.x + r <= ANCHO_ABIERTA && s.y + r <= ALTO_ABIERTA
        }
    }

    /** Y que no se salga de la pantalla: si se pasa por abajo o por la derecha, se mete. */
    fun acotar(x: Float, y: Float, ancho: Int, alto: Int, pantallaAncho: Int, pantallaAlto: Int): Sitio {
        val mx = (pantallaAncho - ancho).coerceAtLeast(0).toFloat()
        val my = (pantallaAlto - alto).coerceAtLeast(0).toFloat()
        return Sitio(x.coerceIn(0f, mx), y.coerceIn(0f, my))
    }
}
