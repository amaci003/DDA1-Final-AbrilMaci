package ar.edu.dai.robotmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Conecta la pantalla con el ViewModel. */
@Composable
fun RobotRoute(viewModel: RobotViewModel) {
    val estado by viewModel.uiState.collectAsStateWithLifecycle()
    val busqueda by viewModel.busqueda.collectAsStateWithLifecycle()
    RobotScreen(
        estado = estado,
        busqueda = busqueda,
        onActualizar = viewModel::actualizar,
        onBuscar = viewModel::cambiarBusqueda,
        onSoloCriticos = viewModel::cambiarSoloCriticos,
        onSolicitar = viewModel::solicitarOperacion,
        onConsultarOperador = viewModel::consultarOperador
    )
}

/** Solo dibuja el estado y avisa acciones. */
@Composable
fun RobotScreen(
    estado: RobotUiState,
    busqueda: String,
    onActualizar: () -> Unit,
    onBuscar: (String) -> Unit,
    onSoloCriticos: (Boolean) -> Unit,
    onSolicitar: (String) -> Unit,
    onConsultarOperador: () -> Unit
) {
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
            }
            item { OperadorCard(estado.operador, onConsultarOperador) }
            item {
                OutlinedTextField(
                    value = busqueda, onValueChange = onBuscar,
                    label = { Text("Buscar por nombre o ID") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Solo críticos (ERROR o batería < 20%)",
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = estado.soloCriticos, onCheckedChange = onSoloCriticos)
                }
            }
            item {
                Button(
                    onClick = onActualizar, enabled = !estado.cargando,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (estado.cargando) "Actualizando..." else "Actualizar") }
                if (estado.cargando) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            item { EstadoFlotaTexto(estado) }
            items(estado.robots, key = { it.robot.id }) { item ->
                RobotCard(item, onSolicitar = { onSolicitar(item.robot.id) })
            }
        }
    }
}

@Composable
private fun OperadorCard(operador: EstadoOperador, onConsultar: () -> Unit) {
    val consultando = operador == EstadoOperador.Consultando
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Operador", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(onClick = onConsultar, enabled = !consultando) { Text("Consultar operador") }
            if (consultando) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                when (operador) {
                    EstadoOperador.SinConsulta -> "Sin consulta"
                    EstadoOperador.Consultando -> "Consultando operador..."
                    is EstadoOperador.Disponible -> operador.texto
                    EstadoOperador.Fallo -> "No se pudo consultar el operador."
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun EstadoFlotaTexto(estado: RobotUiState) {
    val colorError = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        when (estado.flota) {
            EstadoFlota.CargaInicial -> Text("Cargando la flota por primera vez...")
            EstadoFlota.ErrorSinDatos -> Text(
                "${estado.error.orEmpty()} No hay datos guardados. Tocá Actualizar para reintentar.",
                color = colorError
            )
            EstadoFlota.VaciaConfirmada -> Text("La flota está vacía: el servidor confirmó que no hay robots.")
            EstadoFlota.ConDatos -> {
                Text(
                    "Robots: ${estado.robots.size} de ${estado.totalRobots}",
                    style = MaterialTheme.typography.titleMedium
                )
                if (estado.robots.isEmpty()) Text("Ningún robot coincide con el filtro o la búsqueda.")
            }
        }
        if (estado.error != null && estado.flota != EstadoFlota.ErrorSinDatos &&
            estado.flota != EstadoFlota.CargaInicial
        ) {
            Text("${estado.error} Se muestra la última información guardada.", color = colorError)
        }
        estado.sincronizadaHaceSegundos?.let {
            Text("Última consulta exitosa: hace $it s", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RobotCard(item: RobotUi, onSolicitar: () -> Unit) {
    val robot = item.robot
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(
                progress = (robot.battery / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
            Text("Telemetría: hace ${item.antiguedadSegundos} s", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = onSolicitar, enabled = item.puedeSolicitar,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Solicitar operación") }
            item.motivos.forEach {
                Text("No disponible: ${it.texto}", style = MaterialTheme.typography.bodySmall)
            }
            item.solicitud?.let { SolicitudTexto(it) }
        }
    }
}

@Composable
private fun SolicitudTexto(solicitud: EstadoSolicitud) {
    when (solicitud) {
        EstadoSolicitud.EnCurso -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Solicitud en curso...")
        }
        is EstadoSolicitud.Aceptada ->
            Text("Aceptada: ${solicitud.detalle}. Esto no confirma que el robot la haya ejecutado.")
        is EstadoSolicitud.Rechazada ->
            Text("Rechazada: ${solicitud.detalle}.", color = MaterialTheme.colorScheme.error)
        EstadoSolicitud.Desconocida -> Text(
            "Resultado desconocido: falló la comunicación y la solicitud pudo haber llegado. " +
                "No se reenvía sola; verificá el robot antes de repetirla.",
            color = MaterialTheme.colorScheme.error
        )
    }
}
