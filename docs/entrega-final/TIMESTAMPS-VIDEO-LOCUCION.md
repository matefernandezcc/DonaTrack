# ⏱️ Mapa de Timestamps para Locución — Video Entrega Final DonaTrack

- **Archivo de video:** `docs/entrega-final/video/DonaTrack-Presentacion-Entrega-Final-1080p.mp4` (`1920x1080`, `30fps`, `19.7 MB`, duración total **`10:04`**)
- **Formato:** Video visual sin pista de audio, con banners de bloque en pantalla, listo para importar en **Clipchamp / CapCut / OBS / Premiere / Audacity** y grabar tu voz encima.

## Resumen de los 3 Bloques

| Bloque | Inicio | Fin | Contenido |
|---|---|---|---|
| **Bloque 1** | `00:00` | `02:06` | Requerimientos, Casos de Uso, Arquitectura OCI, Persistencia Políglota, ADRs y Stack |
| **Bloque 2** | `02:06` | `07:07` | Demo en Vivo en Producción (`donatrack.social`, GraphiQL, Admin SLDS, Swagger y Grafana) |
| **Bloque 3** | `07:07` | `10:04` | Recorrida por el Código Real (4 paradas) + 464/464 Tests y Cierre |

## Línea de Tiempo Escena por Escena

| Tiempo (`MM:SS`) | Escena / Qué aparece en pantalla |
|---|---|
| **`00:00`** | Bloque 1.0 — Portada DonaTrack (Contexto UTN Solidaria y Grupo 7) |
| **`00:11`** | Bloque 1.1 — Requerimientos y Modelo General de Casos de Uso |
| **`00:33`** | Bloque 1.2 — Arquitectura de Componentes y Despliegue (OCI + Caddy v2 + Entrega 7) |
| **`00:57`** | Bloque 1.3 — Persistencia Políglota (PostgreSQL 4 Schemas vs MongoDB Logística) |
| **`01:20`** | Bloque 1.4 — Decisiones Arquitectónicas Clave (ADRs 01–06) |
| **`01:43`** | Bloque 1.5 — Stack Tecnológico y Evidencia de Calidad (464 Tests) |
| **`02:06`** | Bloque 2.1 — Portal Público (donatrack.social: Landing, Impacto y Mapa) |
| **`03:09`** | Bloque 2.1 — Login Local y OAuth2 SSO (Google / GitHub) |
| **`03:17`** | Bloque 2.2 — Portal Donante (Resumen, Gamificación e Insignias) |
| **`03:36`** | Bloque 2.2 — Portal Donante: Seguimiento en Mapa y Causas Activas |
| **`04:00`** | Bloque 2.2 — API GraphQL en Vivo (graphql.donatrack.social/graphiql) |
| **`04:17`** | Bloque 2.3 — Backoffice Administrador SLDS 2.30.3 (Login + Resumen) |
| **`04:38`** | Bloque 2.3 · Backoffice Admin — Matchmaking y Asignación de Donaciones |
| **`04:52`** | Bloque 2.3 · Backoffice Admin — Importación Masiva CSV (+10.000 donantes) |
| **`05:04`** | Bloque 2.3 · Backoffice Admin — Flota de Camiones (MongoDB + SLDS Data Table) |
| **`05:14`** | Bloque 2.3 · Backoffice Admin — Rutas de Reparto y Trazabilidad Logística |
| **`05:24`** | Bloque 2.3 · Backoffice Admin — Ranking Mensual de Incentivos y Difusión n8n |
| **`05:40`** | Bloque 2.4 — Developer Portal & Swagger Hub (dev.donatrack.social) |
| **`06:10`** | Bloque 2.4 — Observabilidad Grafana (4 Golden Signals, Loki y Alertas) |
| **`06:49`** | Bloque 2.4 — Grafana Alerting (Reglas RNF y Alarma Silenciosa) |
| **`07:07`** | Bloque 3 · Parada 1A — pom.xml (Organización Multi-Módulo Maven) |
| **`07:22`** | Bloque 3 · Parada 1B — CompatibilidadSemantica.java (Hexagonal + Strategy) |
| **`07:38`** | Bloque 3 · Parada 1C — DonacionGraphQLController.java (GraphQL + Anti-IDOR) |
| **`07:58`** | Bloque 3 · Parada 2A — LogisticaBrokerAdapter.java (Broker + Feign + Fallback) |
| **`08:17`** | Bloque 3 · Parada 2B — RabbitMQCommonConfig.java (EDA + Observation Tracing) |
| **`08:33`** | Bloque 3 · Parada 3A — PersonaEntity.java (Herencia JPA JOINED / SINGLE_TABLE) |
| **`08:49`** | Bloque 3 · Parada 3B — RutaDeRepartoDocument.java (MongoDB ODM + Snapshot) |
| **`09:07`** | Bloque 3 · Parada 4A — ApiRateLimitingFilter.java (Seguridad y Bucket4j) |
| **`09:25`** | Bloque 3 · Parada 4B — Caddyfile (Auto-TLS, WAF y Cabeceras OWASP) |
| **`09:41`** | Cierre — 464/464 Tests en Verde y Enlaces Finales |

---

# Referencias

- [`docs/entrega-final/GUION-VIDEO-PRESENTACION.md`](GUION-VIDEO-PRESENTACION.md)
- [`docs/entrega-final/README-INDICE-ENTREGA-FINAL.md`](README-INDICE-ENTREGA-FINAL.md)
