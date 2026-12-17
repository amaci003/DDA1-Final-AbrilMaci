package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.model.Operador
import ar.edu.dai.robotmonitor.remote.ApiClient
import kotlinx.coroutines.CancellationException

interface OperadorRepository {
    /** Devuelve null si no se pudo consultar. */
    suspend fun consultar(): Operador?
}

class OperadorRepositoryImpl(private val client: ApiClient) : OperadorRepository {
    override suspend fun consultar(): Operador? = try {
        val publico = client.operatorSource() == OperatorSource.PUBLIC
        val ficha = (if (publico) client.publicOperator else client.mockOperator).consultarOperador()
        Operador(if (publico) "HTTPS público" else "Mock local", ficha.name, ficha.username)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
