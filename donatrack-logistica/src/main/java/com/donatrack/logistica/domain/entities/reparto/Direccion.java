package com.donatrack.logistica.domain.entities.reparto;

import java.util.Locale;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Direccion {
  private String calle;
  private String altura;
  private String localidad;

  private static String norm(String val) {
    return val == null ? "" : val.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof Direccion that)) return false;
    return Objects.equals(norm(this.calle), norm(that.calle))
        && Objects.equals(norm(this.altura), norm(that.altura))
        && Objects.equals(norm(this.localidad), norm(that.localidad));
  }

  @Override
  public int hashCode() {
    return Objects.hash(norm(calle), norm(altura), norm(localidad));
  }
}
