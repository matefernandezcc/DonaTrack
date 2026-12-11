package com.donatrack.donaciones.infrastructure.adapters.in.graphql;

import com.donatrack.common.infrastructure.security.JwtClaimsExtractor;
import com.donatrack.donaciones.infrastructure.adapters.in.graphql.dto.DonacionGraphQLDTO;
import com.donatrack.donaciones.infrastructure.adapters.in.graphql.dto.DonacionPageGraphQLDTO;
import com.donatrack.donaciones.infrastructure.adapters.in.graphql.dto.EstadisticasDonanteGraphQLDTO;
import com.donatrack.donaciones.infrastructure.adapters.in.graphql.dto.ItemDonacionGraphQLDTO;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.BienEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.DonacionEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.repositories.DonacionJpaRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Controller
public class DonacionGraphQLController {

  private final DonacionJpaRepository donacionJpaRepository;

  @Autowired(required = false)
  private HttpServletRequest request;

  @Value(
      "${donatrack.jwt-secret:${JWT_SECRET:SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!}}")
  private String jwtSecret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";

  @Value(
      "${donatrack.internal-api-key:${INTERNAL_API_KEY:donatrack-internal-key-change-in-prod}}")
  private String internalApiKey = "donatrack-internal-key-change-in-prod";

  @Autowired
  public DonacionGraphQLController(DonacionJpaRepository donacionJpaRepository) {
    this.donacionJpaRepository = donacionJpaRepository;
  }

  public DonacionGraphQLController(
      DonacionJpaRepository donacionJpaRepository,
      HttpServletRequest request,
      String jwtSecret,
      String internalApiKey) {
    this.donacionJpaRepository = donacionJpaRepository;
    this.request = request;
    this.jwtSecret = jwtSecret;
    this.internalApiKey = internalApiKey;
  }

  private HttpServletRequest resolveRequest() {
    if (this.request != null) {
      return this.request;
    }
    RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
    if (attrs instanceof ServletRequestAttributes servletAttrs) {
      return servletAttrs.getRequest();
    }
    return null;
  }

  @QueryMapping
  public DonacionPageGraphQLDTO donaciones(
      @Argument String estado,
      @Argument String idDonante,
      @Argument String categoriaId,
      @Argument Integer pagina,
      @Argument Integer tamanio) {

    int tamanioSeguro = Math.min(Math.max(tamanio != null ? tamanio : 10, 1), 50);
    int paginaSegura = Math.max(pagina != null ? pagina : 0, 0);

    HttpServletRequest req = resolveRequest();
    if (req != null) {
      boolean esAdminOInternal =
          JwtClaimsExtractor.esAdminOInternalService(req, internalApiKey, jwtSecret);
      if (!esAdminOInternal) {
        Optional<UUID> callerIdOpt =
            JwtClaimsExtractor.extraerPersonaId(req, jwtSecret)
                .or(() -> JwtClaimsExtractor.extraerUserId(req, jwtSecret));
        if (callerIdOpt.isPresent()) {
          idDonante = callerIdOpt.get().toString();
        } else if (req.getHeader("Authorization") != null) {
          return new DonacionPageGraphQLDTO(List.of(), 0, 0, paginaSegura);
        }
      }
    }

    UUID donanteUuid = null;
    if (idDonante != null && !idDonante.isBlank()) {
      try {
        donanteUuid = UUID.fromString(idDonante.trim());
      } catch (IllegalArgumentException e) {
        return new DonacionPageGraphQLDTO(List.of(), 0, 0, paginaSegura);
      }
    }

    UUID catUuid = null;
    if (categoriaId != null && !categoriaId.isBlank()) {
      try {
        catUuid = UUID.fromString(categoriaId.trim());
      } catch (IllegalArgumentException e) {
        return new DonacionPageGraphQLDTO(List.of(), 0, 0, paginaSegura);
      }
    }

    Pageable pageable =
        PageRequest.of(
            paginaSegura, tamanioSeguro, Sort.by(Sort.Direction.DESC, "fechaCreacion"));
    Page<DonacionEntity> page =
        donacionJpaRepository.buscarConFiltrosPaginados(estado, donanteUuid, catUuid, pageable);

    List<DonacionGraphQLDTO> items =
        page.getContent().stream().map(this::mapToGraphQLDTO).toList();

    return new DonacionPageGraphQLDTO(
        items, (int) page.getTotalElements(), page.getTotalPages(), page.getNumber());
  }

  @QueryMapping
  public DonacionGraphQLDTO donacion(@Argument String id) {
    if (id == null || id.isBlank()) {
      return null;
    }
    try {
      UUID uuid = UUID.fromString(id);
      Optional<DonacionEntity> opt = donacionJpaRepository.buscarPorIdConBienes(uuid);
      if (opt.isEmpty()) {
        return null;
      }

      DonacionEntity entity = opt.get();
      validarTitularidadDonacion(entity);
      return mapToGraphQLDTO(entity);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private void validarTitularidadDonacion(DonacionEntity entity) {
    HttpServletRequest req = resolveRequest();
    if (req == null
        || JwtClaimsExtractor.esAdminOInternalService(req, internalApiKey, jwtSecret)) {
      return;
    }

    Optional<UUID> callerUserIdOpt = JwtClaimsExtractor.extraerUserId(req, jwtSecret);
    if (callerUserIdOpt.isEmpty()) {
      return;
    }

    UUID callerUserId = callerUserIdOpt.get();
    UUID callerPersonaId = JwtClaimsExtractor.extraerPersonaId(req, jwtSecret).orElse(callerUserId);

    var orig = entity.getDonacionOriginal();
    UUID donanteRolId =
        (orig != null && orig.getDonante() != null) ? orig.getDonante().getId() : null;
    UUID donantePersonaId =
        (orig != null && orig.getDonante() != null && orig.getDonante().getPersona() != null)
            ? orig.getDonante().getPersona().getId()
            : null;
    String usuarioIdStr = orig != null ? orig.getUsuarioId() : null;

    boolean coincideDonante =
        (donanteRolId != null
                && (donanteRolId.equals(callerUserId) || donanteRolId.equals(callerPersonaId)))
            || (donantePersonaId != null
                && (donantePersonaId.equals(callerUserId)
                    || donantePersonaId.equals(callerPersonaId)))
            || (usuarioIdStr != null
                && (usuarioIdStr.equalsIgnoreCase(callerUserId.toString())
                    || usuarioIdStr.equalsIgnoreCase(callerPersonaId.toString())));

    if (!coincideDonante) {
      throw new AccessDeniedException(
          "Acceso denegado: no posee permisos para consultar una donación de otro donante");
    }
  }

  @QueryMapping
  public EstadisticasDonanteGraphQLDTO estadisticasDonante(@Argument String idDonante) {
    HttpServletRequest req = resolveRequest();
    if (req != null) {
      boolean esAdminOInternal =
          JwtClaimsExtractor.esAdminOInternalService(req, internalApiKey, jwtSecret);
      if (!esAdminOInternal) {
        Optional<UUID> callerUserIdOpt = JwtClaimsExtractor.extraerUserId(req, jwtSecret);
        Optional<UUID> callerPersonaIdOpt = JwtClaimsExtractor.extraerPersonaId(req, jwtSecret);
        if (callerUserIdOpt.isPresent()) {
          UUID callerUserId = callerUserIdOpt.get();
          UUID callerPersonaId = callerPersonaIdOpt.orElse(callerUserId);
          if (idDonante != null && !idDonante.isBlank()) {
            try {
              UUID requestedUuid = UUID.fromString(idDonante);
              if (!requestedUuid.equals(callerUserId) && !requestedUuid.equals(callerPersonaId)) {
                throw new AccessDeniedException(
                    "Acceso denegado: no posee permisos para consultar estadísticas de otro donante");
              }
              if (requestedUuid.equals(callerUserId) && !callerPersonaId.equals(callerUserId)) {
                idDonante = callerPersonaId.toString();
              }
            } catch (IllegalArgumentException e) {
              throw new AccessDeniedException(
                  "Acceso denegado: identificador de donante inválido o no autorizado");
            }
          } else {
            idDonante = callerPersonaId.toString();
          }
        }
      }
    }

    if (idDonante == null || idDonante.isBlank()) {
      return new EstadisticasDonanteGraphQLDTO(UUID.fromString("00000000-0000-0000-0000-000000000000"), 0, 0);
    }
    try {
      UUID donanteUuid = UUID.fromString(idDonante);
      long total = donacionJpaRepository.contarPorDonante(donanteUuid);
      long entregadas = donacionJpaRepository.contarEntregadasPorDonante(donanteUuid);
      return new EstadisticasDonanteGraphQLDTO(donanteUuid, (int) total, (int) entregadas);
    } catch (IllegalArgumentException e) {
      return new EstadisticasDonanteGraphQLDTO(
          UUID.nameUUIDFromBytes(idDonante.getBytes(java.nio.charset.StandardCharsets.UTF_8)), 0, 0);
    }
  }

  private DonacionGraphQLDTO mapToGraphQLDTO(DonacionEntity entity) {
    String desc =
        entity.getDonacionOriginal() != null
                && entity.getDonacionOriginal().getDescripcionGeneral() != null
            ? entity.getDonacionOriginal().getDescripcionGeneral()
            : "Donación " + entity.getId();

    String fecha =
        entity.getFechaCreacion() != null
            ? entity.getFechaCreacion().toString()
            : LocalDateTime.now().toString();

    String categoriaNombre = "General";
    if (entity.getSubcategoriaAsignada() != null) {
      if (entity.getSubcategoriaAsignada().getCategoria() != null) {
        categoriaNombre = entity.getSubcategoriaAsignada().getCategoria().getNombre();
      } else if (entity.getSubcategoriaAsignada().getNombre() != null) {
        categoriaNombre = entity.getSubcategoriaAsignada().getNombre();
      }
    }

    List<ItemDonacionGraphQLDTO> items = new ArrayList<>();
    if (entity.getBienes() != null) {
      final String cat = categoriaNombre;
      for (BienEntity b : entity.getBienes()) {
        items.add(
            new ItemDonacionGraphQLDTO(
                b.getId() != null ? b.getId() : UUID.randomUUID(),
                b.getDescripcion() != null ? b.getDescripcion() : "Bien",
                b.getCantidad() != null ? b.getCantidad().intValue() : 1,
                cat));
      }
    }

    return new DonacionGraphQLDTO(
        entity.getId(), desc, entity.getEstado(), fecha, Collections.unmodifiableList(items));
  }
}
