package ar.edu.dai.robotmonitor.model

enum class EstadoRobot {
    IDLE, WORKING, ERROR, DESCONOCIDO;

    companion object {
        /** Un estado que la app no conoce nunca habilita operaciones. */
        fun desde(texto: String): EstadoRobot = entries.find { it.name == texto } ?: DESCONOCIDO
    }
}

/** Modelo de la app: no depende de Retrofit, Room ni Compose. */
data class Robot(
    val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: EstadoRobot,
    val updatedAt: Long
)

/**
 * Última flota confirmada por una consulta exitosa.
 * [cantidadConfirmada] es null si nunca hubo una consulta exitosa; 0 es una flota vacía válida.
 */
data class Flota(
    val robots: List<Robot>,
    val cantidadConfirmada: Int?,
    val sincronizadaEn: Long?
)

data class Operador(val origen: String, val nombre: String, val usuario: String)
