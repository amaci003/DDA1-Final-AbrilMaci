package ar.edu.dai.robotmonitor

import android.app.Application
import ar.edu.dai.robotmonitor.data.OperadorRepository
import ar.edu.dai.robotmonitor.data.OperadorRepositoryImpl
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.data.RobotRepositoryImpl
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient

/** Punto único donde se arman las dependencias: una sola instancia para toda la app. */
class RobotMonitorApp : Application() {
    private val client by lazy { ApiClient(MockSettings(this)) }

    val robotRepository: RobotRepository by lazy {
        RobotRepositoryImpl(client.api, RobotDatabase.get(this).robotDao())
    }
    val operadorRepository: OperadorRepository by lazy { OperadorRepositoryImpl(client) }
}
