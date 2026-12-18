package com.donatrack.donaciones.domain.services;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.donatrack.donaciones.domain.entities.donacion.Donacion;
import com.donatrack.donaciones.domain.entities.donacion.Subcategoria;
import com.donatrack.donaciones.domain.entities.necesidades.NecesidadExtraordinaria;
import com.donatrack.donaciones.domain.entities.roles.Beneficiario;
import com.donatrack.donaciones.domain.entities.roles.strategyAdministrador.asignador.AlgoritmoAsignacion;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class MatchmakerServiceTest {

  private Subcategoria subRopa;
  private Subcategoria subAlimentos;

  @BeforeEach
  void setUp() {
    subRopa = new Subcategoria("Ropa", "Ropa");
    subAlimentos = new Subcategoria("Alimentos", "Alimentos");
  }

  @Test
  public void testObtenerSugerenciasConInterseccion() {
    // Setup: ambos algoritmos sugieren el mismo beneficiario
    Beneficiario beneficiario = new Beneficiario();
    NecesidadExtraordinaria necesidad = new NecesidadExtraordinaria("Necesito ropa", subRopa, 10);
    beneficiario.registrarNecesidad(necesidad);

    Donacion donacion = new Donacion(subRopa);

    // Mock algoritmos que ambos devuelven match con la misma necesidad
    AlgoritmoAsignacion mockPrimario = mock(AlgoritmoAsignacion.class);
    AlgoritmoAsignacion mockSecundario = mock(AlgoritmoAsignacion.class);

    ResultadoMatch match = new ResultadoMatch(donacion, null, necesidad);
    when(mockPrimario.recomendarNecesidades(anyList(), anyList())).thenReturn(List.of(match));
    when(mockSecundario.recomendarNecesidades(anyList(), anyList())).thenReturn(List.of(match));

    MatchmakerService service = new MatchmakerService(mockPrimario, mockSecundario);

    List<Beneficiario> sugerencias = service.obtenerSugerencias(donacion, List.of(beneficiario));

    // Intersección: el beneficiario aparece en ambos → devuelve intersección
    assertFalse(sugerencias.isEmpty());
    assertTrue(sugerencias.contains(beneficiario));
  }

  @Test
  public void testObtenerSugerenciasSinInterseccionDevuelveUnion() {
    // Setup: cada algoritmo sugiere un beneficiario diferente
    Beneficiario beneficiario1 = new Beneficiario();
    NecesidadExtraordinaria necesidad1 = new NecesidadExtraordinaria("Necesito ropa", subRopa, 10);
    beneficiario1.registrarNecesidad(necesidad1);

    Beneficiario beneficiario2 = new Beneficiario();
    NecesidadExtraordinaria necesidad2 =
        new NecesidadExtraordinaria("Necesito alimentos", subAlimentos, 10);
    beneficiario2.registrarNecesidad(necesidad2);

    Donacion donacion = new Donacion(subRopa);

    AlgoritmoAsignacion mockPrimario = mock(AlgoritmoAsignacion.class);
    AlgoritmoAsignacion mockSecundario = mock(AlgoritmoAsignacion.class);

    ResultadoMatch match1 = new ResultadoMatch(donacion, null, necesidad1);
    ResultadoMatch match2 = new ResultadoMatch(donacion, null, necesidad2);

    when(mockPrimario.recomendarNecesidades(anyList(), anyList())).thenReturn(List.of(match1));
    when(mockSecundario.recomendarNecesidades(anyList(), anyList())).thenReturn(List.of(match2));

    MatchmakerService service = new MatchmakerService(mockPrimario, mockSecundario);

    List<Beneficiario> sugerencias =
        service.obtenerSugerencias(donacion, List.of(beneficiario1, beneficiario2));

    // Unión: distintos beneficiarios, no hay intersección
    assertEquals(2, sugerencias.size());
  }

  @Test
  public void testObtenerSugerenciasSinBeneficiariosDisponibles() {
    AlgoritmoAsignacion mockPrimario = mock(AlgoritmoAsignacion.class);
    AlgoritmoAsignacion mockSecundario = mock(AlgoritmoAsignacion.class);

    when(mockPrimario.recomendarNecesidades(anyList(), anyList())).thenReturn(List.of());
    when(mockSecundario.recomendarNecesidades(anyList(), anyList())).thenReturn(List.of());

    MatchmakerService service = new MatchmakerService(mockPrimario, mockSecundario);

    Donacion donacion = new Donacion(subRopa);
    List<Beneficiario> sugerencias = service.obtenerSugerencias(donacion, new ArrayList<>());

    assertTrue(sugerencias.isEmpty());
  }

  @Test
  public void testObtenerSugerenciasConConstructorPorDefecto() {
    // Verifica que el constructor sin argumentos no falla
    MatchmakerService service = new MatchmakerService();
    Donacion donacion = new Donacion(subRopa);
    List<Beneficiario> sugerencias = service.obtenerSugerencias(donacion, new ArrayList<>());

    assertNotNull(sugerencias);
  }

  @Test
  public void testMatchmakingSemanticoPriorizaOngConNecesidadExactaYSubAtendidos() {
    MatchmakerService service = new MatchmakerService();

    Beneficiario utnianos = new Beneficiario();
    utnianos.setCorreoRepresentante("utnianos@gmail.com");
    utnianos.registrarNecesidad(
        new NecesidadExtraordinaria(
            "Alimentos", new Subcategoria("Alimentos no perecederos", "Alimentos"), 20));

    Beneficiario unicef = new Beneficiario();
    unicef.setCorreoRepresentante("unicefong@gmail.com");
    unicef.registrarNecesidad(
        new NecesidadExtraordinaria(
            "Juguetes para Navidad", new Subcategoria("Juguetes y Recreación", "Juguetes"), 50));
    unicef.registrarNecesidad(
        new NecesidadExtraordinaria(
            "Zapatillas o Ropa", new Subcategoria("Ropa y Abrigo", "Ropa"), 50));
    unicef.registrarNecesidad(
        new NecesidadExtraordinaria(
            "Leche en Polvo", new Subcategoria("Alimentos no perecederos", "Alimentos"), 10));

    // Donación 1: Juguetes con instancia NUEVA de Subcategoria (como JPA) -> debe elegir Unicef primero
    Donacion donJuguetes =
        new Donacion(new Subcategoria("Juguetes y Recreación", "Juguetes"));
    donJuguetes.agregarBien(
        new com.donatrack.donaciones.domain.entities.donacion.Bien(
            "Juguetes varios · Depósito: Palermo", 42, "UNIDADES", false, null));

    java.util.Map<java.util.UUID, Integer> carga =
        java.util.Map.of(utnianos.getId(), 8, unicef.getId(), 0);

    List<Beneficiario> sugJuguetes =
        service.obtenerSugerencias(donJuguetes, List.of(utnianos, unicef), carga);
    assertFalse(sugJuguetes.isEmpty());
    assertEquals(unicef.getId(), sugJuguetes.get(0).getId());

    // Donación 2: Leche en polvo -> ambas tienen Alimentos, pero Unicef coincide por texto "Leche en Polvo" y tiene menos carga
    Donacion donLeche =
        new Donacion(new Subcategoria("Alimentos No Perecederos", "Alimentos"));
    donLeche.agregarBien(
        new com.donatrack.donaciones.domain.entities.donacion.Bien(
            "Leche en polvo · Depósito: Chacarita", 4, "UNIDADES", false, null));
    List<Beneficiario> sugLeche =
        service.obtenerSugerencias(donLeche, List.of(utnianos, unicef), carga);
    assertEquals(unicef.getId(), sugLeche.get(0).getId());

    // Donación 3: Calzado usado -> familia compatible con Ropa y Abrigo (Unicef)
    Donacion donCalzado = new Donacion(new Subcategoria("Calzado", "Calzado"));
    donCalzado.agregarBien(
        new com.donatrack.donaciones.domain.entities.donacion.Bien(
            "Zapatillas deportivas usadas", 2, "PARES", true, null));
    List<Beneficiario> sugCalzado =
        service.obtenerSugerencias(donCalzado, List.of(utnianos, unicef), carga);
    assertEquals(unicef.getId(), sugCalzado.get(0).getId());
  }
}
