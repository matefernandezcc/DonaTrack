package com.donatrack.web.dto;

import java.util.UUID;

public record EntregaActivaDonanteDTO(
    UUID idDonacion,
    String codigoCorto,
    String estado,
    String patenteCamion,
    String choferNombre,
    String destinoComedor,
    double lat,
    double lng,
    String ultimaActualizacion,
    Double origenLat,
    Double origenLng,
    String origenNombre) {

  public EntregaActivaDonanteDTO(
      UUID idDonacion,
      String codigoCorto,
      String estado,
      String patenteCamion,
      String choferNombre,
      String destinoComedor,
      double lat,
      double lng,
      String ultimaActualizacion) {
    this(
        idDonacion,
        codigoCorto,
        estado,
        patenteCamion,
        choferNombre,
        destinoComedor,
        lat,
        lng,
        ultimaActualizacion,
        null,
        null,
        null);
  }
}
