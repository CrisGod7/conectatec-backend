# Backend de ConectaTec

Monolito modular en `backend/` (Spring Boot 3.5, Java 17, JPA, TiDB/MySQL). Sin microservicios: login, usuarios, grupos y tareas viven en un solo proceso y una sola base (`conectatec`).

## Despliegue

API en Render (Docker, plan gratis): https://conectatec-api.onrender.com — se despliega sola con cada push a `main`. Variables `DB_*` configuradas en Render. El plan gratis se duerme tras 15 min sin uso y tarda cerca de 1 minuto en despertar: abrir la app un poco antes de una demo.

## Módulos (`backend/src/main/java/com/conectatec/api/`)

| Paquete | Contiene | Depende de |
|---|---|---|
| `comun` | errores JSON `{status, mensaje}`, utilidades de texto y fecha | — |
| `usuarios` | registro, login, sesiones, administración de cuentas, cuentas iniciales | comun |
| `grupos` | grupos, inscripción por código TC-XXXX | usuarios |
| `tareas` | bloques, tareas, entregas, calificación, resúmenes | grupos |

`grupos` no conoce a `tareas`: usa la interfaz `ResumenTareas`, que implementa `tareas`.

## Seguridad

- Contraseñas con BCrypt. El autorregistro siempre crea **ESTUDIANTE**; un admin cambia roles con `PATCH /api/usuarios/{id}`.
- Token de sesión opaco (7 días); en la base solo se guarda su SHA-256. `POST /api/auth/logout` lo revoca.
- Cada ruta exige rol (`ADMIN`, `DOCENTE`, `ESTUDIANTE`). Un docente solo ve sus grupos; un alumno solo ve los suyos (responde 404, no 403, para no revelar que existen).
- Los secretos nunca están en el repo: la API los lee de variables de entorno.

## Variables de entorno

`DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD`, `DB_SSL_MODE`, `DB_NAME` (por defecto `conectatec`), `PORT` (8080), `SEMILLA_PASSWORD` (si se define, crea `admin@`, `docente@` y `alumno@conectatec.mx` con esa contraseña).

## Ejecutar

```
cd backend
./mvnw test                # prueba de punta a punta con H2
./mvnw -DskipTests package
./arrancar.sh              # carga ~/Projects/microservicios/tidb.env y ~/Projects/conectatec.env
```

`ddl-auto=update` crea las tablas al arrancar: `usuario, sesion, grupo, inscripcion, bloque, tarea, entrega`.

## API

Todas llevan `Authorization: Bearer <token>`, salvo login y registro. Los JSON usan los nombres de campo de los modelos de la app (`data/model`). Fechas `dd/MM/aaaa`.

| Método y ruta | Rol | Descripción |
|---|---|---|
| POST `/api/auth/login` `{username,password}` | — | `{token,rol,nombre,correo}`; 401 si falla |
| POST `/api/auth/registro` `{nombre,apellidos,numeroControl,email,password}` | — | crea alumno; 409 si ya existe |
| POST `/api/auth/logout` | cualquiera | revoca el token |
| GET `/api/usuarios`, PATCH `/api/usuarios/{id}` `{rol?,activo?}` | ADMIN | administración de cuentas |
| GET/POST `/api/docente/grupos`, GET `/{id}`, GET `/{id}/miembros` | DOCENTE | crear grupo `{nombre,materia,descripcion}`; el servidor genera el código |
| GET/POST `/api/docente/grupos/{g}/bloques` | DOCENTE | el número de bloque lo asigna el servidor |
| GET/POST `/api/docente/grupos/{g}/bloques/{b}/tareas` | DOCENTE | publicar `{titulo,tipo,descripcion,fechaVence}` |
| GET `/api/docente/tareas/{t}`, `/entregas` | DOCENTE | una fila por alumno inscrito |
| PUT `/api/docente/tareas/{t}/entregas/{a}` `{calificacion 0-100,retroalimentacion}` | DOCENTE | calificar |
| GET `/api/docente/por-calificar`, `/resumen`, `/alumnos/{id}` | DOCENTE | accesos, gráficas y perfil de alumno |
| GET/POST `/api/estudiante/grupos` `{codigo}` | ESTUDIANTE | unirse; 404 código inválido, 409 ya perteneces |
| GET `/api/estudiante/grupos/{id}`, `/{id}/tareas`, `/tareas`, `/tareas/{id}`, `/resumen` | ESTUDIANTE | consultas |
| PUT `/api/estudiante/tareas/{id}/entrega` `{texto}` | ESTUDIANTE | entregar; se puede repetir hasta que se califique o venza |

Estados calculados en el servidor: tarea del docente `EN_CURSO` / `VENCIDA` / `COMPLETADA` (todos calificados); tarea del alumno `PENDIENTE` / `ENTREGADA` / `CALIFICADA` / `VENCIDA`.

## App Android

- `data/network/ApiService` define las llamadas; `BASE_URL` sale de `app/build.gradle.kts` (debug `http://10.0.2.2:8080/`, cambiable con `-PapiUrl=https://.../`). Un interceptor agrega el token.
- `data/repository/*Remoto` implementan los repositorios contra la API; `RepositoryModule` los inyecta. Los `*Impl` con datos de prueba siguen en el código (el chat del alumno aún los usa).
- Las pantallas que escriben (`DocenteCrearGrupo/Bloque/Tarea/CalificarEntrega`) usan `ui/common/Envio`.
- Emulador local: `adb reverse tcp:8080 tcp:8080`. El manifiesto `app/src/debug` permite HTTP solo en debug.

## Pendiente

- Chat, avisos, archivos adjuntos y notificaciones (la app los muestra con datos de prueba o los oculta).
- Pantallas de Admin: siguen leyendo `DatosPruebaAdmin`; ya existe `GET /api/usuarios`.
- Renovación de token: vence a los 7 días y la app manda a iniciar sesión al recibir 401.
- Semestre y carrera del alumno se devuelven como «Sin registrar».
- No probado en el emulador: crear grupo/bloque/tarea, unirse, entregar y calificar desde las pantallas (sí está probado con la prueba automática del servidor y el login de los tres roles en la app).
