package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.model.EstadoRobot
import ar.edu.dai.robotmonitor.model.Robot
import ar.edu.dai.robotmonitor.remote.RobotDto

fun RobotDto.toEntity() = RobotEntity(id, name, sector, battery, status, updatedAt)

fun RobotEntity.toModel() =
    Robot(id, name, sector, battery, EstadoRobot.desde(status), updatedAt)
