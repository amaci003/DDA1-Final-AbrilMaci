package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.local.RobotDao
import ar.edu.dai.robotmonitor.model.Flota
import ar.edu.dai.robotmonitor.remote.RobotApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import retrofit2.HttpException
import java.io.IOException

sealed interface ResultadoConsulta {
    data object Ok : ResultadoConsulta
    data class Fallo(val mensaje: String) : ResultadoConsulta
}

sealed interface ResultadoOperacion {
    data class Aceptada(val detalle: String) : ResultadoOperacion
    data class Rechazada(val detalle: String) : ResultadoOperacion
    /** No hubo una respuesta válida: la solicitud pudo haber llegado o no. */
    data object Desconocida : ResultadoOperacion
}

interface RobotRepository {
    fun observarFlota(): Flow<Flota>
    suspend fun actualizarFlota(): ResultadoConsulta
    suspend fun solicitarOperacion(id: String): ResultadoOperacion
}

/** Room es la fuente de verdad: la red solo escribe en Room y la UI solo observa Room. */
class RobotRepositoryImpl(
    private val api: RobotApi,
    private val dao: RobotDao,
    private val reloj: () -> Long = { System.currentTimeMillis() }
) : RobotRepository {

    override fun observarFlota(): Flow<Flota> =
        combine(dao.observarTodos(), dao.observarSincronizacion()) { robots, sync ->
            Flota(robots.map { it.toModel() }, sync?.cantidad, sync?.sincronizadaEn)
        }

    override suspend fun actualizarFlota(): ResultadoConsulta = try {
        // Primero se obtiene la respuesta completa; si falla, Room no se toca.
        val robots = api.obtenerRobots().map { it.toEntity() }
        dao.reemplazarTodos(robots, reloj())
        ResultadoConsulta.Ok
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        ResultadoConsulta.Fallo("El servidor respondió con error ${e.code()}.")
    } catch (e: IOException) {
        ResultadoConsulta.Fallo("No se pudo comunicar con el servidor.")
    } catch (e: Exception) {
        ResultadoConsulta.Fallo("La respuesta no se pudo procesar o guardar.")
    }

    override suspend fun solicitarOperacion(id: String): ResultadoOperacion = try {
        val respuesta = api.solicitarOperacion(id)
        if (respuesta.accepted) ResultadoOperacion.Aceptada(respuesta.detail)
        else ResultadoOperacion.Rechazada(respuesta.detail)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Solo un accepted=false es un rechazo. Sin respuesta válida no se sabe, y no se reintenta.
        ResultadoOperacion.Desconocida
    }
}
