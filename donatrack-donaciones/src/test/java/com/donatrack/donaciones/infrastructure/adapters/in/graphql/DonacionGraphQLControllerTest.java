package com.donatrack.donaciones.infrastructure.adapters.in.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.BienEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.CategoriaEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.DonacionEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.DonacionOriginalEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities.SubcategoriaEntity;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.repositories.DonacionJpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.graphql.GraphQlTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.graphql.test.tester.GraphQlTester;

@GraphQlTest(DonacionGraphQLController.class)
class DonacionGraphQLControllerTest {

  @Autowired private GraphQlTester graphQlTester;

  @MockBean private DonacionJpaRepository donacionJpaRepository;

  private DonacionEntity crearDonacionMock(UUID id, String estado, String desc, String bienDesc) {
    DonacionEntity entity = new DonacionEntity();
    entity.setId(id);
    entity.setEstado(estado);
    entity.setFechaCreacion(LocalDateTime.of(2026, 11, 14, 10, 0));

    DonacionOriginalEntity orig = new DonacionOriginalEntity();
    orig.setDescripcionGeneral(desc);
    entity.setDonacionOriginal(orig);

    CategoriaEntity cat = new CategoriaEntity();
    cat.setNombre("Alimentos");

    SubcategoriaEntity sub = new SubcategoriaEntity();
    sub.setNombre("No Perecederos");
    sub.setCategoria(cat);
    entity.setSubcategoriaAsignada(sub);

    BienEntity bien = new BienEntity();
    bien.setId(UUID.randomUUID());
    bien.setDescripcion(bienDesc);
    bien.setCantidad(5.0);
    entity.setBienes(List.of(bien));

    return entity;
  }

  @Test
  @DisplayName("GraphQL: Consulta donaciones paginada con filtros y proyección de items")
  void testConsultaDonacionesPaginada() {
    UUID donacionId = UUID.randomUUID();
    DonacionEntity donacion =
        crearDonacionMock(donacionId, "EN_DEPOSITO", "Caja de alimentos secos", "Leche en polvo");

    when(donacionJpaRepository.buscarConFiltrosPaginados(
            eq("EN_DEPOSITO"), any(), any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(donacion)));

    String document =
        """
        query {
          donaciones(estado: EN_DEPOSITO, pagina: 0, tamanio: 10) {
            totalElementos
            totalPaginas
            paginaActual
            contenido {
              id
              descripcion
              estado
              items {
                nombre
                cantidad
                categoria
              }
            }
          }
        }
        """;

    graphQlTester
        .document(document)
        .execute()
        .path("donaciones.totalElementos")
        .entity(Integer.class)
        .isEqualTo(1)
        .path("donaciones.contenido[0].id")
        .entity(String.class)
        .isEqualTo(donacionId.toString())
        .path("donaciones.contenido[0].estado")
        .entity(String.class)
        .isEqualTo("EN_DEPOSITO")
        .path("donaciones.contenido[0].items[0].nombre")
        .entity(String.class)
        .isEqualTo("Leche en polvo")
        .path("donaciones.contenido[0].items[0].categoria")
        .entity(String.class)
        .isEqualTo("Alimentos");
  }

  @Test
  @DisplayName("GraphQL: Consulta donacion por ID específico")
  void testConsultaDonacionPorId() {
    UUID donacionId = UUID.randomUUID();
    DonacionEntity donacion =
        crearDonacionMock(donacionId, "ASIGNADA", "Donación asignada a comedor", "Arroz 1kg");

    when(donacionJpaRepository.buscarPorIdConBienes(donacionId))
        .thenReturn(Optional.of(donacion));

    String document =
        """
        query ObtenerDonacion($id: ID!) {
          donacion(id: $id) {
            id
            descripcion
            estado
            items {
              nombre
              cantidad
            }
          }
        }
        """;

    graphQlTester
        .document(document)
        .variable("id", donacionId.toString())
        .execute()
        .path("donacion.id")
        .entity(String.class)
        .isEqualTo(donacionId.toString())
        .path("donacion.estado")
        .entity(String.class)
        .isEqualTo("ASIGNADA")
        .path("donacion.items[0].nombre")
        .entity(String.class)
        .isEqualTo("Arroz 1kg");
  }

  @Test
  @DisplayName("GraphQL: Consulta estadísticas de donante histórico")
  void testConsultaEstadisticasDonante() {
    UUID donanteId = UUID.randomUUID();

    when(donacionJpaRepository.contarPorDonante(donanteId)).thenReturn(12L);
    when(donacionJpaRepository.contarEntregadasPorDonante(donanteId)).thenReturn(8L);

    String document =
        """
        query Stats($donanteId: ID!) {
          estadisticasDonante(idDonante: $donanteId) {
            idDonante
            totalDonaciones
            donacionesEntregadas
          }
        }
        """;

    graphQlTester
        .document(document)
        .variable("donanteId", donanteId.toString())
        .execute()
        .path("estadisticasDonante.totalDonaciones")
        .entity(Integer.class)
        .isEqualTo(12)
        .path("estadisticasDonante.donacionesEntregadas")
        .entity(Integer.class)
        .isEqualTo(8);
  }

  @Test
  @DisplayName("GraphQL: Consulta donacion inexistente retorna null defensivamente")
  void testConsultaDonacionInexistenteRetornaNull() {
    UUID donacionId = UUID.randomUUID();
    when(donacionJpaRepository.buscarPorIdConBienes(donacionId)).thenReturn(Optional.empty());

    String document =
        """
        query ObtenerDonacion($id: ID!) {
          donacion(id: $id) {
            id
            descripcion
          }
        }
        """;

    graphQlTester
        .document(document)
        .variable("id", donacionId.toString())
        .execute()
        .path("donacion")
        .valueIsNull();
  }

  @Test
  @DisplayName("GraphQL: Consulta donacion con UUID malformado retorna null sin lanzar 500")
  void testConsultaDonacionConIdInvalidoRetornaNull() {
    String document =
        """
        query {
          donacion(id: "formato-no-uuid-invalido") {
            id
            descripcion
          }
        }
        """;

    graphQlTester.document(document).execute().path("donacion").valueIsNull();
  }

  @Test
  @DisplayName("GraphQL: Consulta estadisticas con UUID donante invalido retorna ceros")
  void testConsultaEstadisticasConDonanteInvalidoRetornaCeros() {
    String document =
        """
        query {
          estadisticasDonante(idDonante: "donante-invalido") {
            idDonante
            totalDonaciones
            donacionesEntregadas
          }
        }
        """;

    graphQlTester
        .document(document)
        .execute()
        .path("estadisticasDonante.totalDonaciones")
        .entity(Integer.class)
        .isEqualTo(0)
        .path("estadisticasDonante.donacionesEntregadas")
        .entity(Integer.class)
        .isEqualTo(0);
  }

  @Test
  @DisplayName("GraphQL: Consulta donaciones acota tamanio excesivo a 50 y pagina negativa a 0")
  void testConsultaDonacionesAcotaPaginacionDefensiva() {
    ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    when(donacionJpaRepository.buscarConFiltrosPaginados(any(), any(), any(), pageableCaptor.capture()))
        .thenReturn(new PageImpl<>(List.of()));

    String document =
        """
        query {
          donaciones(pagina: -5, tamanio: 150) {
            totalElementos
            contenido {
              id
            }
          }
        }
        """;

    graphQlTester.document(document).execute().path("donaciones.totalElementos").entity(Integer.class).isEqualTo(0);

    Pageable captured = pageableCaptor.getValue();
    assertEquals(0, captured.getPageNumber());
    assertEquals(50, captured.getPageSize());
  }

  private String crearJwt(UUID userId, String rol, String secret) throws Exception {
    return crearJwtConPersona(userId, null, rol, secret);
  }

  private String crearJwtConPersona(UUID userId, UUID personaId, String rol, String secret)
      throws Exception {
    String header = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    String personaPart =
        personaId != null ? String.format(",\"personaId\":\"%s\"", personaId) : "";
    String payload =
        String.format(
            "{\"sub\":\"%s\"%s,\"roles\":[\"%s\"],\"exp\":%d}",
            userId, personaPart, rol, java.time.Instant.now().getEpochSecond() + 3600);
    String b64Header =
        java.util.Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(header.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    String b64Payload =
        java.util.Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
    mac.init(
        new javax.crypto.spec.SecretKeySpec(
            secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
    byte[] sig =
        mac.doFinal((b64Header + "." + b64Payload).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    String b64Sig = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
    return b64Header + "." + b64Payload + "." + b64Sig;
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Donante no puede consultar estadísticas de otro donante")
  void testAntiIdorEstadisticasDonanteRechazaOtroUsuario() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID callerId = UUID.randomUUID();
    UUID otroId = UUID.randomUUID();
    String token = crearJwt(callerId, "DONANTE", secret);

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    org.junit.jupiter.api.Assertions.assertThrows(
        org.springframework.security.access.AccessDeniedException.class,
        () -> controller.estadisticasDonante(otroId.toString()));
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Donante puede consultar sus propias estadísticas")
  void testAntiIdorEstadisticasDonantePermiteMismoUsuario() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID callerId = UUID.randomUUID();
    String token = crearJwt(callerId, "DONANTE", secret);

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    when(donacionJpaRepository.contarPorDonante(callerId)).thenReturn(5L);
    when(donacionJpaRepository.contarEntregadasPorDonante(callerId)).thenReturn(3L);

    var stats = controller.estadisticasDonante(callerId.toString());
    assertEquals(5, stats.totalDonaciones());
    assertEquals(3, stats.donacionesEntregadas());
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Admin puede consultar estadísticas de cualquier donante")
  void testAntiIdorEstadisticasDonantePermiteAdmin() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID adminId = UUID.randomUUID();
    UUID donanteId = UUID.randomUUID();
    String token = crearJwt(adminId, "ADMIN", secret);

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    when(donacionJpaRepository.contarPorDonante(donanteId)).thenReturn(10L);
    when(donacionJpaRepository.contarEntregadasPorDonante(donanteId)).thenReturn(6L);

    var stats = controller.estadisticasDonante(donanteId.toString());
    assertEquals(10, stats.totalDonaciones());
    assertEquals(6, stats.donacionesEntregadas());
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Donante no-admin es forzado a filtrar sus propias donaciones")
  void testAntiIdorDonacionesFuerzaDonanteAutenticado() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID callerId = UUID.randomUUID();
    UUID idAtacante = UUID.randomUUID();
    String token = crearJwt(callerId, "DONANTE", secret);

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    when(donacionJpaRepository.buscarConFiltrosPaginados(any(), eq(callerId), any(), any()))
        .thenReturn(new PageImpl<>(List.of()));

    // Intenta pasar el id de otro usuario
    controller.donaciones("EN_DEPOSITO", idAtacante.toString(), null, 0, 10);

    // Debe invocar el repositorio con el callerId forzado
    verify(donacionJpaRepository).buscarConFiltrosPaginados(eq("EN_DEPOSITO"), eq(callerId), any(), any());
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Donante no puede consultar por ID una donación de otro usuario")
  void testAntiIdorDonacionPorIdRechazaOtroUsuario() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID callerId = UUID.randomUUID();
    UUID otroId = UUID.randomUUID();
    UUID donacionId = UUID.randomUUID();
    String token = crearJwt(callerId, "DONANTE", secret);

    DonacionEntity donacionOtro =
        crearDonacionMock(donacionId, "EN_DEPOSITO", "Donación ajena", "Ropa de abrigo");
    var donanteOtro =
        new com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities
            .DonanteEntity();
    donanteOtro.setId(otroId);
    donacionOtro.getDonacionOriginal().setDonante(donanteOtro);

    when(donacionJpaRepository.buscarPorIdConBienes(donacionId))
        .thenReturn(Optional.of(donacionOtro));

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    org.junit.jupiter.api.Assertions.assertThrows(
        org.springframework.security.access.AccessDeniedException.class,
        () -> controller.donacion(donacionId.toString()));
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Donante propietario puede consultar su donación por ID")
  void testAntiIdorDonacionPorIdPermitePropietario() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID callerId = UUID.randomUUID();
    UUID donacionId = UUID.randomUUID();
    String token = crearJwt(callerId, "DONANTE", secret);

    DonacionEntity donacionPropia =
        crearDonacionMock(donacionId, "ASIGNADA", "Donación propia", "Leche larga vida");
    var donantePropio =
        new com.donatrack.donaciones.infrastructure.adapters.out.persistence.entities
            .DonanteEntity();
    donantePropio.setId(callerId);
    donacionPropia.getDonacionOriginal().setDonante(donantePropio);

    when(donacionJpaRepository.buscarPorIdConBienes(donacionId))
        .thenReturn(Optional.of(donacionPropia));

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    var result = controller.donacion(donacionId.toString());
    org.junit.jupiter.api.Assertions.assertNotNull(result);
    assertEquals(donacionId, result.id());
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: Donante con personaId distinto a userId filtra donaciones por personaId")
  void testAntiIdorDonacionesUsaPersonaIdCuandoDifiereDeUserId() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID userId = UUID.randomUUID();
    UUID personaId = UUID.randomUUID();
    UUID idAtacante = UUID.randomUUID();
    String token = crearJwtConPersona(userId, personaId, "DONANTE", secret);

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    when(donacionJpaRepository.buscarConFiltrosPaginados(any(), eq(personaId), any(), any()))
        .thenReturn(new PageImpl<>(List.of()));

    controller.donaciones("EN_DEPOSITO", idAtacante.toString(), null, 0, 10);

    verify(donacionJpaRepository)
        .buscarConFiltrosPaginados(eq("EN_DEPOSITO"), eq(personaId), any(), any());
  }

  @Test
  @DisplayName("GraphQL Anti-IDOR: estadisticasDonante resuelve personaId cuando el donante pasa su userId")
  void testAntiIdorEstadisticasResuelvePersonaIdDesdeUserId() throws Exception {
    String secret = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
    UUID userId = UUID.randomUUID();
    UUID personaId = UUID.randomUUID();
    String token = crearJwtConPersona(userId, personaId, "DONANTE", secret);

    org.springframework.mock.web.MockHttpServletRequest mockRequest =
        new org.springframework.mock.web.MockHttpServletRequest();
    mockRequest.addHeader("Authorization", "Bearer " + token);

    DonacionGraphQLController controller =
        new DonacionGraphQLController(donacionJpaRepository, mockRequest, secret, "key-interna-segura");

    when(donacionJpaRepository.contarPorDonante(personaId)).thenReturn(7L);
    when(donacionJpaRepository.contarEntregadasPorDonante(personaId)).thenReturn(4L);

    var stats = controller.estadisticasDonante(userId.toString());
    assertEquals(personaId, stats.idDonante());
    assertEquals(7, stats.totalDonaciones());
    assertEquals(4, stats.donacionesEntregadas());
  }

  @Test
  @DisplayName("GraphQL ExceptionResolver: Mapea AccessDeniedException a FORBIDDEN e IllegalArgumentException a BAD_REQUEST")
  void testGraphQLExceptionResolverMapeaErroresSemanticos() {
    GraphQLExceptionResolver resolver = new GraphQLExceptionResolver();
    graphql.schema.DataFetchingEnvironment env =
        org.mockito.Mockito.mock(graphql.schema.DataFetchingEnvironment.class);
    graphql.execution.ExecutionStepInfo stepInfo =
        org.mockito.Mockito.mock(graphql.execution.ExecutionStepInfo.class);
    when(env.getExecutionStepInfo()).thenReturn(stepInfo);
    when(stepInfo.getPath()).thenReturn(graphql.execution.ResultPath.rootPath().segment("donacion"));
    graphql.language.Field field =
        graphql.language.Field.newField("donacion")
            .sourceLocation(new graphql.language.SourceLocation(1, 1))
            .build();
    when(env.getField()).thenReturn(field);

    graphql.GraphQLError forbidden =
        resolver.resolveToSingleError(
            new org.springframework.security.access.AccessDeniedException("Acceso denegado"), env);
    org.junit.jupiter.api.Assertions.assertNotNull(forbidden);
    assertEquals(
        org.springframework.graphql.execution.ErrorType.FORBIDDEN, forbidden.getErrorType());
    assertEquals("Acceso denegado", forbidden.getMessage());

    graphql.GraphQLError badRequest =
        resolver.resolveToSingleError(new IllegalArgumentException("Filtro inválido"), env);
    org.junit.jupiter.api.Assertions.assertNotNull(badRequest);
    assertEquals(
        org.springframework.graphql.execution.ErrorType.BAD_REQUEST, badRequest.getErrorType());
    assertEquals("Filtro inválido", badRequest.getMessage());

    org.junit.jupiter.api.Assertions.assertNull(
        resolver.resolveToSingleError(new RuntimeException("Error inesperado"), env));
  }
}
