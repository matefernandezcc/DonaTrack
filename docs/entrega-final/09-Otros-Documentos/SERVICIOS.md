# 🛠️ Guía de Servicios - DonaTrack (Arquitectura Distribuida)

Este documento detalla los puertos, endpoints de documentación interactiva (Swagger UI / OpenAPI), healthchecks y comandos de ejecución para cada uno de los microservicios y servicios de soporte de la plataforma DonaTrack.

---

## 📌 Puertos y Swagger por Microservicio

| Microservicio | Módulo Maven | Puerto Local | Swagger UI URL | OpenAPI Docs (JSON) | Health Check |
|---|---|---|---|---|---|
| **Donaciones** | `donatrack-donaciones` | **8000** | [http://localhost:8000/swagger-ui/index.html](http://localhost:8000/swagger-ui/index.html) | [http://localhost:8000/v3/api-docs](http://localhost:8000/v3/api-docs) | [http://localhost:8000/actuator/health](http://localhost:8000/actuator/health) |
| **Incentivos** | `donatrack-incentivos` | **8001** | [http://localhost:8001/swagger-ui/index.html](http://localhost:8001/swagger-ui/index.html) | [http://localhost:8001/v3/api-docs](http://localhost:8001/v3/api-docs) | [http://localhost:8001/actuator/health](http://localhost:8001/actuator/health) |
| **Logística** | `donatrack-logistica` | **8002** | [http://localhost:8002/swagger-ui/index.html](http://localhost:8002/swagger-ui/index.html) | [http://localhost:8002/v3/api-docs](http://localhost:8002/v3/api-docs) | [http://localhost:8002/actuator/health](http://localhost:8002/actuator/health) |
| **Notificaciones** | `donatrack-notificaciones` | **8003** | [http://localhost:8003/swagger-ui/index.html](http://localhost:8003/swagger-ui/index.html) | [http://localhost:8003/v3/api-docs](http://localhost:8003/v3/api-docs) | [http://localhost:8003/actuator/health](http://localhost:8003/actuator/health) |
| **Autenticación (Auth)** | `donatrack-auth` | **8004** | [http://localhost:8004/swagger-ui/index.html](http://localhost:8004/swagger-ui/index.html) | [http://localhost:8004/v3/api-docs](http://localhost:8004/v3/api-docs) | [http://localhost:8004/actuator/health](http://localhost:8004/actuator/health) |
| **Cliente Web (SSR)** | `donatrack-web` | **8080** | N/A (Frontend SSR Thymeleaf + SLDS) | N/A | [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health) |

---

## 🌐 Subdominios y Endpoints en Producción (`{PUBLIC_DOMAIN}`)

En producción (Oracle Cloud ARM64 + Caddy Reverse Proxy), los puertos internos de backend quedan protegidos en la red privada y todo el tráfico público ingresa por HTTPS usando el dominio configurado en `PUBLIC_DOMAIN` (`donatrack.social` por defecto):

| Dominio / Prefijo | Servicio | Swagger UI / UI | OpenAPI JSON | Consumo REST / Health |
|---|---|---|---|---|
| `https://{PUBLIC_DOMAIN}` | **Cliente Web SSR + SSO** | [`https://donatrack.social`](https://donatrack.social) | N/A | `/healthcheck` |
| `https://dev.{PUBLIC_DOMAIN}` | **Developer Portal Unificado** | [`https://dev.donatrack.social`](https://dev.donatrack.social) | Selector multi-servicio | Estado en vivo de los 5 servicios |
| `https://dev.{PUBLIC_DOMAIN}/donaciones` | **Donaciones** (+ GraphiQL) | `/donaciones/swagger-ui/index.html` | `/donaciones/v3/api-docs` | `https://api.{PUBLIC_DOMAIN}/donaciones` |
| `https://dev.{PUBLIC_DOMAIN}/incentivos` | **Incentivos** | `/incentivos/swagger-ui/index.html` | `/incentivos/v3/api-docs` | `https://api.{PUBLIC_DOMAIN}/incentivos` |
| `https://dev.{PUBLIC_DOMAIN}/logistica` | **Logística** | `/logistica/swagger-ui/index.html` | `/logistica/v3/api-docs` | `https://api.{PUBLIC_DOMAIN}/logistica` |
| `https://dev.{PUBLIC_DOMAIN}/notificaciones` | **Notificaciones** | `/notificaciones/swagger-ui/index.html` | `/notificaciones/v3/api-docs` | `https://api.{PUBLIC_DOMAIN}/notificaciones` |
| `https://dev.{PUBLIC_DOMAIN}/auth` | **Auth & SSO** | `/auth/swagger-ui/index.html` | `/auth/v3/api-docs` | `https://api.{PUBLIC_DOMAIN}/auth` |
| `https://graphql.{PUBLIC_DOMAIN}` | **GraphQL & GraphiQL** | [`https://graphql.donatrack.social/graphiql`](https://graphql.donatrack.social/graphiql) | Esquema `donaciones.graphqls` | `POST /graphql` (JWT / `X-Service-Key`) |
| `https://grafana.{PUBLIC_DOMAIN}` | **Grafana Observabilidad** | [`https://grafana.donatrack.social`](https://grafana.donatrack.social) | Prometheus + Loki + Zipkin | 4 Golden Signals & Alertas RNF |
| `https://n8n.{PUBLIC_DOMAIN}` | **n8n Automatización** | [`https://n8n.donatrack.social`](https://n8n.donatrack.social) | Workflows low-code | Webhooks Insignias / Ranking / Notif |

> 🔐 En producción (`DONATRACK_SECURITY_ENABLED=true`), `/swagger-ui/**`, `/v3/api-docs/**`, `/graphiql*`, `/actuator/health` y `/actuator/prometheus` son públicos (estos últimos restringidos en red interna), mientras que `/api/**` y `/graphql` exigen cabecera `Authorization: Bearer <JWT>` o `X-Service-Key: <INTERNAL_API_KEY>`, además de pasar por **Caddy WAF** y **Rate Limiting** (`Bucket4j + Caffeine`).

---

## 🗄️ Servicios de Infraestructura y Soporte

| Servicio | Puerto Local | Detalle / Consola | Credenciales por Defecto |
|---|---|---|---|
| **PostgreSQL 15** | `5432` | Schemas relacionales: `donaciones`, `incentivos`, `notificaciones`, `auth` | `postgres` / `postgres` (DB: `donatrack`) |
| **MongoDB 7.0** | `27017` | Base documental NoSQL: `donatrack_logistica` (camiones, choferes, rutas, remitos) | `donatrack` / `donatrack` (Auth DB: `admin`) |
| **RabbitMQ AMQP** | `5672` | Broker de mensajería asíncrona | `donatrack` / `donatrack` |
| **RabbitMQ Management** | `15672` | Consola Web de Administración: [http://localhost:15672](http://localhost:15672) | `donatrack` / `donatrack` |
| **n8n Workflow Engine** | `5678` | Motor de automatización y webhooks: [http://localhost:5678](http://localhost:5678) | Configuración inicial en primer acceso |
| **Caddy 2 Reverse Proxy** | `80` / `443` | Auto-HTTPS (Let's Encrypt), API Gateway, WAF perimetral y headers OWASP | Configurado en [`Caddyfile`](Caddyfile) |

---

## 📊 Servicios de Observabilidad, Monitoreo y Resiliencia (Entrega 7)

| Servicio | Puerto Local | Consola / Endpoint | Rol en la Arquitectura |
|---|---|---|---|
| **Prometheus v3.3.0** | `9090` | [http://localhost:9090](http://localhost:9090) (`/targets`, `/alerts`) | Scrape cada 5s de `/actuator/prometheus` en los 6 servicios + evaluación de `alerts.yml` |
| **Grafana v12.0.0** | `3000` | [http://localhost:3000](http://localhost:3000) / [`grafana.donatrack.social`](https://grafana.donatrack.social) | Dashboard `donatrack-overview` (4 Golden Signals), logs Loki, trazas Zipkin y Alarma Silenciosa (`admin` / `GRAFANA_PASSWORD`) |
| **Loki v2.9.8** | `3100` | `http://localhost:3100/ready` | Almacenamiento e indexación de logs JSON UTC de todos los contenedores |
| **Promtail v2.9.8** | `9080` *(interno)* | Recolector Docker stdout | Captura logs de contenedores vía `/var/run/docker.sock` y los envía a Loki |
| **Zipkin v3.4** | `9411` | [http://localhost:9411](http://localhost:9411) | Trazabilidad distribuida (Brave HTTP + RabbitMQ `observationEnabled=true`) |
| **Docker Autoheal** | N/A | Contenedor `autoheal_donatrack` | Supervisa healthchecks `wget` cada 10s y reinicia servicios con etiqueta `autoheal=true` en estado `unhealthy` |

---

## 🚀 Comandos de Compilación y Ejecución

### 1. Compilación del Proyecto
DonaTrack es un proyecto Maven multi-módulo. Podés compilarlo y empaquetar todos los artefactos `.jar` de forma centralizada:

```bash
# Compilar todos los módulos con Maven
mvn clean package -DskipTests

# O utilizando el Makefile
make build
```

Esto generará los artefactos ejecutables en el directorio `target/` de cada microservicio (por ejemplo: `donatrack-donaciones/target/donatrack-donaciones-0.0.1-SNAPSHOT.jar`).

### 2. Levantar Todo el Stack con Docker
Para compilar imágenes y levantar la plataforma completa (Postgres, Mongo, RabbitMQ, n8n y los 6 microservicios):

```bash
# Levantar stack completo en segundo plano
docker compose up --build -d

# Detener todos los contenedores
docker compose down
```

Este proceso:
- Utiliza la base de datos PostgreSQL (`postgres_donatrack`) compartida, aislando los datos por esquema mediante la propiedad `currentSchema` (`donaciones`, `incentivos`, `notificaciones` y `auth`).
- Levanta el motor documental MongoDB (`mongo_donatrack`) para Logística (`donatrack_logistica`).
- Inicializa RabbitMQ con el vhost y credenciales correspondientes, y el motor de flujos n8n.

### 3. Levantar Servicios Individuales (Desarrollo Local con Makefile)
Para levantar servicios de forma aislada apuntando al perfil local (`PROFILE=local` por defecto):

```bash
make donaciones      # Donaciones (Puerto 8000)
make incentivos      # Incentivos (Puerto 8001)
make logistica       # Logística (Puerto 8002)
make notificaciones  # Notificaciones (Puerto 8003)
make auth            # Autenticación (Puerto 8004)
make web             # Cliente Web SSR (Puerto 8080)
```

> 📄 **Configuración de Perfiles y Entornos:** Para conocer cómo alternar entre los perfiles `local` y `prod`, la persistencia políglota y la seguridad M2M, consultá la guía canónica en [`docs/PERFILES_Y_ENTORNOS.md`](docs/PERFILES_Y_ENTORNOS.md).

---

## 🧭 Diagramas de Arquitectura y Clases (PlantUML)
Los modelos visuales formales del proyecto se encuentran en formato UML / PlantUML (`.puml`):
- Diagrama de Componentes y Despliegue: [`docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue.puml`](docs/diagramas/DonaTrack-Diagrama-Componentes-y-Despliegue.puml)
- Diagrama de Clases General: [`docs/diagramas/DonaTrack-Diagrama-Clases.puml`](docs/diagramas/DonaTrack-Diagrama-Clases.puml)
- Diagrama de Comunicación entre Servicios: [`docs/diagramas/DonaTrack-Diagrama-Clases-Comunicacion-Entre-Servicios.puml`](docs/diagramas/DonaTrack-Diagrama-Clases-Comunicacion-Entre-Servicios.puml)
