package com.donatrack.donaciones.infrastructure.adapters.in.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.donatrack.donaciones.infrastructure.adapters.in.graphql.dto.DonacionPageGraphQLDTO;
import com.donatrack.donaciones.infrastructure.adapters.out.persistence.repositories.DonacionJpaRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletRequest;

class DonacionGraphQLEdgeCasesTest {

  private static final String SECRET = "SuperSecretoDonaTrack2026ParaFirmaHS256DebeTenerAlMenos32Bytes!";
  private static final String INTERNAL_KEY = "test-internal-key-super-segura-32-bytes";

  @Test
  @DisplayName("Filtro idDonante o categoriaId con formato no-UUID devuelve 0 resultados y no expone toda la BD")
  void filtroUuidMalformadoDevuelvePaginaVacia() {
    DonacionJpaRepository repo = mock(DonacionJpaRepository.class);
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader("X-Service-Key", INTERNAL_KEY);
    DonacionGraphQLController ctrl = new DonacionGraphQLController(repo, req, SECRET, INTERNAL_KEY);

    DonacionPageGraphQLDTO p1 = ctrl.donaciones(null, "no-es-un-uuid", null, 0, 10);
    DonacionPageGraphQLDTO p2 = ctrl.donaciones(null, null, "alimentos-texto", 0, 10);

    assertTrue(p1.contenido().isEmpty());
    assertEquals(0, p1.totalElementos());
    assertTrue(p2.contenido().isEmpty());
    verify(repo, never()).buscarConFiltrosPaginados(any(), any(), any(), any());
  }

  @Test
  @DisplayName("Token Bearer inválido o sin identidad no permite enumerar donaciones de otros usuarios")
  void tokenInvalidoDevuelvePaginaVacia() {
    DonacionJpaRepository repo = mock(DonacionJpaRepository.class);
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader("Authorization", "Bearer token.invalido.malformado");
    DonacionGraphQLController ctrl = new DonacionGraphQLController(repo, req, SECRET, INTERNAL_KEY);

    DonacionPageGraphQLDTO page = ctrl.donaciones(null, null, null, 0, 10);

    assertTrue(page.contenido().isEmpty());
    verify(repo, never()).buscarConFiltrosPaginados(any(), any(), any(), any());
  }

  @Test
  @DisplayName("Paginación extrema (pagina=-5, tamanio=99999) se sanea a pagina=0 y tamanio=50")
  void paginacionExtremaSeAcotaDeFormaSegura() {
    DonacionJpaRepository repo = mock(DonacionJpaRepository.class);
    when(repo.buscarConFiltrosPaginados(any(), any(), any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));

    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader("X-Service-Key", INTERNAL_KEY);
    DonacionGraphQLController ctrl = new DonacionGraphQLController(repo, req, SECRET, INTERNAL_KEY);

    ctrl.donaciones(null, null, null, -5, 99999);

    ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
    verify(repo).buscarConFiltrosPaginados(any(), any(), any(), captor.capture());
    assertEquals(0, captor.getValue().getPageNumber());
    assertEquals(50, captor.getValue().getPageSize());
  }
}
