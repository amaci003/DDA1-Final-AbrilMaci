package ar.edu.dai.robotmonitor.ui

import ar.edu.dai.robotmonitor.model.MotivoBloqueo
import ar.edu.dai.robotmonitor.model.Robot

/** Situaciones excluyentes de la flota. */
sealed interface EstadoFlota {
    data object CargaInicial : EstadoFlota
    data object VaciaConfirmada : EstadoFlota
    data object ErrorSinDatos : EstadoFlota
    data object ConDatos : EstadoFlota
}

sealed interface EstadoSolicitud {
    data object EnCurso : EstadoSolicitud
    data class Aceptada(val detalle: String) : EstadoSolicitud
    data class Rechazada(val detalle: String) : EstadoSolicitud
    data object Desconocida : EstadoSolicitud
}

sealed interface EstadoOperador {
    data object SinConsulta : EstadoOperador
    data object Consultando : EstadoOperador
    data class Disponible(val texto: String) : EstadoOperador
    data object Fallo : EstadoOperador
}

data class RobotUi(
    val robot: Robot,
    val antiguedadSegundos: Long,
    val motivos: List<MotivoBloqueo>,
    val solicitud: EstadoSolicitud?
) {
    val puedeSolicitar: Boolean get() = motivos.isEmpty()
}

data class RobotUiState(
    val flota: EstadoFlota = EstadoFlota.CargaInicial,
    val robots: List<RobotUi> = emptyList(),
    val totalRobots: Int = 0,
    val cargando: Boolean = false,
    /** Fallo de la última consulta. Puede convivir con datos almacenados. */
    val error: String? = null,
    val sincronizadaHaceSegundos: Long? = null,
    val soloCriticos: Boolean = false,
    val operador: EstadoOperador = EstadoOperador.SinConsulta
)
