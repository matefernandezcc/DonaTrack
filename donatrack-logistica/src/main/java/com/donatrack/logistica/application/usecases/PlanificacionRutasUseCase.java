package com.donatrack.logistica.application.usecases;

import com.donatrack.logistica.application.ports.in.ProcesarPlanificacionesPendientesUseCase;
import com.donatrack.logistica.application.ports.out.CamionRepositoryPort;
import com.donatrack.logistica.application.ports.out.ChoferRepositoryPort;
import com.donatrack.logistica.application.ports.out.ItemPlanificacionRepositoryPort;
import com.donatrack.logistica.application.ports.out.RutaDeRepartoRepositoryPort;
import com.donatrack.logistica.domain.entities.entregas.*;
import com.donatrack.logistica.domain.entities.planificacion.*;
import com.donatrack.logistica.domain.entities.reparto.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class PlanificacionRutasUseCase implements ProcesarPlanificacionesPendientesUseCase {

  private static final int MAX_DONACIONES_POR_LOTE = 100;
  private static final Pattern NOMINATIM_LAT = Pattern.compile("\"lat\"\\s*:\\s*\"(-?\\d+(?:\\.\\d+)?)\"");
  private static final Pattern NOMINATIM_LON = Pattern.compile("\"lon\"\\s*:\\s*\"(-?\\d+(?:\\.\\d+)?)\"");

  private final ItemPlanificacionRepositoryPort itemPlanificacionRepository;
  private final CamionRepositoryPort camionRepository;
  private final ChoferRepositoryPort choferRepository;
  private final RutaDeRepartoRepositoryPort rutaRepository;
  private final com.donatrack.logistica.application.ports.out.SolicitudPlanificacionRepositoryPort
      solicitudRepository;
  private final Map<String, Coordenada> cacheGeocoding = new ConcurrentHashMap<>();
  private final HttpClient httpClient =
      HttpClient.newBuilder().connectTimeout(Duration.ofMillis(1800)).build();
  private boolean geocodingExternoHabilitado = true;

  public PlanificacionRutasUseCase(
      ItemPlanificacionRepositoryPort itemPlanificacionRepository,
      CamionRepositoryPort camionRepository,
      ChoferRepositoryPort choferRepository,
      RutaDeRepartoRepositoryPort rutaRepository,
      com.donatrack.logistica.application.ports.out.SolicitudPlanificacionRepositoryPort
          solicitudRepository) {
    this.itemPlanificacionRepository = itemPlanificacionRepository;
    this.camionRepository = camionRepository;
    this.choferRepository = choferRepository;
    this.rutaRepository = rutaRepository;
    this.solicitudRepository = solicitudRepository;
  }

  @Override
  public void procesarPlanificacionesPendientes() {
    List<ItemPlanificacion> itemsPendientes = itemPlanificacionRepository.obtenerTodos();
    if (itemsPendientes.isEmpty()) {
      log.info("No hay ítems de planificación pendientes.");
      return;
    }

    List<Camion> camiones = camionRepository.obtenerTodos();
    List<Chofer> choferes = choferRepository.obtenerTodos();

    if (camiones.isEmpty() || choferes.isEmpty()) {
      log.error("No hay suficientes camiones o choferes para planificar rutas.");
      return;
    }

    int totalItems = itemsPendientes.size();
    log.info("Iniciando procesamiento de {} ítems de planificación", totalItems);

    List<ItemPlanificacion> itemsProcesadosTotal = new ArrayList<>();

    for (int i = 0; i < totalItems; i += MAX_DONACIONES_POR_LOTE) {
      int endIndex = Math.min(i + MAX_DONACIONES_POR_LOTE, totalItems);
      List<ItemPlanificacion> lote = itemsPendientes.subList(i, endIndex);

      log.info("Procesando lote de {} ítems (índice {} al {})", lote.size(), i, endIndex - 1);

      // Crear SolicitudPlanificacion para el lote
      SolicitudPlanificacion solicitud =
          new SolicitudPlanificacion(
              UUID.randomUUID(),
              LocalDateTime.now(),
              EstadoPlanificacion.PENDIENTE,
              lote.stream().map(ItemPlanificacion::getIdDonacionOriginal).toList());
      solicitudRepository.guardar(solicitud);
      log.info("Generada SolicitudPlanificacion con ID {}", solicitud.getId());

      // Procesar el lote
      procesarLote(lote, camiones, choferes);

      itemsProcesadosTotal.addAll(lote);

      // TODO: Enviar solicitud al proveedor externo (simulado por ahora)
      log.info("Enviada solicitud {} al proveedor externo.", solicitud.getId());
    }

    // Limpiar los ítems procesados
    itemPlanificacionRepository.eliminarTodos(itemsProcesadosTotal);
    log.info("Se eliminaron {} ítems de planificación procesados.", itemsProcesadosTotal.size());
  }

  private void procesarLote(
      List<ItemPlanificacion> lote, List<Camion> camiones, List<Chofer> choferes) {
    // Balancear flota por menor cantidad de rutas ya asignadas (evita saturar siempre al índice 0)
    Map<String, Integer> cargaCamiones = new HashMap<>();
    Map<String, Integer> cargaChoferes = new HashMap<>();
    List<RutaDeReparto> rutasExistentes = rutaRepository.obtenerTodas();
    if (rutasExistentes != null) {
      for (RutaDeReparto r : rutasExistentes) {
        if (r == null) continue;
        if (r.getCamion() != null && r.getCamion().getPatente() != null) {
          String key = r.getCamion().getPatente().trim().toUpperCase();
          cargaCamiones.merge(key, 1, Integer::sum);
        }
        if (r.getChofer() != null && r.getChofer().getLegajo() != null) {
          String key = r.getChofer().getLegajo().trim().toUpperCase();
          cargaChoferes.merge(key, 1, Integer::sum);
        }
      }
    }
    List<Camion> camionesOrdenados = new ArrayList<>(camiones);
    camionesOrdenados.sort(
        Comparator.comparingInt(
            c ->
                c != null && c.getPatente() != null
                    ? cargaCamiones.getOrDefault(c.getPatente().trim().toUpperCase(), 0)
                    : Integer.MAX_VALUE));
    List<Chofer> choferesOrdenados = new ArrayList<>(choferes);
    choferesOrdenados.sort(
        Comparator.comparingInt(
            ch ->
                ch != null && ch.getLegajo() != null
                    ? cargaChoferes.getOrDefault(ch.getLegajo().trim().toUpperCase(), 0)
                    : Integer.MAX_VALUE));

    // Algoritmo de asignación (Bin Packing con balanceo de flota)
    int camionIndex = 0;
    int choferIndex = 0;

    List<RutaDeReparto> rutasCreadas = new ArrayList<>();
    RutaDeReparto rutaActual =
        crearNuevaRuta(camionesOrdenados.get(camionIndex), choferesOrdenados.get(choferIndex));
    double pesoAcumulado = 0;
    double volumenAcumulado = 0;
    Map<Direccion, Parada> paradasDeRutaActual = new HashMap<>();
    int ordenParada = 1;

    for (ItemPlanificacion item : lote) {
      Camion camionActual = camionesOrdenados.get(camionIndex);

      // Validar si excede capacidad de peso o volumen del camión actual
      if (pesoAcumulado + item.getPesoEstimado() > camionActual.getCapacidadCarga()
          || volumenAcumulado + item.getVolumenEstimado() > camionActual.getCapacidadVolumen()) {

        // Guardar ruta actual
        guardarRutaYAsociarParadas(rutaActual, paradasDeRutaActual);
        rutasCreadas.add(rutaActual);

        // Rotar camión y chofer
        camionIndex = (camionIndex + 1) % camionesOrdenados.size();
        choferIndex = (choferIndex + 1) % choferesOrdenados.size();

        // Crear nueva ruta
        rutaActual =
            crearNuevaRuta(camionesOrdenados.get(camionIndex), choferesOrdenados.get(choferIndex));
        pesoAcumulado = 0;
        volumenAcumulado = 0;
        paradasDeRutaActual.clear();
        ordenParada = 1;
      }

      // Crear entrega
      Entrega entrega =
          new Entrega(
              item.getIdDonacionOriginal(),
              EstadoEntrega.PENDIENTE,
              item.getPesoEstimado(),
              item.getVolumenEstimado(),
              null);

      // Agrupar por dirección de destino
      Direccion destino = item.getDestino();
      Parada parada = paradasDeRutaActual.get(destino);
      if (parada == null) {
        Coordenada coordenada = resolverCoordenadas(destino);
        parada = new Parada(ordenParada++, destino, coordenada, new ArrayList<>());
        paradasDeRutaActual.put(destino, parada);
      }
      parada.getEntregas().add(entrega);

      pesoAcumulado += item.getPesoEstimado();
      volumenAcumulado += item.getVolumenEstimado();
    }

    // Guardar la última ruta procesada
    guardarRutaYAsociarParadas(rutaActual, paradasDeRutaActual);
    rutasCreadas.add(rutaActual);

    // En una implementación real, estas rutas se enviarían al proveedor.
    // Aquí solo simulamos la generación.
    for (RutaDeReparto ruta : rutasCreadas) {
      rutaRepository.guardar(ruta);
      log.info(
          "Ruta planificada (simulada) exitosamente: ID {} con {} paradas.",
          ruta.getId(),
          ruta.getParadas().size());
    }
  }

  private RutaDeReparto crearNuevaRuta(Camion camion, Chofer chofer) {
    RutaDeReparto ruta = new RutaDeReparto();
    ruta.setId(UUID.randomUUID());
    ruta.setFechaOperativa(LocalDate.now().plusDays(1)); // Operación al día siguiente
    ruta.setIniciada(false);
    ruta.setCamion(camion);
    ruta.setChofer(chofer);
    ruta.setParadas(new ArrayList<>());
    return ruta;
  }

  private void guardarRutaYAsociarParadas(RutaDeReparto ruta, Map<Direccion, Parada> paradasMap) {
    ruta.setParadas(new ArrayList<>(paradasMap.values()));
  }

  void setGeocodingExternoHabilitado(boolean habilitado) {
    this.geocodingExternoHabilitado = habilitado;
  }

  private Coordenada resolverCoordenadas(Direccion destino) {
    if (destino == null) {
      return new Coordenada(-34.6037, -58.3816);
    }
    String calle = destino.getCalle() != null ? destino.getCalle().trim() : "";
    String altura = destino.getAltura() != null ? destino.getAltura().trim() : "";
    String loc = destino.getLocalidad() != null ? destino.getLocalidad().trim() : "";
    String queryKey = (calle + " " + altura + ", " + loc).trim().toLowerCase(Locale.ROOT);

    Coordenada cached = cacheGeocoding.get(queryKey);
    if (cached != null) {
      return cached;
    }

    if (geocodingExternoHabilitado && !calle.isBlank() && !"Sede Beneficiaria".equalsIgnoreCase(calle)) {
      Coordenada nominatim = geocodificarNominatim(calle, altura, loc);
      if (nominatim != null) {
        cacheGeocoding.put(queryKey, nominatim);
        return nominatim;
      }
    }

    Coordenada fallback = resolverCoordenadasFallbackArgentina(calle, altura, loc);
    cacheGeocoding.put(queryKey, fallback);
    return fallback;
  }

  private Coordenada geocodificarNominatim(String calle, String altura, String localidad) {
    try {
      String locQuery = localidad.isBlank() ? "Buenos Aires" : localidad;
      String rawQuery =
          (calle + (altura.isBlank() ? "" : " " + altura) + ", " + locQuery + ", Argentina").trim();
      String url =
          "https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=ar&q="
              + URLEncoder.encode(rawQuery, StandardCharsets.UTF_8);
      HttpRequest req =
          HttpRequest.newBuilder(URI.create(url))
              .timeout(Duration.ofMillis(2200))
              .header("User-Agent", "DonaTrack-Logistica/1.0 (https://donatrack.social)")
              .header("Accept", "application/json")
              .GET()
              .build();
      HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
      if (resp.statusCode() == 200 && resp.body() != null) {
        Matcher mLat = NOMINATIM_LAT.matcher(resp.body());
        Matcher mLon = NOMINATIM_LON.matcher(resp.body());
        if (mLat.find() && mLon.find()) {
          double lat = Double.parseDouble(mLat.group(1));
          double lon = Double.parseDouble(mLon.group(1));
          return new Coordenada(lat, lon);
        }
      }
    } catch (Exception e) {
      log.debug("Geocoding Nominatim no disponible para '{}': {}", calle, e.getMessage());
    }
    return null;
  }

  private Coordenada resolverCoordenadasFallbackArgentina(
      String calleRaw, String alturaRaw, String localidadRaw) {
    String loc = localidadRaw != null ? localidadRaw.toLowerCase(Locale.ROOT) : "";
    String c = calleRaw != null ? calleRaw.toLowerCase(Locale.ROOT) : "";

    // Provincias y ciudades argentinas principales
    if (loc.contains("cordoba") || loc.contains("córdoba")) return new Coordenada(-31.4201, -64.1888);
    if (loc.contains("rosario")) return new Coordenada(-32.9442, -60.6505);
    if (loc.contains("mendoza")) return new Coordenada(-32.8895, -68.8458);
    if (loc.contains("tucuman") || loc.contains("tucumán")) return new Coordenada(-26.8083, -65.2176);
    if (loc.contains("salta")) return new Coordenada(-24.7821, -65.4232);
    if (loc.contains("mar del plata")) return new Coordenada(-38.0055, -57.5426);
    if (loc.contains("santa fe")) return new Coordenada(-31.6107, -60.6973);
    if (loc.contains("neuquen") || loc.contains("neuquén")) return new Coordenada(-38.9516, -68.0591);
    if (loc.contains("bariloche")) return new Coordenada(-41.1335, -71.3103);
    if (loc.contains("bahia blanca") || loc.contains("bahía blanca")) return new Coordenada(-38.7183, -62.2663);
    if (loc.contains("posadas") || loc.contains("misiones")) return new Coordenada(-27.3671, -55.8961);
    if (loc.contains("resistencia") || loc.contains("chaco")) return new Coordenada(-27.4514, -58.9867);
    if (loc.contains("ushuaia")) return new Coordenada(-54.8019, -68.3030);
    if (loc.contains("la plata")) return new Coordenada(-34.9214, -57.9545);
    if (loc.contains("san isidro")) return new Coordenada(-34.4716, -58.5284);
    if (loc.contains("quilmes")) return new Coordenada(-34.7242, -58.2608);
    if (loc.contains("berazategui")) return new Coordenada(-34.7634, -58.2128);

    // Calles y barrios de CABA
    if (c.contains("mozart") || loc.contains("lugano")) return new Coordenada(-34.6625, -58.4611);
    if (c.contains("cabildo") || loc.contains("belgrano")) return new Coordenada(-34.5627, -58.4565);
    if (c.contains("medrano")) return new Coordenada(-34.5986, -58.4201);
    if (c.contains("gascon") || c.contains("gascón") || loc.contains("almagro"))
      return new Coordenada(-34.6061, -58.4239);
    if (c.contains("corrientes")) {
      int alt = 0;
      try {
        alt = Integer.parseInt(alturaRaw.replaceAll("\\D", ""));
      } catch (Exception ignored) {
      }
      if (alt >= 5500) return new Coordenada(-34.5907, -58.4478); // Chacarita
      if (alt >= 3500) return new Coordenada(-34.6033, -58.4274); // Almagro
      return new Coordenada(-34.6037, -58.3816); // Centro
    }
    if (loc.contains("flores") || c.contains("rivadavia")) return new Coordenada(-34.6300, -58.4815);
    if (loc.contains("san telmo") || c.contains("defensa")) return new Coordenada(-34.6186, -58.3712);
    if (loc.contains("palermo") || c.contains("santa fe")) return new Coordenada(-34.5888, -58.4213);
    if (loc.contains("vicente l") || c.contains("libertador")) return new Coordenada(-34.5298, -58.4732);
    if (c.contains("san juan")) return new Coordenada(-34.6241, -58.4038);

    return new Coordenada(-34.6037, -58.3816);
  }
}
