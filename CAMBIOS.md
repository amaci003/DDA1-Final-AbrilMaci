# Cambios

Se conservaron las tecnologías, las versiones y el mock de la cátedra: no se agregaron dependencias ni se modificaron `mock/`, `remote/` ni los escenarios. Se usó asistencia de IA, permitida por la consigna.

## Estructura

```
RobotScreen (Compose)  →  RobotViewModel  →  RobotRepository     →  Room + Retrofit
                                          →  OperadorRepository  →  GET público o mock
```

Las acciones suben y el estado baja. La red escribe en Room y la pantalla observa Room.

| Archivo | Qué hace |
|---|---|
| `RobotMonitorApp.kt` | Crea una sola vez la red, la base y los repositorios |
| `model/` | Modelo `Robot` y reglas (`ReglasRobot`) |
| `data/` | Repositorios y conversión DTO → Entity → modelo |
| `local/RobotDatabase.kt` | Entidades, DAO y reemplazo atómico |
| `ui/` | `RobotUiState`, `RobotViewModel` y `RobotScreen` |

## 1. MVVM y Repository

- **Problema:** `RobotScreen` llamaba a Retrofit y guardaba todo el estado en `remember`.
- **Riesgo:** al girar se perdían los datos y los resultados, se repetía la consulta y se cancelaban las solicitudes en curso. No se podía probar sin la pantalla.
- **Cambio:** el estado está en el ViewModel, en un `StateFlow` de solo lectura, y se recolecta con `collectAsStateWithLifecycle`. La carga inicial está en el `init` del ViewModel: no se repite al recomponer ni al girar. La consulta de operador pasó a `OperadorRepository`.

## 2. Persistencia y fallos

- **Problema:** Room no se usaba, y un error vaciaba la lista y mostraba "Sin robots".
- **Riesgo:** se confundía un error con una flota vacía y se perdía la última información válida.
- **Cambio:**
  - `reemplazarTodos` borra e inserta dentro de una `@Transaction`. Si la consulta falla, Room no se toca.
  - La tabla `sincronizacion` guarda la cantidad de robots de la última consulta exitosa. Así se distingue "vacía confirmada" de "nunca se consultó", incluso después de cerrar la app.
  - La pantalla distingue carga inicial, vacía confirmada, error sin datos y error con datos guardados.
- **Versión de la base:** sigue en 1 porque la app base nunca llegaba a crearla. Con usuarios reales habría que subir la versión y agregar una migración.

## 3. Filtro reactivo

- **Cambio:** un interruptor muestra solo los críticos (ERROR o batería menor a 20%). El ViewModel usa `combine` con la flota, el filtro y la búsqueda, y recalcula cuando cambia cualquiera.
- El filtro y la búsqueda sobreviven al giro porque están en el ViewModel.

## 4. Validación y resultados

- **Problema:** se podía solicitar siempre y varias veces. Un timeout figuraba como "rechazada" y una aceptación como "completada".
- **Riesgo:** solicitudes duplicadas y un operador que cree algo que no se sabe.
- **Cambio:**
  - Las cuatro condiciones están en `ReglasRobot`. Las usan el botón y `solicitarOperacion`, que vuelve a validar con los datos y la hora del momento.
  - La solicitud se marca "en curso" antes de lanzar la corrutina, así un doble toque envía un solo POST.
  - La antigüedad se recalcula cada segundo: el botón se bloquea solo al superar los 30 s y se muestra el motivo.
  - Hay cuatro resultados: en curso, aceptada (aclara que no confirma ejecución), rechazada y desconocida. Ninguna solicitud se reenvía sola.

## Limitaciones

- El filtro, la búsqueda y los resultados de solicitudes no sobreviven a la muerte del proceso. La flota sí.
- Si el proceso muere con una solicitud en curso, no queda registro de ella.

## Verificación

### Lógica (hecho)

Se compiló el código con Kotlin 1.9.24 y reemplazos mínimos de las librerías de Android. Se ejecutaron el ViewModel y el Repository reales con una API y un DAO falsos. Las 20 comprobaciones dieron bien:

- Estados: carga inicial, error sin datos, vacía confirmada, error que conserva datos, reapertura con fallo.
- Filtro: críticos iniciales, robot que entra y que sale al cambiar los datos, 20% no es crítico.
- Solicitudes: robot en ERROR no envía, doble toque envía un solo POST, aceptada, rechazada, desconocida, sin reenvío al recuperar la red.
- Telemetría: 30 s exactos permite, más de 30 s bloquea el botón y también la acción directa.

Esta prueba no cubre Room real, la interfaz ni el build de Gradle.

### En el emulador (pendiente)

| Escenario (`mock_config.json`) | Pasos | Esperado | Resultado |
|---|---|---|---|
| `normal` | Abrir la app | 3 robots. Solo R01 permite solicitar | Pendiente |
| `normal` | Activar "Solo críticos" y girar | R02 y R03, con el filtro activo | Pendiente |
| `normal` | Solicitar en R01 y girar enseguida | Sigue en curso y termina aceptada | Pendiente |
| `normal` | Esperar más de 30 s | R01 se bloquea y muestra el motivo | Pendiente |
| `http_error` | Con datos guardados, cerrar y reabrir | Aviso de error y los 3 robots | Pendiente |
| `http_error` | Borrar los datos de la app y abrir | Error sin datos | Pendiente |
| `empty` | Actualizar | Flota vacía confirmada | Pendiente |
| `operation_rejected` | Solicitar en R01 | Rechazada | Pendiente |
| `operation_timeout` | Solicitar en R01 | Resultado desconocido | Pendiente |
