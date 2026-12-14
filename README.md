# DescansoFit

App de Android que controla los **descansos entre series** en el gimnasio y te avisa cuando toca volver, en el móvil y en un **Redmi Watch 3 Active** (vía Mi Fitness). Funciona en segundo plano: puedes bloquear el móvil o usar otras apps.

## Funciones

- **Temporizador de descanso en segundo plano**: aviso previo, aviso al cumplirse el descanso y avisos repetidos (cada 30 s por defecto) hasta que vuelves a la serie. A partir del límite (3 min por defecto) el aviso cambia a «te has pasado».
- **Aviso en el reloj**: las notificaciones se reenvían al Redmi Watch con Mi Fitness, y el reloj vibra.
- **Borrar el aviso en el reloj = empezar serie**: si Mi Fitness sincroniza el borrado con el móvil, al borrar «¡A la serie!» en el reloj se para el descanso sin tocar el móvil. Se puede desactivar en Ajustes.
- **Botones en la notificación**: «Serie hecha → descansar» y «Empezar serie», sin abrir la app.
- **Flujo guiado**: Ejercicio → Serie → Descanso, con botones −/+ para peso y repeticiones, y ±tiempo de descanso.
- **Rutinas** con descanso objetivo por ejercicio.
- **Historial y estadísticas**: volumen, descanso medio, % de descansos a tiempo y descansos por encima del límite.
- **Pulso y pasos del reloj** a través de Health Connect, si Mi Fitness (o Google Fit) sincroniza con él.
- **Tutorial de inicio** y recuperación del entreno en curso tras reiniciar el móvil.

## Instalación

1. Descarga el APK desde [Releases](../../releases).
2. Ábrelo en el móvil y permite instalar apps de origen desconocido.
3. Sigue el tutorial: activa las notificaciones y quita la restricción de batería.
4. En **Mi Fitness → Perfil → tu reloj → Notificaciones de apps**, activa **DescansoFit**.
5. Pruébalo en **Ajustes → «Probar aviso en el reloj»**, con el móvil bloqueado.

> Algunas marcas (Samsung, Oppo, Huawei…) cierran las apps en segundo plano. Si los avisos no llegan, pon DescansoFit en «Sin restricciones» en los ajustes de batería del móvil.

## Compilar

Requisitos: JDK 17–21 y Android SDK (API 36).

```bash
./gradlew assembleDebug
# APK en app/build/outputs/apk/debug/app-debug.apk
```

## Cómo funciona por dentro

| Pieza | Archivo |
|---|---|
| Datos (JSON local) | `data/Store.kt` |
| Lógica de series y descansos, alarmas (`AlarmManager.setAlarmClock`) | `rest/RestEngine.kt` |
| Notificaciones (canal de alarma, id nuevo en cada aviso para que Mi Fitness lo reenvíe) | `rest/Notifs.kt` |
| Avisos, botones de la notificación, reinicio, servicio en primer plano | `rest/Receivers.kt` |
| Health Connect | `health/HealthRepo.kt` |
| Interfaz (Jetpack Compose) | `ui/` |

## Limitaciones conocidas

- El Redmi Watch 3 Active no tiene SDK para otras apps: solo se puede usar a través del reenvío de notificaciones de Mi Fitness. No hay pulso en directo.
- Los datos de pulso llegan a Health Connect con retraso, cuando el reloj se sincroniza.
- El APK está firmado con la clave de depuración.
