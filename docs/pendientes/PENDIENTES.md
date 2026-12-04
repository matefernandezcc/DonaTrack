# 📋 Lista Maestra Consolidada de Tareas Pendientes — DonaTrack

**Proyecto:** DonaTrack (Trabajo Práctico Anual K3002 — UTN FRBA)  
**Última Actualización:** 4 de Diciembre de 2026  
**Rama de Trabajo:** `fix/entrega-7-p0` (basada en `dev`)  
**Enunciados de Referencia:** [`DDS-TP-Anual-2026.pdf`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/enunciado/DDS-TP-Anual-2026.pdf) · [`Entrega Final TP Integrador DDS.pdf`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf)

---

## 1. Resumen Ejecutivo

- **Entregas 1 a 6:** Implementadas, integradas y desplegadas en **Oracle Cloud Infrastructure (OCI ARM64)** detrás de **Caddy 2** (`donatrack.social`, `dev.donatrack.social`, `api.donatrack.social`).
- **Seguridad P0 (Auditoría SecOps):** Todos los hallazgos críticos P0 fueron remediados y cubiertos por tests unitarios/integración (Mock SSO aislado, `/admin/usuarios/**` protegido, fail-closed M2M, validación de entropía en `prod`, CSRF, Anti-IDOR en REST y GraphQL, `AuthDataSeeder` perfilado, magic bytes S3, CSP/HSTS/WAF).
- **Entrega 7 (Observabilidad y Seguridad):** Core técnico y documentación principal **completados** (Prometheus, Grafana + Alertas RNF/Alarma Silenciosa, Loki + Promtail, Zipkin + Brave HTTP/AMQP, Docker Autoheal, Rate Limiting en Web y APIs/Auth/GraphQL, GraphQL + GraphiQL). Restan solo ajustes menores P1/P2 y el empaquetado de la Entrega Final (Google Drive + video).

---

## 2. Estado de Bloques Cerrados (P0 Seguridad + Entrega 7 Core + Documentación)

### ✅ Bloque A — Seguridad P0 & Hardening (Completado)
- [x] **P0-1:** Aislamiento de Mock SSO en `MockSsoController` con `@Profile({"local", "test", "dev"})`.
- [x] **P0-2:** Protección de `/admin/usuarios/**` con `hasAnyRole("ADMIN", "INTERNAL_SERVICE")` en `donatrack-auth`.
- [x] **P0-3:** Eliminación de credenciales productivas hardcodeadas en properties y manejo vía `.env`.
- [x] **P0-4:** Política fail-closed por defecto (`DONATRACK_SECURITY_ENABLED:true`) y `@ConditionalOnMissingBean(SecurityFilterChain.class)`.
- [x] **P0-5:** Validación fail-closed de entropía de `INTERNAL_API_KEY` y `JWT_SECRET` en perfil `prod` (`CredencialesEntropiaValidator`).
- [x] **P0-6:** Protección CSRF habilitada con `CookieCsrfTokenRepository` en `donatrack-web`.
- [x] **P0-7:** Protección Anti-IDOR / BOLA en REST (`DonacionController`, `AuthController`) y GraphQL (`DonacionGraphQLController` con resolución de `personaId` + `GraphQLExceptionResolver`).
- [x] **P0-8:** `AuthDataSeeder` restringido a `@Profile({"local", "dev", "test"})`.
- [x] **P1-1 / P1-2 / P1-3 / P1-4 / P1-5 / P1-6:** Validación de magic bytes en S3 (`SupabaseS3StorageAdapter`), sanitización de `Referer` en `AdminController`, `show-details=when-authorized`, cabeceras OWASP + CSP + Caddy WAF, CORS restringido a `${WEB_URL}` y logs estructurados JSON UTC sin `System.out`.

### ✅ Bloque B — Entrega 7: Observabilidad, Resiliencia, Rate Limiting y GraphQL (Completado)
- [x] **Métricas y Alertas:** `/actuator/prometheus` con histogramas HTTP en los 6 servicios, Prometheus v3.3.0 (`:9090`), Grafana v12.0.0 (`grafana.donatrack.social`) con dashboard `donatrack-overview.json` (4 Golden Signals) y alertas RNF + Alarma Silenciosa.
- [x] **Trazabilidad Distribuida y Logs:** Micrometer Tracing + Brave + Zipkin v3.4 (`:9411`) con propagación HTTP y RabbitMQ (`setObservationEnabled(true)`), más Promtail + Loki v2.9.8 (`:3100`) y salto directo `traceId` → Zipkin.
- [x] **Monitoreo Proactivo y Autorestart:** Healthchecks `wget` en `/actuator/health` + `willfarrell/autoheal` (`autoheal=true`) en los 6 servicios.
- [x] **Rate Limiting Integral:** `RateLimitingFilter` en `donatrack-web` (60 rpm) y `ApiRateLimitingFilter` en `donatrack-common` (120 rpm API/GraphQL y 20 rpm estricto en `/auth/login` y registro, con exención M2M `X-Service-Key`).
- [x] **Web Service GraphQL (Opción 2):** `donaciones.graphqls`, `DonacionGraphQLController`, `GraphQLExceptionResolver`, `@BatchSize` sin N+1, colección Bruno, GraphiQL en `graphql.donatrack.social` y suite `@GraphQlTest`.
- [x] **Documentación de Entrega 7:** Actualizados [`entrega-7-observabilidad-seguridad.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/notas_y_borradores/entrega-7-observabilidad-seguridad.md), [`README.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/README.md), [`SERVICIOS.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/SERVICIOS.md), [`DEMO-PASO-A-PASO.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/DEMO-PASO-A-PASO.md) y creada la propuesta revisada [`DonaTrack-Diagrama-Componentes-y-Despliegue-Entrega7-propuesta.puml`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue-Entrega7-propuesta.puml).

---

## 3. Pendientes Restantes (Opcionales P1/P2 + Empaquetado Entrega Final)

### 🟡 Mejoras Técnicas Menores (P1)
- [ ] **Definir reemplazo del Diagrama Oficial PlantUML:** Revisar [`DonaTrack-Diagrama-Componentes-y-Despliegue-Entrega7-propuesta.puml`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue-Entrega7-propuesta.puml) y, una vez aprobado, reemplazar [`DonaTrack-Diagrama-Componentes-y-Despliegue.puml`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue.puml).
- [ ] **Orden de `WebObservabilityMdcFilter` (`donatrack-web`):** Ajustar su ejecución para que corra después de `SecurityContextHolderFilter` y registre el usuario autenticado real (en lugar de `anonymous`) en los logs de `donatrack-web`.
- [ ] **Propagación de trazas en OpenFeign:** Incorporar `io.github.openfeign:feign-micrometer` en `donatrack-donaciones` y `donatrack-incentivos` para propagar `traceId`/`spanId` en llamadas Feign internas.

### 🔵 Deuda Técnica (P2)
- [ ] Validar entropía de `JWT_SECRET` / `INTERNAL_API_KEY` al arrancar `donatrack-web` en perfil `prod` (actualmente solo corre en los módulos que importan `donatrack-common`).
- [ ] Evaluar `N8N_BLOCK_ENV_ACCESS_IN_NODE=true` en `compose.yaml` si los workflows actuales dejan de leer variables vía `$env`.
- [ ] Job `@Scheduled` de limpieza de códigos SSO expirados en memoria en `AuthService.java`.

### 📦 Checklist de Entrega Final ([`Entrega Final TP Integrador DDS.pdf`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf))
- [ ] **Parte 1 (Carpeta Google Drive):** Consolidar diagramas exportados (Casos de Uso, Clases, DER, Secuencia, Componentes y Despliegue), documentación de API, justificaciones de diseño, bocetos UI y casos de prueba.
- [ ] **Parte 2 (Código y scripts BD):** Verificar enlace a Git actualizado (`main`/`dev`) y scripts [`database/init.sql`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/database/init.sql), [`database/local-seed-data.sql`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/database/local-seed-data.sql) y [`database/mongo-init.js`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/database/mongo-init.js).
- [ ] **Parte 3 (Software desplegado):** Verificar acceso público a `https://donatrack.social`, `https://dev.donatrack.social`, `https://graphql.donatrack.social/graphiql` y `https://grafana.donatrack.social`.
- [ ] **Parte 4 (Video de presentación):** Grabar repaso de requerimientos/diseño/stack, demo del producto desplegado y recorrida por el código (arquitectura, integración, persistencia y observabilidad).

---

# Referencias
- [`README.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/README.md)
- [`SERVICIOS.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/SERVICIOS.md)
- [`docs/DEMO-PASO-A-PASO.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/DEMO-PASO-A-PASO.md)
- [`docs/notas_y_borradores/entrega-7-observabilidad-seguridad.md`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/notas_y_borradores/entrega-7-observabilidad-seguridad.md)
