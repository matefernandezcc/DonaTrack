package com.donatrack.donaciones.domain.entities.roles.strategyAdministrador.asignador;

import com.donatrack.donaciones.domain.entities.donacion.Bien;
import com.donatrack.donaciones.domain.entities.donacion.Donacion;
import com.donatrack.donaciones.domain.entities.donacion.Subcategoria;
import com.donatrack.donaciones.domain.entities.necesidades.Necesidad;
import com.donatrack.donaciones.domain.entities.necesidades.NecesidadExtraordinaria;
import com.donatrack.donaciones.domain.services.ResultadoMatch;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CompatibilidadSemantica implements AlgoritmoAsignacion {

  private static final Set<String> STOPWORDS =
      Set.of(
          "para",
          "con",
          "sin",
          "del",
          "las",
          "los",
          "una",
          "uno",
          "unos",
          "unas",
          "por",
          "que",
          "como",
          "mas",
          "muy",
          "varios",
          "varias",
          "deposito",
          "retiro",
          "caba",
          "buenos",
          "aires",
          "unidades",
          "kilos",
          "litros",
          "pares",
          "bultos",
          "paquete",
          "paquetes",
          "usado",
          "usada",
          "nuevo",
          "nueva",
          "general",
          "necesito",
          "necesitamos");

  @Override
  public List<ResultadoMatch> recomendarNecesidades(
      List<Donacion> donaciones, List<Necesidad> necesidades) {
    List<ResultadoMatch> matches = new ArrayList<>();
    if (donaciones == null || necesidades == null) {
      return matches;
    }

    for (Donacion donacion : donaciones) {
      Necesidad mejorNecesidad = null;
      int mejorPuntaje = 0;
      for (Necesidad necesidad : necesidades) {
        int puntaje = calcularPuntajeCompatibilidad(donacion, necesidad);
        if (puntaje > mejorPuntaje) {
          mejorPuntaje = puntaje;
          mejorNecesidad = necesidad;
        }
      }
      if (mejorNecesidad != null && mejorPuntaje > 0) {
        matches.add(new ResultadoMatch(donacion, null, mejorNecesidad));
      }
    }
    return matches;
  }

  /**
   * Calcula un puntaje semántico (0 = incompatible) combinando subcategoría exacta, familia
   * relacionada (ej. Calzado ↔ Ropa/Abrigo), coincidencia de palabras clave entre bienes donados y
   * descripción de la necesidad, y prioridad extraordinaria.
   */
  public int calcularPuntajeCompatibilidad(Donacion donacion, Necesidad necesidad) {
    if (donacion == null || necesidad == null) {
      return 0;
    }
    String subDon =
        donacion.getSubCategoria() != null
            ? Subcategoria.normalizarNombre(donacion.getSubCategoria().getNombre())
            : "";
    String subNec =
        necesidad.getSubcategoriaRequerida() != null
            ? Subcategoria.normalizarNombre(necesidad.getSubcategoriaRequerida().getNombre())
            : "";

    String textoBienes = extraerTextoBienes(donacion);
    if (subDon.isEmpty() && textoBienes.isEmpty()) {
      return 0;
    }

    int score = 0;

    // 1. Coincidencia exacta de subcategoría (case-insensitive y sin tildes)
    if (!subDon.isEmpty() && !subNec.isEmpty()) {
      if (subDon.equals(subNec)) {
        score += 100;
      } else if (subDon.contains(subNec) || subNec.contains(subDon)) {
        score += 80;
      } else if (sonFamiliasCompatibles(subDon, subNec)) {
        score += 70;
      }
    }

    // 2. Coincidencia léxica entre bienes donados y descripción de la necesidad (ej. "Juguetes", "Leche en polvo", "Zapatillas")
    Set<String> tokensDon = tokenizar(textoBienes + " " + subDon);
    Set<String> tokensNec = tokenizar(necesidad.getDescripcion() + " " + subNec);
    int coincidenciasClave = 0;
    for (String tDon : tokensDon) {
      for (String tNec : tokensNec) {
        if (tDon.equals(tNec)
            || (tDon.length() >= 5 && tNec.length() >= 5 && (tDon.startsWith(tNec.substring(0, 5)) || tNec.startsWith(tDon.substring(0, 5))))) {
          coincidenciasClave++;
          break;
        }
      }
    }
    if (coincidenciasClave > 0) {
      // Solo sumar tokens si hay match de categoría o si los tokens coinciden con la descripción concreta del pedido
      Set<String> tokensDescBienes = tokenizar(textoBienes);
      Set<String> tokensDescNec = tokenizar(necesidad.getDescripcion());
      boolean matchDirectoEnDescripcion =
          tokensDescBienes.stream()
              .anyMatch(
                  td ->
                      tokensDescNec.stream()
                          .anyMatch(
                              tn ->
                                  td.equals(tn)
                                      || (td.length() >= 5
                                          && tn.length() >= 5
                                          && td.substring(0, 5).equals(tn.substring(0, 5)))));
      if (score > 0 || matchDirectoEnDescripcion) {
        score += Math.min(130, coincidenciasClave * 65);
      }
    }

    // 3. Bonus por necesidad extraordinaria / urgente (solo si ya hubo match semántico)
    if (score > 0 && necesidad instanceof NecesidadExtraordinaria) {
      score += 25;
    }

    return score;
  }

  private boolean sonFamiliasCompatibles(String a, String b) {
    return (esRopaOCalzado(a) && esRopaOCalzado(b))
        || (esAlimento(a) && esAlimento(b))
        || (esEducacionOMobiliario(a) && esEducacionOMobiliario(b))
        || (esJuguete(a) && esJuguete(b))
        || (esSaludOHigiene(a) && esSaludOHigiene(b));
  }

  private boolean esRopaOCalzado(String s) {
    return s.contains("ropa") || s.contains("abrigo") || s.contains("calzado") || s.contains("indumentaria") || s.contains("zapatill");
  }

  private boolean esAlimento(String s) {
    return s.contains("alimento") || s.contains("perecedero") || s.contains("comida");
  }

  private boolean esEducacionOMobiliario(String s) {
    return s.contains("mobiliario") || s.contains("equipamiento") || s.contains("utiles") || s.contains("escolar") || s.contains("educac");
  }

  private boolean esJuguete(String s) {
    return s.contains("juguete") || s.contains("recreac") || s.contains("infantil");
  }

  private boolean esSaludOHigiene(String s) {
    return s.contains("medicamento") || s.contains("salud") || s.contains("higiene") || s.contains("limpieza");
  }

  private String extraerTextoBienes(Donacion donacion) {
    if (donacion.getBienes() == null || donacion.getBienes().isEmpty()) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (Bien bien : donacion.getBienes()) {
      if (bien != null && bien.getDescripcion() != null) {
        String desc = bien.getDescripcion();
        // Recortar metadatos de depósito/retiro agregados por el BFF para no contaminar el matching semántico
        int idxMeta = desc.indexOf("· Depósito:");
        if (idxMeta < 0) idxMeta = desc.indexOf("· Retiro en:");
        if (idxMeta > 0) desc = desc.substring(0, idxMeta);
        sb.append(' ').append(desc);
      }
    }
    return sb.toString().trim();
  }

  private Set<String> tokenizar(String raw) {
    Set<String> tokens = new HashSet<>();
    if (raw == null || raw.isBlank()) {
      return tokens;
    }
    String norm = Subcategoria.normalizarNombre(raw).replaceAll("[^a-z0-9\\s]", " ");
    Arrays.stream(norm.split("\\s+"))
        .filter(t -> t.length() >= 3 && !STOPWORDS.contains(t) && !t.matches("\\d+"))
        .forEach(tokens::add);
    return tokens;
  }
}
