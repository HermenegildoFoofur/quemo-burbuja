package home.hermenegildo.quemo

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** Un punto del recorrido, tal como lo guarda Quémo (`puntos[]`). */
data class Punto(
    val lat: Double,
    val lon: Double,
    val t: Long,       // ms del reloj al recibirlo (no el del GPS: llega atrasado)
    val acc: Float,
    val v: Double,     // m/s
)

/**
 * El estado de una grabación, sin nada de Android: se puede probar con JUnit y tiene que dar
 * los mismos números que la web de Quémo.
 *
 * Reglas (las que costaron sangre en la web, copiadas aquí):
 *  · la velocidad se mide con el reloj del sistema y el intervalo real, nunca con el `speed`
 *    del GPS ni con su marca de tiempo;
 *  · un intervalo de más de 2 min es un hueco (no suma distancia ni da velocidad) y el que se
 *    cobra va topado a 30 s;
 *  · un salto imposible para la modalidad se descarta (ni aguja ni distancia);
 *  · para la media solo cuenta el intervalo que avanza **más de 4 km/h**, y se dividen los km
 *    de esos intervalos entre su tiempo: así no se cuelan los metros que el GPS regala quieta.
 */
class Grabador(
    var modo: String = "bici",
    var asistencia: String = "media",
    var peso: Double = 85.0,
) {
    val puntos = mutableListOf<Punto>()

    var inicio: Long = 0
    var fin: Long = 0
    var grabando: Boolean = false
        private set

    var km: Double = 0.0
        private set
    var tiempoMovimiento: Long = 0   // ms en movimiento real
    var kmMovimiento: Double = 0.0
    var kcal: Double = 0.0
    var velActual: Double = 0.0      // m/s, suavizada

    private var ultimoValido: Punto? = null
    private var ultimos3 = ArrayDeque<Double>()

    companion object {
        const val HUECO_MAX_MS = 30_000L       // 30 s: por encima, el intervalo se cobra topado
        const val HUECO_ROTO_MS = 120_000L     // 2 min: es un hueco, no un intervalo
        const val UMBRAL_MOV_M = 1.0
        const val VEL_MOV_MS = 1.1             // 4 km/h
        const val R = 6371000.0
        const val MET_PARADO = 1.3
        /** Saltos imposibles por modalidad (m/s): andar ~29 km/h, MTB ~47, bici ~79. */
        val TOPE_SALTO = mapOf(
            "andando" to 8.06, "montana" to 13.05, "convencional" to 21.94,
            "bici" to 21.94, "electrica" to 21.94,
        )
    }

    fun empezar(ahora: Long = System.currentTimeMillis()) {
        puntos.clear()
        ultimos3.clear()
        ultimoValido = null
        km = 0.0; tiempoMovimiento = 0; kmMovimiento = 0.0; kcal = 0.0; velActual = 0.0
        inicio = ahora; fin = 0; grabando = true
    }

    fun acabar(ahora: Long = System.currentTimeMillis()) {
        grabando = false
        fin = ahora
    }

    fun minutos(): Int = if (inicio == 0L) 0 else (((if (fin > 0) fin else System.currentTimeMillis()) - inicio) / 60000.0).roundToLong().toInt()

    fun mediaKmh(): Double {
        if (tiempoMovimiento > 10_000 && kmMovimiento > 0) {
            return (kmMovimiento / (tiempoMovimiento / 3_600_000.0)).coerceAtMost(60.0)
        }
        val h = ((if (fin > 0) fin else System.currentTimeMillis()) - inicio) / 3_600_000.0
        return if (h > 0) km / h else 0.0
    }

    /** Mete un punto. `t` es el reloj del sistema al recibirlo. */
    fun anadir(lat: Double, lon: Double, t: Long, acc: Float = 10f) {
        if (!grabando) return
        val p = Punto(lat, lon, t, acc, velActual)
        puntos += p

        val ult = ultimoValido ?: run { ultimoValido = p; return }
        val dtMs = t - ult.t
        if (dtMs < 200) return                  // dos posiciones del mismo instante
        if (dtMs > HUECO_ROTO_MS) {             // hueco: no hay intervalo
            ultimoValido = p
            return
        }
        val d = haversine(ult, p)
        val v = d / (dtMs / 1000.0)
        val tope = TOPE_SALTO[modo] ?: 21.94
        if (d > 0 && v > tope) {                // salto imposible: ni distancia ni aguja
            ultimoValido = p
            return
        }
        // aguja: mediana de los últimos 3 intervalos, y suavizado por tiempo
        ultimos3.addLast(v)
        if (ultimos3.size > 3) ultimos3.removeFirst()
        val mediana = ultimos3.sorted()[ultimos3.size / 2]
        val alfa = (dtMs / 6000.0).coerceIn(0.15, 0.6)
        velActual = alfa * mediana + (1 - alfa) * velActual

        val cobrado = min(dtMs, HUECO_MAX_MS)
        if (d >= UMBRAL_MOV_M && v >= VEL_MOV_MS) {
            km += d / 1000.0
            tiempoMovimiento += cobrado
            kmMovimiento += d / 1000.0
        }
        kcal += Calorias.kcalIntervalo(modo, asistencia, v * 3.6, cobrado / 1000.0, peso)
        ultimoValido = p
    }

    private fun haversine(a: Punto, b: Punto): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * R * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Copia del estado para el disco: lo justo para poder seguir donde se quedó. */
    fun instantanea(): Instantanea = Instantanea(
        modo = modo, asistencia = asistencia, inicio = inicio, km = km, peso = peso,
        tiempoMovimiento = tiempoMovimiento, kmMovimiento = kmMovimiento, kcal = kcal,
        puntos = puntos.toList(),
    )

    /** Vuelve a la vida desde una copia: mismo recorrido, mismas cuentas. */
    fun reanudar(i: Instantanea) {
        modo = i.modo
        asistencia = i.asistencia
        peso = i.peso
        inicio = i.inicio
        fin = 0
        km = i.km
        tiempoMovimiento = i.tiempoMovimiento
        kmMovimiento = i.kmMovimiento
        kcal = i.kcal
        velActual = 0.0
        ultimos3.clear()
        puntos.clear()
        puntos.addAll(i.puntos)
        ultimoValido = i.puntos.lastOrNull()
        grabando = true
    }

    /** Los tramos, como los guarda el servicio: un tramo por modalidad. */
    fun tramos(): List<Map<String, Any>> = listOf(
        mapOf(
            "modo" to modo,
            "asistencia" to if (modo == "electrica") asistencia else "",
            "km" to round(km, 2),
            "minutos" to round(((if (fin > 0) fin else System.currentTimeMillis()) - inicio) / 60000.0, 1),
            "kcal" to round(kcal, 1),
        )
    )

    fun aJson(): Map<String, Any> = mapOf(
        /* Id estable: el mismo recorrido lleva siempre el mismo `id`, así reenviarlo (porque se
           perdió la respuesta, porque se reanudó, o porque quedó en la cola) no lo duplica en
           el historial. El servidor actualiza el que ya existe. */
        "id" to "burbuja-${inicio}",
        "modo" to modo,
        "asistencia" to asistencia,
        "km" to round(km, 2),
        "minutos" to minutos(),
        "kcal" to round(kcal, 1),
        "peso" to peso,
        "inicio" to iso(inicio),
        "fin" to iso(if (fin > 0) fin else System.currentTimeMillis()),
        "velocidadMedia" to round(mediaKmh(), 1),
        "fuente" to "burbuja",
        "puntos" to puntos.map { mapOf("lat" to it.lat, "lon" to it.lon, "t" to it.t, "acc" to it.acc, "v" to round(it.v, 2)) },
        "tramos" to tramos(),
    )

    private fun round(x: Double, d: Int): Double {
        var f = 1.0
        repeat(d) { f *= 10 }
        return Math.round(x * f) / f
    }

    private fun iso(ms: Long): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return fmt.format(java.util.Date(ms))
    }
}

/** Tablas MET, con los mismos anclajes que el servicio de Quémo (`src/calorias.js`). */
object Calorias {
    /** Puntos (km/h → MET) por modalidad; se interpola linealmente y se extrapola con el extremo. */
    private val TABLAS = mapOf(
        "andando" to listOf(0.0 to 2.8, 3.0 to 3.0, 5.0 to 3.4, 6.0 to 4.3, 7.0 to 5.0, 8.0 to 7.0, 9.0 to 8.3, 11.0 to 9.8, 13.0 to 11.0),
        "convencional" to listOf(0.0 to 3.5, 10.0 to 4.0, 15.0 to 6.8, 19.0 to 8.0, 22.0 to 10.0, 25.0 to 12.0, 30.0 to 15.8),
        "bici" to listOf(0.0 to 3.5, 10.0 to 4.0, 15.0 to 6.8, 19.0 to 8.0, 22.0 to 10.0, 25.0 to 12.0, 30.0 to 15.8),
        "montana" to listOf(0.0 to 3.5, 10.0 to 6.0, 14.0 to 8.5, 18.0 to 10.0, 22.0 to 11.5, 26.0 to 13.0),
        "electrica" to listOf(0.0 to 3.0, 10.0 to 4.0, 15.0 to 4.8, 20.0 to 5.6, 25.0 to 6.2, 30.0 to 6.8),
    )

    fun met(modo: String, kmh: Double): Double {
        val tabla = TABLAS[modo] ?: TABLAS.getValue("bici")
        if (kmh <= tabla.first().first) return tabla.first().second
        for (i in 1 until tabla.size) {
            val (x1, y1) = tabla[i - 1]
            val (x2, y2) = tabla[i]
            if (kmh <= x2) {
                val t = (kmh - x1) / (x2 - x1)
                return y1 + t * (y2 - y1)
            }
        }
        return tabla.last().second
    }

    /** ±15 % por asistencia en eléctrica; el resto, sin ajuste. */
    fun factorAsistencia(modo: String, asistencia: String): Double =
        if (modo != "electrica") 1.0 else when (asistencia) {
            "baja" -> 1.15
            "alta" -> 0.85
            else -> 1.0
        }

    /** kcal de un intervalo. Parada = de pie (1,3 MET), no el MET de la bici. */
    fun kcalIntervalo(modo: String, asistencia: String, kmh: Double, segundos: Double, peso: Double): Double {
        if (segundos <= 0 || peso <= 0) return 0.0
        val m = if (kmh < 1.0) Grabador.MET_PARADO else met(modo, kmh) * factorAsistencia(modo, asistencia)
        return m * peso * (segundos / 3600.0)
    }
}
