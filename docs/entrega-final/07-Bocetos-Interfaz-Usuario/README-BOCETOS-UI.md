# Bocetos de Interfaz de Usuario (UI Wireframes) — DonaTrack

## 🎨 Enlace Oficial en Figma (Wireframes y Diseño UI)

- **Figma — DonaTrack UI Wireframes (acceso público para docentes y ayudantes):**  
  https://www.figma.com/design/YPDsvLjqsSUo56IJyRthpW/DonaTrack---UI-wireframes?node-id=0-1&p=f

---

## 🖥️ Evolución de Bocetos a Producto Final Desplegado

Los wireframes diseñados en Figma desde la Entrega 1 evolucionaron hacia una implementación **Server-Side Rendering (SSR)** desacoplada (`donatrack-web`, Spring Boot 3.5 + Thymeleaf) con **estrategia dual de layouts** y cumplimiento de pautas de accesibilidad **WCAG 2.1 AA**:

1. **Portal Público (`layout-public.html` — CSS propio sin SLDS):**
   - Landing page institucional de **UTN Solidaria** con métricas de impacto, mapa interactivo de donaciones entregadas, calculadora de impacto cívico, rastreo de remitos con comprobante SVG, catálogo de entidades beneficiarias, postulación de nuevas ONGs, asistente chatbot y pantallas de Login / Registro / OAuth2 SSO (Google y GitHub).
   - **URL en vivo:** https://donatrack.social
2. **Backoffice y Portales por Rol (`layout-admin.html` — Salesforce Lightning Design System 2.30.3 puro):**
   - **Portal Donante (`/app/donante`):** Tablero de gamificación (categoría, misiones secuenciales, insignias), carga e historial de donaciones y seguimiento en mapa Leaflet.
   - **Portal Entidad Beneficiaria (`/app/beneficiaria`):** Declaración de necesidades recurrentes y extraordinarias, visualización de donaciones asignadas y confirmación de entregas con carga de fotos (validadas por magic bytes en Supabase S3).
   - **Backoffice Persona Administradora (`/app/admin`):** Gestión de flota (camiones y choferes), matchmaking y confirmación de asignaciones, auditoría de vencimientos en depósito, importación batch de donantes vía CSV (+10.000 filas), ranking mensual, usuarios y solicitudes de adhesión de ONGs.

> **Nota para subida a Google Drive:** Si se desea adjuntar capturas estáticas adicionales en esta carpeta además del enlace interactivo a Figma, pueden exportarse directamente los frames de Figma como PNG/PDF y colocarse en este directorio.

---

# Referencias

- Figma Wireframes: https://www.figma.com/design/YPDsvLjqsSUo56IJyRthpW/DonaTrack---UI-wireframes?node-id=0-1&p=f
- [`docs/notas_y_borradores/decisiones-arquitectura.md`](../../notas_y_borradores/decisiones-arquitectura.md) (ADR-02: Estrategia Dual de UI)
- [`docs/notas_y_borradores/entrega-6-implementacion-ssr-seguridad.md`](../../notas_y_borradores/entrega-6-implementacion-ssr-seguridad.md)
