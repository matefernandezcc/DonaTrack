package com.donatrack.donaciones.domain.services;

import com.donatrack.donaciones.domain.entities.donacion.Donacion;
import com.donatrack.donaciones.domain.entities.necesidades.Necesidad;
import com.donatrack.donaciones.domain.entities.roles.Beneficiario;
import com.donatrack.donaciones.domain.entities.roles.strategyAdministrador.asignador.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class MatchmakerService {

  private final AlgoritmoAsignacion algoritmoPrimario;
  private final AlgoritmoAsignacion algoritmoSecundario;

  public MatchmakerService() {
    this.algoritmoPrimario = new CompatibilidadSemantica();
    this.algoritmoSecundario = new PrioridadASubAtendidos();
  }

  public MatchmakerService(
      AlgoritmoAsignacion algoritmoPrimario, AlgoritmoAsignacion algoritmoSecundario) {
    this.algoritmoPrimario = algoritmoPrimario;
    this.algoritmoSecundario = algoritmoSecundario;
  }

  public List<Beneficiario> obtenerSugerencias(Donacion donacion, List<Beneficiario> disponibles) {
    return obtenerSugerencias(donacion, disponibles, Collections.emptyMap());
  }

  public List<Beneficiario> obtenerSugerencias(
      Donacion donacion, List<Beneficiario> disponibles, Map<UUID, Integer> cargaPorBeneficiario) {
    if (disponibles == null || disponibles.isEmpty()) {
      return List.of();
    }

    // Modo por defecto con estrategias reales: ranking semántico + desempate real por menor carga (sub-atendidos)
    if (algoritmoPrimario instanceof CompatibilidadSemantica cs
        && algoritmoSecundario instanceof PrioridadASubAtendidos) {
      return sugerirHibridoConScore(donacion, disponibles, cs, cargaPorBeneficiario);
    }

    List<Necesidad> necesidades =
        disponibles.stream()
            .flatMap(b -> b.getNecesidadesDeclaradas().stream())
            .collect(Collectors.toList());

    List<Donacion> donaciones = List.of(donacion);

    List<ResultadoMatch> matchesPrimarios =
        algoritmoPrimario.recomendarNecesidades(donaciones, necesidades);
    List<ResultadoMatch> matchesSecundarios =
        algoritmoSecundario.recomendarNecesidades(donaciones, necesidades);

    // Mapear los matches de necesidades de vuelta a sus beneficiarios declarantes preservando orden
    List<Beneficiario> sugerenciasPrimarias =
        buscarBeneficiariosDeNecesidades(matchesPrimarios, disponibles);
    List<Beneficiario> sugerenciasSecundarias =
        buscarBeneficiariosDeNecesidades(matchesSecundarios, disponibles);

    Set<Beneficiario> interseccion =
        sugerenciasPrimarias.stream()
            .filter(sugerenciasSecundarias::contains)
            .collect(Collectors.toCollection(LinkedHashSet::new));

    if (!interseccion.isEmpty()) {
      return List.copyOf(interseccion);
    } else {
      Set<Beneficiario> union = new LinkedHashSet<>(sugerenciasPrimarias);
      union.addAll(sugerenciasSecundarias);
      return List.copyOf(union);
    }
  }

  public List<Beneficiario> obtenerSugerenciasPorAlgoritmo(
      Donacion donacion, List<Beneficiario> disponibles, String modoAlgoritmo) {
    return obtenerSugerenciasPorAlgoritmo(
        donacion, disponibles, modoAlgoritmo, Collections.emptyMap());
  }

  public List<Beneficiario> obtenerSugerenciasPorAlgoritmo(
      Donacion donacion,
      List<Beneficiario> disponibles,
      String modoAlgoritmo,
      Map<UUID, Integer> cargaPorBeneficiario) {
    if (disponibles == null || disponibles.isEmpty()) {
      return List.of();
    }
    if (modoAlgoritmo == null
        || modoAlgoritmo.isBlank()
        || "HIBRIDO".equalsIgnoreCase(modoAlgoritmo)) {
      return obtenerSugerencias(donacion, disponibles, cargaPorBeneficiario);
    }

    if ("SEMANTICO".equalsIgnoreCase(modoAlgoritmo)) {
      if (algoritmoPrimario instanceof CompatibilidadSemantica cs) {
        return ordenarPorCompatibilidadSemantica(donacion, disponibles, cs, cargaPorBeneficiario);
      }
      List<Necesidad> necesidades =
          disponibles.stream()
              .flatMap(b -> b.getNecesidadesDeclaradas().stream())
              .collect(Collectors.toList());
      List<ResultadoMatch> matches =
          algoritmoPrimario.recomendarNecesidades(List.of(donacion), necesidades);
      return buscarBeneficiariosDeNecesidades(matches, disponibles);
    } else if ("SUBATENDIDOS".equalsIgnoreCase(modoAlgoritmo)) {
      return ordenarPorSubAtendidos(disponibles, cargaPorBeneficiario);
    }
    return obtenerSugerencias(donacion, disponibles, cargaPorBeneficiario);
  }

  private List<Beneficiario> sugerirHibridoConScore(
      Donacion donacion,
      List<Beneficiario> disponibles,
      CompatibilidadSemantica cs,
      Map<UUID, Integer> cargaPorBeneficiario) {
    List<Beneficiario> semanticos =
        ordenarPorCompatibilidadSemantica(donacion, disponibles, cs, cargaPorBeneficiario);
    List<Beneficiario> subAtendidos = ordenarPorSubAtendidos(disponibles, cargaPorBeneficiario);

    LinkedHashSet<Beneficiario> resultado = new LinkedHashSet<>(semanticos);
    resultado.addAll(subAtendidos);
    return List.copyOf(resultado);
  }

  private List<Beneficiario> ordenarPorCompatibilidadSemantica(
      Donacion donacion,
      List<Beneficiario> disponibles,
      CompatibilidadSemantica cs,
      Map<UUID, Integer> cargaPorBeneficiario) {
    Map<Beneficiario, Integer> scores = new HashMap<>();
    for (Beneficiario b : disponibles) {
      int bestScore = 0;
      if (b.getNecesidadesDeclaradas() != null) {
        for (Necesidad n : b.getNecesidadesDeclaradas()) {
          int s = cs.calcularPuntajeCompatibilidad(donacion, n);
          if (s > bestScore) {
            bestScore = s;
          }
        }
      }
      if (bestScore > 0) {
        scores.put(b, bestScore);
      }
    }
    List<Beneficiario> matched = new ArrayList<>(scores.keySet());
    matched.sort(
        Comparator.<Beneficiario>comparingInt(b -> scores.getOrDefault(b, 0))
            .reversed()
            .thenComparingInt(b -> obtenerCarga(b, cargaPorBeneficiario)));
    return matched;
  }

  private List<Beneficiario> ordenarPorSubAtendidos(
      List<Beneficiario> disponibles, Map<UUID, Integer> cargaPorBeneficiario) {
    List<Beneficiario> ordenados = new ArrayList<>(disponibles);
    ordenados.sort(
        Comparator.<Beneficiario>comparingInt(b -> obtenerCarga(b, cargaPorBeneficiario))
            .thenComparing(
                b -> b.getNecesidadesDeclaradas() == null || b.getNecesidadesDeclaradas().isEmpty()));
    return ordenados;
  }

  private int obtenerCarga(Beneficiario b, Map<UUID, Integer> cargaPorBeneficiario) {
    int cargaMapa =
        (cargaPorBeneficiario != null && b.getId() != null)
            ? cargaPorBeneficiario.getOrDefault(b.getId(), 0)
            : 0;
    int cargaEntidad = b.getDonacionesAsignadas() != null ? b.getDonacionesAsignadas().size() : 0;
    return Math.max(cargaMapa, cargaEntidad);
  }

  private List<Beneficiario> buscarBeneficiariosDeNecesidades(
      List<ResultadoMatch> matches, List<Beneficiario> disponibles) {
    List<Beneficiario> resultado = new ArrayList<>();
    for (ResultadoMatch match : matches) {
      for (Beneficiario b : disponibles) {
        if (b.getNecesidadesDeclaradas().contains(match.getNecesidad())) {
          if (!resultado.contains(b)) {
            resultado.add(b);
          }
        }
      }
    }
    return resultado;
  }
}
