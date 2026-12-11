# 📦 Índice Maestro — Entrega Final TP Integrador DDS (DonaTrack · Grupo 7)

**Materia:** Diseño de Sistemas de Información (K3002 — UTN FRBA)  
**Integrantes:** Fernandez Cruz, Mateo (209.986-0) · Hidalgo, Máximo Juan Manuel (176.585-1)  
**Fecha:** Diciembre 2026

---

## 🔗 Recopilación Completa de Enlaces Públicos del Proyecto

### Entregables Oficiales (4 enlaces requeridos por la cátedra)

| # | Entregable | Enlace |
|---|---|---|
| **1** | **Carpeta de Google Drive (Documentación)** | *(Completar con el enlace público compartido de Google Drive al subir esta carpeta `docs/entrega-final/`)* |
| **2** | **Repositorio Git (Código y Scripts de BD)** | https://github.com/matefernandezcc/DonaTrack |
| **3** | **Software Desplegado (Portal Principal)** | https://donatrack.social |
| **4** | **Video de Presentación** | *(Completar con el enlace público del video grabado siguiendo [`GUION-VIDEO-PRESENTACION.md`](GUION-VIDEO-PRESENTACION.md))* |

### Ecosistema Productivo Desplegado (Oracle Cloud OCI ARM64 + Caddy v2 Auto-TLS)

| Servicio / Plataforma | Enlace Público | Descripción |
|---|---|---|
| **Portal Web SSR & Backoffice SLDS** | https://donatrack.social | Portal público, Donante, Beneficiaria y Backoffice Admin |
| **Developer Portal & Swagger Hub** | https://dev.donatrack.social | Documentación OpenAPI interactiva y healthchecks de los 5 microservicios |
| **API Gateway REST (Caddy v2 + WAF)** | https://api.donatrack.social | Acceso unificado (`/auth/*`, `/donaciones/*`, `/incentivos/*`, `/logistica/*`, `/notificaciones/*`) |
| **GraphQL & GraphiQL Interactivo** | https://graphql.donatrack.social/graphiql | Consultas dinámicas paginadas con Anti-IDOR en `donatrack-donaciones` |
| **Observabilidad — Grafana (4 Golden Signals)** | https://grafana.donatrack.social | Métricas Prometheus, logs JSON Loki, trazas Zipkin y Alarma Silenciosa |
| **Automatización Low-Code — n8n** | https://n8n.donatrack.social | Workflows de difusión de insignias, ranking podio, notificaciones y chatbot |

### Diseño, Diagramas y Documentación Viva en la Nube

| Artefacto | Enlace Público | Descripción |
|---|---|---|
| **Diagramas Interactivos (Lucidchart)** | https://lucid.app/lucidchart/9c714d54-d357-4b30-bec0-bf22dbca2003/edit?invitationId=inv_e1b331a9-2e4d-4ad1-9950-03039fc83537&page=urVHmVP9Pdmg# | Secuencias, Donaciones, Incentivos, Notificaciones, Logística, **Componentes y Despliegue**, Clases y Comunicación |
| **Bocetos de Interfaz de Usuario (Figma)** | https://www.figma.com/design/YPDsvLjqsSUo56IJyRthpW/DonaTrack---UI-wireframes?node-id=0-1&p=f | Wireframes y diseño de pantallas del producto |
| **Matriz de Justificación de Decisiones (Sheets)** | https://docs.google.com/spreadsheets/d/11DzQADqRpE_TcK2WRcoIe8IABggNBNa6HdwcTFqDTk4/edit?gid=840902037#gid=840902037 | Matriz evolutiva Grupo 7 (también incluida en Excel local en `06-Justificaciones-de-Diseno/`) |
| **Documento de Arquitectura (Google Docs)** | https://docs.google.com/document/d/13hTdi0vbxlDucil3xkIJeWVklnWnoVpT/edit?usp=sharing&rtpof=true&sd=true | Versión colaborativa en Drive (también incluida en `.md`/`.pdf`/`.docx` en `06-Justificaciones-de-Diseno/`) |

---

## 📁 Estructura de esta Carpeta (Alineada 1:1 con Parte 1 del Enunciado)

| Carpeta | Contenido Incluido |
|---|---|
| **`01-Modelo-Casos-de-Uso/`** | `DonaTrack-Casos-De-Uso` (sistema completo) y `CU-Donaciones` (en `.puml` + `.png`) |
| **`02-Modelo-de-Objetos/`** | Diagrama de Clases Global, Comunicación entre Servicios, `DC-*` por microservicio (`Donaciones`, `Incentivos`, `Logística`, `Notificaciones`, `Auth`), `Estados-Donaciones` (en `.puml` + `.png`) + subcarpeta `lucidchart/` con exportaciones PNG directas |
| **`03-Modelo-de-Datos-DER/`** | 4 DER físicos PostgreSQL (`DER-Donaciones`, `DER-Incentivos`, `DER-Notificaciones`, `DER-Auth`) + 1 DER documental MongoDB (`DER-Logistica`) en `.puml` + `.png` |
| **`04-Diagramas-Secuencia-Componentes-Despliegue/`** | `DonaTrack-Diagrama-Componentes-y-Despliegue` (alineado a Lucidchart + OCI + Entrega 7) y 5 diagramas de secuencia (`InicioRuta`, `EntregaExitosa`, `EntregaFallida`, `Autenticacion-SSO-JWT`, `Donacion-Matchmaking-Incentivos`) en `.puml` + `.png` + `lucidchart/` |
| **`05-Documentacion-API/`** | `Documentacion-API-DonaTrack.md` (inventario REST + GraphQL + contratos AMQP RabbitMQ), `donaciones.graphqls`, guía de la colección **Bruno** y enlace al Developer Portal Swagger |
| **`06-Justificaciones-de-Diseno/`** | `arquitectura.md` (`.pdf`/`.docx`), `decisiones-arquitectura.md` (ADRs 01–06), `entrega-6-implementacion-ssr-seguridad.md`, `entrega-7-observabilidad-seguridad.md` y `Justificación Decisiones - DonaTrack - Grupo 7.xlsx` |
| **`07-Bocetos-Interfaz-Usuario/`** | `README-BOCETOS-UI.md` con enlace a los wireframes en **Figma** y correspondencia con los layouts duales implementados |
| **`08-Casos-de-Prueba/`** | `Casos-de-Prueba-DonaTrack.md` (matriz formal + evidencia real de **464/464 tests en verde**), `DEMO-PASO-A-PASO.md` y guía de flujo logístico |
| **`09-Otros-Documentos/`** | `SERVICIOS.md`, `PERFILES_Y_ENTORNOS.md`, `AUDITORIA_SEGURIDAD.md` (actualizada con remediación P0/P1) |
| **`10-Scripts-Base-de-Datos/`** | `init.sql` (DDL 4 schemas PostgreSQL), `local-seed-data.sql` (datos de prueba + usuarios demo), `mongo-init.js` (6 colecciones MongoDB + documentos semilla) y `README.md` |
| **`GUION-VIDEO-PRESENTACION.md`** | Guión paso a paso para grabar el video de la Parte 4 cubriendo los 3 bloques solicitados por la cátedra |
| **`TIMESTAMPS-VIDEO-LOCUCION.md`** | Mapa exacto `MM:SS` de cada escena del video 1080p grabado (`docs/entrega-final/video/`) para locutar encima |

---

# Referencias

- [`docs/enunciado/Entrega Final TP Integrador DDS.pdf`](../enunciado/Entrega%20Final%20TP%20Integrador%20DDS.pdf)
- [`README.md`](../../README.md)
- [`SERVICIOS.md`](../../SERVICIOS.md)
