# Guía de Defensa Oral — Entrega Final DonaTrack (DDS 2026)

> **Curso:** Diseño de Sistemas de Información — K3002 (UTN FRBA)  
> **Grupo 7:** Fernandez Cruz, Mateo (Leg. 209.986-0) · Hidalgo, Máximo Juan Manuel (Leg. 176.585-1)  
> **Rama auditada:** `main` (`a92b4854`) · **Entorno productivo verificado:** `https://donatrack.social` (OCI ARM64 + Caddy 2)

Este documento consolida los argumentos técnicos para la defensa oral integrando toda la documentación producida (`arquitectura.pdf`, ADRs de Entrega 6, planilla de decisiones E1–E5, guías teóricas y paquete `driveFinal/`), una **auditoría real del cumplimiento de cada requerimiento del enunciado (`DDS-TP-Anual-2026.pdf`) contra el código fuente**, el **stack tecnológico verificado**, las **páginas y archivos a abrir durante la exposición** y un **guion operativo minuto a minuto** con preguntas difíciles de los docentes.

---

## Índice

1. [Puntos Clave de Arquitectura y Diseño (El "Por Qué")](#1-puntos-clave-de-arquitectura-y-diseño-el-por-qué)
2. [Auditoría de Cumplimiento del Enunciado (`DDS-TP-Anual-2026.pdf`)](#2-auditoría-de-cumplimiento-del-enunciado-dds-tp-anual-2026pdf)
3. [Alertas Honestas: Discrepancias Código vs. Documentación](#3-alertas-honestas-discrepancias-código-vs-documentación)
4. [Stack Tecnológico Verificado y Trade-offs](#4-stack-tecnológico-verificado-y-trade-offs)
5. [Páginas, URLs y Archivos de Código para Mostrar](#5-páginas-urls-y-archivos-de-código-para-mostrar)
6. [Guion de Presentación Oral (Paso a Paso)](#6-guion-de-presentación-oral-paso-a-paso)
7. [Banco de Preguntas Difíciles y Respuestas Modelo](#7-banco-de-preguntas-difíciles-y-respuestas-modelo)
8. [Checklist Pre-Defensa (15 minutos antes)](#8-checklist-pre-defensa-15-minutos-antes)
9. [Referencias](#referencias)

---

## 1. Puntos Clave de Arquitectura y Diseño (El "Por Qué")

La cátedra evalúa decisiones justificadas y análisis de *trade-offs*, no solo que el sistema "ande" (Decálogo, puntos 3, 4 y 8). Estos son los ejes centrales a defender, apoyados en [`docs/notas/arquitectura.pdf`](../notas/arquitectura.pdf), [`docs/notas/decisiones-arquitectura.md`](../notas/decisiones-arquitectura.md) y [`Justificación Decisiones - DonaTrack - Grupo 7.xlsx`](../notas/Justificación%20Decisiones%20-%20DonaTrack%20-%20Grupo%207.xlsx):

### 1.1 Evolución Arquitectónica: Monolito Modular → Microservicios (SOA) + Arquitectura Hexagonal
- **Por qué no empezamos con microservicios desde el día 1 (E1):** En Entrega 1 elegimos un **monolito modular** en Maven para respetar fronteras lógicas sin pagar latencia de red ni consistencia distribuida antes de madurar el dominio.
- **Por qué migramos a microservicios autónomos (E2–E7):** Los ritmos de cambio y perfiles de carga son dispares:
  - `donatrack-donaciones` (`:8000`): núcleo transaccional (personas, bienes, necesidades, matchmaking, GraphQL).
  - `donatrack-incentivos` (`:8001`): analítica, gamificación, misiones, insignias y ranking.
  - `donatrack-logistica` (`:8002`): flota, planificación en lotes y lectura intensiva de hojas de ruta jerárquicas.
  - `donatrack-notificaciones` (`:8003`): despacho multicanal y auditoría de envíos (agnóstico del negocio).
  - `donatrack-auth` (`:8004`): servidor de identidad perimetral (JWT HS256 + SSO OAuth2).
  - `donatrack-web` (`:8080`): Cliente Liviano SSR / BFF desacoplado en Thymeleaf sin acceso a base de datos.
  - `donatrack-common`: librería compartida estricta (*Shared Kernel*) para contratos de eventos, seguridad transversal (`ServiceSecurityFilter`, `JwtClaimsExtractor`, `CredencialesEntropiaValidator`) y trazabilidad (`ObservabilityMdcFilter`, `RabbitMQCommonConfig`).
- **Arquitectura Hexagonal (Puertos y Adaptadores):** Cada microservicio de dominio separa `domain` (POJOs Java puros, 0 anotaciones `@Entity`/`@Document`/Spring en `donaciones`, `logistica`, `incentivos`), `application` (casos de uso + puertos `in`/`out`) e `infrastructure` (REST, GraphQL, RabbitMQ, JPA/Mongo, Feign, S3).
  - **Prueba concreta de valor:** En la Entrega 5 migramos `donatrack-logistica` entero de PostgreSQL/JPA a MongoDB 7.0 **sin tocar una sola línea de sus 12 clases de dominio** (`RutaDeReparto`, `Parada`, `Entrega`, `Camion`, `Chofer`, etc.); solo reemplazamos adaptadores y mappers (`RutaDeRepartoMongoMapper`). Además, pudimos ejecutar **408 tests JUnit 5** (62 clases) mockeando puertos en segundos.

### 1.2 Persistencia Políglota (El punto estrella de `arquitectura.pdf` — Entrega 5)

| Microservicio | Motor | Esquema / Base | Justificación técnica |
|---|---|---|---|
| `donaciones` | PostgreSQL 15 (JPA/Hibernate) | `donaciones` | Integridad referencial ACID en personas, bienes, estados y auditoría. |
| `incentivos` | PostgreSQL 15 (JPA/Hibernate) | `incentivos` | Consistencia contable de métricas, misiones e historial de rankings. |
| `notificaciones` | PostgreSQL 15 (JPA/Hibernate) | `notificaciones` | Auditoría relacional de eventos y entregas multicanal. |
| `auth` | PostgreSQL 15 (JPA/Hibernate) | `auth` (local) / `public` (prod) | Unicidad de credenciales, roles y proveedores OAuth2. |
| `logistica` | **MongoDB 7.0** (Spring Data MongoDB) | `donatrack_logistica` | Lecturas $O(1)$ del árbol jerárquico `RutaDeReparto` sin JOINs. |
| Remitos/Fotos | **Supabase S3 Storage** | Bucket `remitos` | Almacenamiento de objetos binarios fuera de la BD (solo URLs en MongoDB). |

**Los 6 argumentos clave de MongoDB en Logística (de `arquitectura.pdf`):**
1. **Fin del JOIN de 6 tablas:** En relacional, cargar la hoja de ruta del chofer exigía hacer `JOIN` entre `rutas_reparto`, `paradas`, `entregas`, `comprobantes`, `direcciones` y `coordenadas`, con riesgo de $N+1$ selects. Al modelar `RutaDeReparto` como **Agregado Raíz Documental** (`RutaDeRepartoDocument`), paradas, entregas, coordenadas y comprobantes viajan en un único documento BSON con lectura directa por `_id` en $O(1)$.
2. **Desnormalización como Snapshot Histórico Inmutable:** En lugar de usar `DBRef` hacia `camiones` y `choferes`, embebemos patente, capacidades y legajo dentro de `RutaDeRepartoDocument`. Si dentro de 6 meses un chofer se desvincula o un camión se vende, la auditoría histórica de esa ruta conserva los datos exactos con los que salió el reparto.
3. **Índice Compuesto Multikey B-Tree ($O(\log N)$):** Para encontrar a qué ruta pertenece una donación al confirmar/reportar entrega sin hacer *collection scan* ($O(N \cdot M)$), declaramos el índice multikey sobre el array embebido en [`RutaDeRepartoDocument.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/infrastructure/adapters/out/persistence/documents/RutaDeRepartoDocument.java):
   ```java
   @CompoundIndex(name = "idx_entregas_id", def = "{'paradas.entregas.idEntrega': 1}")
   ```
4. **Validación cuantitativa del límite de 16 MB de BSON:** Una ruta excepcional tiene cota de 100 entregas (límite del proveedor externo) y ~50 paradas. Las fotos se suben a Supabase S3 y en Mongo solo persisten URLs (~120 bytes por comprobante). Un documento máximo pesa ~150 KB:
   $$\frac{150\text{ KB}}{16.384\text{ KB}} \approx 0,91\% < 1\%\text{ del tope BSON}$$
   Se descarta el antipatrón *unbounded arrays*.
5. **Conversores BSON Binary $\leftrightarrow$ Java UUID ([`MongoConfig.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/infrastructure/config/MongoConfig.java)):** `BinaryToUuidConverter` (`@ReadingConverter`) y `UuidToBinaryConverter` (`@WritingConverter`, `BsonBinarySubType.UUID_STANDARD`) + `uuid-representation=standard` garantizan compatibilidad exacta entre Java y `mongosh`/Compass sin problemas de *endianness*.
6. **Segregación lógica en PostgreSQL:** Compartir 1 servidor físico PostgreSQL (Supabase) con 4 schemas aislados (`currentSchema`) reduce costos cloud sin sacrificar el límite de cada *Bounded Context*.

**Decisiones clave en JPA/Relacional:**
- **Herencia `JOINED` en Personas y Roles (`PersonaEntity`, `RolEntity`):** Personas humanas (DNI, nombre, edad) y jurídicas (CUIT, razón social, rubro) tienen atributos legales muy distintos. `JOINED` evita tablas con decenas de `NULL` y permite constraints `NOT NULL` por subtipo.
- **Herencia `SINGLE_TABLE` en Necesidades (`NecesidadEntity`, discriminador `dtype`):** `NecesidadRecurrente` y `NecesidadExtraordinaria` comparten >90% de sus atributos; `SINGLE_TABLE` acelera las consultas frecuentes del catálogo sin `JOIN`.
- **UUID generado en el Dominio (`UUID.randomUUID()`):** En las entidades core (`Persona`, `Donacion`, `DonacionOriginal`, `Necesidad`, `RutaDeReparto`, `PerfilDonante`), el objeto nace con identidad sin esperar un `flush()` a BD, habilitando publicación temprana de eventos de dominio y evitando colisiones entre servicios.
- **Prevención de N+1 en JPA/GraphQL:** `@BatchSize(size = 50)` / `@BatchSize(size = 30)` en colecciones + `hibernate.default_batch_fetch_size=50` + `LEFT JOIN FETCH`.

### 1.3 Patrones de Diseño en Objetos (Entregas 1 a 3)
- **PartyRole (Composición `Persona` → `List<Rol>`):** Una misma persona puede ser `Donante` y `Representante` al mismo tiempo sin explosión de subclases. Regla de dominio: `PersonaHumana` rechaza `Beneficiario`; `PersonaJuridica` rechaza `Representante`.
- **Pipes & Filters + Strategy en Segmentación (`ProcesadorCargaInicial`):** Separa `DonacionOriginal` (carga física en depósito) de las `Donacion` atómicas encadenando 3 filtros (`SegmentarPorSubcategoria` → `SegmentarPorEstado` → `SegmentarPorVencimiento`, segmentando perecederos por fecha exacta de vencimiento para no vencer bienes sanos por rangos).
- **Tipado fuerte `Categoria` / `Subcategoria`:** Evita validaciones defensivas frágiles impidiendo en compilación anidar subcategorías dentro de subcategorías.
- **Strategy en Matchmaking (`AlgoritmoAsignacion`), Importación (`ImportadorStrategy`), Ranking (`RankingStrategy`) y Notificaciones (`NotificacionAdapter`):** Cumplimiento de Open/Closed (OCP).
- **YAGNI / KISS explícito:** En E2 eliminamos los patrones `State` (para `CategoriaDonante`) y `Prototype` (para inicializar misiones) porque resultaron sobre-ingeniería sin comportamiento polimórfico real. Tampoco modelamos entidad `Deposito` en el dominio de Logística porque todos los camiones parten de un origen único (evita complejizar los lotes de 100 donaciones).
- **Necesidades recurrentes no acumulativas (`PeriodoNecesidad`):** Al cerrar período (`SEMANAL`/`MENSUAL`), se archiva y el nuevo arranca en 0 para no distorsionar la planificación futura.

### 1.4 Integración: EDA con RabbitMQ + ACL Broker + Enriquecimiento Unidireccional
- **Por qué EDA (RabbitMQ) y Consistencia Eventual en vez de REST síncrono o 2PC:** Si `donatrack-notificaciones` sufre una caída momentánea, confirmar una entrega en calle no puede bloquearse ni abortarse. Aceptamos unos segundos de consistencia eventual a cambio de **alta disponibilidad** y desacoplamiento temporal.
- **Cumplimiento estricto de E3 (Logística aislada):** `donatrack-logistica` tiene **cero clientes HTTP** hacia Donaciones, Incentivos o Notificaciones. Publica eventos crudos (`RutaIniciadaEvent`, `EntregaRealizadaEvent`, `EntregaNoSatisfactoriaEvent`) en `logistica.exchange`.
- **Enriquecimiento de eventos en Donaciones:** Logística no conoce emails ni teléfonos. `donatrack-donaciones` consume de `logistica.exchange`, actualiza estados + `HistorialEstado`, enriquece con los contactos del donante/beneficiaria/admins y publica en `donaciones.exchange` para que `donatrack-notificaciones` solo despache.
- **Capa Anticorrupción (ACL) — `LogisticaBrokerAdapter`:** Diseñado para absorber múltiples proveedores de logística (requisito E4) y los *cold-starts* de 30–50s del Free Tier de Render mediante fallback secuencial en 3 niveles (`LogisticaRemoto1Client` → `LogisticaRemoto2Client` → `LogisticaLocalClient`).
- **Observabilidad propagada en AMQP:** `RabbitMQCommonConfig` activa `observationEnabled=true` en `RabbitTemplate` y `SimpleRabbitListenerContainerFactory` para mantener el mismo `traceId` en Zipkin a través de las colas.

### 1.5 Cliente Liviano SSR, Dual Layout, Seguridad y Observabilidad (Entregas 6 y 7)
- **ADR-01 (Cliente Liviano BFF `donatrack-web`):** Cero dependencias JPA/JDBC ni a módulos de dominio; consume las 5 APIs vía Spring 6 `RestClient` + `CompletableFuture` con propagación del `SecurityContext`.
- **ADR-02 (Dual Layout aislado):**
  - `layout-public.html`: diseño accesible WCAG 2.1 AA, modo claro/oscuro, sin cargar SLDS para evitar colisiones de CSS.
  - `layout-admin.html`: backoffice puro en **Salesforce Lightning Design System (SLDS 2.30.3)** respetando blueprints oficiales.
- **ADR-03 (JWT HS256 en `HttpSession` + `X-Service-Key`):**
  - Elegimos **HS256** (secreto compartido $\ge 256$ bits validado por `CredencialesEntropiaValidator` en `prod`) en lugar de RS256/JWKS para evitar llamadas síncronas a `donatrack-auth` en cada request.
  - El navegador **nunca toca el JWT** (no va a `localStorage`, mitigando XSS): `donatrack-web` lo guarda server-side en `HttpSession` y entrega solo cookie `JSESSIONID` (`HttpOnly`, `SameSite=Lax`, `Secure`) + CSRF (`CookieCsrfTokenRepository`).
  - Tráfico máquina-a-máquina protegido con header `X-Service-Key` comparado en tiempo constante (`MessageDigest.isEqual`).
- **Evolución de Despliegue (ADR-04 → Entrega Final):** Empezamos con 2 cuentas gratuitas de Render (E4–E6) y consolidamos en **Oracle Cloud Infrastructure (OCI ARM64 Always-On)** con Docker Compose + **Caddy 2** (Auto-HTTPS Let's Encrypt, API Gateway unificado, WAF perimetral HTTP 403 y headers OWASP) eliminando los *cold-starts*, manteniendo DBaaS/SaaS gestionados (Supabase PostgreSQL + S3, MongoDB Atlas, CloudAMQP).
- **Observabilidad Integral y Resiliencia (E7):** 4 Golden Signals en Grafana 12 + Prometheus 3.3 + Loki/Promtail (logs JSON UTC) + Zipkin 3.4 (trazas HTTP+AMQP) + **Alarma Silenciosa** (`up == 0 > 30s` y `absent(up) > 1m`) + `willfarrell/autoheal` (autorestart ante `unhealthy`) + Rate Limiting con **Bucket4j + Caffeine** (HTTP `429` + `Retry-After`) + **GraphQL (Opción 2)** con filtros dinámicos, paginación y Anti-IDOR.

---

## 2. Auditoría de Cumplimiento del Enunciado (`DDS-TP-Anual-2026.pdf`)

Verificación rigurosa realizada directamente sobre el código fuente actual en `main` (`a92b4854`).

### 2.1 Decálogo de Consideraciones del TPA (Págs. 5–6)
| # | Principio del Decálogo | Estado | Evidencia en DonaTrack |
|---|---|---|---|
| 1 | Dominio rico, realista y con impacto social | Cumplido | UTN Solidaria, 6 depósitos CABA, trazabilidad de bienes perecederos/usados, remitos fotográficos, gamificación cívica. |
| 2 | Sistema evolutivo e incremental | Cumplido | Evolución real documentada: Monolito Modular (E1) → Microservicios REST (E2–E3) → RabbitMQ/JPA/Render (E4) → Políglota MongoDB (E5) → SSR/Auth (E6) → Observabilidad/GraphQL/OCI (E7). |
| 3 | Separar dominio, arquitectura y tecnología | Cumplido | Hexagonal con `domain/` puro en Donaciones, Logística e Incentivos; migración SQL→NoSQL sin tocar dominio. |
| 4 | Decisiones de diseño no triviales | Cumplido | Consistencia eventual vs 2PC, Snapshot inmutable vs DBRef, JOINED vs SINGLE_TABLE, HS256+HttpSession vs localStorage, ACL 3 niveles. |
| 5 | Arquitectura distribuida explícita | Cumplido | 6 microservicios + Caddy + 2 motores de BD + RabbitMQ + n8n + stack de monitoreo (14 contenedores en `compose.yaml`). |
| 6 | Procesos sincrónicos y asincrónicos justificados | Cumplido | REST/GraphQL para lectura y operaciones inmediatas; RabbitMQ + webhooks n8n + jobs calendarizados para desacoplar notificaciones, rutas y procesos batch. |
| 7 | Preocupaciones transversales graduales | Cumplido | Seguridad (JWT, CSRF, RBAC, Anti-IDOR, WAF, entropía, magic bytes S3), observabilidad (métricas, trazas, logs) y resiliencia (`autoheal`, caché resiliente). |
| 8 | Justificaciones explícitas en cada entrega | Cumplido | `arquitectura.pdf`, `decisiones-arquitectura.md`, planilla Excel E1–E5, guías en `docs/notas/teorico/`. |
| 9 | Variabilidad controlada | Cumplido | Spring Boot 3.5 + Thymeleaf + Bruno + Caddy + GraphQL (Opción 2) sobre la arquitectura base de la cátedra. |
| 10 | Visión sistémica y profesional | Cumplido | Despliegue HTTPS productivo vivo en `donatrack.social`, Developer Portal unificado, 408 tests JUnit + 71 requests Bruno. |

### 2.2 Los 20 Requerimientos Mínimos de UI/UX (Págs. 9–10)

| # | Requerimiento UI/UX | Estado | Ruta / Evidencia Real | Justificación / Matiz para el oral |
|---|---|---|---|---|
| **1** | Landing pública: propósito, ejemplos último mes, fotos sin login, login/registro, legal y privacidad | **Parcial** | `GET /` (`public/index.html`), `/privacidad`, `/terminos`, `/login`, `/registro`, `/remitos/DT-3300.svg` | Cumple propósito, Top 3 donantes reales, campañas, novedades, login/registro, Ley 25.326 y WCAG. **Matiz:** se ven fotos de remito sin login desde el botón *"Ver comprobante auditado (#DT-3300)"* del Hero, pero no hay enlace/galería dedicada de fotos en navbar. |
| **2** | Mapa interactivo de donaciones entregadas con detalles al clic | **Parcial** | Backend: `GET /api/public/mapa-entregas` (`PublicApiController`) · UI: `#mapa` (`map.js`) | **Matiz importante:** el endpoint `/api/public/mapa-entregas` sí devuelve entregas auditadas con fotos y detalles, pero en la landing actual `map.js` consume `/api/public/depositos` (los 6 depósitos CABA). En `/app/donante` y `/app/beneficiaria/entregas` sí hay mapas de entregas activas/entregadas. |
| **3** | Registro de donantes y entidades beneficiarias | **Cumplido** | `GET/POST /registro` + modal `POST /api/public/solicitudes-ong` | Selector dual con validación de CUIT/celular y alta preventiva `BENEFICIARIA_PENDIENTE` hasta aprobación admin. |
| **4** | Inicio de sesión (donantes, beneficiarias, admins) | **Cumplido** *(matiz)* | `GET/POST /login`, `/oauth2/authorization/{provider}`, `/auth/callback` | Autenticación contra `donatrack-auth` con redirección por rol. **Matiz:** los botones SSO en `login.html` envían `mock=true` por defecto (el flujo OAuth2 real Google/GitHub está implementado con `mock=false`). |
| **5** | Donante filtra donaciones por estado y categoría/subcategoría | **Cumplido** | `/app/donante?tab=seguimiento` (`admin/donante/panel.html`) | Filtros reactivos en vivo por estado, subcategoría, texto y 6 ordenamientos. |
| **6** | Donante navega entidades beneficiarias registradas | **Cumplido** | `/app/donante?tab=directorio`, `?tab=causas`, `/app/organizaciones/{id}` | Directorio buscable de ONGs verificadas y ficha individual con necesidades e historial. |
| **7** | Donante accede a Incentivos: misiones e insignias (y visibilidad) | **Parcial** | `/app/donante` (pestaña Resumen) | Muestra rango, puntos, progreso de misiones, insignias (paginadas de a 3) y racha. **Matiz:** no existe toggle UI ni endpoint para cambiar la visibilidad pública/privada de una insignia (aunque la columna `visible_publicamente` existe en BD). |
| **8** | Donante recibe notificaciones | **Cumplido** | Header SLDS (`#popover-notificaciones`) + `GET /api/notificaciones/mis-alertas` + canales n8n | Centro de notificaciones con polling cada 45s, contador no leídas y respaldo multicanal en `donatrack-notificaciones`. |
| **9** | Donante sigue entregas activas en mapa (camión, ubicación, última actualización) | **Cumplido** | `/app/donante?tab=seguimiento` + `donante-mapa.js` + `GET /api/donante/mapa-camiones` | Mapa Leaflet con camión pulsante, popup con patente, chofer, destino, estado y `ultimaActualizacion`. |
| **10** | Beneficiaria registra necesidades materiales concretas | **Cumplido** | `GET/POST /app/beneficiaria/necesidades` | Carga necesidades extraordinarias (urgentes) y recurrentes (mensuales) por subcategoría y cantidad. |
| **11** | Beneficiaria ve estado de donaciones asignadas | **Cumplido** | `/app/beneficiaria` y `/app/beneficiaria/entregas` | KPIs, asignadas esperando ruta, entregas programadas/en camino e historial de recibidas. |
| **12** | Beneficiaria confirma recepción cargando fotos | **Cumplido** | `POST /app/beneficiaria/entregas/confirmar` (modal `#modal-confirmar-entrega`) | Cámara/archivo con preview, validación de magic bytes y subida a Supabase S3 + visor zoom de comprobantes. |
| **13** | Beneficiaria recibe notificaciones | **Cumplido** | Header SLDS + `GET /api/notificaciones/mis-alertas` + RabbitMQ/n8n | Resuelve automáticamente también el `correoRepresentante` de la entidad beneficiaria. |
| **14** | Beneficiaria sigue entregas activas en mapa (camión, ubicación, última actualización) | **Cumplido** | `/app/beneficiaria/entregas` (`#leaflet-map-container`) | Mapa Leaflet con camiones pulsantes (naranja en tránsito, azul planificada) y marcadores verdes de entregadas. |
| **15** | Admin registra donantes y donaciones en depósito asociándolas al donante | **Cumplido** | `/app/admin/donaciones/recepcion` + `POST /app/admin/personas` | Modal de alta de Persona Humana/Jurídica preseleccionada + formulario de recepción con vencimiento y usado/nuevo. |
| **16** | Admin actualiza estado de donaciones disponibles vencidas | **Cumplido** | `POST /app/admin/donaciones/{id}/vencer` y `/app/admin/donaciones/auditoria-vencidos` | Tanto individual (con modal de confirmación SLDS) como auditoría sanitaria masiva. |
| **17** | Admin selecciona entidad beneficiaria final desde algoritmos de selección | **Cumplido** | `/app/admin/matchmaking`, `POST .../asignar`, `POST .../batch` | Selección entre 3 estrategias (`HIBRIDO`, `SEMANTICO`, `SUBATENDIDOS`), tabla de candidatos y asignación individual o batch. |
| **18** | Admin administra camiones disponibles | **Cumplido** | `/app/admin/camiones` (y `/choferes`, `/rutas`) | Alta y baja de camiones (patente validada, volumen, altura, carga), choferes y gestión/inicio de rutas. |
| **19** | Admin visualiza ranking mensual e historial de rankings anteriores | **Cumplido** | `/app/admin/ranking` (`#selector-periodo-ranking`) | Podio actual + selector dinámico de meses históricos consolidados. |
| **20** | Admin importa donantes desde CSV (+10.000 filas) | **Cumplido** *(matiz)* | `/app/admin/csv` → `POST /api/personas/importar-csv` | Dropzone SLDS + plantilla descargable + `ImportadorCSV` streaming. **Matiz:** en `donatrack-donaciones` `max-file-size=50MB`, pero en `donatrack-web/application.yml` quedó el default de Spring Boot (1 MB) y timeout de 12s (archivos de 20.000 filas conviene probarlos directo contra API o subir el límite). |

### 2.3 Cumplimiento por Entrega (Entregas 1 a 7)

| Entrega | Requerimiento del Enunciado | Estado | Evidencia Real y Justificación |
|---|---|---|---|
| **E1** | Personas humanas/jurídicas + representantes + medios contacto | **Parcial** | `PersonaHumana`, `PersonaJuridica`, `Contacto`, `MedioContacto`, `Representante`. **Matiz:** `genero` existe en `PersonaHumanaEntity` pero no en dominio/DTO; `PersonaController` no dispara correo de bienvenida ni crea cuenta en `auth`. |
| **E1** | Donaciones originales vs segmentación automática por subcategoría, estado y vencimiento | **Cumplido** *(matiz)* | `DonacionOriginal` + `ProcesadorCargaInicial` (Pipes & Filters: `SegmentarPorSubcategoria`, `SegmentarPorEstado`, `SegmentarPorVencimiento`). **Matiz:** `Subcategoria` no sobrescribe `equals`/`hashCode`, lo que en alta REST con instancias nuevas separa bienes aunque compartan nombre. |
| **E1** | Entidades beneficiarias y necesidades (extraordinarias parciales + recurrentes por período) | **Cumplido** *(matiz)* | `NecesidadExtraordinaria` (acumula parciales hasta cubrir), `NecesidadRecurrente` + `PeriodoNecesidad` (no acumulativo) + `RenovacionPeriodosJob`. **Matiz:** falta `@EnableScheduling` en `DonacionesApplication` y `NecesidadMapper` no rehidrata `periodoActual` desde BD. |
| **E1** | Importación masiva CSV (+10.000 filas) + actualización por email | **Parcial** | `ImportadorCSV` lee en streaming, limpia BOM, actualiza existentes por email y crea nuevos. **Matiz:** sin batching JDBC (1 query/fila) y sin creación automática de usuario/credenciales en `donatrack-auth`. |
| **E1** | Aplicación multimódulo + diagramas + bocetos | **Cumplido** *(aviso)* | Maven multi-módulo (7 módulos), 16 SVGs + 15 `.puml`. **Aviso:** `docs/driveFinal/04-Bocetos-UI/` tiene hoy solo un `LEEME` — subir los exports de Figma al Drive antes de la entrega. |
| **E2** | Trazabilidad de los 7 estados + `HistorialEstado` + marcado `VENCIDA` | **Cumplido** | `EstadoDonacion` (7 estados exactos), `HistorialEstado` auditado en `donaciones.historial_estado`, `PUT .../vencer` y `POST /api/donaciones/auditoria/vencidos`. |
| **E2** | Matchmaking con Strategy (Compatibilidad Semántica + Sub-atendidos), intersección/fallback y baja carga | **Parcial** | `AlgoritmoAsignacion`, `CompatibilidadSemantica`, `PrioridadASubAtendidos`, `MatchmakerService` (intersección + fallback a unión), `AsignacionBatchJob` (`cron 02:00`) + API a demanda. **Matiz:** `PrioridadASubAtendidos` está simplificado (empareja por índice), sin `.limit(10)`, y falta `@EnableScheduling` en `DonacionesApplication`. |
| **E2** | Incentivos: analítica, 3 categorías, misiones secuenciales, pérdida de racha, insignias | **Parcial** | `CategoriaDonante` usa `COLABORADOR`, `SOSTENEDOR`, `TRANSFORMADOR` (tiene `ORO/PLATA/BRONCE` como legacy), `MisionesFactory` (4 tipos de misión secuenciales), `VerificarInactividadJob` (`@EnableScheduling` activo). **Matiz:** `posicionRanking` en `/metricas` está hardcodeado (`5`/`0`); `fechaCorteRacha`/`fechaDonacion` no se mapean a columnas en BD; falta endpoint de visibilidad de insignias y métricas agregadas admin. |
| **E2** | Difusión de insignias en red social vía n8n + ranking mensual Top 3 | **Parcial** | `N8nDifusionAdapter` → `POST /webhook/donatrack/badge-earned` (n8n genera PNG con DiceBear y publica en Discord); `GET /api/ranking/top3`, `/historial` y `POST /api/ranking/publicar`. **Matiz:** no hay `@Scheduled` de cierre mensual en Java (el cron `0 10 1 * *` vive en el workflow `DonaTrack - Ranking` de n8n, que usa datos mock en el JSON exportado). |
| **E2** | Notificaciones multicanal con Strategy + 5 eventos (inactividad >20d, asignación, misión, categoría) | **Cumplido** *(matiz)* | `NotificacionAdapter` (`EMAIL`, `SMS`, `WHATSAPP`, `DISCORD`) + `NotificacionInactividadJob` (>20 días) + eventos de asignación, misión y categoría por RabbitMQ. **Matiz:** `DonanteEntity` no rehidrata `donacionesRealizadas` para inactividad en BD y `DonacionesApplication` no tiene `@EnableScheduling`. |
| **E2** | Exposición REST de servicios | **Cumplido** | 71 operaciones documentadas en Swagger UI (`dev.donatrack.social`) y colección Bruno. |
| **E3** | Flota de camiones/choferes + planificación externa en lotes máx. 100 + URL Callback + baja carga | **Parcial** | `Camion`, `Chofer`, `PlanificacionScheduler` (`@EnableScheduling` activo, 02:00 AM), `MAX_DONACIONES_POR_LOTE = 100`, `POST /api/planificacion/callback` idempotente. **Matiz:** el optimizador externo está simulado localmente con Bin Packing + geocoding CABA/GBA en `PlanificacionRutasUseCase`. |
| **E3** | Trazabilidad de entregas (iniciar ruta, confirmar + fotos, entrega fallida + retorno `PENDIENTE`) | **Cumplido** | `POST /api/rutas/{id}/iniciar`, `/entregas/{id}/confirmar`, `/fotos/subir` (Supabase S3 + magic bytes), `/falla` + listener `logistica.replanificada.queue` (`volverAPendiente()`). |
| **E3** | **Regla crítica:** Logística NO invoca Donaciones, Incentivos ni Notificaciones | **Cumplido 100%** | Verificado: cero clientes HTTP en `donatrack-logistica`; solo publica eventos crudos en `logistica.exchange`. |
| **E3** | Monitoreo de camiones en tiempo real + Swagger + Bruno/Postman + Docker | **Parcial / Cumplido** | Swagger, Bruno (71 requests) y Docker multi-stage **100% cumplidos**. **Matiz GPS:** las coordenadas se toman de cada `Parada` en la ruta (no hay ingesta de telemetría GPS continua del camión). |
| **E4** | Cola de mensajes para notificaciones (RabbitMQ) | **Cumplido** | 3 Topic Exchanges (`logistica.exchange`, `donaciones.exchange`, `incentivos.exchange`) y 5 `@RabbitListener` en `donatrack-notificaciones`. |
| **E4** | Broker de Integración con Logística (selecciona entre >1 servicio) | **Cumplido** | `LogisticaBrokerAdapter` con 3 clientes OpenFeign en cascada (2 remotos + 1 local). |
| **E4** | Despliegue del servicio de logística vía web | **Cumplido** | Desplegado inicialmente en Render y hoy activo 24/7 en OCI (`https://api.donatrack.social/logistica` y Swagger en `dev.donatrack.social`). |
| **E5** | Persistencia políglota: Documental (ODM) en Logística + Relacional (ORM) en el resto + desnormalización | **Cumplido** | MongoDB 7.0 (`Spring Data MongoDB`, 6 colecciones, agregado `RutaDeRepartoDocument`, snapshot, índice multikey `idx_entregas_id`) + PostgreSQL 15 (`JPA/Hibernate`, 4 schemas, `JOINED` + `SINGLE_TABLE`). |
| **E6** | Cliente Liviano desacoplado (MVC + Template Engine) + Servicio Auth (JWT + SSO) + Maquetado WCAG | **Cumplido** | `donatrack-web` (Thymeleaf + Dual Layout Público/SLDS 2.30.3, 0 deps de BD/dominio, WCAG AA, toasts, loaders, CSRF) + `donatrack-auth` (JWT HS256 + Google/GitHub OAuth2 + código de intercambio 60s). |
| **E7** | Observabilidad integral (métricas, trazas y logs en tiempo real) | **Cumplido 100%** | Prometheus 3.3 (6 targets `/actuator/prometheus` cada 5s) + Grafana 12 (4 Golden Signals + 6 reglas/Alarma Silenciosa) + Loki 2.9 + Promtail + Zipkin 3.4 (HTTP + RabbitMQ). |
| **E7** | Monitoreo proactivo + políticas de autorestart ante fallos | **Cumplido 100%** | Healthchecks `wget /actuator/health` cada 30s en los 6 servicios + `willfarrell/autoheal` (`autoheal=true`, chequeo cada 10s). |
| **E7** | Rate Limiting | **Cumplido en Web** *(alerta rama)* | `RateLimitingFilter` (Bucket4j 8.10.1 + Caffeine, 60 rpm/IP, HTTP `429` + `Retry-After`) activo en `donatrack-web`. **⚠️ Ver Alerta #1 en Sección 3:** `ApiRateLimitingFilter` para APIs backend está en la rama `fix/entrega-7-p0`, sin mergear a `main`. |
| **E7** | Opción 2: Interfaz GraphQL (filtros dinámicos y selección de campos) | **Cumplido** *(matiz)* | `POST /graphql` + `https://graphql.donatrack.social/graphiql`, `donaciones.graphqls`, filtros (`estado`, `idDonante`, `categoriaId`), paginación `[1..50]`, `@BatchSize`, Anti-IDOR y 13 tests `@GraphQlTest`. **Matiz:** falta `GraphQLExceptionResolver` custom para mapear `AccessDeniedException` a `ErrorType.FORBIDDEN`. |

---

## 3. Alertas Honestas: Discrepancias Código vs. Documentación

> **Por qué esta sección vale oro hoy:** Si un profesor abre el código en vivo o contrasta `arquitectura.pdf` contra el repo, conocer estos detalles de antemano evita contradicciones y demuestra dominio real del sistema.

1. **⚠️ Rama `fix/entrega-7-p0` sin mergear en `main`:**
   - En `main`, el Rate Limiting con Bucket4j+Caffeine (`RateLimitingFilter`, 60 rpm) corre **solo en `donatrack-web`**. El `ApiRateLimitingFilter` de `donatrack-common` (120 rpm APIs / 20 rpm `/auth/login`) y el bloqueo de auto-registro como `ADMIN` en `POST /auth/register` existen en la rama `fix/entrega-7-p0`, **no en `main`** (aunque `README.md` y `Casos-de-Prueba` los mencionen).
   - **Acción / Respuesta:** Si van a demostrar HTTP `429` en vivo, háganlo contra `donatrack-web` (60 rpm), o revisen antes del oral si quieren mergear `fix/entrega-7-p0` y redesplegar.
2. **Evolución entre `arquitectura.pdf` (Entrega 5, Oct 2026) y Entrega Final (Dic 2026):**
   - `arquitectura.pdf` fue la memoria de E5: describe **4 microservicios, 3 schemas, despliegue en Render, PostgreSQL 16 y un exchange conceptual `donatrack.events`**.
   - Hoy en `main` y producción corren **6 microservicios + `donatrack-common`, 4 schemas, despliegue consolidado en Oracle Cloud (OCI ARM64) + Caddy 2, PostgreSQL `15-alpine` y 3 Topic Exchanges reales (`logistica.exchange`, `donaciones.exchange`, `incentivos.exchange`)** — de hecho, en el código real Logística cumple aún más estrictamente E3 porque `EntregaNoSatisfactoriaEvent` pasa por Donaciones antes de ir a Notificaciones.
   - **Cómo presentarlo:** Aclaren al abrir `arquitectura.pdf`: *"Esta memoria consolida la base arquitectónica de Entrega 5 (Hexagonal + Políglota + EDA), sobre la cual en Entregas 6 y 7 sumamos Auth, Web SSR, GraphQL, Observabilidad y consolidamos el hosting en OCI ARM64 detrás de Caddy 2."*
3. **Nombres exactos en código vs. `arquitectura.pdf`:**
   - Paquete raíz real: **`com.donatrack.*`** (no `ar.edu.utn.donatrack`).
   - Índice multikey real en `RutaDeRepartoDocument`: **`idx_entregas_id`** (no `idx_rutas_entregas_donacion`).
   - Clases reales en Logística: **`Parada`**, **`ItemPlanificacion`**, **`RutaDeRepartoDocument`**, **`RutaDeRepartoMongoMapper`**.
   - Endpoint `GET /api/entregas/{idDonacion}/estado`: **no existe** en `LogisticaController` (sí existe el método de repositorio `findByEntregaId` usando el índice multikey, y los endpoints `GET /api/rutas`, `GET /api/rutas/{id}`, más `GET /api/donante/mapa-camiones` en Web).
4. **Matices de pureza Hexagonal y UUIDs:**
   - `donaciones/domain`, `logistica/domain` e `incentivos/domain` son **100% Java puro sin anotaciones de framework**.
   - En los servicios soporte más simples (`donatrack-auth` y `donatrack-notificaciones`) priorizamos pragmatismo: `Usuario` lleva `@Entity` y `NotificadorService` usa repositorios JPA directamente, con `@GeneratedValue(strategy = GenerationType.UUID)`. Es un trade-off válido (arquitectura rica en el *core domain*, CRUD liviano en servicios genéricos de soporte).
5. **Matices en Jobs `@Scheduled` y Mappers:**
   - `@EnableScheduling` está activo en `LogisticaApplication` e `IncentivosApplication`, pero **falta en `DonacionesApplication`** (los 4 jobs de Donaciones existen y son invocables vía endpoint REST a demanda).
   - En `donatrack-web`, el botón SSO en `login.html` usa `?mock=true` para demos sin depender de credenciales OAuth externas (el flujo OAuth2 real Google/GitHub corre con `mock=false`).
   - En `donatrack-logistica`, `MongoDataInitializer` está restringido a `@Profile({"local", "dev"})` con `seed-enabled=false` por defecto (no siembra automáticamente en Atlas `prod`, para no pisar datos productivos).
   - En `donatrack-logistica`, `SupabaseS3StorageAdapter` sube a S3 en `prod`, pero en `local` (sin S3) hace fallback a `data:{mime};base64,...` para imágenes $\le 2$ MB.
6. **Entregable Drive `04-Bocetos-UI`:** Actualmente contiene [`LEEME-Subir-Wireframes-Figma.txt`](../driveFinal/04-Bocetos-UI/LEEME-Subir-Wireframes-Figma.txt). Asegúrense de haber subido los PDFs/PNGs de Figma a la carpeta de Google Drive compartida con el docente y ayudantes.

---

## 4. Stack Tecnológico Verificado y Trade-offs

Todos los componentes y versiones fueron validados en [`pom.xml`](../../pom.xml), [`compose.yaml`](../../compose.yaml), [`Caddyfile`](../../Caddyfile) y las plantillas de `donatrack-web`:

| Capa | Tecnología y Versión Exacta | Dónde corre | Por qué se eligió (Trade-off) |
|---|---|---|---|
| **Lenguaje y Build** | **Java 21 LTS** + **Maven Multi-Módulo** (7 módulos) + `fmt-maven-plugin 2.25` | Todos los módulos | Tipado estricto, records/pattern matching, gestión centralizada de versiones en `pom.xml` padre y formato Google Java Style automatizado. |
| **Framework Backend** | **Spring Boot `3.5.14`** + **Spring Cloud `2023.0.1`** (OpenFeign) | 6 microservicios | Ecosistema maduro (Security, Data JPA/Mongo, GraphQL, AMQP, Actuator/Micrometer) que acelera la entrega sin contaminar el dominio hexagonal. |
| **APIs y Contratos** | **REST + SpringDoc OpenAPI `2.8.5`** + **Spring for GraphQL + GraphiQL** | `dev.donatrack.social` / `api.` / `graphql.` | REST estándar para operaciones CRUD/comandos; **GraphQL** en Donaciones para consultas dinámicas paginadas evitando *over-fetching* y *under-fetching* en un solo viaje HTTP. |
| **Frontend SSR (BFF)** | **Thymeleaf** + `thymeleaf-extras-springsecurity6` + **SLDS `2.30.3`** + **Leaflet `1.9.4`** | `donatrack-web` (`:8080`) | Cumple el requisito de Cliente Liviano MVC con *template engine*; HTML renderizado en servidor, 0 acceso a BD, JWT seguro en `HttpSession` (sin exponer en JS) y backoffice corporativo SLDS. |
| **BD Relacional (ORM)** | **PostgreSQL `15-alpine`** (local) / **Supabase** (prod) · Driver `42.7.5` · **H2 `2.3.232`** (tests) | `donaciones`, `incentivos`, `notificaciones`, `auth` | Garantías ACID, claves foráneas, herencia `JOINED`/`SINGLE_TABLE` y aislamiento por schemas lógicos sin multiplicar costos de instancias físicas. |
| **BD Documental (ODM)** | **MongoDB `7.0`** (`mongo:7-jammy` / **MongoDB Atlas**) + Spring Data MongoDB | `donatrack_logistica` (6 colecciones) | Lecturas $O(1)$ de `RutaDeReparto` sin 6 JOINs, snapshot histórico inmutable y búsqueda de entrega por índice multikey $O(\log N)$. |
| **Object Storage** | **Supabase S3 Storage** (`software.amazon.awssdk:s3:2.29.50`) | `donatrack-logistica` | Mantiene archivos binarios fuera de MongoDB (documentos <1% del límite de 16 MB) con validación de magic bytes contra Stored XSS. |
| **Mensajería (EDA)** | **RabbitMQ `4.3.2`** (`rabbitmq:4.3.2-management-alpine` / **CloudAMQP** AMQPS) | 3 Topic Exchanges | Desacopla fallos parciales y picos de carga entre Logística, Donaciones, Incentivos y Notificaciones con colas durables y trazabilidad Brave. |
| **Automatización Low-Code** | **n8n `2.39.7`** + Webhooks (Discord, Gmail SMTP, Twilio, Salesforce Agentforce) | `n8n.donatrack.social` (`:5678`) | Aísla SDKs externos del backend Java; permite cambiar o agregar canales y flujos de difusión sin recompilar microservicios. |
| **Seguridad & Borde** | **Spring Security 6** + **JWT HS256 (Nimbus)** + **OAuth2 (Google/GitHub)** + **Bucket4j `8.10.1` + Caffeine** + **Caddy `2-alpine`** | `auth`, `web`, `common`, Edge | Defensa en profundidad: Caddy corta SQLi/XSS/path traversal en el borde (`403`) + Auto-HTTPS + headers OWASP; Bucket4j frena abuso (`429`); CSRF + RBAC + Anti-IDOR en aplicación. |
| **Observabilidad & Resiliencia** | **Prometheus `v3.3.0`** + **Grafana `12.0.0`** + **Loki `2.9.8`** + **Promtail `2.9.8`** + **Zipkin `3.4`** + `logstash-logback-encoder 8.0` + **`willfarrell/autoheal`** | `grafana.donatrack.social` + red interna OCI | Los 3 pilares correlacionados por `traceId` (métricas 4 Golden Signals, logs JSON UTC, trazas distribuidas HTTP+AMQP), Alarma Silenciosa y recuperación automática ante contenedores `unhealthy`. |
| **Infraestructura & QA** | **Oracle Cloud (OCI ARM64 Always-On)** + **Docker Compose** + **JUnit 5 / Mockito / `@GraphQlTest`** (408 tests) + **Bruno CLI** (71 requests) | Cloud + Local | Paridad total `local`/`prod` con perfiles Spring y Docker multi-stage; colecciones API en texto plano versionadas en Git (Bruno > Postman). |

---

## 5. Páginas, URLs y Archivos de Código para Mostrar

### 5.1 URLs de Producción en Vivo (Verificadas HTTP 200 hoy)

> **Consejo operativo:** Abrid estas pestañas 5 minutos antes del oral para dejar TLS y caché calientes (el primer golpe en frío a `donatrack.social` demoró ~13s desde esta red, mientras que los servicios backend respondieron en 60–580ms).

| Orden | Sitio / Herramienta | URL de Producción | Alternativa Local (Docker) | Qué mostrar ahí |
|---|---|---|---|---|
| **1** | **Portal Público & App Web** | `https://donatrack.social` | `http://localhost:8080` | Landing accesible, rastreador `#DT-3300`, comprobante SVG, dial circular, Top 3, mapa de depósitos, dark mode, login/registro. |
| **2** | **Developer Portal (Swagger Hub)** | `https://dev.donatrack.social` | `:8000`..`:8004/swagger-ui/index.html` | Semáforo `UP` en vivo de los 5 microservicios + selector unificado OpenAPI 3 con `BearerAuth`/`X-Service-Key`. |
| **3** | **API Gateway REST** | `https://api.donatrack.social` | — | JSON raíz de estado del Gateway + prueba de bloqueo **WAF 403** (`https://donatrack.social/.env` o `?q=UNION+SELECT+1`). |
| **4** | **Consola GraphQL (GraphiQL)** | `https://graphql.donatrack.social/graphiql` | `http://localhost:8000/graphiql` | Consulta dinámica paginada (`donaciones` + `estadisticasDonante` en 1 request) y selección granular de campos. |
| **5** | **Observabilidad (Grafana)** | `https://grafana.donatrack.social` | `http://localhost:3000` | Dashboard **4 Golden Signals**, Alarma Silenciosa, logs Loki filtrados por servicio y salto por `traceId` a Zipkin. |
| **6** | **Automatización (n8n)** | `https://n8n.donatrack.social` | `http://localhost:5678` | Workflows visuales: `DonaTrack - Insignias`, `DonaTrack - Notificador`, `DonaTrack - Chatbot Orquestador` (Agentforce). |
| **7** | **Repositorio GitHub** | `https://github.com/matefernandezcc/DonaTrack` | Repo local | Estructura multi-módulo, `compose.yaml`, `Caddyfile`, scripts `database/`, `docs/driveFinal/`. |

*(En entorno local adicionalmente están accesibles Prometheus `:9090`, Zipkin `:9411` y RabbitMQ Management `:15672` con `donatrack`/`donatrack`).*

### 5.2 Rutas Clave dentro de la Aplicación Web (`donatrack.social`)

**A. Portal Público (sin login — `layout-public.html`):**
- `/` — Landing: Hero + rastreador `#DT-3300` + botón *"Ver comprobante auditado"* (`/remitos/DT-3300.svg`) + dial de 6 etapas + Top 3 real + mapa de 6 depósitos CABA con geolocalización + botón Agentforce.
- `/novedades` y `/novedades/1` — Blog filtrable y paginado.
- `/privacidad` (incluye `#accesibilidad` WCAG 2.1 AA y Ley 25.326) y `/terminos`.
- `/registro` (`?rol=DONANTE` / `?rol=BENEFICIARIA`) y `/login` (split-screen + SSO Google/GitHub).

**B. Credenciales de Demo (verificar antes del oral qué passwords tienen activas en producción; en local semilla son):**
- **Admin:** `admin` / `admin` → redirige a `/app/admin`
- **Donante:** `donante` / `donante` → redirige a `/app/donante`
- **Beneficiaria:** `beneficiaria` / `beneficiaria` → redirige a `/app/beneficiaria`

**C. Backoffice Administrador (`layout-admin.html` — SLDS 2.30.3 puro):**
- `/app/admin` — Resumen operativo (KPIs en paralelo + guía en 4 pasos).
- `/app/admin/donaciones/recepcion` — Recepción en depósito + modal alta de donante.
- `/app/admin/matchmaking` — Matchmaking (`HIBRIDO` / `SEMANTICO` / `SUBATENDIDOS`), asignación individual/batch y vencimiento individual/auditoría masiva.
- `/app/admin/camiones` y `/app/admin/choferes` — Flota en MongoDB (patentes y legajos validados).
- `/app/admin/rutas` — Planificación de rutas pendientes e inicio de recorrido (dispara RabbitMQ).
- `/app/admin/csv` — Importación masiva de donantes `.csv`.
- `/app/admin/ranking` — Podio mensual y selector histórico por mes.
- `/app/admin/usuarios` — Roles y aprobación de ONGs (`BENEFICIARIA_PENDIENTE` → `BENEFICIARIA`).

**D. Portal Donante (`layout-admin.html`):**
- `/app/donante?tab=resumen` — Avatar Blobatar con eye-tracking, rango, puntos, misiones secuenciales con progreso, insignias y racha + Copiloto Nativo (probar lenguaje natural: *"quiero donar 10 kg de fideos"*).
- `/app/donante?tab=seguimiento` — Filtros por estado/subcategoría + mapa Leaflet en vivo de camiones (`/api/donante/mapa-camiones`).
- `/app/donante?tab=causas` y `?tab=directorio` + `/app/organizaciones/{id}` — Exploración de necesidades y ficha de ONG.
- `/app/donante/donaciones` — Formulario de nueva donación (6 depósitos o retiro por camión).

**E. Portal Beneficiaria (`layout-admin.html`):**
- `/app/beneficiaria` — Panel institucional con KPIs y Welcome Mat.
- `/app/beneficiaria/necesidades` — Alta de necesidades extraordinarias y recurrentes.
- `/app/beneficiaria/entregas` — Mapa Leaflet en vivo de camiones arribando + confirmación de recepción con carga de foto (Supabase S3) y visor zoom de comprobantes.

### 5.3 Archivos Clave a Tener Abiertos en el IDE (Recorrida de Código)

El instructivo de Entrega Final pide explícitamente mostrar **arquitectura, integración de componentes, persistencia y organización del código**. Tened estas 9 pestañas ya abiertas en el IDE:

1. **Arquitectura Hexagonal + MongoDB ODM:** [`RutaDeReparto.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/domain/entities/reparto/RutaDeReparto.java) (POJO puro) al lado de [`RutaDeRepartoDocument.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/infrastructure/adapters/out/persistence/documents/RutaDeRepartoDocument.java) (`@CompoundIndex`, snapshot) y [`MongoConfig.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/infrastructure/config/MongoConfig.java) (conversores UUID).
2. **Persistencia JPA Relacional:** [`PersonaEntity.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/out/persistence/entities/PersonaEntity.java) (`JOINED`) y [`NecesidadEntity.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/out/persistence/entities/NecesidadEntity.java) (`SINGLE_TABLE` + `@BatchSize`).
3. **Patrones de Dominio (Pipes & Filters + Strategy):** [`ProcesadorCargaInicial.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/application/usecases/ProcesadorCargaInicial.java) y [`MatchmakerService.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/domain/services/MatchmakerService.java).
4. **Integración Resiliente (ACL Broker + EDA RabbitMQ):** [`LogisticaBrokerAdapter.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/out/client/logistica/LogisticaBrokerAdapter.java) y [`LogisticaRabbitMQAdapter.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/infrastructure/adapters/out/messaging/LogisticaRabbitMQAdapter.java) + [`RabbitMQCommonConfig.java`](../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/config/RabbitMQCommonConfig.java).
5. **GraphQL + Anti-IDOR:** [`donaciones.graphqls`](../../donatrack-donaciones/src/main/resources/graphql/donaciones.graphqls) y [`DonacionGraphQLController.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/in/graphql/DonacionGraphQLController.java).
6. **Cliente Liviano desacoplado + Rate Limiting:** [`donatrack-web/pom.xml`](../../donatrack-web/pom.xml) (0 deps de BD) + [`RateLimitingFilter.java`](../../donatrack-web/src/main/java/com/donatrack/web/security/RateLimitingFilter.java).
7. **Seguridad Perimetral e Infraestructura:** [`Caddyfile`](../../Caddyfile), [`compose.yaml`](../../compose.yaml) (healthchecks + `autoheal`) y [`alerts.yml`](../../monitoring/prometheus/alerts.yml).
8. **Diagramas SVG oficiales:** [`Componentes-Despliegue.svg`](../driveFinal/01-Diagramas/05-Componentes-y-Despliegue/Componentes-Despliegue.svg) y [`Secuencia-EntregaExitosa.svg`](../driveFinal/01-Diagramas/04-Secuencias/Secuencia-EntregaExitosa.svg).
9. **Evidencia de Testing:** [`Casos-de-Prueba-DonaTrack.pdf`](../driveFinal/05-Casos-de-Prueba/Casos-de-Prueba-DonaTrack.pdf) (62 clases / 408 tests JUnit 5 + 71 requests Bruno).

---

## 6. Guion de Presentación Oral (Paso a Paso — ~20 a 25 minutos)

Se sugiere dividir la exposición alternando roles para mostrar dominio compartido (por ejemplo, uno conduce arquitectura/backend/observabilidad y el otro frontend/flujo E2E/persistencia).

### Bloque 1 — Apertura, Contexto y Arquitectura en Diagramas (4 min)
- **Qué mostrar:** [`Componentes-Despliegue.svg`](../driveFinal/01-Diagramas/05-Componentes-y-Despliegue/Componentes-Despliegue.svg) y tabla de persistencia políglota de `arquitectura.pdf`.
- **Qué decir:**
  1. Problema de UTN Solidaria (falta de trazabilidad desde el depósito hasta la ONG) y cómo DonaTrack resuelve todo el ciclo.
  2. Evolución incremental del TP: empezamos con Monolito Modular (E1), pasamos a 4 microservicios de dominio + RabbitMQ (E2–E4), migramos Logística a MongoDB (E5), agregamos `auth` y `web` SSR (E6) y cerramos con Observabilidad, Seguridad y GraphQL consolidados en **OCI ARM64 + Caddy 2** (E7).
  3. Remarcar las 3 decisiones de oro: **Arquitectura Hexagonal** (migración a MongoDB con 0 cambios en dominio), **Persistencia Políglota** (Mongo $O(1)$ vs PostgreSQL ACID en 4 schemas) y **EDA con Consistencia Eventual** (Logística nunca invoca HTTP a Donaciones/Incentivos/Notificaciones).

### Bloque 2 — Demo en Vivo del Producto Desplegado (`donatrack.social`) (8 min)
*Consejo: no recorrer 100% de cada botón (el enunciado de entrega final lo pide explícitamente); mostrar el hilo conductor de una donación de punta a punta y los puntos diferencialmente construidos.*

1. **Portal Público (`https://donatrack.social`) — 1.5 min:**
   - Mostrar accesibilidad, modo claro/oscuro, Top 3 donantes reales, rastreo `#DT-3300` + comprobante digital SVG sin login, mapa de 6 depósitos CABA y enlace a `/privacidad#accesibilidad` (WCAG 2.1 AA).
2. **Login Seguro y Portal Donante (`/login` → `/app/donante`) — 2 min:**
   - Explicar qué pasa por detrás: `donatrack-web` pide JWT HS256 a `donatrack-auth`, lo guarda en `HttpSession` (nunca en `localStorage`) y emite cookie `JSESSIONID` `HttpOnly`. Mencionar soporte SSO Google/GitHub.
   - Mostrar el cambio estético deliberado (**Dual Layout**: de web pública moderna a backoffice **SLDS 2.30.3 puro**).
   - En `/app/donante`: mostrar misiones secuenciales, progreso, insignias, racha, filtros en pestaña *Seguimiento* y mapa de camiones (`/api/donante/mapa-camiones`).
   - *Toque wow opcional (20s):* abrir el Copiloto Nativo y escribir *"quiero donar 10 kg de fideos"* para mostrar autocompletado inteligente del formulario.
3. **Backoffice Administrador (`/app/admin`) — 2.5 min:**
   - `/app/admin/donaciones/recepcion`: explicar la **segmentación automática** (`DonacionOriginal` → `Donacion` atómicas por subcategoría/estado/vencimiento).
   - `/app/admin/matchmaking`: mostrar los algoritmos de selección (`HIBRIDO`/`SEMANTICO`/`SUBATENDIDOS`), asignación de una donación (dispara `LogisticaBrokerAdapter` + notificaciones) y el botón de auditoría/vencimiento.
   - `/app/admin/camiones` y `/app/admin/rutas`: mostrar que flota y rutas viven en **MongoDB**, planificar ruta e iniciarla (dispara `RutaIniciadaEvent` por RabbitMQ).
   - Mencionar brevemente `/app/admin/csv` (importación masiva) y `/app/admin/ranking` (podio + historial).
4. **Portal Beneficiaria (`/app/beneficiaria`) — 2 min:**
   - `/app/beneficiaria/necesidades`: diferenciar extraordinaria (parcial) vs recurrente (períodos no acumulativos).
   - `/app/beneficiaria/entregas`: mapa de camión en camino + abrir modal de **Confirmar recepción con foto** → explicar validación de magic bytes + subida a **Supabase S3** + cadena asíncrona RabbitMQ (`logistica` → `donaciones` → `incentivos` + `notificaciones` → Discord vía n8n).

### Bloque 3 — APIs (Swagger + GraphQL), Observabilidad y Seguridad en Vivo (5 min)
1. **Developer Portal (`https://dev.donatrack.social`) — 1 min:**
   - Mostrar el semáforo `UP` en tiempo real de los 5 microservicios y el catálogo OpenAPI unificado (71 endpoints versionados en Bruno).
2. **GraphQL (`https://graphql.donatrack.social/graphiql`) — 1.5 min:**
   - Ejecutar una consulta compuesta paginada (`donaciones(estado: EN_DEPOSITO, pagina: 0, tamanio: 5)` + `estadisticasDonante`) demostrando filtros dinámicos, proyección de campos (cero *over-fetching*), `@BatchSize` contra N+1 y control **Anti-IDOR** por claim `personaId`.
3. **Observabilidad (`https://grafana.donatrack.social`) — 1.5 min:**
   - Recorrer el dashboard de **4 Golden Signals** (Latencia p95 umbral 1.5s, Errores 5xx umbral 5%, Tráfico RPS, Saturación Heap JVM umbral 85% + HikariCP).
   - Mostrar el panel de **Alarma Silenciosa** (`up == 0 > 30s`) y el stream de logs JSON en **Loki**, haciendo clic en un `traceId` para saltar a la traza distribuida en **Zipkin**.
4. **Seguridad y Automatización — 1 min:**
   - Abrir en una pestaña `https://donatrack.social/.env` → mostrar el bloqueo inmediato **HTTP 403 Forbidden** del WAF de Caddy 2.
   - Mostrar rápidamente `https://n8n.donatrack.social` (flujo de difusión de insignias con imagen hacia Discord) y mencionar el Rate Limiting con Bucket4j (`HTTP 429` + `Retry-After`) + `autoheal`.

### Bloque 4 — Recorrida Quirúrgica por el Código (5 min)
Mostrar **4 pantallas clave del IDE** (sin scrollear código de relleno):
1. **Aislamiento Hexagonal + MongoDB:** `RutaDeReparto.java` (0 imports de framework) vs `RutaDeRepartoDocument.java` (agregado embebido + snapshot + `@CompoundIndex`) + `MongoConfig.java` (conversores Binary $\leftrightarrow$ UUID).
2. **JPA Estrategias diferenciadas:** `PersonaEntity.java` (`JOINED`) vs `NecesidadEntity.java` (`SINGLE_TABLE` + `@BatchSize`).
3. **Integración Desacoplada:** `LogisticaBrokerAdapter.java` (ACL fallback 3 niveles) + `LogisticaRabbitMQAdapter.java` (emisión cruda sin acoplarse a Notificaciones) + `RabbitMQCommonConfig.java` (`observationEnabled=true`).
4. **GraphQL + Cliente Liviano + Tests:** `DonacionGraphQLController.java` (Anti-IDOR) + `donatrack-web/pom.xml` (sin JPA ni módulos core) + resumen de los **408 tests JUnit 5**.

### Bloque 5 — Cierre (1 min)
- Resumir que el sistema no solo cumple la funcionalidad de punta a punta, sino que está **desplegado, documentado, testeado y observable en producción**, y abrir espacio a preguntas.

---

## 7. Banco de Preguntas Difíciles y Respuestas Modelo

| Pregunta probable del docente | Respuesta corta y sólida |
|---|---|
| **¿Por qué MongoDB solo en Logística y no en todo el sistema?** | Porque en Donaciones e Incentivos necesitamos integridad referencial estricta y transacciones ACID (personas, bienes, estados, puntajes). En Logística, en cambio, el patrón dominante es leer/actualizar un árbol jerárquico completo (`RutaDeReparto` → `Parada` → `Entrega` → `Comprobante`): en SQL eso costaba 6 JOINs; en MongoDB es $O(1)$ por `_id` y el documento máximo pesa ~150 KB (<1% del límite de 16 MB). |
| **¿Y si un chofer renuncia o cambia un camión, cómo auditan rutas viejas en MongoDB?** | Con el patrón **Snapshot Histórico Inmutable**: al generar la ruta embebemos patente, capacidades y legajo en `RutaDeRepartoDocument` en lugar de usar `DBRef`. Así la foto histórica del operativo no se altera. |
| **Si las entregas están embebidas dentro de rutas, ¿no hacen *full scan* al confirmar una entrega por `idDonacion`?** | No. Declaramos un **índice compuesto multikey B-Tree** (`idx_entregas_id` sobre `paradas.entregas.idEntrega`), que reduce la búsqueda de $O(N \cdot M)$ a $O(\log N)$. |
| **¿Por qué no guardan las fotos en MongoDB en Base64?** | Para no inflar los documentos hacia el límite de 16 MB ni degradar la caché WiredTiger. En producción subimos a **Supabase S3 Storage** (validando magic bytes JPEG/PNG/WEBP contra Stored XSS) y en BSON guardamos solo la URL liviana. *(Solo dejamos fallback Base64 $\le 2$ MB en entorno local sin S3).* |
| **¿Cómo aseguran que Logística no conozca a Donaciones ni a Notificaciones (regla E3)?** | `donatrack-logistica` no tiene ni Feign ni clientes HTTP salientes. Publica eventos crudos en `logistica.exchange` (RabbitMQ). `donatrack-donaciones` los consume, actualiza el estado, enriquece con contactos y publica en `donaciones.exchange` para que `donatrack-notificaciones` solo despache. |
| **¿Qué pasa si `notificaciones` o `incentivos` está caído cuando confirman una entrega?** | Como usamos **EDA con colas durables en RabbitMQ**, priorizamos **Disponibilidad sobre Consistencia Fuerte (teorema CAP / consistencia eventual en vez de 2PC)**. La entrega se confirma igual y los mensajes quedan encolados hasta que el consumidor vuelva a levantarse (apoyado por `autoheal`). |
| **¿Por qué usan `JOINED` en Personas y `SINGLE_TABLE` en Necesidades?** | `PersonaHumana` y `PersonaJuridica` tienen campos legales muy disjuntos (DNI/edad vs CUIT/razón social/rubro); `JOINED` evita columnas `NULL` masivas y preserva constraints por subtipo. `NecesidadRecurrente` y `Extraordinaria` comparten >90% de sus atributos; `SINGLE_TABLE` evita `JOIN` en la consulta más frecuente del catálogo. |
| **¿Por qué eligieron JWT HS256 y no RS256? ¿Y dónde guardan el token en el frontend?** | HS256 evita llamadas síncronas a un endpoint JWKS en cada request (mitiga latencia y *cold-starts*), validando entropía mínima de 32 bytes al arrancar en `prod`. En el navegador el JWT **nunca se guarda en `localStorage`** (evita robo por XSS): reside en `HttpSession` dentro de `donatrack-web` detrás de una cookie `JSESSIONID` `HttpOnly` + `SameSite=Lax` + CSRF. |
| **¿Por qué `donatrack-web` usa dos layouts distintos y no SLDS en la landing pública?** | Son dos perfiles de uso opuestos: la landing busca conversión, calidez y WCAG 2.1 AA con design system liviano; el backoffice necesita alta densidad operativa (tablas, modales, navegación lateral), por eso aislamos **SLDS 2.30.3 puro** en `layout-admin.html` evitando que los resets de SLDS contaminen el sitio público. |
| **¿Por qué eligieron GraphQL (Opción 2) en vez de gRPC (Opción 1)?** | Porque el dolor real del cliente en Donaciones son las consultas combinadas con filtros dinámicos (`estado`, `idDonante`, `categoriaId`), paginación y proyección variable de campos (sin crear decenas de endpoints REST). gRPC brilla en streaming interno de baja latencia; acá GraphQL resolvía mejor la flexibilidad de lectura y lo blindamos contra N+1 (`@BatchSize`) e IDOR (`personaId`). |
| **¿Qué es la "Alarma Silenciosa" y qué diferencia tiene con una alerta normal?** | Una alerta normal detecta errores `5xx` o latencia alta cuando el servicio sigue respondiendo. La **Alarma Silenciosa** detecta la ausencia total de telemetría (`up == 0` por 30s o `absent(up)` por 1 min, con `noDataState: Alerting` en Grafana), avisando si un proceso murió o dejó de reportar métricas. |
| **¿Cómo resolvieron el problema de los *cold-starts* de Render y por qué hoy están en OCI?** | En E4–E6 implementamos el patrón ACL `LogisticaBrokerAdapter` con conmutación en 3 niveles (2 instancias remotas + 1 local) y `CacheResilienteService` en Web. Para la entrega final migramos el cómputo a **Oracle Cloud ARM64 Always-On** con Docker Compose + Caddy 2, manteniendo las bases SaaS (Supabase, Atlas, CloudAMQP) para tener 0 *cold-starts* y un único punto HTTPS con WAF. |

---

## 8. Checklist Pre-Defensa (15 minutos antes)

- [ ] **Abrir y calentar pestañas** en el navegador: `donatrack.social`, `dev.donatrack.social`, `graphql.donatrack.social/graphiql`, `grafana.donatrack.social`, `n8n.donatrack.social`, GitHub y carpeta de Google Drive.
- [ ] **Verificar permisos de Google Drive** (lectura para el docente y ayudantes) y confirmar que la carpeta `04-Bocetos-UI` tenga los wireframes de Figma subidos (reemplazando el `LEEME`).
- [ ] **Verificar en `dev.donatrack.social`** que los 5 semáforos aparezcan en verde `UP`.
- [ ] **Tener 1 copia de la query GraphQL lista para pegar** en GraphiQL junto con un JWT válido en el header `Authorization: Bearer <token>`:
  ```graphql
  query ($estado: EstadoDonacion, $idDonante: ID!) {
    donaciones(estado: $estado, pagina: 0, tamanio: 5) {
      totalElementos
      totalPaginas
      contenido { id descripcion estado items { nombre cantidad categoria } }
    }
    estadisticasDonante(idDonante: $idDonante) {
      idDonante totalDonaciones donacionesEntregadas
    }
  }
  ```
- [ ] **Verificar credenciales de login en producción** (`admin`, `donante`, `beneficiaria` y `grafana.donatrack.social`) y tener una foto liviana (`.jpg`/`.png` < 1 MB) + un archivo `donantes_sample.csv` a mano en el Escritorio para la demo.
- [ ] **Plan B sin internet / caída puntual:** Docker local listo (`docker compose --profile local up -d`) y el video de respaldo (`docs/entrega-final/video/DonaTrack-Presentacion-Entrega-Final-1080p.mp4`).
- [ ] **Decidir antes del oral sobre `fix/entrega-7-p0`:** confirmar si mantienen `main` como está (demostrando Rate Limit 429 en `donatrack-web`) o si mergean esa rama para habilitar también `ApiRateLimitingFilter` y el bloqueo de rol en `/auth/register`.

---

# Referencias

### Enlaces Productivos Validados (HTTP 200)
- Aplicación Web DonaTrack (OCI + Caddy 2): https://donatrack.social
- Developer Portal & Swagger Hub Unificado: https://dev.donatrack.social
- API Gateway REST: https://api.donatrack.social
- Consola Interactiva GraphiQL: https://graphql.donatrack.social/graphiql
- Observabilidad Grafana (4 Golden Signals, Loki, Zipkin): https://grafana.donatrack.social
- Orquestación Low-Code n8n: https://n8n.donatrack.social
- Repositorio Git Oficial: https://github.com/matefernandezcc/DonaTrack

### Documentación del Proyecto Investigada
- Enunciado oficial TP Anual 2026: [`docs/enunciado/DDS-TP-Anual-2026.pdf`](../enunciado/DDS-TP-Anual-2026.pdf)
- Instructivo de Entrega Final: [`docs/enunciado/Entrega Final TP Integrador DDS.pdf`](../enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf)
- Memoria de Arquitectura (Entrega 5): [`docs/notas/arquitectura.pdf`](../notas/arquitectura.pdf) y [`docs/notas/arquitectura.md`](../notas/arquitectura.md)
- Registro de Decisiones de Arquitectura (ADRs Entrega 6): [`docs/notas/decisiones-arquitectura.md`](../notas/decisiones-arquitectura.md)
- Planilla de Justificación de Decisiones (E1–E5): [`docs/notas/Justificación Decisiones - DonaTrack - Grupo 7.xlsx`](../notas/Justificación%20Decisiones%20-%20DonaTrack%20-%20Grupo%207.xlsx)
- Guía de Demo E2E y Servicios: [`docs/DEMO-PASO-A-PASO.md`](../DEMO-PASO-A-PASO.md), [`SERVICIOS.md`](../../SERVICIOS.md), [`README.md`](../../README.md), [`PRODUCT.md`](../../PRODUCT.md)
- Paquete de Entrega Final (`driveFinal/`): [`00-Indice-y-Accesos-DonaTrack.pdf`](../driveFinal/00-Indice-y-Accesos-DonaTrack.pdf), [`Documentacion-API-DonaTrack.pdf`](../driveFinal/02-Documentacion-API/Documentacion-API-DonaTrack.pdf), [`Casos-de-Prueba-DonaTrack.pdf`](../driveFinal/05-Casos-de-Prueba/Casos-de-Prueba-DonaTrack.pdf), [`Guia-Demo-y-Operacion-DonaTrack.pdf`](../driveFinal/06-Otros-Documentos/Guia-Demo-y-Operacion-DonaTrack.pdf)
- Guías teóricas internas: [`APIGateway.md`](../notas/teorico/arquitectura/APIGateway.md), [`decisiones-arquitectura-incentivos.md`](../notas/teorico/arquitectura/decisiones-arquitectura-incentivos.md), [`Mappers.md`](../notas/teorico/arquitectura/Mappers.md), [`guia-capa-persistencia.md`](../notas/teorico/bases_de_datos/guia-capa-persistencia.md), [`ORM.md`](../notas/teorico/bases_de_datos/ORM.md), [`RabbitMQ.md`](../notas/teorico/infraestructura/RabbitMQ.md), [`seguridad_clave_discord.md`](../notas/teorico/seguridad/seguridad_clave_discord.md), [`guia_pruebas_flujo_logistica.md`](../notas/teorico/testing/guia_pruebas_flujo_logistica.md)

### Código Fuente y Configuración Auditados
- Descriptores y orquestación: [`pom.xml`](../../pom.xml), [`compose.yaml`](../../compose.yaml), [`Caddyfile`](../../Caddyfile), [`Makefile`](../../Makefile)
- Observabilidad y alertas: [`monitoring/prometheus/prometheus.yml`](../../monitoring/prometheus/prometheus.yml), [`monitoring/prometheus/alerts.yml`](../../monitoring/prometheus/alerts.yml), [`monitoring/grafana/provisioning/dashboards/donatrack-overview.json`](../../monitoring/grafana/provisioning/dashboards/donatrack-overview.json)
- Scripts de persistencia políglota: [`database/init.sql`](../../database/init.sql), [`database/local-seed-data.sql`](../../database/local-seed-data.sql), [`database/mongo-init.js`](../../database/mongo-init.js)
- Automatización n8n: [`n8n/workflows/workflows.json`](../../n8n/workflows/workflows.json)
- Módulos Java auditados: [`donatrack-common`](../../donatrack-common), [`donatrack-donaciones`](../../donatrack-donaciones), [`donatrack-logistica`](../../donatrack-logistica), [`donatrack-incentivos`](../../donatrack-incentivos), [`donatrack-notificaciones`](../../donatrack-notificaciones), [`donatrack-auth`](../../donatrack-auth), [`donatrack-web`](../../donatrack-web)
