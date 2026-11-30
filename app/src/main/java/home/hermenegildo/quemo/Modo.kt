package home.hermenegildo.quemo

/**
 * Las cinco formas de moverse. Se eligen desde la **notificación**: la burbuja se queda con un
 * solo botón (empezar/acabar) y en la notificación van las modalidades y el botón de cerrar.
 *
 * Sin nada de Android aquí, para poder probar el orden y la traducción al servicio.
 */
enum class Modo(val clave: String, val asistencia: String, val emoji: String, val etiqueta: String) {
    ANDANDO("andando", "media", "🚶", "a pié"),
    BICI("convencional", "media", "🚲", "bici"),
    ELECTRICA_ALTA("electrica", "alta", "⚡", "alta"),
    ELECTRICA_MEDIA("electrica", "media", "⚡", "media"),
    ELECTRICA_BAJA("electrica", "baja", "⚡", "baja");

    val corto: String get() = etiqueta

    companion object {
        /** El orden de los cinco botones de la notificación, de izquierda a derecha. */
        val EN_FILA = listOf(BICI, ELECTRICA_ALTA, ELECTRICA_MEDIA, ELECTRICA_BAJA, ANDANDO)

        /** El botón `i` de la notificación (0..4). Fuera de rango, la bici. */
        fun deIndice(i: Int): Modo = EN_FILA.getOrNull(i) ?: BICI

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
