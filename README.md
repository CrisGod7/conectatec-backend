# ConectaTec · Backend

API de **ConectaTec** (plataforma académica: grupos, tareas, entregas, calificaciones, avisos, chat y archivos para Docentes, Estudiantes y Administradores).

Es un **monolito modular**: un solo proceso Spring Boot y una sola base de datos, dividido en módulos con dependencias de una sola dirección. No hay microservicios (ver [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md) para el porqué).

| | |
|---|---|
| Lenguaje y marco | Java 17 · Spring Boot 3.5 · Spring Data JPA |
| Base de datos | TiDB Cloud (compatible con MySQL), base `conectatec` |
| Producción | https://conectatec-api.onrender.com (Render, Docker, plan gratis) |
| Cliente | App Android (repositorio de la app: `ConectaTec`) |

## Ejecutar

```bash
./mvnw test                  # pruebas de punta a punta con H2 en memoria (no tocan TiDB)
./mvnw -DskipTests package   # genera target/api-1.0.0.jar
./arrancar.sh                # arranca con las credenciales de ~/Projects/*.env (fuera del repo)
```

`ddl-auto=update` crea las tablas al arrancar.

### Variables de entorno

| Variable | Uso |
|---|---|
| `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD` | conexión a TiDB |
| `DB_SSL_MODE` | `VERIFY_IDENTITY` en TiDB Cloud |
| `DB_NAME` | por defecto `conectatec` |
| `PORT` | por defecto 8080 |
| `SEMILLA_PASSWORD` | si existe, crea `admin@`, `docente@` y `alumno@conectatec.mx` con esa contraseña |

**Los secretos nunca están en el repositorio.** Si una credencial se comparte por error, se rota en TiDB.

## Despliegue en Render

El servicio se crea desde el `Dockerfile` (compilación en dos etapas con JDK 17). Las variables `DB_*` están configuradas en Render.

- El plan gratis **se duerme tras 15 minutos sin tráfico** y tarda cerca de 1 minuto en despertar. Antes de una demostración, abrir la app un par de minutos antes.
- Si el despliegue automático no se dispara tras un `push`, hay que lanzarlo a mano (Render → Manual Deploy).

## Módulos

Código en `src/main/java/com/conectatec/api/`.

| Módulo | Responsabilidad | Depende de |
|---|---|---|
| `comun` | errores JSON `{status, mensaje}`, utilidades de texto y fecha | — |
| `usuarios` | registro, login, sesiones, cuentas, cuentas iniciales | comun |
| `grupos` | grupos, inscripción por código `TC-XXXX`, avisos | comun, usuarios |
| `archivos` | subida y descarga de archivos, foto de perfil | comun, usuarios |
| `tareas` | bloques, tareas, entregas, calificación, resúmenes | comun, usuarios, grupos, archivos |
| `chat` | salas de grupo y privadas, mensajes, no leídos | comun, usuarios, grupos, archivos |
| `novedades` | lo nuevo desde un instante, para notificaciones | usuarios, grupos, tareas, chat |
| `admin` | vista global y operaciones del administrador | todos los anteriores |

## Seguridad

- Contraseñas con **BCrypt**. El autorregistro siempre crea **ESTUDIANTE**; solo un administrador cambia roles.
- Token de sesión **opaco** (7 días). En la base solo se guarda su SHA-256, así que un volcado de la base no sirve para entrar. `POST /api/auth/logout` lo revoca.
- Cada ruta exige rol. Un docente solo ve sus grupos y un alumno solo los suyos: lo ajeno responde **404, no 403**, para no revelar que existe.
- Un administrador no puede cambiar ni eliminar su propia cuenta.
- Archivos: solo los descarga quien los subió o quien el módulo dueño autoriza (`VisorArchivos`). Se sirven siempre como descarga, con `X-Content-Type-Options: nosniff`, y solo con extensiones permitidas.

## API

Todas llevan `Authorization: Bearer <token>`, salvo login y registro. Los JSON usan los nombres de campo de los modelos de la app. Fechas `dd/MM/aaaa`. Los errores responden `{"status": 400, "mensaje": "…"}`.

### Cuentas
| Método y ruta | Rol | Descripción |
|---|---|---|
| POST `/api/auth/login` `{username,password}` | — | `{token,rol,nombre,correo}`; 401 si falla |
| POST `/api/auth/registro` `{nombre,apellidos,numeroControl,email,password}` | — | crea alumno; 409 si ya existe |
| POST `/api/auth/logout` | cualquiera | revoca el token |
| GET `/api/usuarios` · PATCH `/api/usuarios/{id}` `{rol?,activo?}` | ADMIN | listar y cambiar rol (`ADMIN`, `DOCENTE`, `ESTUDIANTE`, `PENDIENTE`) o activar/desactivar |

### Docente
| Método y ruta | Descripción |
|---|---|
| GET/POST `/api/docente/grupos` · GET `/{id}` · GET `/{id}/miembros` | grupos propios; el servidor genera el código |
| GET/POST `/api/docente/grupos/{g}/avisos` | avisos del grupo |
| GET/POST `/api/docente/grupos/{g}/bloques` · `…/bloques/{b}/tareas` | bloques (número asignado por el servidor) y tareas |
| GET `/api/docente/tareas/{t}` · `/entregas` | una fila por alumno inscrito |
| PUT `/api/docente/tareas/{t}/entregas/{a}` `{calificacion 0-100,retroalimentacion}` | calificar |
| GET `/api/docente/por-calificar` · `/resumen` · `/alumnos/{id}` | accesos, gráficas y perfil de alumno |

### Estudiante
| Método y ruta | Descripción |
|---|---|
| GET/POST `/api/estudiante/grupos` `{codigo}` | mis grupos / unirme (404 código inválido, 409 ya perteneces) |
| GET `/api/estudiante/grupos/{id}` · `/{id}/tareas` · `/{id}/avisos` | detalle del grupo |
| GET `/api/estudiante/tareas` · `/tareas/{id}` · `/resumen` | tareas y resumen |
| PUT `/api/estudiante/tareas/{id}/entrega` `{texto,archivos}` | entregar; se puede repetir hasta que se califique o venza |

Estados calculados en el servidor: tarea del docente `EN_CURSO` / `VENCIDA` / `COMPLETADA`; tarea del alumno `PENDIENTE` / `ENTREGADA` / `CALIFICADA` / `VENCIDA`.

### Chat, archivos y novedades
| Método y ruta | Descripción |
|---|---|
| GET `/api/chat/salas` | salas de grupo (se crean al primer uso) y privadas, con `noLeidos` |
| POST `/api/chat/privado` `{usuarioId}` | sala docente–alumno solo si comparten grupo; si no, 403 |
| GET `/api/chat/salas/{id}/mensajes?despues=N` | mensajes con id > N; los marca leídos |
| POST `/api/chat/salas/{id}/mensajes` `{texto,archivos}` | enviar |
| GET `/api/chat/no-leidos` | `{total}` |
| POST `/api/archivos?nombre=x.pdf` (cuerpo = bytes) | sube (≤ 4 MB; pdf, docx, xlsx, pptx, jpg, png, zip) |
| GET `/api/archivos/{id}` | descarga; 404 si no hay acceso |
| GET `/api/archivos/foto-perfil/{usuarioId}` | imagen de la foto de otro usuario; 404 si no tiene o no comparten grupo (admin siempre la ve) |
| GET · PUT · DELETE `/api/archivos/foto-perfil` | foto propia: `{archivoId}`; PUT `{archivoId}` (solo JPG/PNG propios, borra la anterior) |
| GET `/api/novedades?desde=<ms>` | `{ahora, novedades[]}`: mensajes, avisos, entregas y calificaciones nuevas (máx. 1 h atrás) |

### Administrador
| Método y ruta | Descripción |
|---|---|
| GET `/api/admin/resumen` | usuarios, grupos, actividades, calificaciones por rango y avance por alumno, en una sola respuesta |
| PATCH `/api/admin/grupos/{id}` `{activo}` · DELETE `/api/admin/grupos/{id}` | desactivar / eliminar grupo con todo su contenido |
| DELETE `/api/admin/usuarios/{id}` | elimina al usuario; 409 si es docente con grupos |

## Rendimiento

Cada consulta a TiDB cuesta de 110 a 180 ms desde fuera de su red, así que lo que importa es **cuántas consultas hace cada petición**:

- Se eliminaron los N+1 (alumnos, entregas, archivos y resúmenes se leen en bloque; los conteos usan `COUNT`).
- La sesión se guarda 30 s en memoria (se vacía al cambiar o eliminar una cuenta y al cerrar sesión): ahorra 2 consultas por petición.
- Opciones del driver (`useLocalSessionState`, `elideSetAutoCommits`, `cacheServerConfiguration`) y Hikari sin `autocommit` quitan viajes de red alrededor de cada consulta.
- Resultado en Render: de 3–7 s a 1.9–2.8 s por pantalla.

## Límites conocidos

- **Latencia:** Render está en Oregon y TiDB en us-east-1. Pasar el servicio a la región de Virginia ahorraría unos 70 ms por consulta (exige crear el servicio de nuevo).
- **Plan gratis de Render:** se duerme a los 15 min; el primer acceso tarda cerca de 1 minuto.
- **Token de 7 días sin renovación:** al vencer, la app pide iniciar sesión otra vez.
- **Chat sin tiempo real:** la app consulta cada 4 s (no hay WebSocket).
- **Sin notificaciones push:** las novedades se consultan periódicamente (ver la app). Para push instantáneo haría falta Firebase Cloud Messaging.
- **Archivos en la base:** se guardan en TiDB (`LONGBLOB`), máximo 4 MB. Es suficiente para una escuela pequeña; con muchos archivos conviene un almacenamiento de objetos.
- **El resumen de Admin no pagina:** devuelve todo en una respuesta; está pensado para cientos de registros, no para miles.
- **Una sola instancia:** la caché de sesión es local. Con varias instancias, un cambio de rol tardaría hasta 30 s en verse en las otras.
- **Datos académicos del alumno:** carrera y semestre no se guardan (se devuelve «Sin registrar»).
- **Foto de perfil:** la ven su dueño, el administrador y quienes comparten grupo con él; la foto elegida durante el registro no se sube (en ese momento aún no hay sesión).
- **Un administrador no puede crear cuentas:** un docente nuevo se obtiene registrando al usuario y cambiándole el rol.
