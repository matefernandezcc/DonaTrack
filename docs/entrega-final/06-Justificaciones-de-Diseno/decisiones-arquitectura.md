# DonaTrack — Registro de Decisiones de Arquitectura (ADR)
## Entrega 6: Cliente Liviano (SSR), Arquitectura Distribuida y Seguridad

---

## 1. Contexto y Objetivos

Para la **Entrega 6** del proyecto **DonaTrack** (*Interfaz de Usuario y Arquitectura MVC*), el sistema transiciona de un esquema de backend orientado puramente a APIs REST hacia un ecosistema distribuido completo que provee:
1. Una interfaz de usuario accesible, responsive y usable bajo las heurísticas de Nielsen y normas WCAG 2.1 AA.
2. Un cliente liviano desacoplado basado en Renderizado del Lado del Servidor (SSR) con Spring Boot y **Thymeleaf**.
3. Un servicio dedicado de Autenticación (`donatrack-auth`) con soporte para Single Sign-On (SSO / Social Login con Google y GitHub) y emisión de JSON Web Tokens (JWT).
4. Un despliegue optimizado y particionado en dos cuentas de **Render** para balancear límites de recursos (Free Tier) y desacoplar la capa de interacción de la capa de procesamiento de datos pesada.

---

## 2. Decisiones Arquitectónicas Formales

### ADR-01: Desacoplamiento del Cliente Liviano (`donatrack-web`)

- **Estado:** Aceptado.
- **Contexto:** Inicialmente el repositorio contaba con un módulo agregador (`donatrack-server`) que agrupaba todos los microservicios en un único artefacto ejecutable.
- **Decisión:** Se crea un microservicio dedicado e independiente denominado `donatrack-web`. Este módulo:
  - **No** incluye dependencias Maven a los módulos de dominio de negocio (`donatrack-donaciones`, `donatrack-logistica`, etc.) ni a drivers de base de datos relacionales/documentales.
  - Actúa estrictamente como **BFF (Backend-For-Frontend) / Cliente Liviano SSR**.
  - Consume las APIs REST remotas y locales utilizando el cliente síncrono moderno `RestClient` de Spring Boot 3.5.
- **Consecuencias Positivas:**
  - El artefacto Docker resultante es sumamente liviano (arranque rápido y bajo consumo de memoria RAM en Render).
  - Aislamiento estricto de responsabilidades: los cambios en la UI o en los controladores web no impactan en la compilación ni estabilidad de los servicios de negocio.

---

### ADR-02: Estrategia Dual de UI y Aislamiento Estricto de Layouts

- **Estado:** Aceptado.
- **Contexto:** La plataforma requiere dos experiencias de usuario radicalmente distintas:
  1. *Pública:* Portal de donaciones, historia visual de impacto, catálogo de necesidades, ranking y landing institucional accesible a donantes y público general.
  2. *Administrativa (Backoffice):* Gestión operativa de flotas de camiones, logística de envíos, asignación por matchmaking, auditoría de vencimientos y carga masiva.
- **Decisión:** Implementar dos layouts de Thymeleaf 100% aislados a nivel CSS y componentes:
  - **`layout-public.html` (Experiencia Pública / E-Commerce):**
    - Enfoque visual moderno, dinámico y amigable.
    - Carga únicamente las hojas de estilo personalizadas (`variables.css`, `base.css`, `components.css`, `sections.css`).
    - **Prohibición estricta de cargar Salesforce Lightning Design System (SLDS):** Evita la sobreescritura de estilos globales (`html`, `body`, tipografía base) y el sangrado de estilos.
    - Incluye la pantalla de **Login y Registro** dentro de este entorno para maximizar la conversión y la estética visual moderna.
  - **`layout-admin.html` (Backoffice Administrativo - SLDS Puro):**
    - Uso estricto de **Salesforce Lightning Design System (SLDS 2.30.3)** oficial.
    - **Regla de oro:** No inventar clases CSS personalizadas ni prefijos `dt-*` sobre componentes nativos de SLDS. Se utilizan directamente los **HTML Blueprints oficiales** para:
      - Global Header y Navbar (`slds-global-header`).
      - Navegación lateral por rol (`slds-nav-vertical`).
      - Encabezados de página (`slds-page-header`).
      - Tablas de datos de alta densidad (`slds-table`, `slds-table_bordered`).
      - Modales accesibles (`slds-modal`, `slds-backdrop`).
      - Notificaciones y alertas contextuales (`slds-notify_toast`).
    - Única excepción permitida: hoja de estilos para la librería de mapas Leaflet (`leaflet.css`).
- **Consecuencias Positivas:** Garantiza consistencia corporativa en el backoffice sin limitar la flexibilidad y calidez visual de la web pública.

---

### ADR-03: Esquema de Autenticación Centralizada, JWT y SSO

- **Estado:** Aceptado.
- **Contexto:** Se requiere autenticación segura, soporte para roles (`ADMIN`, `DONANTE`, `BENEFICIARIA`), integración de Social Login (Google y GitHub) y consumo seguro de las APIs de negocio.
- **Decisión:**
  1. **Servicio Central `donatrack-auth`:**
     - Maneja el repositorio de credenciales de usuario y el intercambio OAuth2 con proveedores externos.
     - Expone endpoints:
       - `POST /auth/login`: Autenticación tradicional mediante usuario y contraseña.
       - `POST /auth/token/exchange`: Intercambio de códigos temporales de un solo uso emitidos tras el flujo de Social Login hacia el cliente web.
       - `GET /auth/me`: Verificación de identidad y roles del token activo.
  2. **Firma Simétrica HS256 (HMAC-SHA256):**
     - Se opta por una clave simétrica compartida (`JWT_SECRET` $\ge$ 256 bits) distribuida vía variables de entorno a todos los microservicios.
     - **Justificación técnica:** Evita llamadas de red síncronas en tiempo de ejecución para descarga de claves públicas (JWKS endpoint) hacia `donatrack-auth`, mitigando fallos por cold-start o límites de tiempo de espera en instancias Free Tier de Render.
  3. **Seguridad de Sesión y Almacenamiento:**
     - El cliente Thymeleaf (`donatrack-web`) retiene el JWT dentro de la `HttpSession` del servidor (almacenado en memoria o repositorio seguro).
     - La comunicación navegador-servidor se gestiona a través de una cookie estándar de sesión `JSESSIONID` marcada con flags `HttpOnly`, `SameSite=Lax` y `Secure` (en producción).
     - El token JWT **nunca** se expone en el LocalStorage ni en scripts accesibles por JavaScript del navegador, erradicando vectores de ataque XSS para el token.
  4. **Seguridad Inter-Servicios (Broker Feign ACL):**
     - Para las llamadas directas máquina-a-máquina (ej. Donaciones consultando Logística o Incentivos notificando Donaciones), se incorpora la cabecera `X-Service-Key` validada por `ServiceKeyFilter` mediante un secreto de infraestructura (`INTERNAL_API_KEY`).
  5. **Política Fail-Closed por Defecto:**
     - Cada microservicio incorpora la propiedad `donatrack.security.enabled=${DONATRACK_SECURITY_ENABLED:true}` (política *fail-closed* por defecto tras el hardening P0), complementada por validación de entropía de `JWT_SECRET` e `INTERNAL_API_KEY` al arrancar en perfil `prod` (`CredencialesEntropiaValidator` y `WebCredencialesEntropiaValidator`).

---

### ADR-04: Estrategia de Despliegue Distribuido Inicial en Render y SaaS Externos *(Evolucionada por ADR-05)*

- **Estado:** Reemplazado en cómputo por **ADR-05 (Oracle Cloud OCI ARM64)**; se mantiene la capa de datos SaaS administrada.
- **Contexto:** El despliegue de múltiples microservicios en una única cuenta de Render colapsa los límites de memoria y horas activas del plan gratuito.
- **Decisión:**
  - **Partición en Dos Cuentas de Cómputo (Render):**
    - **Cuenta 1 (Compañero):** Aloja el procesamiento intensivo y el núcleo de datos del negocio:
      - `donatrack-donaciones` (Puerto 8000)
      - `donatrack-incentivos` (Puerto 8001)
      - `donatrack-notificaciones` (Puerto 8003)
    - **Cuenta 2 (Nuestra):** Aloja la capa de interacción, seguridad y logística:
      - `donatrack-web` (Cliente Liviano SSR Thymeleaf, Puerto 8080)
      - `donatrack-auth` (Servidor de Identidad y JWT, Puerto 8004)
      - `donatrack-logistica` (Servicio Logístico único activo, Puerto 8002)
  - **Unificación de Instancia de Logística:** Se apaga la réplica redundante de Logística en la Cuenta 1; la instancia de la Cuenta 2 asume la titularidad oficial de toda la gestión de rutas, camiones y choferes.
  - **Aislamiento de Bases de Datos SaaS:** Las bases de datos persisten en servicios externos dedicados y no en contenedores efímeros de Render:
    - **PostgreSQL:** Instancia administrada en **Supabase** (schemas `donaciones`, `logistica`, `incentivos`, `notificaciones` y nuevo schema `auth`).
    - **MongoDB:** Cluster administrado en **MongoDB Atlas** (base `donatrack_logistica`).
    - **RabbitMQ:** Broker administrado en la nube con **CloudAMQP**.
    - **Automatización & Webhooks:** Instancia de **n8n**.
- **Consecuencias Positivas:** Se optimiza el uso de CPU/RAM de Render, cada servicio escala o reinicia de forma independiente, y la capa de datos permanece inmutable y compartida sin importar qué instancia se suspenda.

---

### ADR-05: Consolidación Productiva en Oracle Cloud (OCI ARM64) + Caddy 2 (Auto-TLS, WAF y API Gateway)

- **Estado:** Aceptado (Despliegue Final Vigente).
- **Contexto:** El plan gratuito de Render introduce *cold-starts* de 40–60 segundos y limitaciones de memoria que degradan la experiencia SSR y dificultan ejecutar un stack completo de observabilidad (Prometheus, Grafana, Loki, Zipkin y n8n).
- **Decisión:** Migrar el cómputo de los 6 microservicios y la infraestructura de soporte a una VM **Oracle Cloud Infrastructure (OCI ARM64 Always-On)** orquestada con Docker Compose detrás de **Caddy 2**, manteniendo las bases de datos y mensajería administradas (Supabase PostgreSQL + S3 Storage, MongoDB Atlas, CloudAMQP).
  - Subdominios unificados bajo `PUBLIC_DOMAIN` (`donatrack.social`): portal web (`donatrack.social`), Developer Portal (`dev.donatrack.social`), API Gateway (`api.donatrack.social`), GraphQL (`graphql.donatrack.social`), Grafana (`grafana.donatrack.social`) y n8n (`n8n.donatrack.social`).
  - Caddy 2 gestiona certificados TLS automáticos con Let's Encrypt, cabeceras OWASP y reglas WAF perimetrales.
- **Consecuencias Positivas:** Eliminación de *cold-starts*, latencia estable, HTTPS automático en todos los subdominios y coexistencia del stack completo de observabilidad y automatización.

---

### ADR-06: Observabilidad Integral, Rate Limiting en Dos Capas e Interfaz GraphQL (Entrega 7)

- **Estado:** Aceptado.
- **Contexto:** Se requiere visibilidad operativa de punta a punta en arquitectura distribuida (métricas, logs, trazas y alertas ante caídas silenciosas), control de abusos de tráfico y consultas flexibles sobre el dominio de donaciones.
- **Decisión:**
  1. **Observabilidad:** Micrometer + Prometheus v3.3.0 (histogramas HTTP), Grafana v12.0.0 (tablero de los 4 Golden Signals + Alarma Silenciosa `noDataState: Alerting`), Loki v2.9.8 + Promtail (logs JSON UTC correlacionados con `traceId`/`requestId`), Micrometer Tracing/Brave + Zipkin v3.4 (propagación HTTP, OpenFeign con `feign-micrometer` y RabbitMQ con `setObservationEnabled(true)`) y `willfarrell/autoheal` sobre healthchecks nativos `wget`.
  2. **Rate Limiting Dual:** Bucket4j 8.10 + Caffeine en `donatrack-web` (`60 rpm`) y en `donatrack-common` (`120 rpm` general en APIs/GraphQL y `20 rpm` anti fuerza bruta en `/auth/login`, `/auth/register`, `/auth/token/exchange`), devolviendo HTTP `429` + `Retry-After`.
  3. **GraphQL con Anti-IDOR:** Endpoint `POST /graphql` en `donatrack-donaciones` con filtros dinámicos, paginación, `@BatchSize` para evitar N+1, control de titularidad `personaId` y `GraphQLExceptionResolver`.
- **Consecuencias Positivas:** Diagnóstico en segundos desde un log de Loki hasta la traza completa en Zipkin, protección efectiva contra abuso de tráfico y consultas flexibles sin *over-fetching*.

---

## 3. Matriz de Variables de Entorno y Conectividad

| Servicio | Variable | Propósito | Entorno |
| :--- | :--- | :--- | :--- |
| **Todos** | `JWT_SECRET` | Clave secreta compartida (HS256) | Compartido |
| **Todos** | `INTERNAL_API_KEY` | Clave de autenticación inter-servicio (`X-Service-Key`) | Compartido |
| **Todos** | `DONATRACK_SECURITY_ENABLED` | Activa/Desactiva el filtro estricto de JWT (`true`/`false`) | Producción |
| **donatrack-web** | `AUTH_URL` | URL base del microservicio `donatrack-auth` | Cuenta 2 |
| **donatrack-web** | `DONACIONES_URL` | URL base de `donatrack-donaciones` | Cuenta 1 |
| **donatrack-web** | `INCENTIVOS_URL` | URL base de `donatrack-incentivos` | Cuenta 1 |
| **donatrack-web** | `LOGISTICA_URL` | URL base de `donatrack-logistica` | Cuenta 2 |
| **donatrack-web** | `NOTIFICACIONES_URL` | URL base de `donatrack-notificaciones` | Cuenta 1 |
| **donatrack-auth** | `WEB_URL` | URL base del frontend para redirección post-OAuth2 | Cuenta 2 |
| **donatrack-auth** | `GOOGLE_CLIENT_ID` / `_SECRET` | Credenciales de Google OAuth 2.0 | Cuenta 2 |
| **donatrack-auth** | `GITHUB_CLIENT_ID` / `_SECRET` | Credenciales de GitHub OAuth App | Cuenta 2 |
| **donatrack-donaciones**| `LOGISTICA_URL_REMOTA` | Apunta a la instancia única activa de Cuenta 2 | Cuenta 1 |

---

## 4. Diagrama de Flujo de Interacción Distribuida

```mermaid
sequenceDiagram
    autonumber
    actor Donante as Usuario (Navegador)
    participant Web as donatrack-web (Cuenta 2)
    participant Auth as donatrack-auth (Cuenta 2)
    participant Donaciones as donatrack-donaciones (Cuenta 1)
    participant Logistica as donatrack-logistica (Cuenta 2)
    participant Incentivos as donatrack-incentivos (Cuenta 1)

    Note over Donante,Auth: Flujo de Autenticación
    Donante->>Web: GET /login (Layout Público)
    Donante->>Auth: Credenciales o Social Login
    Auth-->>Web: Emite JWT (Roles + personaId)
    Web->>Web: Almacena JWT en HttpSession cifrada
    Web-->>Donante: 302 Redirección a Backoffice / Panel

    Note over Donante,Incentivos: Operación en Backoffice (SLDS)
    Donante->>Web: GET /app/admin/camiones (Layout Admin SLDS)
    Web->>Logistica: GET /api/camiones [Bearer JWT]
    Logistica-->>Web: 200 OK (Lista de Camiones)
    Web-->>Donante: Renderiza Vista HTML con Blueprint SLDS Data Table

    Donante->>Web: POST /app/donaciones/nueva
    Web->>Donaciones: POST /api/recepciones [Bearer JWT]
    Donaciones->>Logistica: POST /api/planificacion/items [X-Service-Key]
    Donaciones->>Incentivos: POST /donantes/{id}/actividad [X-Service-Key]
    Incentivos-->>Donaciones: 200 OK
    Donaciones-->>Web: 200 OK
    Web-->>Donante: Redirige con Toast SLDS de éxito
```

