# Casos de Prueba y Evidencia de Verificación — DonaTrack

Este documento detalla la estrategia de aseguramiento de calidad, la matriz formal de casos de prueba y los resultados reales de ejecución de la suite automatizada de **DonaTrack** (`./mvnw.cmd test`).

---

## 1. Resumen Ejecutivo de Ejecución Automatizada

- **Comando ejecutado:** `./mvnw.cmd test` (Java 21 · Maven Multi-Módulo · JUnit 5 · Mockito · Spring Boot Test · `@GraphQlTest` · H2)
- **Resultado global:** `BUILD SUCCESS` — **464 pruebas ejecutadas, 0 fallos, 0 errores, 0 omitidas (100% en verde)**.

| Módulo Maven | Suites de Test | Casos Ejecutados | Fallos | Errores | Cobertura Principal |
|---|---:|---:|---:|---:|---|
| `donatrack-common` | 4 | **62** | 0 | 0 | `ServiceSecurityFilter`, `JwtClaimsExtractor`, `ApiRateLimitingFilter`, `CredencialesEntropiaValidator` |
| `donatrack-donaciones` | 23 | **106** | 0 | 0 | Dominio, Segmentación, CSV +10k, Matchmaking, Eventos Logísticos, Seguridad Anti-IDOR, **GraphQL (16)**, JPA/H2 |
| `donatrack-logistica` | 8 | **34** | 0 | 0 | Flota, Planificación y Callback, Inicio Ruta, Entregas, MongoDB Persistence, Magic Bytes S3 |
| `donatrack-incentivos` | 10 | **48** | 0 | 0 | Métricas, Misiones Secuenciales, Insignias, Categorías, Ranking Mensual, JPA/H2 |
| `donatrack-notificaciones` | 5 | **9** | 0 | 0 | Factory, Estrategias de envío, Discord Adapter, Consultas multi-destinatario, JPA/H2 |
| `donatrack-auth` | 7 | **29** | 0 | 0 | Login, Registro, JWT HS256, OAuth2 SSO Exchange + Limpieza `@Scheduled`, Seguridad P0 `prod`, Seeder |
| `donatrack-web` | 8 | **176** | 0 | 0 | Portales Público/Donante/Beneficiaria/Admin SLDS, CSRF, Rate Limiting, MDC, Entropía, Remito SVG, Chatbot |
| **TOTAL PLATAFORMA** | **65** | **464** | **0** | **0** | **100% PASS** |

---

## 2. Estrategia y Niveles de Prueba

1. **Pruebas Unitarias de Dominio:** Validan invariantes de negocio en objetos puros sin infraestructura (segmentación, estados de donación, algoritmos de matchmaking, progreso de misiones, reglas de entrega).
2. **Pruebas de Integración de Persistencia:** Verifican mapeos ORM (JPA/Hibernate con H2 para `donaciones`, `incentivos`, `notificaciones`) y ODM (Spring Data MongoDB para `logistica`), además de validación binaria de magic bytes en `SupabaseS3StorageAdapter`.
3. **Pruebas de Contrato API (REST & GraphQL):** Pruebas con `MockMvc` y `@GraphQlTest` sobre controladores, deserialización polimórfica (`HUMANA`/`JURIDICA`), paginación y resolución semántica de errores.
4. **Pruebas de Seguridad y Resiliencia (OWASP / Entrega 7):** Pruebas dedicadas a CSRF, RBAC, Anti-IDOR (BOLA), aislamiento de Mock SSO en perfil `prod`, validación *fail-closed* de entropía (`JWT_SECRET` / `INTERNAL_API_KEY`) y Rate Limiting Bucket4j (`429 Too Many Requests`).
5. **Pruebas End-to-End y de Colección API:** Guía reproducible en [`DEMO-PASO-A-PASO.md`](DEMO-PASO-A-PASO.md) y colección automatizable **Bruno** (`docs/donatrack-api/bruno-collection/`) con entornos `dev` y `prod`.

---

## 3. Matriz Formal de Casos de Prueba

### 3.1 Módulo Donaciones & Matchmaking (`donatrack-donaciones`)

| ID | Requerimiento / Escenario | Precondiciones | Entrada / Pasos | Resultado Esperado | Suite Automatizada | Estado |
|---|---|---|---|---|---|---|
| **TC-001** | Alta de donación original y segmentación automática | Donante y subcategorías existentes | Enviar `DonacionOriginal` con bienes de múltiples subcategorías (`POST /api/recepciones`) | Se crean donaciones segmentadas en estado `EN_DEPOSITO` agrupadas por subcategoría | `SegmentadorTest` (6), `RecepcionDonacionesServiceTest` (5) | ✅ PASS |
| **TC-002** | Validación de personas humanas y jurídicas | Reglas de DNI/CUIT/email | Crear `PersonaHumana` y `PersonaJuridica` con datos válidos e inválidos | Acepta formatos válidos, deserializa polimórficamente y rechaza documentos inválidos | `PersonaValidatorTest` (4), `PersonaDtoDeserializationTest` (1) | ✅ PASS |
| **TC-003** | Importación masiva CSV de donantes (+10.000 filas) | Archivo CSV válido con duplicados por email | Ejecutar `ImportadorCSV` (`POST /api/personas/importar-csv`) | Procesa lote completo, deduplica/actualiza donantes repetidos sin fallos de memoria | `ImportadorCSVTest` (4), `AdminControllerTest` (3) | ✅ PASS |
| **TC-004** | Gestión de necesidades recurrentes y extraordinarias | Entidad beneficiaria registrada | Registrar necesidad extraordinaria y necesidad recurrente; asignar donaciones parciales | Acumula cantidades, cierra/renueva `PeriodoNecesidad` (`ABIERTA` → `SATISFECHA`) | `NecesidadExtraordinariaTest` (6), `NecesidadRecurrenteTest` (4), `PeriodoNecesidadTest` (5) | ✅ PASS |
| **TC-005** | Máquina de estados de la donación | Donación creada | Transicionar `EN_DEPOSITO` → `ASIGNADA` → `LISTA_PARA_ENTREGAR` → `EN_TRASLADO` → `ENTREGADA` / `VENCIDA` | Registra `HistorialEstado` en cada paso y bloquea transiciones inválidas | `DonacionTest` (7) | ✅ PASS |
| **TC-006** | Matchmaking: Compatibilidad Semántica y Prioridad a Sub-atendidos | Donaciones `EN_DEPOSITO` y necesidades abiertas | Ejecutar `MatchmakerService` con ambas estrategias | Ordena candidatos por afinidad de categoría/subcategoría y prioriza beneficiarios menos asistidos | `CompatibilidadSemanticaTest` (5), `PrioridadASubAtendidosTest` (4), `MatchmakerServiceTest` (4), `AsignadorDonacionesTest` (2) | ✅ PASS |
| **TC-007** | Eventos logísticos recibidos en Donaciones | Donación asignada en ruta | Procesar eventos `RutaIniciada`, `EntregaRealizada` y `EntregaFallida` | Actualiza estado (`EN_TRASLADO` / `ENTREGADA` / replanificación) y dispara notificaciones | `ProcesarInicioRutaUseCaseTest` (6), `ConfirmarRecepcionYNotificarUseCaseTest` (4), `ReplanificarEntregaUseCaseTest` (5), `GestorEventosLogisticaTest` (5) | ✅ PASS |
| **TC-008** | Persistencia JPA con herencia `JOINED` y `SINGLE_TABLE` | Contexto H2 JPA | Persistir y consultar `Persona`/`Roles` y `Necesidades` | Recupera subclases correctamente sin pérdida de atributos ni referencias | `JpaPersistenceTest` (2) | ✅ PASS |
| **TC-009** | Consultas GraphQL paginadas, filtros y Anti-IDOR | JWT de `DONANTE` y `ADMIN` | Consultar `donaciones(...)`, `donacion(id)` y `estadisticasDonante(id)` vía `POST /graphql` | Filtra por estado/categoría/donante, pagina correctamente y devuelve error `FORBIDDEN` si un donante intenta consultar otro `idDonante` | `DonacionGraphQLControllerTest` (16) | ✅ PASS |
| **TC-010** | Protección Anti-IDOR en REST Donaciones | JWT de donante A solicitando recurso de donante B | `GET /api/donaciones/{idDeB}` | Retorna `403 Forbidden`; permite acceso a `ADMIN` y al propietario | `DonacionControllerSecurityTest` (4) | ✅ PASS |

### 3.2 Módulo Logística & Almacenamiento S3 (`donatrack-logistica`)

| ID | Requerimiento / Escenario | Precondiciones | Entrada / Pasos | Resultado Esperado | Suite Automatizada | Estado |
|---|---|---|---|---|---|---|
| **TC-011** | ABM de flota de camiones y choferes con reasignación | Camiones y choferes existentes en MongoDB | Consultar flota y eliminar camión/chofer asignado | Reasigna o protege rutas activas sin dejar referencias huérfanas | `LogisticaControllerTest` (8) | ✅ PASS |
| **TC-012** | Planificación de rutas en lotes (<=100) y Callback | Ítems pendientes de planificación | Invocar planificación y luego `POST /api/planificacion/callback` | Agrupa en lotes válidos y crea agregados `RutaDeReparto` con paradas ordenadas | `PlanificacionRutasUseCaseTest` (3), `ProcesarCallbackPlanificacionServiceTest` (3) | ✅ PASS |
| **TC-013** | Inicio de ruta y ciclo de vida de entregas | Ruta pendiente con camión y chofer | Ejecutar `IniciarRutaService` y confirmar recepción / reportar falla | Marca ruta iniciada, entrega `EN_TRASLADO` → `ENTREGADA`/`NO_RECIBIDA` y publica eventos RabbitMQ | `IniciarRutaServiceTest` (3), `RutaDeRepartoTest` (5), `EntregaTest` (6) | ✅ PASS |
| **TC-014** | Persistencia documental MongoDB y conversores UUID | Repositorio MongoDB | Guardar y leer `RutaDeRepartoDocument` con snapshot de camión/chofer y subdocumentos embebidos | Lectura $O(1)$ sin JOINs y serialización correcta de UUID BSON | `LogisticaMongoPersistenceTest` (4) | ✅ PASS |
| **TC-015** | Validación de Magic Bytes en subida de fotos a S3 | Archivo JPEG/PNG válido vs payload falsificado | Subir comprobante vía `SupabaseS3StorageAdapter` | Acepta JPEG/PNG/WEBP válidos (<5 MB) y rechaza archivos con cabecera binaria adulterada | `SupabaseS3StorageAdapterTest` (2) | ✅ PASS |

### 3.3 Módulo Incentivos & Gamificación (`donatrack-incentivos`)

| ID | Requerimiento / Escenario | Precondiciones | Entrada / Pasos | Resultado Esperado | Suite Automatizada | Estado |
|---|---|---|---|---|---|---|
| **TC-016** | Progreso de misiones, racha e insignias | Perfil donante en categoría `COLABORADOR` | Registrar donaciones exitosas y simular inactividad mensual | Avanza misiones secuenciales, otorga insignias, asciende categoría y resetea racha ante inactividad | `PerfilDonanteTest` (10), `MisionTest` (7), `MisionesFactoryTest` (4), `MetricasDonanteTest` (5) | ✅ PASS |
| **TC-017** | Ranking mensual Top 3 e historial | Múltiples perfiles con misiones completadas | Consultar `GET /api/ranking/top3`, `GET /api/ranking/historial` y `POST /api/ranking/publicar` | Calcula puntajes correctamente, ordena podio y persiste snapshot histórico | `RankingMisionesStrategyTest` (4), `RankingMensualServiceTest` (3), `IncentivoControllerTest` (11) | ✅ PASS |
| **TC-018** | Resolución de email real y persistencia JPA Incentivos | Actividad recibida desde Donaciones | Ejecutar `RegistrarActividadDonacionUseCase` | Resuelve email real del donante y persiste métricas/progreso en schema `incentivos` | `RegistrarActividadDonacionUseCaseTest` (2), `IncentivosJpaPersistenceTest` (2) | ✅ PASS |

### 3.4 Módulo Notificaciones (`donatrack-notificaciones`)

| ID | Requerimiento / Escenario | Precondiciones | Entrada / Pasos | Resultado Esperado | Suite Automatizada | Estado |
|---|---|---|---|---|---|---|
| **TC-019** | Creación y despacho multicanal (Email/SMS/WA/Discord) | Evento de dominio válido | Crear notificación con `NotificacionFactory` y despachar vía `AdaptadorDiscord` / `NotificadorService` | Genera mensaje acorde al evento, marca completada y consulta por múltiples destinatarios | `NotificacionFactoryTest` (3), `NotificacionTest` (3), `AdaptadorDiscordTest` (1), `NotificacionControllerTest` (1), `NotificacionesJpaPersistenceTest` (1) | ✅ PASS |

### 3.5 Módulo Autenticación, Seguridad Transversal y Rate Limiting (`donatrack-auth` + `donatrack-common`)

| ID | Requerimiento / Escenario | Precondiciones | Entrada / Pasos | Resultado Esperado | Suite Automatizada | Estado |
|---|---|---|---|---|---|---|
| **TC-020** | Login, registro, JWT HS256 y limpieza `@Scheduled` de códigos SSO | Usuario registrado en `auth.usuarios` | Ejecutar login, registro, intercambio de código SSO y barrido de códigos expirados | Emite JWT firmado con rol y `personaId`; invalida códigos vencidos en memoria | `AuthControllerTest` (4), `AuthServiceTest` (4), `JwtServiceTest` (2) | ✅ PASS |
| **TC-021** | Hardening P0 en perfil `prod` (aislamiento Mock SSO + protección `/admin/**`) | Perfil `prod` activo | Intentar acceder a `/api/auth/sso/codigo` y `/admin/usuarios` sin rol `ADMIN` | Mock SSO retorna `404` (bean ausente); `/admin/**` rechaza con `401`/`403` | `AuthSecurityIntegrationTest` (8), `MockSsoControllerTest` (3), `SecurityConfigTest` (4), `AuthDataSeederTest` (4) | ✅ PASS |
| **TC-022** | Filtro M2M, RBAC y validación criptográfica JWT (`donatrack-common`) | Requests con/sin Bearer JWT o `X-Service-Key` | Invocar rutas protegidas y administrativas | Fail-closed por defecto; bloquea tokens adulterados/expirados y permite `X-Service-Key` válido | `ServiceSecurityFilterTest` (38), `JwtClaimsExtractorTest` (12) | ✅ PASS |
| **TC-023** | Validación *fail-closed* de entropía en `prod` | Secretos por defecto o `< 32` caracteres en perfil `prod` | Inicializar `CredencialesEntropiaValidator` y `WebCredencialesEntropiaValidator` | Lanza `IllegalStateException` abortando arranque inseguro; en `local` solo emite WARN | `CredencialesEntropiaValidatorTest` (5), `WebObservabilityMdcAndEntropiaTest` (4) | ✅ PASS |
| **TC-024** | Rate Limiting en APIs, GraphQL y Auth (`429`) | Límite configurado por IP | Enviar ráfaga que supera rpm en `/api/*`, `/graphql` y `/auth/login` | Devuelve HTTP `429` + `Retry-After`; exime tráfico M2M con `X-Service-Key` | `ApiRateLimitingFilterTest` (7) | ✅ PASS |

### 3.6 Módulo Web SSR, Backoffice SLDS y Seguridad Web (`donatrack-web`)

| ID | Requerimiento / Escenario | Precondiciones | Entrada / Pasos | Resultado Esperado | Suite Automatizada | Estado |
|---|---|---|---|---|---|---|
| **TC-025** | Portal Público, Impacto, Rastreo de Remito, SVG, Postulación ONG y Chatbot | Usuario anónimo | Navegar `/`, calcular impacto, rastrear remito, generar comprobante SVG, postular ONG y consultar chatbot | Renderiza vistas SSR (`layout-public`), responde JSON/SVG válido y maneja errores con fallback | `PublicControllerTest` (44), `SatelliteApiControllersTest` (14) | ✅ PASS |
| **TC-026** | Portal Donante (Dashboard, Alta Donación, Gamificación) | Sesión autenticada `DONANTE` | Navegar tabs de donante y enviar alta de donación | Renderiza métricas/insignias y registra donaciones correctamente | `DonanteFlowTest` (23) | ✅ PASS |
| **TC-027** | Portal Beneficiaria (Necesidades y Confirmación con Fotos) | Sesión autenticada `BENEFICIARIA` | Declarar necesidad y confirmar entrega recibida | Persiste necesidad y dispara confirmación hacia Logística | `BeneficiariaFlowTest` (11) | ✅ PASS |
| **TC-028** | Backoffice Admin SLDS (Flota, Matchmaking, Depósito, CSV, Usuarios, ONGs) | Sesión autenticada `ADMIN` | Operar ABM camiones/choferes, matchmaking, auditoría vencidos, CSV, usuarios y solicitudes ONG | Renderiza blueprints SLDS sin errores y aplica controles de rol | `AdminControllerTest` (60) | ✅ PASS |
| **TC-029** | Protección CSRF, Cabeceras OWASP, Rate Limiting Web y MDC Usuario Real | `WebSecurityConfig` activa | Enviar POST sin token CSRF, ráfagas por IP y requests autenticadas | Bloquea POST sin CSRF (`403`), limita ráfagas (`429`) y registra usuario autenticado real en MDC | `WebSecurityCsrfTest` (11), `RateLimitingFilterTest` (9), `WebObservabilityMdcAndEntropiaTest` (4) | ✅ PASS |

---

# Referencias

- [`docs/DEMO-PASO-A-PASO.md`](../../DEMO-PASO-A-PASO.md)
- [`docs/notas_y_borradores/teorico/testing/guia_pruebas_flujo_logistica.md`](../../notas_y_borradores/teorico/testing/guia_pruebas_flujo_logistica.md)
- [`docs/donatrack-api/bruno-collection/`](../../donatrack-api/bruno-collection/)
- [`pom.xml`](../../../pom.xml)
