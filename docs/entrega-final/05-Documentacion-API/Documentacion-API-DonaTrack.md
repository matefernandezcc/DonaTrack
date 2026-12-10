# Documentación de API — Plataforma DonaTrack

Esta especificación consolida las interfaces expuestas por el ecosistema de microservicios de **DonaTrack** (REST, GraphQL y Eventos Asíncronos AMQP / RabbitMQ), junto con los entornos interactivos desplegados y la colección automatizada de **Bruno**.

---

## 1. Puntos de Acceso e Interfaces Interactivas

| Recurso | URL Pública (Producción OCI) | URL Local (Docker / Maven) |
|---|---|---|
| **Developer Portal & Swagger Hub** | https://dev.donatrack.social | `docs/dev-portal/index.html` |
| **API Gateway REST (Caddy v2)** | https://api.donatrack.social | `http://localhost:8000`..`8004` |
| **GraphQL & GraphiQL Interactivo** | https://graphql.donatrack.social/graphiql | `http://localhost:8000/graphiql` |
| **Swagger — Donaciones** | https://dev.donatrack.social/donaciones/swagger-ui/index.html | `http://localhost:8000/swagger-ui.html` |
| **Swagger — Incentivos** | https://dev.donatrack.social/incentivos/swagger-ui/index.html | `http://localhost:8001/swagger-ui.html` |
| **Swagger — Logística** | https://dev.donatrack.social/logistica/swagger-ui/index.html | `http://localhost:8002/swagger-ui.html` |
| **Swagger — Notificaciones** | https://dev.donatrack.social/notificaciones/swagger-ui/index.html | `http://localhost:8003/swagger-ui.html` |
| **Swagger — Autenticación (Auth)** | https://dev.donatrack.social/auth/swagger-ui/index.html | `http://localhost:8004/swagger-ui.html` |
| **Colección Bruno (CLI / Desktop)** | [`docs/donatrack-api/bruno-collection/`](../../donatrack-api/bruno-collection/) | `npx @usebruno/cli run --env dev` |

---

## 2. Seguridad, Rate Limiting y Esquema de Errores

### 2.1 Autenticación y Autorización
- **JWT Bearer (`Authorization: Bearer <token>`):** Firmado con **HMAC-SHA256 (`HS256`)** por `donatrack-auth`. Incluye los claims `sub`, `rol` (`ADMIN`, `DONANTE`, `BENEFICIARIA`) y `personaId`.
- **Comunicación Interna M2M (`X-Service-Key`):** Validada por `ServiceSecurityFilter` (`donatrack-common`) con política *fail-closed* por defecto (`DONATRACK_SECURITY_ENABLED=true`).
- **RBAC y Anti-IDOR (BOLA):** Las operaciones destructivas o administrativas requieren `ADMIN` o `INTERNAL_SERVICE` (`403 Forbidden`). Los donantes solo acceden a recursos propios vinculados a su `personaId`.

### 2.2 Rate Limiting (Bucket4j + Caffeine)
- **Web SSR (`donatrack-web`):** `60 req/min` por IP (`RateLimitingFilter`).
- **APIs Backend y GraphQL (`donatrack-common`):** `120 req/min` por IP (`ApiRateLimitingFilter`).
- **Auth Sensible (`/auth/login`, `/auth/register`, `/auth/token/exchange`):** `20 req/min` por IP (mitigación anti fuerza bruta).
- **Respuesta al exceder límite:** HTTP `429 Too Many Requests` con cabecera `Retry-After` y JSON estructurado.

### 2.3 Formato Estándar de Respuestas de Error
Todos los microservicios manejan excepciones mediante `GlobalExceptionHandler` (`donatrack-common`) devolviendo:
```json
{
  "timestamp": "2026-12-09T23:00:00Z",
  "status": 400,
  "error": "BAD_REQUEST",
  "message": "Descripción legible del error",
  "path": "/api/donaciones"
}
```

---

## 3. Inventario de APIs REST por Microservicio

### 3.1 `donatrack-auth` (Puerto `:8004` · Gateway `/auth/*`)

| Método | Endpoint | Auth / Rol | Descripción |
|---|---|---|---|
| `POST` | `/auth/login` | Público (20 rpm) | Autenticación con usuario/contraseña (BCrypt); devuelve JWT HS256 y perfil |
| `POST` | `/auth/register` | Público (20 rpm) | Registro de nuevo usuario (`DONANTE` o `BENEFICIARIA`) |
| `POST` | `/auth/token/exchange` | Público (20 rpm) | Intercambio de código temporal SSO (Google/GitHub OAuth2) por Bearer JWT |
| `GET` | `/api/auth/perfil/{id}` | JWT (Propietario / ADMIN) | Consulta perfil de usuario (protección Anti-IDOR) |
| `PUT` | `/api/auth/perfil/{id}` | JWT (Propietario / ADMIN) | Actualiza nombre, descripción, ubicación o vinculación `personaId` |
| `GET` | `/admin/usuarios` | `ADMIN` / `INTERNAL_SERVICE` | Listado completo de usuarios registrados |
| `PUT` | `/admin/usuarios/{id}/rol` | `ADMIN` / `INTERNAL_SERVICE` | Cambio de rol de usuario |
| `POST` | `/admin/usuarios/{id}/reset-password` | `ADMIN` / `INTERNAL_SERVICE` | Restablecimiento administrativo de contraseña |
| `GET` | `/healthcheck` | Público | Verificación básica de salud |

### 3.2 `donatrack-donaciones` (Puerto `:8000` · Gateway `/donaciones/*`)

| Método | Endpoint | Auth / Rol | Descripción |
|---|---|---|---|
| `POST` | `/api/recepciones` | JWT | Registra una `DonacionOriginal` y la segmenta automáticamente por subcategoría |
| `GET` | `/api/donaciones` | JWT (Anti-IDOR) | Lista donaciones con filtros por estado, subcategoría y donante |
| `GET` | `/api/donaciones/{id}` | JWT (Anti-IDOR) | Obtiene detalle e historial de estados de una donación |
| `PUT` | `/api/donaciones/{id}` | `ADMIN` / Propietario | Actualiza atributos de una donación |
| `DELETE` | `/api/donaciones/{id}` | `ADMIN` | Elimina donación |
| `PUT` | `/api/donaciones/{id}/estado` | `ADMIN` / M2M | Transición genérica de estado de la máquina de estados |
| `PUT` | `/api/donaciones/{id}/estado/en_deposito` | `ADMIN` / M2M | Marca donación como `EN_DEPOSITO` |
| `PUT` | `/api/donaciones/{id}/estado/asignar` | `ADMIN` / M2M | Asigna donación a una necesidad y entidad beneficiaria (`ASIGNADA`) |
| `PUT` | `/api/donaciones/{id}/estado/entregada` | `ADMIN` / M2M | Confirma entrega (`ENTREGADA`) y dispara evento a Incentivos/Notificaciones |
| `PUT` | `/api/donaciones/{id}/estado/vencer` | `ADMIN` | Marca donación individual como `VENCIDA` |
| `POST` | `/api/donaciones/auditoria/vencidos` | `ADMIN` | Ejecuta auditoría batch de bienes vencidos en depósito |
| `GET` | `/api/donaciones/{id}/matchmaking` | `ADMIN` | Sugiere entidades beneficiarias (`CompatibilidadSemantica` / `PrioridadASubAtendidos`) |
| `POST` | `/api/donaciones/matchmaking/batch` | `ADMIN` | Ejecuta matchmaking masivo sobre donaciones disponibles |
| `POST` | `/api/donaciones/asignacion-batch` | `ADMIN` | Confirma asignación en lote |
| `POST` | `/api/personas` | JWT / `ADMIN` | Alta de persona humana o jurídica con roles y contacto |
| `GET` / `GET /{id}` / `PUT /{id}` / `DELETE /{id}` | `/api/personas` | JWT / `ADMIN` | CRUD de personas donantes y representantes |
| `POST` | `/api/personas/importar-csv` | `ADMIN` | Importación masiva `multipart/form-data` (+10.000 donantes, deduplicación por email) |
| `POST` / `GET` / `PUT` / `DELETE` | `/api/beneficiarios` | Público (GET) / JWT | Gestión de entidades beneficiarias |
| `POST` / `GET` | `/api/beneficiarios/{id}/necesidades` | JWT | Registro y consulta de necesidades recurrentes y extraordinarias |
| `POST` / `GET` / `PUT /{id}/estado` | `/api/solicitudes-ong` | Público (POST) / `ADMIN` | Postulación de nuevas ONGs y aprobación/rechazo administrativo |

### 3.3 `donatrack-incentivos` (Puerto `:8001` · Gateway `/incentivos/*`)

| Método | Endpoint | Auth / Rol | Descripción |
|---|---|---|---|
| `GET` | `/api/donantes/{id}/metricas` | JWT | Métricas históricas del donante (categoría, total donaciones, ONGs ayudadas) |
| `GET` | `/api/donantes/{id}/misiones` | JWT | Progreso de misiones secuenciales activas y completadas |
| `GET` | `/api/donantes/{id}/insignias` | JWT | Insignias obtenidas por el donante |
| `POST` | `/api/donantes/{id}/actividad` | M2M / `ADMIN` | Registra nueva actividad de donación, recalcula misiones e dispara webhook n8n |
| `GET` | `/api/ranking/top3` | Público / JWT | Podio mensual de los 3 donantes más activos |
| `GET` | `/api/ranking/historial` | JWT / `ADMIN` | Historial de rankings mensuales publicados |
| `POST` | `/api/ranking/publicar` | `ADMIN` | Publica el ranking del mes actual y notifica vía n8n / Discord |

### 3.4 `donatrack-logistica` (Puerto `:8002` · Gateway `/logistica/*`)

| Método | Endpoint | Auth / Rol | Descripción |
|---|---|---|---|
| `POST` / `GET` / `PUT /{patente}` / `DELETE /{patente}` | `/api/camiones` | `ADMIN` / JWT | Gestión de flota de camiones (con reasignación controlada al eliminar) |
| `POST` / `GET` / `DELETE /{legajo}` | `/api/choferes` | `ADMIN` / JWT | Gestión de choferes habilitados |
| `GET` | `/api/planificacion/pendientes` | `ADMIN` / JWT | Lista ítems pendientes de ruteo |
| `POST` | `/api/planificacion/items` | M2M / `ADMIN` | Encola donación para planificación de entregas |
| `POST` | `/api/planificacion/ejecutar` | `ADMIN` | Dispara planificación asíncrona en lotes de hasta 100 donaciones |
| `POST` | `/api/planificacion/callback` | M2M / Callback | Recibe rutas generadas por el optimizador externo |
| `GET` / `GET /{id}` | `/api/rutas` | JWT / Público (tracking) | Consulta rutas de reparto y paradas geolocalizadas (MongoDB $O(1)$) |
| `POST` | `/api/rutas/{id}/iniciar` | `ADMIN` / Chofer | Inicia ruta (`EN_TRASLADO`) y publica `RutaIniciadaEvent` |
| `POST` | `/api/entregas/{idDonacion}/confirmar` | JWT (JSON / Multipart) | Confirma recepción con fotos validadas por magic bytes en Supabase S3 |
| `POST` | `/api/entregas/{idDonacion}/falla` | `ADMIN` / Chofer | Reporta falla de entrega y publica `EntregaNoSatisfactoriaEvent` |

### 3.5 `donatrack-notificaciones` (Puerto `:8003` · Gateway `/notificaciones/*`)

| Método | Endpoint | Auth / Rol | Descripción |
|---|---|---|---|
| `POST` | `/api/mensajes` | M2M / `ADMIN` | Despacha notificación multicanal (`EMAIL`, `SMS`, `WHATSAPP`, `DISCORD`) vía Strategy + n8n |
| `GET` | `/api/mensajes` | JWT | Consulta historial de notificaciones por destinatario |

---

## 4. API GraphQL (`donatrack-donaciones`)

- **Endpoint:** `POST https://graphql.donatrack.social/graphql` (local: `http://localhost:8000/graphql`)
- **Consola interactiva:** `https://graphql.donatrack.social/graphiql`
- **Esquema fuente:** [`donaciones.graphqls`](../../../donatrack-donaciones/src/main/resources/graphql/donaciones.graphqls)
- **Protecciones aplicadas:**
  - Anti-IDOR en `DonacionGraphQLController`: un usuario `DONANTE` únicamente consulta donaciones de su propio `personaId`; solicitar otro donante retorna `FORBIDDEN` vía `GraphQLExceptionResolver`.
  - Prevención de problema **N+1** mediante `@BatchSize` en las relaciones de bienes/subcategorías.
  - Paginación acotada (`pagina`, `tamanio`).

### Ejemplo de Consulta GraphQL

```graphql
query ConsultarDonacionesYEstadisticas($idDonante: ID!) {
  donaciones(estado: ENTREGADA, idDonante: $idDonante, pagina: 0, tamanio: 10) {
    totalElementos
    totalPaginas
    paginaActual
    contenido {
      id
      descripcion
      estado
      fechaCreacion
      items {
        id
        nombre
        cantidad
        categoria
      }
    }
  }
  estadisticasDonante(idDonante: $idDonante) {
    idDonante
    totalDonaciones
    donacionesEntregadas
  }
}
```

---

## 5. Contratos de Mensajería Asíncrona (RabbitMQ / CloudAMQP)

Configuración transversal en [`RabbitMQCommonConfig.java`](../../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/config/RabbitMQCommonConfig.java) con serialización `Jackson2JsonMessageConverter` y **Observation Tracing habilitado** (`setObservationEnabled(true)`) para propagar `traceId`/`spanId` hasta Zipkin.

| Topic Exchange | Routing Key | Productor | Consumidor(es) | Cola | Evento DTO (`donatrack-common`) |
|---|---|---|---|---|---|
| `logistica.exchange` | `ruta.iniciada` | `donatrack-logistica` | `donatrack-donaciones` | `ruta_iniciada_queue` | `RutaIniciadaEvent` |
| `logistica.exchange` | `entrega.realizada` | `donatrack-logistica` | `donatrack-donaciones` | `entrega_realizada_queue` | `EntregaRealizadaEvent` |
| `logistica.exchange` | `entrega.fallida` | `donatrack-logistica` | `donatrack-donaciones` | `entrega_fallida_queue` | `EntregaNoSatisfactoriaEvent` |
| `donaciones.exchange` | `donacion.replanificada` | `donatrack-donaciones` | `donatrack-logistica` | `donacion_replanificada_queue` | `DonacionReplanificadaEvent` |
| `donaciones.exchange` | `notificacion.inicio_ruta` | `donatrack-donaciones` | `donatrack-notificaciones` | `notif_ruta_iniciada_queue` | `NotificacionInicioRutaEvent` |
| `donaciones.exchange` | `notificacion.entrega_exitosa` | `donatrack-donaciones` | `donatrack-notificaciones` | `notif_entrega_exitosa_queue` | `NotificacionEntregaExitosaEvent` |
| `donaciones.exchange` | `notificacion.entrega_fallida` | `donatrack-donaciones` | `donatrack-notificaciones` | `notif_entrega_fallida_queue` | `NotificacionEntregaFallidaEvent` |
| `donaciones.exchange` | `notificacion.general` | `donatrack-donaciones` | `donatrack-notificaciones` | Cola de notificaciones generales | Solicitud de notificación |
| `incentivos.exchange` | `insignia.nueva` | `donatrack-incentivos` | `donatrack-notificaciones` | `nueva_insignia_queue` (durable) | Evento de insignia obtenida |

---

# Referencias

- [`donatrack-donaciones/src/main/resources/graphql/donaciones.graphqls`](../../../donatrack-donaciones/src/main/resources/graphql/donaciones.graphqls)
- [`donatrack-common/src/main/java/com/donatrack/common/infrastructure/config/RabbitMQCommonConfig.java`](../../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/config/RabbitMQCommonConfig.java)
- [`docs/donatrack-api/README.md`](../../donatrack-api/README.md)
- [`docs/dev-portal/index.html`](../../dev-portal/index.html)
- [`SERVICIOS.md`](../../../SERVICIOS.md)
