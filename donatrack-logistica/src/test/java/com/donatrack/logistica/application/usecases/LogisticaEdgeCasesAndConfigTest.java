package com.donatrack.logistica.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.donatrack.logistica.application.ports.out.*;
import com.donatrack.logistica.domain.entities.entregas.Entrega;
import com.donatrack.logistica.domain.entities.entregas.EstadoEntrega;
import com.donatrack.logistica.domain.entities.planificacion.ItemPlanificacion;
import com.donatrack.logistica.domain.entities.reparto.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LogisticaEdgeCasesAndConfigTest {

  @Test
  @DisplayName("Doble clic en iniciarRuta() no revierte entregas ya ENTREGADA o NO_RECIBIDA")
  void dobleIniciarRutaNoPisaEntregasFinalizadas() {
    Entrega entregada = new Entrega(UUID.randomUUID(), EstadoEntrega.ENTREGADA, 10.0, 0.5, null);
    Entrega fallida = new Entrega(UUID.randomUUID(), EstadoEntrega.NO_RECIBIDA, 10.0, 0.5, null);
    Entrega pendiente = new Entrega(UUID.randomUUID(), EstadoEntrega.PENDIENTE, 10.0, 0.5, null);

    Parada parada = new Parada();
    parada.setOrden(1);
    parada.setEntregas(List.of(entregada, fallida, pendiente));

    RutaDeReparto ruta = new RutaDeReparto();
    ruta.setId(UUID.randomUUID());
    ruta.setFechaOperativa(LocalDate.now());
    ruta.setIniciada(true);
    ruta.setParadas(List.of(parada));

    ruta.iniciarRuta();

    assertEquals(EstadoEntrega.ENTREGADA, entregada.getEstado());
    assertEquals(EstadoEntrega.NO_RECIBIDA, fallida.getEstado());
    assertEquals(EstadoEntrega.EN_TRASLADO, pendiente.getEstado());
  }

  @Test
  @DisplayName("Cambio de config max-donaciones-por-lote=2 particiona 5 ítems en 3 solicitudes (2+2+1)")
  void planificacionRespetaTamanoDeLoteConfigurable() {
    ItemPlanificacionRepositoryPort itemRepo = mock(ItemPlanificacionRepositoryPort.class);
    CamionRepositoryPort camionRepo = mock(CamionRepositoryPort.class);
    ChoferRepositoryPort choferRepo = mock(ChoferRepositoryPort.class);
    RutaDeRepartoRepositoryPort rutaRepo = mock(RutaDeRepartoRepositoryPort.class);
    SolicitudPlanificacionRepositoryPort solRepo = mock(SolicitudPlanificacionRepositoryPort.class);

    Direccion dir = new Direccion("Av. Rivadavia", "1000", "CABA");
    List<ItemPlanificacion> items =
        List.of(
            new ItemPlanificacion(UUID.randomUUID(), 10.0, 0.5, dir),
            new ItemPlanificacion(UUID.randomUUID(), 10.0, 0.5, dir),
            new ItemPlanificacion(UUID.randomUUID(), 10.0, 0.5, dir),
            new ItemPlanificacion(UUID.randomUUID(), 10.0, 0.5, dir),
            new ItemPlanificacion(UUID.randomUUID(), 10.0, 0.5, dir));

    when(itemRepo.obtenerTodos()).thenReturn(items);
    when(camionRepo.obtenerTodos())
        .thenReturn(List.of(new Camion(UUID.randomUUID(), "AA111BB", 20.0, 3.0, 5000.0)));
    when(choferRepo.obtenerTodos()).thenReturn(List.of(new Chofer(UUID.randomUUID(), "CH-1", "A")));

    PlanificacionRutasUseCase useCase =
        new PlanificacionRutasUseCase(itemRepo, camionRepo, choferRepo, rutaRepo, solRepo, 2);

    useCase.procesarPlanificacionesPendientes();

    verify(solRepo, times(3)).guardar(any());
    verify(itemRepo).eliminarTodos(any());
  }

  @Test
  @DisplayName("Cambio de config inválido max-donaciones-por-lote=0 sanea a 1 sin bucle infinito")
  void planificacionConLoteCeroSaneaA1() {
    ItemPlanificacionRepositoryPort itemRepo = mock(ItemPlanificacionRepositoryPort.class);
    CamionRepositoryPort camionRepo = mock(CamionRepositoryPort.class);
    ChoferRepositoryPort choferRepo = mock(ChoferRepositoryPort.class);
    RutaDeRepartoRepositoryPort rutaRepo = mock(RutaDeRepartoRepositoryPort.class);
    SolicitudPlanificacionRepositoryPort solRepo = mock(SolicitudPlanificacionRepositoryPort.class);

    Direccion dir = new Direccion("Corrientes", "500", "CABA");
    when(itemRepo.obtenerTodos())
        .thenReturn(List.of(new ItemPlanificacion(UUID.randomUUID(), 5.0, 0.2, dir)));
    when(camionRepo.obtenerTodos())
        .thenReturn(List.of(new Camion(UUID.randomUUID(), "AA111BB", 20.0, 3.0, 5000.0)));
    when(choferRepo.obtenerTodos()).thenReturn(List.of(new Chofer(UUID.randomUUID(), "CH-1", "A")));

    PlanificacionRutasUseCase useCase =
        new PlanificacionRutasUseCase(itemRepo, camionRepo, choferRepo, rutaRepo, solRepo, 0);

    useCase.procesarPlanificacionesPendientes();

    verify(solRepo, times(1)).guardar(any());
  }
}
