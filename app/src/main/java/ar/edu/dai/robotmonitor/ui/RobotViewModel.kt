package ar.edu.dai.robotmonitor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.OperadorRepository
import ar.edu.dai.robotmonitor.data.ResultadoConsulta
import ar.edu.dai.robotmonitor.data.ResultadoOperacion
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.model.Flota
import ar.edu.dai.robotmonitor.model.ReglasRobot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RobotViewModel(
    private val robots: RobotRepository,
    private val operadores: OperadorRepository,
    private val reloj: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private data class Controles(
        val cargando: Boolean = false,
        val error: String? = null,
        val soloCriticos: Boolean = false,
        val operador: EstadoOperador = EstadoOperador.SinConsulta
    )

    private val controles = MutableStateFlow(Controles())
    private val solicitudes = MutableStateFlow<Map<String, EstadoSolicitud>>(emptyMap())

    private val _busqueda = MutableStateFlow("")
    val busqueda: StateFlow<String> = _busqueda.asStateFlow()

    // Última flota leída de Room. null = Room todavía no respondió.
    private val flota: StateFlow<Flota?> =
        robots.observarFlota().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Recalcula la antigüedad cada segundo, para bloquear el botón al superar los 30 s.
    private val ahora = flow {
        while (true) {
            emit(reloj())
            delay(1_000)
        }
    }

    // WhileSubscribed: con la app en segundo plano el reloj se detiene.
    val uiState: StateFlow<RobotUiState> =
        combine(flota, controles, solicitudes, _busqueda, ahora, ::armarEstado)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RobotUiState())

    // Carga inicial: una vez por ViewModel, no por recomposición ni por giro.
    init { actualizar() }

    fun actualizar() {
        if (controles.value.cargando) return
        controles.update { it.copy(cargando = true) }
        viewModelScope.launch {
            val error = when (val resultado = robots.actualizarFlota()) {
                ResultadoConsulta.Ok -> null
                is ResultadoConsulta.Fallo -> resultado.mensaje
            }
            controles.update { it.copy(cargando = false, error = error) }
        }
    }

    fun cambiarBusqueda(texto: String) { _busqueda.value = texto }

    fun cambiarSoloCriticos(activo: Boolean) { controles.update { it.copy(soloCriticos = activo) } }

    /** Vuelve a validar con datos y hora actuales: no confía en que el botón esté bien habilitado. */
    fun solicitarOperacion(id: String) {
        val robot = flota.value?.robots?.find { it.id == id } ?: return
        val enCurso = solicitudes.value[id] == EstadoSolicitud.EnCurso
        if (ReglasRobot.motivosDeBloqueo(robot, reloj(), enCurso).isNotEmpty()) return

        // Se marca antes de lanzar la corrutina: un segundo toque ya la encuentra en curso.
        solicitudes.update { it + (id to EstadoSolicitud.EnCurso) }
        viewModelScope.launch {
            val estado = when (val resultado = robots.solicitarOperacion(id)) {
                is ResultadoOperacion.Aceptada -> EstadoSolicitud.Aceptada(resultado.detalle)
                is ResultadoOperacion.Rechazada -> EstadoSolicitud.Rechazada(resultado.detalle)
                ResultadoOperacion.Desconocida -> EstadoSolicitud.Desconocida
            }
            solicitudes.update { it + (id to estado) }
        }
    }

    fun consultarOperador() {
        if (controles.value.operador == EstadoOperador.Consultando) return
        controles.update { it.copy(operador = EstadoOperador.Consultando) }
        viewModelScope.launch {
            val operador = operadores.consultar()
            val estado = if (operador == null) EstadoOperador.Fallo
            else EstadoOperador.Disponible("${operador.origen}: ${operador.nombre} (${operador.usuario})")
            controles.update { it.copy(operador = estado) }
        }
    }

    private fun armarEstado(
        flota: Flota?,
        controles: Controles,
        solicitudes: Map<String, EstadoSolicitud>,
        busqueda: String,
        ahora: Long
    ): RobotUiState {
        val todos = flota?.robots.orEmpty()
        val visibles = todos
            .filter { !controles.soloCriticos || ReglasRobot.esCritico(it) }
            .filter { it.name.contains(busqueda, ignoreCase = true) || it.id.contains(busqueda, ignoreCase = true) }
            .map { robot ->
                val solicitud = solicitudes[robot.id]
                RobotUi(
                    robot = robot,
                    antiguedadSegundos = ((ahora - robot.updatedAt) / 1000).coerceAtLeast(0),
                    motivos = ReglasRobot.motivosDeBloqueo(robot, ahora, solicitud == EstadoSolicitud.EnCurso),
                    solicitud = solicitud
                )
            }
        return RobotUiState(
            flota = when {
                todos.isNotEmpty() -> EstadoFlota.ConDatos
                flota?.cantidadConfirmada == 0 -> EstadoFlota.VaciaConfirmada
                flota != null && !controles.cargando && controles.error != null -> EstadoFlota.ErrorSinDatos
                else -> EstadoFlota.CargaInicial
            },
            robots = visibles,
            totalRobots = todos.size,
            cargando = controles.cargando,
            error = controles.error,
            sincronizadaHaceSegundos = flota?.sincronizadaEn?.let { ((ahora - it) / 1000).coerceAtLeast(0) },
            soloCriticos = controles.soloCriticos,
            operador = controles.operador
        )
    }

    class Factory(
        private val robots: RobotRepository,
        private val operadores: OperadorRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RobotViewModel(robots, operadores) as T
    }
}
