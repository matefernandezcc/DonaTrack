# 🎬 Guión de Video de Presentación — Entrega Final DonaTrack (Parte 4)

**Duración recomendada:** 12 a 15 minutos (ágil, enfocado en decisiones de diseño, flujos diferenciales y código real).  
**Criterios obligatorios del enunciado ([`Entrega Final TP Integrador DDS.pdf`](../enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf)):**
1. Repaso por requerimientos, diseño, decisiones (mostrando documentación) y resumen del stack tecnológico.
2. Demo del producto desplegado (mostrando partes clave y claramente diferentes, sin repetir flujos idénticos).
3. Recorrida por el código (arquitectura, integración de componentes, persistencia y organización).

---

## ✅ Preparación Previa antes de Grabar (Checklist de 2 minutos)

- Tener abiertas las pestañas del navegador (en ventana limpia):
  1. `https://donatrack.social` (Portal Público + Login)
  2. `https://dev.donatrack.social` (Developer Portal / Swagger Hub)
  3. `https://graphql.donatrack.social/graphiql` (GraphiQL con query lista)
  4. `https://grafana.donatrack.social` (Dashboard 4 Golden Signals + Loki/Zipkin)
  5. `https://lucid.app/lucidchart/9c714d54-d357-4b30-bec0-bf22dbca2003/edit?invitationId=inv_e1b331a9-2e4d-4ad1-9950-03039fc83537&page=urVHmVP9Pdmg#` (Diagrama de Componentes y Despliegue)
  6. `https://www.figma.com/design/YPDsvLjqsSUo56IJyRthpW/DonaTrack---UI-wireframes?node-id=0-1&p=f` (Wireframes Figma)
- Tener abierto el IDE en el repositorio `DonaTrack` con los archivos del **Bloque 3** listos en pestañas.
- Tener a mano un archivo CSV de prueba ([`docs/enunciado/CSV/donantes_sample.csv`](../enunciado/CSV/donantes_sample.csv)) y una imagen PNG/JPG pequeña para simular un comprobante de entrega.

---

## 🧭 Bloque 1 — Requerimientos, Diseño, Decisiones y Stack Tecnológico (00:00 – 03:30)

### Qué mostrar en pantalla
1. **Lucidchart (página `Componentes y Despliegue`)** o `04-Diagramas-Secuencia-Componentes-Despliegue/DonaTrack-Diagrama-Componentes-y-Despliegue.png`.
2. Breve vistazo a **Figma** (bocetos iniciales) y a `06-Justificaciones-de-Diseno/decisiones-arquitectura.md` + `03-Modelo-de-Datos-DER/` (comparando `DER-Donaciones.png` vs `DER-Logistica.png`).

### Puntos clave a explicar
- **Problema y alcance (UTN Solidaria):** Trazabilidad integral de donaciones materiales desde la recepción en depósito y segmentación por subcategoría, hasta matchmaking, logística de entregas con comprobantes fotográficos, gamificación de donantes y notificaciones multicanal.
- **Decisiones arquitectónicas centrales (Trade-offs):**
  - **Microservicios + Arquitectura Hexagonal + DDD:** 6 servicios independientes (`web`, `auth`, `donaciones`, `incentivos`, `logistica`, `notificaciones`) + librería compartida `donatrack-common`.
  - **Persistencia Políglota:** PostgreSQL 15 en Supabase con 4 schemas aislados (`donaciones`, `incentivos`, `notificaciones`, `auth`) donde prima integridad referencial/ACID, vs **MongoDB 7.0 (Atlas)** en `donatrack-logistica` para recuperar rutas completas con paradas y snapshot histórico de camión/chofer en $O(1)$ sin JOINs + **Supabase S3 Storage** para remitos.
  - **Cliente Liviano SSR Dual (`donatrack-web`):** Thymeleaf sin dependencias de BD; layout público moderno separado estrictamente del backoffice administrativo en **Salesforce Lightning Design System (SLDS 2.30.3)**, con JWT almacenado server-side en `HttpSession` (inmune a robo por XSS).
  - **Despliegue y Seguridad (E6–E7):** Migración desde Render Free Tier hacia **Oracle Cloud (OCI ARM64 Always-On) + Caddy v2** (Auto-HTTPS Let's Encrypt, WAF y API Gateway), seguridad *fail-closed* con validación de entropía, Rate Limiting en 2 capas (Bucket4j) y Observabilidad completa (Prometheus, Grafana, Loki, Zipkin, Autoheal).
- **Resumen del Stack:** Java 21, Spring Boot 3.5, Maven multi-módulo, Thymeleaf + SLDS, Spring for GraphQL, PostgreSQL/JPA, MongoDB/ODM, RabbitMQ/CloudAMQP, n8n, Docker Compose, Caddy v2, Prometheus/Grafana/Loki/Zipkin.

---

## 🚀 Bloque 2 — Demo del Producto Desplegado (03:30 – 09:30)

> **Regla del enunciado:** *No repasar el 100% del producto ni repetir ABM idénticos; mostrar partes clave que evidencien distintas técnicas y soluciones.*

### Escena 2.1 — Portal Público, Impacto, Mapa y Auth/SSO (~1 min)
- Mostrar `https://donatrack.social`: landing institucional, métricas de impacto, mapa interactivo de entregas y calculador/rastreo de remito (SVG digital).
- Mostrar el login (soporte local + OAuth2 SSO Google/GitHub) e iniciar sesión como **Donante** (o mostrar la diferencia visual inmediata entre layout público y backoffice SLDS).

### Escena 2.2 — Flujo Diferencial 1: Donante + Gamificación + GraphQL (~1.5 min)
- En `/app/donante`: mostrar misiones secuenciales, progreso, insignias y alta o seguimiento de donaciones.
- Cambiar a `https://graphql.donatrack.social/graphiql`: ejecutar una query paginada `donaciones(estado: ENTREGADA, pagina: 0, tamanio: 5)` + `estadisticasDonante` mostrando la proyección selectiva de campos y mencionar la protección **Anti-IDOR** (un donante no puede consultar el `idDonante` de otro).

### Escena 2.3 — Flujo Diferencial 2: Backoffice Admin SLDS + Matchmaking + CSV + Logística (~2 min)
- Iniciar sesión como **Administrador** (`/app/admin` en SLDS puro):
  - Mostrar brevemente **Matchmaking** (estrategias `CompatibilidadSemantica` / `PrioridadASubAtendidos`) y confirmación de asignación.
  - Mostrar la **Importación Masiva CSV** (explicando soporte para +10.000 filas con deduplicación por email).
  - Mostrar **Logística / Rutas** (flota en MongoDB) y confirmar una entrega o mostrar el flujo de comprobante con validación de magic bytes en **Supabase S3** + difusión automática en **n8n / Discord**.

### Escena 2.4 — Flujo Diferencial 3: Developer Portal Swagger & Observabilidad en Vivo (~1.5 min)
- Mostrar `https://dev.donatrack.social` (Swagger Hub unificado y healthchecks en vivo de los 5 microservicios).
- Mostrar `https://grafana.donatrack.social`:
  - Tablero **4 Golden Signals** (Tráfico RPS, Errores 4xx/5xx, Latencia p95, Saturación JVM/Hikari) y reglas de alerta (incluyendo la **Alarma Silenciosa**).
  - Explorar un log JSON en **Loki** con `traceId` y hacer el salto a la traza distribuida en **Zipkin** (mostrando la propagación de punta a punta desde `donatrack-web` pasando por microservicios y RabbitMQ).

---

## 💻 Bloque 3 — Recorrida por el Código (09:30 – 14:30)

Mostrar el proyecto en el IDE en 4 paradas concretas (1 minuto por parada):

### Parada 1 — Organización Multi-Módulo y Arquitectura Hexagonal
- Abrir [`pom.xml`](../../pom.xml) (mostrar los 7 submódulos + `donatrack-common`).
- Abrir estructura de `donatrack-donaciones`:
  - `domain/` (entidades puras y patrones Strategy: [`CompatibilidadSemantica.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/domain/entities/roles/strategyAdministrador/asignador/CompatibilidadSemantica.java) / `Segmentador`).
  - `application/` (casos de uso).
  - `infrastructure/adapters/in` (REST + [`DonacionGraphQLController.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/in/graphql/DonacionGraphQLController.java)) y `infrastructure/adapters/out` (JPA, RabbitMQ, Feign).

### Parada 2 — Integración entre Componentes (Síncrona + Asíncrona)
- **Broker con Fallback + OpenFeign:** Mostrar [`LogisticaBrokerAdapter.java`](../../donatrack-donaciones/src/main/java/com/donatrack/donaciones/infrastructure/adapters/out/client/logistica/LogisticaBrokerAdapter.java) (invocación remota con fallback transparente y propagación de trazas vía `feign-micrometer`).
- **Event-Driven con RabbitMQ + Tracing:** Mostrar [`RabbitMQCommonConfig.java`](../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/config/RabbitMQCommonConfig.java) (`setObservationEnabled(true)`) y un listener como `EntregaRealizadaRabbitMQListener`.

### Parada 3 — Relación con la Persistencia (Políglota: JPA vs MongoDB)
- **PostgreSQL / JPA:** Mostrar herencia `JOINED` (`PersonaEntity` / `PersonaHumanaEntity`) y `SINGLE_TABLE` (`NecesidadEntity` / `NecesidadRecurrenteEntity`) + `@BatchSize` para evitar N+1 en GraphQL.
- **MongoDB / ODM:** Mostrar [`RutaDeRepartoDocument.java`](../../donatrack-logistica/src/main/java/com/donatrack/logistica/infrastructure/adapters/out/persistence/documents/RutaDeRepartoDocument.java) (agregado raíz con paradas embebidas y snapshot inmutable del camión/chofer) y los scripts en [`database/init.sql`](../../database/init.sql) y [`database/mongo-init.js`](../../database/mongo-init.js).

### Parada 4 — Seguridad Transversal, Rate Limiting y Tests Automatizados
- Mostrar en `donatrack-common`: [`ServiceSecurityFilter.java`](../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/security/ServiceSecurityFilter.java), [`ApiRateLimitingFilter.java`](../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/security/ApiRateLimitingFilter.java) y [`CredencialesEntropiaValidator.java`](../../donatrack-common/src/main/java/com/donatrack/common/infrastructure/security/CredencialesEntropiaValidator.java).
- Mostrar [`Caddyfile`](../../Caddyfile) (Auto-TLS, WAF y headers OWASP) y cerrar mencionando la suite de **464 tests automatizados en verde** (JUnit 5, Mockito, `@GraphQlTest`, Spring Security).

---

## 🎯 Cierre (14:30 – 15:00)
- Recordar los 4 enlaces entregados (Drive, GitHub, `donatrack.social` y este video) y agradecer a la cátedra.

---

# Referencias

- [`docs/enunciado/Entrega Final TP Integrador DDS.pdf`](../enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf)
- [`docs/DEMO-PASO-A-PASO.md`](../DEMO-PASO-A-PASO.md)
- [`docs/entrega-final/README-INDICE-ENTREGA-FINAL.md`](README-INDICE-ENTREGA-FINAL.md)
