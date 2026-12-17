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

### Lógica

Se compiló el código con Kotlin 1.9.24 y reemplazos mínimos de las librerías de Android. Se ejecutaron el ViewModel y el Repository reales con una API y un DAO falsos. Las 20 comprobaciones dieron bien:

- Estados: carga inicial, error sin datos, vacía confirmada, error que conserva datos, reapertura con fallo.
- Filtro: críticos iniciales, robot que entra y que sale al cambiar los datos, 20% no es crítico.
- Solicitudes: robot en ERROR no envía, doble toque envía un solo POST, aceptada, rechazada, desconocida, sin reenvío al recuperar la red.
- Telemetría: 30 s exactos permite, más de 30 s bloquea el botón y también la acción directa.

Esta prueba no cubre Room real ni la interfaz.

### En el emulador

La app compiló en Android Studio y se ejecutó en un Pixel 7 virtual (API 37.2). Salvo que se indique otro, el escenario es `NORMAL`:

| Prueba | Resultado |
|---|---|
| Abrir la app | Muestra los 3 robots y R01 permite solicitar ([captura](capturas/01_flota_inicial.png)) |
| Esperar más de 30 s | R01 se bloquea solo y muestra el motivo ([captura](capturas/02_telemetria_vencida.png)) |
| Solicitar en R01 y girar | El resultado "Aceptada" se ve con la pantalla girada ([captura](capturas/03_aceptada_tras_giro.png)) |
| Activar "Solo críticos" | Quedan R02 (batería 15%) y R03 (ERROR), 2 de 3 ([captura](capturas/04_solo_criticos.png)) |
| Escenario `HTTP_ERROR`, reabriendo la app con datos guardados | Avisa el error 503 y conserva los 3 robots ([captura](capturas/05_error_con_datos_guardados.png)) |
| `operationMode` en `TIMEOUT`, solicitar en R01 | Resultado desconocido, distinto de un rechazo ([captura](capturas/06_resultado_desconocido.png)) |
| `operationMode` en `ACCEPTED`, solicitar en R01 | Aceptada, sin afirmar que se ejecutó ([captura](capturas/07_solicitud_aceptada.png)) |

Los demás escenarios (error sin datos guardados, flota vacía y rechazo) se comprobaron solo en la prueba de lógica.
