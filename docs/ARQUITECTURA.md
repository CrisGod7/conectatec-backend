# Arquitectura: monolito modular

## Por qué un monolito modular

El proyecto lo pidió así ("todo un monolito o monolito modular, nada de microservicios") y es lo que conviene a este tamaño:

- **Un solo despliegue y una sola base.** Una escuela pequeña no necesita coordinar varios servicios, colas ni redes entre ellos. El plan gratis de Render permite un servicio; varios habrían sido varios que dormir y despertar.
- **Transacciones simples.** Crear un grupo, una entrega y su archivo adjunto ocurre en la misma base: no hay consistencia eventual que explicar.
- **Los límites existen igual.** Que sea un solo proceso no obliga a que sea un solo "bloque": cada módulo tiene su paquete, sus tablas, sus controladores y reglas de quién puede depender de quién. Si algún día hiciera falta separar uno, la frontera ya está trazada.

## Capas y dirección de las dependencias

```
                    ┌──────────────┐   ┌───────────────┐
        capa 4      │    admin     │   │  novedades    │   ← lo leen todo, nadie los usa
                    └──────┬───────┘   └───────┬───────┘
                           │                   │
                    ┌──────▼───────┐   ┌───────▼───────┐
        capa 3      │    tareas    │   │     chat      │
                    └──────┬───────┘   └───────┬───────┘
                           │                   │
                    ┌──────▼───────┐   ┌───────▼───────┐
        capa 2      │    grupos    │   │   archivos    │
                    └──────┬───────┘   └───────┬───────┘
                           │                   │
                    ┌──────▼───────────────────▼───────┐
        capa 1      │            usuarios              │
                    └──────────────┬───────────────────┘
                    ┌──────────────▼───────────────────┐
        capa 0      │              comun               │
                    └──────────────────────────────────┘
```

Regla: **un módulo solo conoce a los de capas inferiores**. El grafo real (sacado de los `import`) no tiene ciclos:

```
comun      → —
usuarios   → comun
grupos     → comun, usuarios
archivos   → comun, usuarios
tareas     → comun, usuarios, grupos, archivos
chat       → comun, usuarios, grupos, archivos
novedades  → usuarios, grupos, tareas, chat
admin      → todos (es la cima)
```

## Cómo se rompen los ciclos (inversión de dependencias)

Dos casos donde el negocio parecía pedir una dependencia hacia arriba:

| Caso | Problema | Solución |
|---|---|---|
| `grupos` necesita mostrar «tareas por calificar» en cada grupo | `grupos` no puede importar `tareas` | `grupos` define la interfaz `ResumenTareas`; `tareas` (clase `Vistas`) la implementa y Spring la inyecta |
| `archivos` debe decidir si alguien puede ver un archivo de una tarea, entrega o mensaje | `archivos` no puede conocer a `tareas` ni a `chat` | `archivos` define `VisorArchivos`; cada módulo dueño registra el suyo (`VisoresTareas`, y el de chat). Spring los reúne con `ObjectProvider` |

Con eso, `archivos` guarda y entrega bytes, y **cada módulo decide quién ve lo suyo**.

## Anatomía de un módulo

Cada paquete sigue el mismo patrón:

| Pieza | Papel |
|---|---|
| Entidad (`Grupo`, `Tarea`, …) | tabla JPA, campos públicos simples |
| `*Repo` | `JpaRepository` con las consultas |
| Servicio (`Grupos`, `Archivos`, `Chat`, `Acceso`, `Vistas`) | reglas del módulo; es lo único que otros módulos usan |
| `*Controller` | rutas HTTP; valida el rol con `Acceso.exigir(...)` y delega |

Los controladores nunca consultan repositorios de otro módulo: pasan por su servicio.

## Decisiones y su porqué

| Decisión | Porqué |
|---|---|
| **Token de sesión opaco**, con solo su SHA-256 en la base | Se puede revocar al instante (logout, desactivar cuenta) y un volcado de la base no sirve para entrar. Un JWT firmado no se revoca sin una lista aparte. |
| **404 en vez de 403** para lo ajeno | No revela qué grupos o archivos existen. |
| **El autorregistro crea ESTUDIANTE** | Nadie puede hacerse docente o administrador solo. El rol lo cambia un administrador. |
| **Archivos en la base (`LONGBLOB`)** | Render gratis no tiene disco persistente y no se quería otro servicio (S3). 4 MB por archivo y lista de extensiones. |
| **Foto de perfil = adjunto de tipo `FOTO`** | Reusa el mecanismo de archivos y sus reglas de acceso sin tocar la tabla `usuario` ni crear dependencias nuevas. Quién la puede ver lo decide `VisorFotos` (módulo `grupos`) por el mismo mecanismo `VisorArchivos`. |
| **Estados calculados** (`EN_CURSO`, `VENCIDA`, `COMPLETADA`…) | Se derivan de fechas y entregas al consultar; no hay un campo que pueda quedar desincronizado. |
| **Chat y notificaciones por consulta periódica** | Sin WebSocket ni Firebase hay menos piezas que fallen; es suficiente para el alcance. Su costo es un retraso de segundos (chat) a minutos (notificaciones). |
| **`/api/novedades?desde=`** | Un solo punto reúne lo nuevo (chat, avisos, entregas, calificaciones) para que la app haga una consulta y no cuatro. |
| **`/api/admin/resumen` en una respuesta** | Las pantallas del admin filtran y buscan en el teléfono sobre los mismos datos; una carga evita decenas de peticiones. |
| **Eliminar en cascada a mano** (`eliminarGrupo`, `eliminarUsuario`) | No se usan claves foráneas ni `ON DELETE` para no atar las tablas entre módulos; el administrador borra en el orden correcto y en una transacción. Un docente con grupos no se borra (409). |
| **Errores JSON uniformes** `{status, mensaje}` | La app muestra `mensaje` tal cual; un solo formato para todos los errores. |

## Datos

Tablas (creadas con `ddl-auto=update`): `usuario`, `sesion`, `grupo`, `inscripcion`, `aviso`, `bloque`, `tarea`, `entrega`, `archivo`, `archivo_datos`, `adjunto`, `sala`, `mensaje`, `lectura`.

`adjunto(archivoId, tipo, refId)` enlaza un archivo con algo: `TAREA`, `ENTREGA`, `MENSAJE` o `FOTO` (refId = id de usuario).

## Rendimiento: lo que se aprendió

Cada consulta a TiDB cuesta 110–180 ms. La lentitud de una pantalla es casi siempre **número de consultas × latencia**, no cómputo. Por eso:

1. Los servicios devuelven listas leídas en bloque (`findAllById`, `COUNT`) en lugar de buscar de a una.
2. La sesión se recuerda 30 s.
3. Una petición que arma una pantalla completa (admin, resumen del docente) reutiliza los datos ya cargados en vez de volver a pedirlos por cada tarea.

## Pruebas

`FlujoTest` levanta la aplicación completa con H2 y recorre flujos de punta a punta: grupo → tarea → entrega → calificación; chat, avisos y archivos con sus permisos; novedades; administrador (resumen, desactivar/eliminar, 409 al borrar un docente con grupos, rol PENDIENTE); y foto de perfil (rechaza PDF, reemplaza y borra la anterior). Las pruebas **no tocan TiDB**.
