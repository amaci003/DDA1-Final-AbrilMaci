package ar.edu.dai.robotmonitor.model

enum class MotivoBloqueo(val texto: String) {
    EN_CURSO("Ya hay una solicitud en curso para este robot."),
    NO_IDLE("El robot no está en estado IDLE."),
    BATERIA_BAJA("Batería inferior al 20%."),
    TELEMETRIA_VIEJA("La telemetría tiene más de 30 segundos. Actualizá la flota.")
}

/** Único lugar donde se definen las reglas. Las usan el filtro, el botón y la acción. */
object ReglasRobot {
    const val BATERIA_MINIMA = 20
    const val ANTIGUEDAD_MAXIMA_MS = 30_000L

    fun esCritico(robot: Robot): Boolean =
        robot.status == EstadoRobot.ERROR || robot.battery < BATERIA_MINIMA

    /** Devuelve todos los motivos que impiden operar. Lista vacía = permitido. */
    fun motivosDeBloqueo(robot: Robot, ahora: Long, enCurso: Boolean): List<MotivoBloqueo> = buildList {
        if (enCurso) add(MotivoBloqueo.EN_CURSO)
        if (robot.status != EstadoRobot.IDLE) add(MotivoBloqueo.NO_IDLE)
        if (robot.battery < BATERIA_MINIMA) add(MotivoBloqueo.BATERIA_BAJA)
        if (ahora - robot.updatedAt > ANTIGUEDAD_MAXIMA_MS) add(MotivoBloqueo.TELEMETRIA_VIEJA)
    }
}
