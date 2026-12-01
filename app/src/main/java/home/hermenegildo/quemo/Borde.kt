package home.hermenegildo.quemo

/**
 * La burbuja pegada a un lado: se queda asomando y se saca entera al tocarla.
 *
 * Sin Android dentro, para poder probar los tres casos (borde izquierdo, borde derecho y
 * centro) con JUnit en vez de a ojo en la calle.
 */
object Borde {

    /** Cuánto se deja asomar cuando está escondida (dp). */
    const val ASOMO = 26

    /** A qué distancia del borde hay que soltarla para que se esconda (dp). */
    const val IMAN = 44

    data class Quedada(val x: Int, val oculto: Boolean)

    /**
     * Dónde acaba la burbuja al soltarla: si la has dejado cerca de un lado, se esconde
     * dejando un trozo fuera (para verla y poder sacarla) y si no, se queda donde está.
     */
    fun alSoltar(x: Int, ancho: Int, pantalla: Int, asomo: Int = ASOMO, iman: Int = IMAN): Quedada {
        val derechaMax = (pantalla - ancho).coerceAtLeast(0)
        return when {
            x <= iman -> Quedada(x = -ancho + asomo, oculto = true)          // asoma por la izquierda
            x >= derechaMax - iman -> Quedada(x = pantalla - asomo, oculto = true)  // por la derecha
            else -> Quedada(x = x.coerceIn(0, derechaMax), oculto = false)
        }
    }

    /** Al tocarla estando escondida: sale entera, del lado por el que asomaba. */
    fun alMostrar(x: Int, ancho: Int, pantalla: Int): Int {
        val derechaMax = (pantalla - ancho).coerceAtLeast(0)
        val veniaDeIzquierda = x < 0
        return if (veniaDeIzquierda) 0 else derechaMax
    }
}
