# 📋 Lista Maestra Consolidada de Tareas Pendientes — DonaTrack

**Proyecto:** DonaTrack (Trabajo Práctico Anual K3002 — UTN FRBA)  
**Última Actualización:** 9 de Diciembre de 2026  
**Rama de Trabajo:** `fix/entrega-7-p0` (lista para revisión y merge a `dev`/`main`)  
**Enunciados de Referencia:** [`DDS-TP-Anual-2026.pdf`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/enunciado/DDS-TP-Anual-2026.pdf) · [`Entrega Final TP Integrador DDS.pdf`](file:///c:/Users/asus/OneDrive/Escritorio/FACULTAD%20MAX/DonaTrack/docs/enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf)

---

## 1. Resumen Ejecutivo

- **Entregas 1 a 7:** 100% implementadas, integradas, documentadas y verificadas con **464/464 tests automatizados en verde (`BUILD SUCCESS`)**.
- **Seguridad P0/P1/P2 (Auditoría SecOps):** Todos los hallazgos críticos P0 (8/8), P1 (8/8) y mejoras técnicas P1/P2 fueron cerrados y cubiertos por tests. Las credenciales históricas del reporte [`AUDITORIA_SEGURIDAD.md`](AUDITORIA_SEGURIDAD.md) fueron rotadas y redactadas.
- **Entrega Final:** Paquete documental completo armado en [`docs/entrega-final/`](../entrega-final/README-INDICE-ENTREGA-FINAL.md) (todos los `.puml` + `.png` + exportaciones de Lucidchart + API + Casos de Prueba + Scripts de BD + Guión del Video). Solo restan las 3 acciones manuales finales del equipo: **revisar/mergear a `dev`, subir `docs/entrega-final/` a Google Drive y grabar el video**.

---

## 2. Bloques Técnicos Cerrados al 100%

### ✅ Bloque A — Seguridad P0 & Hardening (Completado)
- [x] **P0-1:** Aislamiento de Mock SSO en `MockSsoController` con `@Profile({"local", "test", "dev"})`.
- [x] **P0-2:** Protección de `/admin/usuarios/**` con `hasAnyRole("ADMIN", "INTERNAL_SERVICE")` en `donatrack-auth`.
- [x] **P0-3:** Eliminación de credenciales productivas hardcodeadas en properties y redacción en `AUDITORIA_SEGURIDAD.md`.
- [x] **P0-4:** Política fail-closed por defecto (`DONATRACK_SECURITY_ENABLED:true`) y `@ConditionalOnMissingBean(SecurityFilterChain.class)`.
- [x] **P0-5:** Validación fail-closed de entropía de `INTERNAL_API_KEY` y `JWT_SECRET` en perfil `prod` en backend (`CredencialesEntropiaValidator`) y en web (`WebCredencialesEntropiaValidator`).
- [x] **P0-6:** Protección CSRF habilitada con `CookieCsrfTokenRepository` en `donatrack-web`.
- [x] **P0-7:** Protección Anti-IDOR / BOLA en REST (`DonacionController`, `AuthController`) y GraphQL (`DonacionGraphQLController` con resolución de `personaId` + `GraphQLExceptionResolver`).
- [x] **P0-8:** `AuthDataSeeder` restringido a `@Profile({"local", "dev", "test"})`.
- [x] **P1-1..P1-6:** Validación de magic bytes en S3 (`SupabaseS3StorageAdapter`), sanitización de `Referer` en `AdminController`, `show-details=when-authorized`, cabeceras OWASP + CSP + Caddy WAF, CORS restringido a `${WEB_URL}` y logs estructurados JSON UTC sin `System.out`.

### ✅ Bloque B — Entrega 7 y Mejoras Técnicas P1/P2 (Completado)
- [x] **Observabilidad Integral:** `/actuator/prometheus`, Prometheus v3.3.0, Grafana v12.0.0 (4 Golden Signals + Alertas RNF + Alarma Silenciosa), Loki v2.9.8 + Promtail y Zipkin v3.4 + Brave (HTTP + RabbitMQ).
- [x] **Monitoreo Proactivo y Autorestart:** Healthchecks `wget` + `willfarrell/autoheal`.
- [x] **Rate Limiting Dual:** `RateLimitingFilter` (60 rpm Web) + `ApiRateLimitingFilter` (120 rpm APIs/GraphQL, 20 rpm Auth).
- [x] **Web Service GraphQL:** `donaciones.graphqls`, `DonacionGraphQLController`, `@BatchSize`, Anti-IDOR, GraphiQL en `graphql.donatrack.social` y 16 tests `@GraphQlTest`.
- [x] **Diagrama Oficial PlantUML actualizado:** [`DonaTrack-Diagrama-Componentes-y-Despliegue.puml`](../diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue.puml) alineado 100% con la versión oficial de Lucidchart + Entrega 7 y exportado a PNG.
- [x] **Orden de `WebObservabilityMdcFilter` (`donatrack-web`):** Registrado tras `SecurityContextHolderFilter` y verificado con `WebObservabilityMdcAndEntropiaTest`.
- [x] **Propagación de trazas en OpenFeign:** Incorporado `io.github.openfeign:feign-micrometer` en `donatrack-donaciones` y `donatrack-incentivos`.
- [x] **Entropía en `donatrack-web`:** Incorporado `WebCredencialesEntropiaValidator` con tests en `WebObservabilityMdcAndEntropiaTest`.
- [x] **Limpieza `@Scheduled` de códigos SSO:** Implementada en `AuthService.java` + `@EnableScheduling` en `DonatrackAuthApplication` + tests en `AuthServiceTest`.
- [x] **Evaluación de `N8N_BLOCK_ENV_ACCESS_IN_NODE`:** Auditado `n8n/workflows/workflows.json`; los workflows de Discord y Twilio dependen activamente de `$env.DISCORD_WEBHOOK_URL`, `$env.TWILIO_ACCOUNT_SID`, `$env.TWILIO_AUTH_TOKEN_BASE64` y `$env.TWILIO_PHONE_NUMBER`, por lo que se mantiene `false` por necesidad funcional (se cierra el análisis P2).

### ✅ Bloque C — Preparación Técnica de la Entrega Final (Completado en Repo)
- [x] **Scripts de BD sincronizados (Parte 2):** [`database/init.sql`](../../database/init.sql) (agregados `donaciones.solicitudes_ong`, `fotos.url TEXT`, `auth.usuarios.descripcion/ubicacion`, UTF-8 limpio), [`database/local-seed-data.sql`](../../database/local-seed-data.sql) (usuarios demo BCrypt + solicitud ONG), [`database/mongo-init.js`](../../database/mongo-init.js) y [`database/README.md`](../../database/README.md).
- [x] **Paquete Documental Completo (Parte 1):** Armado en [`docs/entrega-final/`](../entrega-final/README-INDICE-ENTREGA-FINAL.md) con los 22 diagramas `.puml` + `.png` (Casos de Uso, Clases, DERs incluyendo `DER-Auth`, Componentes y Despliegue, 5 Secuencias), 6 exportaciones de Lucidchart, enlace a Figma, `Documentacion-API-DonaTrack.md`, `Casos-de-Prueba-DonaTrack.md` (464/464 tests), Justificaciones de Diseño actualizadas (ADRs 01–06) y Scripts de BD.
- [x] **Recopilación de URLs Públicas:** Consolidada en [`README.md`](../../README.md) y [`README-INDICE-ENTREGA-FINAL.md`](../entrega-final/README-INDICE-ENTREGA-FINAL.md).
- [x] **Guión del Video (Parte 4):** Redactado en [`docs/entrega-final/GUION-VIDEO-PRESENTACION.md`](../entrega-final/GUION-VIDEO-PRESENTACION.md).

---

## 3. Acciones Manuales Finales del Equipo (Fuera del Repo)

- [ ] **Git Merge & Deploy:** Revisar los commits en `fix/entrega-7-p0`, hacer merge a `dev`/`main` y correr `deploy.sh` en OCI para subir las mejoras P1/P2.
- [ ] **Google Drive (Parte 1):** Subir la carpeta [`docs/entrega-final/`](../entrega-final/), habilitar permisos para el docente y ayudantes, y pegar el enlace en `README.md` y el mail de entrega.
- [ ] **Video (Parte 4):** Grabar la presentación siguiendo [`GUION-VIDEO-PRESENTACION.md`](../entrega-final/GUION-VIDEO-PRESENTACION.md), compartir con permisos para docentes/ayudantes y enviar los 4 enlaces finales.

---

# Referencias

- [`README.md`](../../README.md)
- [`docs/entrega-final/README-INDICE-ENTREGA-FINAL.md`](../entrega-final/README-INDICE-ENTREGA-FINAL.md)
- [`docs/entrega-final/GUION-VIDEO-PRESENTACION.md`](../entrega-final/GUION-VIDEO-PRESENTACION.md)
- [`docs/pendientes/AUDITORIA_SEGURIDAD.md`](AUDITORIA_SEGURIDAD.md)
