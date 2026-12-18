package com.donatrack.donaciones.domain.entities.donacion;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class Subcategoria {
  private String nombre;
  private String descripcion;
  private Categoria categoriaPadre;

  public Subcategoria(String nombre, String descripcion) {
    this.nombre = nombre;
    this.descripcion = descripcion;
  }

  public boolean esSubcategoriaDe(Categoria otraCategoria) {
    return this.categoriaPadre == otraCategoria;
  }

  public static String normalizarNombre(String raw) {
    if (raw == null) return "";
    String sinTildes =
        Normalizer.normalize(raw.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    return sinTildes.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof Subcategoria that)) return false;
    return Objects.equals(normalizarNombre(this.nombre), normalizarNombre(that.nombre));
  }

  @Override
  public int hashCode() {
    return Objects.hash(normalizarNombre(this.nombre));
  }
}
