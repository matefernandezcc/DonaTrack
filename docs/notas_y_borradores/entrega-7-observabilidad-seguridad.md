# DonaTrack — Entrega 7: Observabilidad Distribuida, Resiliencia, Seguridad y GraphQL

## 1. Visión General y Objetivos Arquitectónicos

La Entrega 7 de DonaTrack consolida la madurez operativa y de seguridad del ecosistema distribuido, desplegado en **Oracle Cloud Infrastructure (OCI ARM64)** con Docker Compose detrás de **Caddy 2**. Incorpora observabilidad integral (métricas, trazas distribuidas, logs estructurados y alertas RNF/Alarma Silenciosa), monitoreo proactivo con auto-recuperación ante fallos, protección perimetral (WAF + headers OWASP + Rate Limiting en borde web y microservicios) y una interfaz **GraphQL** con filtros dinámicos y proyección selectiva de campos en `donatrack-donaciones`.

```text
+-----------------------------------------------------------------------------------------+
|                                 DONATRACK STACK (OCI ARM64)                             |
+-----------------------------------------------------------------------------------------+
|  [ Navegador / API / GraphiQL ] --> [ Caddy 2 :80/:443 (Auto-HTTPS + WAF + Gateway) ]   |
+---------------------------------------------------+-------------------------------------+
                                                    |
             +--------------------------------------+--------------------------------+
             | HTTPS -> donatrack.social            | HTTPS -> api. / graphql.       |
             v                                      v                                |
 [ donatrack-web :8080 ]             +--------------+---------------+                |
   Thymeleaf SSR + CSRF + CSP        |                              |                |
   RateLimitingFilter (Bucket4j)     |                              |                |
   Brave Root Span + MDC             |                              |                |
             |                       |                              |                |
             | HTTP REST + JWT + X-Service-Key                      |                |
             v                       v                              v                |
+----------------+  +---------------------+  +---------------+  +----------------+   |
| donatrack-auth |  | donatrack-donaciones|  | donatrack-    |  | donatrack-     |   |
|    (:8004)     |  | (:8000 + /graphql)  |  | logistica     |  | incentivos     |   |
+----------------+  +---------------------+  |   (:8002)     |  |   (:8001)      |   |
        \                     |              +---------------+  +----------------+   |
         \                    |                      |                   |           |
          \     [ donatrack-common: ApiRateLimitingFilter + ServiceSecurityFilter ]  |
           \                  |                      |                   |           |
            +-----------------+----------------------+-------------------+           |
                                                     |                               |
                             RabbitMQ / CloudAMQP (ObservationEnabled=true)          |
                                                     |                               |
+--------------------+--------------------+----------+----------+--------------------+
| Prometheus :9090   | Grafana :3000      | Loki :3100          | Zipkin :9411       |
| Scrape 5s + alerts | 4 Golden Signals + | Promtail stdout JSON| Distributed Traces |
|                    | Alarma Silenciosa  | (UTC + traceId)     | Autoheal Supervisor|
+--------------------+--------------------+---------------------+--------------------+
```

---

## 2. Remediación P0 de Seguridad y Defensa en Profundidad

### 2.1 Aislamiento de Endpoints Mock SSO
El endpoint `/api/auth/sso/codigo` y las rutas simuladas de OAuth2 fueron extraídos a `MockSsoController.java`, anotado exclusivamente con `@Profile({"local", "test", "dev"})`. En perfil `prod`, el bean no se registra en el `ApplicationContext` de Spring y cualquier intento de acceso devuelve HTTP 404.

### 2.2 Hardening de Entropía (`CredencialesEntropiaValidator`)
Desacoplado en `donatrack-common` y registrado vía `AutoConfiguration.imports` para ejecutarse en todos los microservicios backend (incluido `donatrack-auth`):
- **Validación M2M:** En perfil `prod`, `INTERNAL_API_KEY` no puede coincidir con el valor por defecto (`donatrack-internal-key-change-in-prod`) ni tener menos de 32 caracteres.
- **Validación JWT:** En perfil `prod`, `JWT_SECRET` debe tener longitud ≥ 32 caracteres y diferir de la clave de desarrollo.
- Ante incumplimiento, el servicio aborta el arranque (*fail-closed*) con `IllegalStateException`.

### 2.3 Mitigación Criptográfica, RBAC y Anti-IDOR (BOLA)
- **Firma HS256 y expiración en `JwtClaimsExtractor`:** `esAdminOInternalService(request, internalApiKey, jwtSecret)` verifica criptográficamente la firma HMAC-SHA256 y `exp` antes de conceder privilegios `ADMIN` o `INTERNAL_SERVICE`.
- **RBAC por operación en `ServiceSecurityFilter`:** Las escrituras críticas (`DELETE`, `/admin/**`, flota/planificación en Logística, importación CSV, matchmaking, auditoría de vencidos y cambios de estado críticos) exigen rol `ADMIN` o `X-Service-Key` válido, retornando HTTP 403 para usuarios sin privilegios.
- **Control de titularidad (Anti-IDOR):** En `DonacionController`, `AuthController` y `DonacionGraphQLController`, los donantes no administradores solo acceden a recursos vinculados a su propio `userId` / `personaId`.
- **Validación de Magic Bytes en remitos S3:** `SupabaseS3StorageAdapter` inspecciona magic bytes binarios para admitir únicamente JPEG, PNG y WEBP (máx. 5 MB), ignorando nombres o extensiones provistas por el cliente.
- **Protección CSRF y CSP en `donatrack-web`:** `WebSecurityConfig` activa `CookieCsrfTokenRepository.withHttpOnlyFalse()`, CSP explícita, HSTS, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff` y `Referrer-Policy`.

> [!TIP]
> **Trade-off arquitectónico (Validación programática con `JwtClaimsExtractor` vs `@PreAuthorize` con SpEL):** Se eligió validación explícita en controladores y `ServiceSecurityFilter` para evitar dependencia de SpEL/reflexión sobre repositorios hexagonales puros y facilitar pruebas unitarias deterministas sin levantar todo el contexto de Spring Security.

---

## 3. Observabilidad Integral: Métricas, Alertas, Trazas y Logs

### 3.1 Métricas con Micrometer, Prometheus y Grafana
En el `pom.xml` padre se incorporó `micrometer-registry-prometheus`, habilitando `/actuator/prometheus` con histogramas HTTP en los **6 servicios**:

```properties
management.endpoints.web.exposure.include=health,info,prometheus,metrics
management.endpoint.prometheus.access=unrestricted
management.endpoint.health.show-details=when-authorized
management.metrics.tags.application=${spring.application.name}
management.metrics.distribution.percentiles-histogram.http.server.requests=true
```

- **Prometheus (`prom/prometheus:v3.3.0`, `:9090`):** Recolecta métricas cada 5 segundos (`monitoring/prometheus/prometheus.yml`) de `donaciones:8000`, `incentivos:8001`, `logistica:8002`, `notificaciones:8003`, `auth:8004` y `web:8080`, y evalúa reglas en `monitoring/prometheus/alerts.yml`.
- **Grafana (`grafana/grafana:12.0.0`, `:3000` / `https://grafana.donatrack.social`):** Auto-aprovisiona los 3 datasources (`Prometheus`, `Loki`, `Zipkin`) y el tablero `donatrack-overview.json` orientado a los **4 Golden Signals**:
  1. **Tráfico:** Throughput por microservicio (RPS).
  2. **Errores:** Códigos `4xx`/`5xx` y tasa de `5xx` frente al umbral RNF `< 5%`.
  3. **Latencia:** Percentil `p95` global y por servicio frente al umbral RNF `< 1.5s`.
  4. **Saturación:** Heap JVM `%` (umbral `85%`), CPU del proceso, hilos activos y conexiones HikariCP.
- **Alertas RNF y Alarma Silenciosa (`monitoring/prometheus/alerts.yml` y `monitoring/grafana/provisioning/alerting/alert-rules.yml`):**
  - `SilentAlarmServiceDown` / `dt-silent-alarm-service-down` (`up == 0` y `noDataState: Alerting` durante 30s): detecta caídas o pérdida total de telemetría.
  - `SilentAlarmTelemetryAbsent`: ausencia global de series del job `donatrack-services` (> 1m).
  - `HighHttp5xxErrorRate`: errores `5xx` > 5% (1m).
  - `HighHttpLatencyP95`: latencia `p95` > 1.5s (1m).
  - `HighJvmHeapSaturation`: uso de Heap JVM > 85% (2m).
  - `RateLimitingBurstDetected`: más de 10 bloqueos HTTP `429` en 1 minuto.

### 3.2 Trazabilidad Distribuida con Brave y Zipkin
Se configuró `micrometer-tracing-bridge-brave` + `zipkin-reporter-brave` en el `pom.xml` padre reportando a `openzipkin/zipkin:3.4` (`:9411`):
- **Propagación HTTP:** `donatrack-web` actúa como Span raíz y propaga el contexto de traza vía `RestClient.Builder` auto-configurado hacia todos los microservicios.
- **Propagación AMQP (RabbitMQ):** En `RabbitMQCommonConfig.java`, tanto `RabbitTemplate` como `SimpleRabbitListenerContainerFactory` activan `setObservationEnabled(true)`, propagando `traceId` y `spanId` a través de eventos asíncronos.
- **Perfil de tests:** Todos los `application-test.properties` fijan `management.tracing.sampling.probability=0.0` para evitar intentos de envío a Zipkin durante la suite de pruebas.

> [!NOTE]
> **Trade-off arquitectónico (Brave vs OpenTelemetry SDK):** Se seleccionó Brave por su integración nativa con Spring Boot 3.5 / Micrometer Tracing, menor huella de RAM por contenedor en la VM OCI ARM64 (~15 MB vs ~60 MB) y compatibilidad directa con Zipkin v2 sin agente Java externo.

### 3.3 Logs Estructurados JSON (UTC), Correlación MDC, Promtail y Loki
Tanto `donatrack-common/src/main/resources/logback-spring.xml` como `donatrack-web/src/main/resources/logback-spring.xml` implementan logging dual por perfil:
- **Perfiles `local`, `test`, `default`:** Consola legible con timestamp UTC, servicio, instancia, versión y campos MDC (`traceId`, `spanId`, `req`, `user`, `session`).
- **Perfiles `prod`, `docker`:** JSON estructurado en UTC mediante `LogstashEncoder` (`logstash-logback-encoder:8.0`).
- **Correlación transversal:** `ObservabilityMdcFilter` (`donatrack-common`) y `WebObservabilityMdcFilter` (`donatrack-web`) inyectan `requestId`, `user` y `sessionId` en MDC y devuelven las cabeceras HTTP `X-Request-Id` y `X-Trace-Id` en cada respuesta.
- **Centralización y salto a trazas:** `Promtail` (`grafana/promtail:2.9.8`) recolecta los logs de todos los contenedores Docker vía `/var/run/docker.sock` y los envía a `Loki` (`grafana/loki:2.9.8`, `:3100`). El datasource `Loki` en Grafana declara `derivedFields` sobre `traceId` para abrir la traza correspondiente en `Zipkin` con un clic.

---

## 4. Monitoreo Proactivo y Auto-Recuperación (Autoheal)

### 4.1 Healthchecks Nativos Compatibles con Alpine Linux
Al utilizar imágenes livianas `eclipse-temurin:21-jre-alpine`, los healthchecks en `compose.yaml` utilizan `wget` nativo de BusyBox sobre `/actuator/health` en los **6 microservicios** (`donaciones`, `incentivos`, `logistica`, `notificaciones`, `auth` y `web`):

```yaml
healthcheck:
  test: ["CMD-SHELL", "wget --no-verbose --tries=1 --spider http://localhost:8000/actuator/health || exit 1"]
  interval: 30s
  timeout: 10s
  retries: 3
  start_period: 60s
```

### 4.2 Políticas de Autorestart (`willfarrell/autoheal`)
Todos los contenedores de aplicación llevan `restart: always` y la etiqueta `labels: ["autoheal=true"]`. El servicio supervisor `autoheal_donatrack` (`willfarrell/autoheal:latest`) monitorea `/var/run/docker.sock` cada 10 segundos (`AUTOHEAL_INTERVAL=10`, `AUTOHEAL_START_PERIOD=60`) y reinicia automáticamente cualquier microservicio cuyo healthcheck pase a estado `unhealthy` (por deadlock, OOM parcial o caída de conexión), complementando la detección en Grafana mediante la Alarma Silenciosa.

---

## 5. Control de Tráfico (Rate Limiting) y Seguridad Perimetral (WAF)

### 5.1 Rate Limiting en Dos Capas (Bucket4j 8.10.1 + Caffeine)
Para proteger tanto el portal web como las APIs REST, Auth y GraphQL expuestas directamente detrás de Caddy, se implementó limitación de tasa mediante el algoritmo **Token Bucket** con caché **Caffeine** acotada (`expireAfterAccess=10m`, `maximumSize=10_000` para prevenir memory leaks ante IP spoofing):

1. **Capa Web SSR — `RateLimitingFilter` (`donatrack-web`):**
   - Protege `https://donatrack.social` con una cuota configurable (`RATE_LIMIT_RPM`, por defecto **60 rpm** por IP cliente resuelta desde `X-Forwarded-For` / `getRemoteAddr()`).
   - Excluye recursos estáticos (`/css/**`, `/js/**`, `/assets/**`, `/slds-icons/**`, `/img/**`, `/remitos/**`, `/fotos/**`) y `/actuator/**`.
2. **Capa API / Auth / GraphQL — `ApiRateLimitingFilter` (`donatrack-common`):**
   - Auto-registrado vía `ServiceSecurityAutoConfiguration` en los **5 microservicios backend** (`donaciones`, `incentivos`, `logistica`, `notificaciones` y `auth`), protegiendo `api.donatrack.social` y `graphql.donatrack.social`.
   - **Cuota general API/GraphQL:** `API_RATE_LIMIT_RPM` (por defecto **120 rpm** por IP).
   - **Cuota estricta anti fuerza bruta en Auth:** `API_AUTH_RATE_LIMIT_RPM` (por defecto **20 rpm** por IP en `/auth/login`, `/auth/register`, `/auth/token/exchange` y `/api/auth/sso/**`).
   - **Exención M2M:** Exime tráfico interno autenticado con cabecera `X-Service-Key` válida (validada en tiempo constante con `MessageDigest.isEqual`) para no doble-limitar las llamadas originadas desde `donatrack-web`, además de `OPTIONS`, `/actuator/**`, `/swagger-ui/**`, `/v3/api-docs/**` y `/graphiql**`.

En ambas capas, al agotarse los tokens se devuelve **HTTP 429 Too Many Requests** con cabecera RFC 6585 `Retry-After`, `X-Rate-Limit-Remaining: 0` y payload JSON estructurado (`error: "RATE_LIMIT_EXCEEDED"`), alimentando directamente la alerta `RateLimitingBurstDetected` en Prometheus y Grafana.

> [!TIP]
> **Trade-off arquitectónico (Bucket4j + Caffeine in-memory vs Redis):** Con una instancia por microservicio en el despliegue actual de Docker Compose en OCI, Bucket4j + Caffeine provee latencia sub-milisegundo sin agregar otro servicio de estado en memoria (Redis). Si el sistema escalara horizontalmente a múltiples réplicas por servicio, Bucket4j permite migrar el backend de estado a Redis/Hazelcast sin cambiar la interfaz del filtro.

### 5.2 WAF Perimetral y Cabeceras OWASP en Caddy 2 (`Caddyfile`)
El snippet `(waf_and_headers)` de `Caddyfile` aplica en el borde HTTPS:
- Cabeceras de seguridad: `Strict-Transport-Security` (1 año + `includeSubDomains; preload`), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy` y remoción de `-Server`.
- Reglas WAF de bloqueo inmediato con **HTTP 403 Forbidden** ante intentos de *path traversal* (`../`), acceso a archivos sensibles (`/.env`, `/.git`, `/.htaccess`, `wp-admin`, `phpinfo`) y patrones de SQLi/XSS en query strings (`UNION SELECT`, `<script`, `javascript:`, `DROP TABLE`).

---

## 6. Interfaz Web Service GraphQL en `donatrack-donaciones`

### 6.1 Motivación y Trade-Offs (GraphQL vs gRPC vs REST)
Se seleccionó la **Opción 2 (GraphQL en `donatrack-donaciones`)** del enunciado de Entrega 7:
- **GraphQL vs gRPC:** El dominio de Donaciones requiere consultas flexibles con filtros combinados (estado, donante, categoría, paginación) y selección granular de campos (por ejemplo, listar resúmenes sin traer ítems o traer el árbol completo junto a estadísticas en una sola petición). gRPC brilla en streaming binario de alta frecuencia servicio-a-servicio, pero implica contratos `.proto`, generación de stubs y adaptadores adicionales para consumo web/exploración interactiva.
- **GraphQL vs REST:** Permite consultar en una sola llamada `POST /graphql` tanto el listado paginado filtrado como las métricas agregadas del donante, evitando *over-fetching* y *under-fetching* sin alterar los endpoints REST existentes.

### 6.2 Esquema GraphQL (`donaciones.graphqls`)
Definido en `donatrack-donaciones/src/main/resources/graphql/donaciones.graphqls`:

```graphql
type Query {
    donaciones(
        estado: EstadoDonacion
        idDonante: ID
        categoriaId: ID
        pagina: Int = 0
        tamanio: Int = 10
    ): DonacionPage!
    donacion(id: ID!): Donacion
    estadisticasDonante(idDonante: ID!): EstadisticasDonante!
}

type DonacionPage {
    contenido: [Donacion!]!
    totalElementos: Int!
    totalPaginas: Int!
    paginaActual: Int!
}

type Donacion {
    id: ID!
    descripcion: String
    estado: EstadoDonacion!
    fechaCreacion: String!
    items: [ItemDonacion!]!
}

type ItemDonacion {
    id: ID!
    nombre: String!
    cantidad: Int!
    categoria: String
}

type EstadisticasDonante {
    idDonante: ID!
    totalDonaciones: Int!
    donacionesEntregadas: Int!
}
```

### 6.3 Optimización JPA sin Antipatrón N+1 ni Paginación en Memoria
Para evitar la advertencia de Hibernate `HHH000104: firstResult/maxResults specified with collection fetch; applying in memory!`:
- `DonacionJpaRepository.buscarConFiltrosPaginados(...)` ejecuta la paginación (`LIMIT` / `OFFSET`) directamente en PostgreSQL sin `JOIN FETCH` sobre colecciones.
- En `DonacionEntity`, la colección `@OneToMany` `bienes` está anotada con `@BatchSize(size = 30)`, agrupando la carga de ítems en lotes `WHERE donacion_id IN (...)` y evitando el problema $N+1$.

### 6.4 Seguridad, Anti-IDOR, Manejo Semántico de Errores y GraphiQL
- **Autenticación y Rate Limiting:** `/graphql` pasa por `ApiRateLimitingFilter` y `ServiceSecurityFilter` (exige `Authorization: Bearer <JWT>` o `X-Service-Key`).
- **Anti-IDOR en los 3 resolvers (`DonacionGraphQLController`):**
  - `donaciones(...)`: para usuarios no administradores, fuerza el filtro al `personaId` del token (`JwtClaimsExtractor.extraerPersonaId`, con fallback a `userId`), impidiendo listar donaciones de terceros.
  - `donacion(id)`: valida coincidencia entre el titular de la donación y el `userId`/`personaId` autenticado; rechaza accesos ajenos con `AccessDeniedException`.
  - `estadisticasDonante(idDonante)`: valida titularidad y resuelve `personaId` si el donante envía su `userId`, rechazando consultas ajenas con `AccessDeniedException`.
- **Errores semánticos (`GraphQLExceptionResolver`):** Mapea `AccessDeniedException` → `ErrorType.FORBIDDEN` e `IllegalArgumentException` → `ErrorType.BAD_REQUEST`, en lugar de exponer `INTERNAL_ERROR` genéricos.
- **Paginación defensiva:** `tamanio` acotado a `Math.min(Math.max(tamanio, 1), 50)` y `pagina` a `>= 0`.
- **Exposición interactiva:** GraphiQL se habilita de forma parametrizable (`GRAPHIQL_ENABLED`, por defecto `true` para demostración académica) detrás de Caddy en `https://graphql.donatrack.social/graphiql`, manteniendo protegido el endpoint de ejecución `POST /graphql`.

---

## 7. Verificación y Resultados de Pruebas

Las pruebas de los módulos modificados y críticos de Entrega 7 fueron ejecutadas con Maven (`mvnw.cmd test`) con **0 fallos**:

| Módulo | Cobertura principal de Entrega 7 | Resultado verificado |
|---|---|---|
| `donatrack-common` | `ApiRateLimitingFilterTest` (7), `CredencialesEntropiaValidatorTest` (5), `JwtClaimsExtractorTest` (12), `ServiceSecurityFilterTest` (38) | **62 / 62 exitosos** |
| `donatrack-donaciones` | Dominio, JPA, `DonacionControllerSecurityTest`, `DonacionGraphQLControllerTest` (16 tests con `@GraphQlTest`, Anti-IDOR con `personaId` y `GraphQLExceptionResolver`) | **106 / 106 exitosos** |
| `donatrack-auth` | `AuthSecurityIntegrationTest` en perfil `prod`, `MockSsoControllerTest`, `AuthDataSeederTest`, `JwtServiceTest`, `SecurityConfigTest` | **28 / 28 exitosos** |

---

# Referencias

- [Spring Boot Actuator — Metrics](https://docs.spring.io/spring-boot/reference/actuator/metrics.html)
- [Micrometer Tracing Reference](https://docs.micrometer.io/tracing/reference/index.html)
- [Spring for GraphQL Reference](https://docs.spring.io/spring-graphql/reference/index.html)
- [Bucket4j Official Documentation](https://bucket4j.com/)
- [Docker Autoheal Repository](https://github.com/willfarrell/docker-autoheal)
- [Prometheus Alerting Rules](https://prometheus.io/docs/prometheus/latest/configuration/alerting_rules/)
- Código fuente y configuración del proyecto:
  - [compose.yaml](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/compose.yaml)
  - [Caddyfile](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/Caddyfile)
  - [prometheus.yml](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/monitoring/prometheus/prometheus.yml) y [alerts.yml](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/monitoring/prometheus/alerts.yml)
  - [donatrack-overview.json](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/monitoring/grafana/provisioning/dashboards/donatrack-overview.json) y [alert-rules.yml](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/monitoring/grafana/provisioning/alerting/alert-rules.yml)
  - [ApiRateLimitingFilter.java](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-common/src/main/java/com/donatrack/common/infrastructure/security/ApiRateLimitingFilter.java) y [RateLimitingFilter.java](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-web/src/main/java/com/donatrack/web/security/RateLimitingFilter.java)
  - [ServiceSecurityFilter.java](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-common/src/main/java/com/donatrack/common/infrastructure/security/ServiceSecurityFilter.java) y [CredencialesEntropiaValidator.java](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-common/src/main/java/com/donatrack/common/infrastructure/security/CredencialesEntropiaValidator.java)
  - [DonacionGraphQLController.java](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/in/graphql/DonacionGraphQLController.java), [GraphQLExceptionResolver.java](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/in/graphql/GraphQLExceptionResolver.java) y [donaciones.graphqls](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/donatrack-donaciones/src/main/resources/graphql/donaciones.graphqls)
  - [DonaTrack-Diagrama-Componentes-y-Despliegue.puml](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue.puml) y [DonaTrack-Diagrama-Componentes-y-Despliegue-Entrega7-propuesta.puml](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue-Entrega7-propuesta.puml)
