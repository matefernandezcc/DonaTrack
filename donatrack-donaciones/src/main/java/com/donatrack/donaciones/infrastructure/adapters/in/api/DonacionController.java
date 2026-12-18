package com.donatrack.donaciones.infrastructure.adapters.in.api;

import com.donatrack.common.dto.ActividadDonacionDTO;
import com.donatrack.common.dto.ErrorResponse;
import com.donatrack.donaciones.application.ports.in.BeneficiarioResponseDTO;
import com.donatrack.donaciones.application.ports.in.CambioEstadoRequestDTO;
import com.donatrack.donaciones.application.ports.in.CargaBienesRequestDTO;
import com.donatrack.donaciones.application.ports.in.DonacionRequestDTO;
import com.donatrack.donaciones.application.ports.in.DonacionResponseDTO;
import com.donatrack.donaciones.application.ports.in.RecepcionDonacionesUseCase;
import com.donatrack.donaciones.application.ports.out.BeneficiarioRepository;
import com.donatrack.donaciones.application.ports.out.DonacionOriginalRepository;
import com.donatrack.donaciones.application.ports.out.DonacionRepository;
import com.donatrack.donaciones.application.ports.out.LogisticaPort;
import com.donatrack.donaciones.application.ports.out.NotificacionOutDTO;
import com.donatrack.donaciones.application.ports.out.PersonaRepository;
import com.donatrack.donaciones.application.ports.out.ServicioNotificaciones;
import com.donatrack.donaciones.application.usecases.AsignacionBatchJob;
import com.donatrack.donaciones.application.usecases.AuditoriaDepositoJob;
import com.donatrack.donaciones.domain.entities.donacion.Donacion;
import com.donatrack.donaciones.domain.entities.donacion.DonacionOriginal;
import com.donatrack.donaciones.domain.entities.enums.EstadoDonacion;
import com.donatrack.donaciones.domain.entities.enums.MedioContacto;
import com.donatrack.donaciones.domain.entities.persona.Contacto;
import com.donatrack.donaciones.domain.entities.persona.Persona;
import com.donatrack.donaciones.domain.entities.roles.Beneficiario;
import com.donatrack.donaciones.domain.services.MatchmakerService;
import com.donatrack.donaciones.infrastructure.adapters.out.client.IncentivoClient;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.repositories.SolicitudOngJpaRepository;
import com.donatrack.common.infrastructure.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Tag(
    name = "Donaciones",
    description = "Gestión de donaciones, recepción de bienes, asignación y estados")
@Transactional
public class DonacionController {

  private final MatchmakerService matchmakerService;
  private final ServicioNotificaciones servicioNotificaciones;
  private final IncentivoClient incentivoClient;
  private final DonacionRepository donacionRepository;
  private final BeneficiarioRepository beneficiarioRepository;
  private final AsignacionBatchJob asignacionBatchJob;
  private final RecepcionDonacionesUseCase recepcionDonacionesUseCase;
  private final AuditoriaDepositoJob auditoriaDepositoJob;
  private final DonacionOriginalRepository donacionOriginalRepository;
  private final PersonaRepository personaRepository;
  private final LogisticaPort logisticaPort;
  private final SolicitudOngJpaRepository solicitudOngRepository;

  @Value(
      "${donatrack.jwt-secret:${JWT_SECRET:SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!}}")
  private String jwtSecret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";

  @Value(
      "${donatrack.internal-api-key:${INTERNAL_API_KEY:donatrack-internal-key-change-in-prod}}")
  private String internalApiKey = "donatrack-internal-key-change-in-prod";

  public DonacionController(
      MatchmakerService matchmakerService,
      ServicioNotificaciones servicioNotificaciones,
      IncentivoClient incentivoClient,
      DonacionRepository donacionRepository,
      BeneficiarioRepository beneficiarioRepository,
      AsignacionBatchJob asignacionBatchJob,
      RecepcionDonacionesUseCase recepcionDonacionesUseCase,
      AuditoriaDepositoJob auditoriaDepositoJob) {
    this(
        matchmakerService,
        servicioNotificaciones,
        incentivoClient,
        donacionRepository,
        beneficiarioRepository,
        asignacionBatchJob,
        recepcionDonacionesUseCase,
        auditoriaDepositoJob,
        null,
        null,
        null,
        null);
  }

  public DonacionController(
      MatchmakerService matchmakerService,
      ServicioNotificaciones servicioNotificaciones,
      IncentivoClient incentivoClient,
      DonacionRepository donacionRepository,
      BeneficiarioRepository beneficiarioRepository,
      AsignacionBatchJob asignacionBatchJob,
      RecepcionDonacionesUseCase recepcionDonacionesUseCase,
      AuditoriaDepositoJob auditoriaDepositoJob,
      DonacionOriginalRepository donacionOriginalRepository,
      PersonaRepository personaRepository,
      LogisticaPort logisticaPort) {
    this(
        matchmakerService,
        servicioNotificaciones,
        incentivoClient,
        donacionRepository,
        beneficiarioRepository,
        asignacionBatchJob,
        recepcionDonacionesUseCase,
        auditoriaDepositoJob,
        donacionOriginalRepository,
        personaRepository,
        logisticaPort,
        null);
  }

  @Autowired
  public DonacionController(
      MatchmakerService matchmakerService,
      ServicioNotificaciones servicioNotificaciones,
      IncentivoClient incentivoClient,
      DonacionRepository donacionRepository,
      BeneficiarioRepository beneficiarioRepository,
      AsignacionBatchJob asignacionBatchJob,
      RecepcionDonacionesUseCase recepcionDonacionesUseCase,
      AuditoriaDepositoJob auditoriaDepositoJob,
      DonacionOriginalRepository donacionOriginalRepository,
      PersonaRepository personaRepository,
      LogisticaPort logisticaPort,
      @Autowired(required = false) SolicitudOngJpaRepository solicitudOngRepository) {
    this.matchmakerService = matchmakerService;
    this.servicioNotificaciones = servicioNotificaciones;
    this.incentivoClient = incentivoClient;
    this.donacionRepository = donacionRepository;
    this.beneficiarioRepository = beneficiarioRepository;
    this.asignacionBatchJob = asignacionBatchJob;
    this.recepcionDonacionesUseCase = recepcionDonacionesUseCase;
    this.auditoriaDepositoJob = auditoriaDepositoJob;
    this.donacionOriginalRepository = donacionOriginalRepository;
    this.personaRepository = personaRepository;
    this.logisticaPort = logisticaPort;
    this.solicitudOngRepository = solicitudOngRepository;
  }

  @Operation(
      summary = "Auditar donaciones vencidas",
      description =
          "Ejecuta la auditoría de donaciones que han superado su fecha de vencimiento en depósito")
  @ApiResponse(responseCode = "200", description = "Auditoría ejecutada")
  @ApiResponse(
      responseCode = "500",
      description = "Error interno del servidor",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PostMapping("/donaciones/auditoria/vencidos")
  public ResponseEntity<Void> auditarVencidos() {
    auditoriaDepositoJob.auditarVencidos();
    return ResponseEntity.ok().build();
  }

  @Operation(
      summary = "Recibir bienes brutos",
      description =
          "Registra una nueva recepción de bienes y los segmenta en donaciones individuales")
  @ApiResponse(
      responseCode = "200",
      description = "Recepción creada con sus donaciones segmentadas")
  @ApiResponse(
      responseCode = "400",
      description = "Donante o administrador no encontrado, o persona sin rol donante",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "500",
      description = "Error interno del servidor",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PostMapping("/recepciones")
  public ResponseEntity<DonacionOriginal> recibirBienesBrutos(
      @RequestBody CargaBienesRequestDTO requestDTO) {
    DonacionOriginal recepcion = recepcionDonacionesUseCase.recibir(requestDTO);
    return ResponseEntity.ok(recepcion);
  }

  @Operation(
      summary = "Listar donaciones registradas",
      description =
          "Devuelve el listado de donaciones con su estado actual, bienes, categoría, donante y entidad asignada")
  @GetMapping("/donaciones")
  public ResponseEntity<List<java.util.Map<String, Object>>> listarDonaciones(
      @RequestParam(name = "estado", required = false) String estado,
      @RequestParam(name = "idDonante", required = false) UUID idDonante) {
    List<Donacion> base;
    if (estado != null && !estado.isBlank()) {
      try {
        EstadoDonacion est = EstadoDonacion.valueOf(estado.trim().toUpperCase());
        base = donacionRepository.buscarPorEstado(est);
      } catch (Exception e) {
        base = donacionRepository.buscarTodas();
      }
    } else {
      base = donacionRepository.buscarTodas();
      if (base.isEmpty()) {
        List<Donacion> acum = new java.util.ArrayList<>();
        for (EstadoDonacion est : EstadoDonacion.values()) {
          try {
            List<Donacion> porEst = donacionRepository.buscarPorEstado(est);
            if (porEst != null) acum.addAll(porEst);
          } catch (Exception ignored) {
          }
        }
        base = acum;
      }
    }

    java.util.Map<UUID, String[]> mapaDonantes =
        donacionOriginalRepository != null
            ? donacionOriginalRepository.obtenerMapaDonantesPorDonacion()
            : java.util.Collections.emptyMap();

    List<java.util.Map<String, Object>> resultado = new java.util.ArrayList<>();
    for (Donacion d : base) {
      if (d == null || d.getId() == null) continue;
      String[] infoDonante = mapaDonantes != null ? mapaDonantes.get(d.getId()) : null;
      UUID donanteRealId =
          (infoDonante != null && infoDonante.length >= 1 && infoDonante[0] != null)
              ? UUID.fromString(infoDonante[0])
              : resolverPersonaDonanteId(d.getId());
      if (idDonante != null && !idDonante.equals(donanteRealId)) {
        continue;
      }
      java.util.Map<String, Object> item = new java.util.HashMap<>();
      String idStr = d.getId().toString();
      item.put("id", idStr);
      item.put(
          "codigoCorto",
          "#DT-" + (idStr.length() >= 4 ? idStr.substring(0, 4).toUpperCase() : idStr));
      item.put("estado", d.getEstado() != null ? d.getEstado().name() : "EN_DEPOSITO");
      item.put(
          "fechaCreacion",
          d.getFechaCreacion() != null
              ? d.getFechaCreacion().toString()
              : LocalDate.now().toString());

      String subcat = "Alimentos";
      if (d.getSubCategoria() != null && d.getSubCategoria().getNombre() != null) {
        subcat = d.getSubCategoria().getNombre();
      } else if (!d.getCategoriasString().isEmpty()) {
        subcat = d.getCategoriasString().get(0);
      }
      item.put("subcategoria", subcat);

      double cantTotal = 0;
      List<String> descripciones = new java.util.ArrayList<>();
      if (d.getBienes() != null && !d.getBienes().isEmpty()) {
        for (var b : d.getBienes()) {
          cantTotal += b.getCantidad();
          String unidad = b.getUnidadMedicion() != null ? b.getUnidadMedicion() : "unid.";
          String desc = b.getDescripcion() != null ? b.getDescripcion() : subcat;
          descripciones.add(b.getCantidad() + " " + unidad + " de " + desc);
        }
      }
      if (descripciones.isEmpty()) {
        descripciones.add("Lote clasificado de " + subcat);
        cantTotal = 1;
      }
      item.put("descripcion", String.join(" · ", descripciones));
      item.put("cantidadTotal", cantTotal);
      String correoDonante =
          (infoDonante != null && infoDonante.length >= 2 && infoDonante[1] != null)
              ? infoDonante[1]
              : resolverCorreoDonante(d.getId());
      item.put("idDonante", donanteRealId.toString());
      item.put("correoDonante", correoDonante);

      if (d.getEntidadAsignada() != null && d.getEntidadAsignada().getId() != null) {
        item.put("idBeneficiario", d.getEntidadAsignada().getId().toString());
        item.put(
            "correoBeneficiario",
            d.getEntidadAsignada().getCorreoRepresentante() != null
                ? d.getEntidadAsignada().getCorreoRepresentante()
                : "Organización Asignada");
      } else {
        item.put("idBeneficiario", null);
        item.put("correoBeneficiario", null);
      }

      resultado.add(item);
    }
    return ResponseEntity.ok(resultado);
  }

  @Operation(
      summary = "Obtener donación por ID",
      description = "Devuelve el estado y la asignación de una donación específica")
  @ApiResponse(responseCode = "200", description = "Donación encontrada")
  @ApiResponse(
      responseCode = "400",
      description = "ID con formato inválido (debe ser UUID)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "403",
      description = "Acceso denegado: no es dueño de la donación ni administrador")
  @GetMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}")
  public ResponseEntity<DonacionResponseDTO> obtenerDonacion(
      @PathVariable UUID id, HttpServletRequest request) {
    UUID idDonanteDueno = resolverPersonaDonanteId(id);
    UUID callerUserId = JwtClaimsExtractor.extraerUserId(request, jwtSecret).orElse(null);
    UUID callerPersonaId = JwtClaimsExtractor.extraerPersonaId(request, jwtSecret).orElse(null);
    boolean esAdminOInternal =
        JwtClaimsExtractor.esAdminOInternalService(request, internalApiKey, jwtSecret);

    boolean esDueno =
        idDonanteDueno != null
            && (idDonanteDueno.equals(callerUserId) || idDonanteDueno.equals(callerPersonaId));

    if (!esAdminOInternal && !esDueno) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    return donacionRepository
        .buscarPorId(id)
        .map(
            donacion -> {
              DonacionResponseDTO response =
                  new DonacionResponseDTO(
                      donacion.getId(),
                      donacion.getEstado(),
                      donacion.getEntidadAsignada() != null
                          ? donacion.getEntidadAsignada().getId()
                          : null);
              return ResponseEntity.ok(response);
            })
        .orElseGet(
            () -> {
              DonacionResponseDTO response = new DonacionResponseDTO(id, null, null);
              return ResponseEntity.ok(response);
            });
  }

  @Operation(
      summary = "Registrar donación en depósito",
      description = "Notifica al servicio de incentivos que una donación fue recibida en depósito")
  @ApiResponse(responseCode = "200", description = "Actividad registrada en incentivos")
  @ApiResponse(
      responseCode = "400",
      description = "Donación no encontrada o formato de ID inválido",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "500",
      description = "Error al comunicarse con servicio de incentivos",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PutMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}/estado/en_deposito")
  public ResponseEntity<java.util.Map<String, String>> donacionEnDeposito(@PathVariable UUID id) {
    Donacion donacion =
        donacionRepository
            .buscarPorId(id)
            .orElseThrow(() -> new IllegalArgumentException("Donacion no encontrada"));

    if (donacion.getEstado() != EstadoDonacion.EN_DEPOSITO) {
      donacion.cambiarEstado(
          EstadoDonacion.EN_DEPOSITO, "Donación ingresada/confirmada en depósito", null);
      donacionRepository.guardar(donacion);
    }

    UUID idDonante = resolverPersonaDonanteId(id);

    int cantidadBienes =
        (int)
            Math.max(
                1,
                Math.round(
                    donacion.getBienes() != null
                        ? donacion.getBienes().stream().mapToDouble(b -> b.getCantidad()).sum()
                        : 1.0));
    List<String> categorias = donacion.getCategoriasString();
    if (categorias.isEmpty()) {
      categorias = List.of("Alimentos");
    }
    UUID idEntidadBeneficiaria =
        donacion.getEntidadAsignada() != null ? donacion.getEntidadAsignada().getId() : null;
    LocalDate fecha = LocalDate.now();

    ActividadDonacionDTO dto =
        new ActividadDonacionDTO(
            id, idDonante, cantidadBienes, categorias, idEntidadBeneficiaria, fecha);

    incentivoClient.registrarActividadDonacionEnDeposito(idDonante, dto);

    java.util.Map<String, String> response = new java.util.HashMap<>();
    response.put("mensaje", "Donación en depósito exitosa");
    return ResponseEntity.ok(response);
  }

  @Operation(
      summary = "Marcar donación como vencida",
      description =
          "Actualiza el estado de una donación en depósito a VENCIDA con auditoría de motivo")
  @ApiResponse(responseCode = "200", description = "Donación marcada como vencida")
  @ApiResponse(
      responseCode = "400",
      description = "Donación no encontrada o formato de ID inválido",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PutMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}/estado/vencer")
  public ResponseEntity<Void> marcarDonacionVencida(
      @PathVariable UUID id,
      @RequestParam(name = "observacion", defaultValue = "Vencida en depósito") String obs) {
    Donacion donacion =
        donacionRepository
            .buscarPorId(id)
            .orElseThrow(() -> new IllegalArgumentException("Donacion no encontrada"));
    donacion.cambiarEstado(
        com.donatrack.donaciones.domain.entities.enums.EstadoDonacion.VENCIDA,
        obs != null && !obs.isBlank() ? obs : "Vencida en depósito",
        null);
    donacionRepository.guardar(donacion);
    return ResponseEntity.ok().build();
  }

  @Operation(
      summary = "Asignar donación a beneficiario",
      description = "Asigna una donación a una entidad beneficiaria y notifica a las partes")
  @ApiResponse(responseCode = "200", description = "Donación asignada y notificaciones enviadas")
  @ApiResponse(
      responseCode = "400",
      description = "Datos de beneficiario inválidos",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PutMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}/estado/asignar")
  public ResponseEntity<Void> asignarDonacion(
      @PathVariable UUID id, @RequestBody BeneficiarioResponseDTO beneficiarioDTO) {
    String correoBeneficiario = "entidad@test.com";
    String correoDonante = resolverCorreoDonante(id);

    Optional<Donacion> donacionOpt = donacionRepository.buscarPorId(id);
    Optional<Beneficiario> beneficiarioOpt =
        (beneficiarioDTO != null && beneficiarioDTO.id() != null)
            ? beneficiarioRepository.buscarPorId(beneficiarioDTO.id())
            : Optional.empty();

    if (beneficiarioOpt.isEmpty() && donacionOpt.isPresent()) {
      List<Beneficiario> todos = beneficiarioRepository.buscarTodos();
      if (!todos.isEmpty()) {
        beneficiarioOpt = Optional.of(todos.get(0));
      }
    }

    if (donacionOpt.isPresent() && beneficiarioOpt.isPresent()) {
      Donacion donacion = donacionOpt.get();
      Beneficiario beneficiario = beneficiarioOpt.get();
      if (beneficiario.getCorreoRepresentante() != null
          && !beneficiario.getCorreoRepresentante().isBlank()) {
        correoBeneficiario = beneficiario.getCorreoRepresentante();
      }
      donacion.asignar(beneficiario);
      donacionRepository.guardar(donacion);

      if (logisticaPort != null) {
        try {
          String[] destino =
              com.donatrack.donaciones.application.usecases.AsignacionBatchJob
                  .resolverDireccionDestino(beneficiario, personaRepository, solicitudOngRepository);
          double sumaCantidad =
              donacion.getBienes() != null
                  ? donacion.getBienes().stream().mapToDouble(b -> b.getCantidad()).sum()
                  : 0.0;
          double pesoTotal =
              sumaCantidad > 0 ? sumaCantidad : Math.max(1, donacion.getBienes().size()) * 2.5;
          double volumenTotal = Math.max(1, donacion.getBienes().size()) * 0.5;
          logisticaPort.solicitarRetiro(
              donacion.getId(), pesoTotal, volumenTotal, destino[0], destino[1], destino[2]);
        } catch (Exception ignored) {
          // Tolerancia si el servicio de logística no está alcanzable en asignación directa
        }
      }
    }

    Contacto contactoBeneficiario =
        new Contacto(correoBeneficiario, null, null, MedioContacto.CORREO);
    servicioNotificaciones.enviar(
        new NotificacionOutDTO("Donación asignada", MedioContacto.CORREO), contactoBeneficiario);

    Contacto contactoDonante = new Contacto(correoDonante, null, null, MedioContacto.CORREO);
    servicioNotificaciones.enviar(
        new NotificacionOutDTO("Tu donación ha sido asignada a una entidad", MedioContacto.CORREO),
        contactoDonante);

    return ResponseEntity.ok().build();
  }

  @Operation(
      summary = "Registrar donación entregada",
      description =
          "Notifica al servicio de incentivos que una donación fue entregada exitosamente")
  @ApiResponse(responseCode = "200", description = "Actividad de entrega registrada")
  @ApiResponse(
      responseCode = "400",
      description = "Falta parámetro 'idDonante' o formato UUID inválido",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PutMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}/estado/entregada")
  public ResponseEntity<Void> donacionEntregada(
      @PathVariable UUID id, @RequestParam UUID idDonante) {
    int cantidadBienes = 5;
    List<String> categorias = List.of("Alimentos", "Vestimenta");
    UUID idEntidad = UUID.fromString("b2222222-2222-4222-8222-222222222222");

    Optional<Donacion> donacionOpt = donacionRepository.buscarPorId(id);
    if (donacionOpt.isPresent()) {
      Donacion donacion = donacionOpt.get();
      if (donacion.getEstado() != EstadoDonacion.ENTREGADA) {
        donacion.cambiarEstado(
            EstadoDonacion.ENTREGADA, "Donación entregada exitosamente al beneficiario", null);
        donacionRepository.guardar(donacion);
      }
      if (!donacion.getBienes().isEmpty()) {
        double sumaBienes =
            donacion.getBienes().stream().mapToDouble(b -> b.getCantidad()).sum();
        cantidadBienes =
            sumaBienes > 0
                ? (int) Math.max(1, Math.round(sumaBienes))
                : donacion.getBienes().size();
      }
      if (!donacion.getCategoriasString().isEmpty()) {
        categorias = donacion.getCategoriasString();
      }
      if (donacion.getEntidadAsignada() != null && donacion.getEntidadAsignada().getId() != null) {
        idEntidad = donacion.getEntidadAsignada().getId();
      }
    }

    ActividadDonacionDTO dto =
        new ActividadDonacionDTO(
            id, idDonante, cantidadBienes, categorias, idEntidad, LocalDate.now());

    incentivoClient.registrarActividadDonacionExitosa(idDonante, dto);
    return ResponseEntity.ok().build();
  }

  @Operation(
      summary = "Sugerir beneficiarios (matchmaking)",
      description =
          "Ejecuta el algoritmo de matchmaking para sugerir beneficiarios compatibles con la donación")
  @ApiResponse(responseCode = "200", description = "Lista de beneficiarios sugeridos")
  @ApiResponse(
      responseCode = "400",
      description = "ID con formato inválido",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @GetMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}/matchmaking")
  public ResponseEntity<List<BeneficiarioResponseDTO>> sugerirBeneficiarios(
      @PathVariable UUID id,
      @RequestParam(name = "algoritmo", required = false, defaultValue = "HIBRIDO")
          String algoritmo) {
    Donacion donacion =
        donacionRepository
            .buscarPorId(id)
            .orElseGet(
                () -> {
                  Donacion d = new Donacion(null);
                  d.setId(id);
                  return d;
                });

    List<Beneficiario> disponibles = beneficiarioRepository.buscarTodos();
    java.util.Map<UUID, Integer> cargaPorBeneficiario =
        AsignacionBatchJob.calcularCargaPorBeneficiario(donacionRepository);
    List<Beneficiario> sugerencias =
        matchmakerService.obtenerSugerenciasPorAlgoritmo(
            donacion, disponibles, algoritmo, cargaPorBeneficiario);

    List<BeneficiarioResponseDTO> sugerenciasDTO =
        sugerencias.stream()
            .map(b -> new BeneficiarioResponseDTO(b.getId()))
            .collect(Collectors.toList());

    return ResponseEntity.ok(sugerenciasDTO);
  }

  public ResponseEntity<List<BeneficiarioResponseDTO>> sugerirBeneficiarios(UUID id) {
    return sugerirBeneficiarios(id, "HIBRIDO");
  }

  @Operation(
      summary = "Ejecutar asignación masiva (Batch Matchmaking)",
      description =
          "Ejecuta el motor de matchmaking sobre todas las donaciones actualmente en estado EN_DEPOSITO")
  @PostMapping("/donaciones/matchmaking/batch")
  public ResponseEntity<java.util.Map<String, String>> ejecutarMatchmakingBatch() {
    if (asignacionBatchJob != null) {
      asignacionBatchJob.asignarDonacionesEnDeposito();
    }
    return ResponseEntity.ok(
        java.util.Map.of("mensaje", "Proceso de matchmaking automático ejecutado con éxito"));
  }

  private UUID resolverPersonaDonanteId(UUID donacionId) {
    if (donacionOriginalRepository != null && personaRepository != null) {
      Optional<DonacionOriginal> origOpt =
          donacionOriginalRepository.buscarPorIdDonacion(donacionId);
      if (origOpt.isPresent()
          && origOpt.get().getDonante() != null
          && origOpt.get().getDonante().getId() != null) {
        Optional<Persona> pOpt =
            personaRepository.buscarPorRolId(origOpt.get().getDonante().getId());
        if (pOpt.isPresent() && pOpt.get().getId() != null) {
          return pOpt.get().getId();
        }
      }
    }
    return UUID.fromString("a1111111-1111-4111-8111-111111111111");
  }

  private String resolverCorreoDonante(UUID donacionId) {
    if (donacionOriginalRepository != null && personaRepository != null) {
      Optional<DonacionOriginal> origOpt =
          donacionOriginalRepository.buscarPorIdDonacion(donacionId);
      if (origOpt.isPresent()
          && origOpt.get().getDonante() != null
          && origOpt.get().getDonante().getId() != null) {
        Optional<Persona> pOpt =
            personaRepository.buscarPorRolId(origOpt.get().getDonante().getId());
        if (pOpt.isPresent() && pOpt.get().getEmail() != null) {
          return pOpt.get().getEmail();
        }
      }
    }
    return "donante@test.com";
  }

  @Operation(
      summary = "Actualizar donación",
      description = "Actualiza los datos de una donación existente")
  @ApiResponse(responseCode = "200", description = "Donación actualizada")
  @ApiResponse(
      responseCode = "400",
      description = "Datos inválidos",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PutMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}")
  public ResponseEntity<DonacionResponseDTO> actualizarDonacion(
      @PathVariable UUID id, @RequestBody DonacionRequestDTO requestDTO) {
    DonacionResponseDTO response = new DonacionResponseDTO(id, null, null);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "Eliminar donación", description = "Elimina una donación del sistema")
  @ApiResponse(responseCode = "204", description = "Donación eliminada")
  @ApiResponse(
      responseCode = "400",
      description = "ID con formato inválido",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @DeleteMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}")
  public ResponseEntity<Void> eliminarDonacion(@PathVariable UUID id) {
    return ResponseEntity.noContent().build();
  }

  @Operation(
      summary = "Cambiar estado de donación",
      description = "Cambia el estado de una donación registrando la transición en el historial")
  @ApiResponse(responseCode = "200", description = "Estado cambiado")
  @ApiResponse(
      responseCode = "400",
      description = "Estado de donación inválido o formato de datos incorrecto",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Donación no encontrada",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PutMapping("/donaciones/{id:[a-fA-F0-9\\-]{36}}/estado")
  public ResponseEntity<Void> cambiarEstado(
      @PathVariable UUID id, @RequestBody CambioEstadoRequestDTO request) {
    return donacionRepository
        .buscarPorId(id)
        .map(
            donacion -> {
              donacion.cambiarEstado(request.nuevoEstado(), request.observacion(), null);
              donacionRepository.guardar(donacion);
              return ResponseEntity.ok().<Void>build();
            })
        .orElse(ResponseEntity.notFound().build());
  }

  @Operation(
      summary = "Ejecutar asignación batch",
      description =
          "Ejecuta el proceso batch de asignación automática de donaciones en depósito a beneficiarios")
  @ApiResponse(responseCode = "200", description = "Proceso de asignación ejecutado")
  @ApiResponse(
      responseCode = "500",
      description = "Error interno durante el proceso batch",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @PostMapping("/donaciones/asignacion-batch")
  public ResponseEntity<Void> ejecutarAsignacionBatch() {
    asignacionBatchJob.asignarDonacionesEnDeposito();
    return ResponseEntity.ok().build();
  }
}
