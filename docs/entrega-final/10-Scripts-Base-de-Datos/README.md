# Scripts de Base de Datos — DonaTrack (Persistencia Políglota)

DonaTrack implementa **persistencia políglota** aislando cada Bounded Context en el motor más adecuado a su patrón de acceso:

| Motor | Base / Schemas | Script de Estructura y Datos | Microservicios |
|---|---|---|---|
| **PostgreSQL 15** (local / Supabase) | Schemas `donaciones`, `incentivos`, `notificaciones`, `auth` | [`init.sql`](init.sql) (DDL completo) + [`local-seed-data.sql`](local-seed-data.sql) (datos de prueba) | `donatrack-donaciones`, `donatrack-incentivos`, `donatrack-notificaciones`, `donatrack-auth` |
| **MongoDB 7.0** (local / MongoDB Atlas) | Base `donatrack_logistica` (6 colecciones: `camiones`, `choferes`, `items_planificacion`, `entregas`, `solicitudes_planificacion`, `rutas_reparto`) | [`mongo-init.js`](mongo-init.js) (creación + upsert idempotente de documentos con UUID BSON) | `donatrack-logistica` |

---

## Ejecución Rápida

### Con Docker Compose / Makefile (recomendado)

```bash
# 1. Levantar contenedores de bases de datos (PostgreSQL + MongoDB)
docker compose up -d postgres_donatrack mongo_donatrack

# 2. Aplicar estructura DDL y datos de prueba en PostgreSQL
make db-init

# 3. Cargar colecciones y documentos de prueba en MongoDB
make mongo-init
```

### Ejecución Manual con `psql` y `mongosh`

```bash
# PostgreSQL (estructura + datos de prueba)
psql -h localhost -U donatrack -d donatrack -f database/init.sql
psql -h localhost -U donatrack -d donatrack -f database/local-seed-data.sql

# MongoDB (estructura de colecciones + datos de prueba)
mongosh "mongodb://localhost:27017/donatrack_logistica" database/mongo-init.js
```

---

## Credenciales de Prueba (Seed Local)

Los usuarios precargados en `auth.usuarios` (solo para entorno local/pruebas; en producción se gestionan por registro/administración) son:

| Usuario | Contraseña | Rol | `persona_id` vinculado |
|---|---|---|---|
| `admin` | `admin` | `ADMIN` | `a2222222-2222-4222-8222-222222222222` |
| `donante` | `donante` | `DONANTE` | `a1111111-1111-4111-8111-111111111111` |
| `beneficiaria` | `beneficiaria` | `BENEFICIARIA` | `b2222222-2222-4222-8222-222222222222` |

> **Idempotencia:** Todos los scripts utilizan `CREATE ... IF NOT EXISTS`, `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, `ON CONFLICT DO NOTHING` y `replaceOne(..., { upsert: true })`, por lo que pueden re-ejecutarse de forma segura sin duplicar registros.

---

# Referencias

- [`database/init.sql`](init.sql)
- [`database/local-seed-data.sql`](local-seed-data.sql)
- [`database/mongo-init.js`](mongo-init.js)
- [`compose.yaml`](../compose.yaml)
- [`Makefile`](../Makefile)
