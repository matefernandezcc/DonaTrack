package com.donatrack.logistica.domain.entities.reparto;

import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Chofer {
  private UUID id;
  private String legajo;
  private String nombre;
  private String apellido;
  private String telefono;

  public Chofer(UUID id, String legajo, String nombre) {
    this(id, legajo, nombre, null, null);
  }
}
