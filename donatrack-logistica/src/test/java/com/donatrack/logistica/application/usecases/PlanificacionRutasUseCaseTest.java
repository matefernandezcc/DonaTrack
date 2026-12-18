package com.donatrack.logistica.application.usecases;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.donatrack.logistica.application.ports.out.CamionRepositoryPort;
import com.donatrack.logistica.application.ports.out.ChoferRepositoryPort;
import com.donatrack.logistica.application.ports.out.ItemPlanificacionRepositoryPort;
import com.donatrack.logistica.application.ports.out.RutaDeRepartoRepositoryPort;
import com.donatrack.logistica.application.ports.out.SolicitudPlanificacionRepositoryPort;
import com.donatrack.logistica.domain.entities.planificacion.ItemPlanificacion;
import com.donatrack.logistica.domain.entities.planificacion.SolicitudPlanificacion;
import com.donatrack.logistica.domain.entities.reparto.Camion;
import com.donatrack.logistica.domain.entities.reparto.Chofer;
import com.donatrack.logistica.domain.entities.reparto.Direccion;
import com.donatrack.logistica.domain.entities.reparto.RutaDeReparto;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PlanificacionRutasUseCaseTest {

  private ItemPlanificacionRepositoryPort itemPlanificacionRepository;
  private CamionRepositoryPort camionRepository;
  private ChoferRepositoryPort choferRepository;
  private RutaDeRepartoRepositoryPort rutaRepository;
  private SolicitudPlanificacionRepositoryPort solicitudRepository;

  private PlanificacionRutasUseCase useCase;

  @BeforeEach
  void setUp() {
    itemPlanificacionRepository = mock(ItemPlanificacionRepositoryPort.class);
    camionRepository = mock(CamionRepositoryPort.class);
    choferRepository = mock(ChoferRepositoryPort.class);
    rutaRepository = mock(RutaDeRepartoRepositoryPort.class);
    solicitudRepository = mock(SolicitudPlanificacionRepositoryPort.class);

    useCase =
        new PlanificacionRutasUseCase(
            itemPlanificacionRepository,
            camionRepository,
            choferRepository,
            rutaRepository,
            solicitudRepository);
    useCase.setGeocodingExternoHabilitado(false);
  }

  @Test
  void sin_items_pendientes_no_hace_nada() {
    when(itemPlanificacionRepository.obtenerTodos()).thenReturn(new ArrayList<>());

    useCase.procesarPlanificacionesPendientes();

    verify(camionRepository, never()).obtenerTodos();
    verify(choferRepository, never()).obtenerTodos();
    verify(solicitudRepository, never()).guardar(any());
  }

  @Test
  void sin_camiones_o_choferes_no_planifica() {
    List<ItemPlanificacion> items = List.of(crearItem());
    when(itemPlanificacionRepository.obtenerTodos()).thenReturn(items);
    when(camionRepository.obtenerTodos()).thenReturn(new ArrayList<>());
    when(choferRepository.obtenerTodos()).thenReturn(new ArrayList<>());

    useCase.procesarPlanificacionesPendientes();

    verify(solicitudRepository, never()).guardar(any());
  }

  @Test
  void respeta_el_limite_de_100_items_por_lote_y_procesa_correctamente() {
    // Preparar 150 ítems (deberían ser 2 lotes: 100 y 50)
    List<ItemPlanificacion> items = new ArrayList<>();
    for (int i = 0; i < 150; i++) {
      items.add(crearItem());
    }

    when(itemPlanificacionRepository.obtenerTodos()).thenReturn(items);
    when(camionRepository.obtenerTodos())
        .thenReturn(List.of(new Camion(UUID.randomUUID(), "ABC1234", 10.0, 2.0, 1000.0)));
    when(choferRepository.obtenerTodos())
        .thenReturn(List.of(new Chofer(UUID.randomUUID(), "CH1", "Juan")));

    // Ejecutar
    useCase.procesarPlanificacionesPendientes();

    // Verificar que se guardaron exactamente 2 solicitudes
    ArgumentCaptor<SolicitudPlanificacion> solicitudCaptor =
        ArgumentCaptor.forClass(SolicitudPlanificacion.class);
    verify(solicitudRepository, times(2)).guardar(solicitudCaptor.capture());

    List<SolicitudPlanificacion> solicitudes = solicitudCaptor.getAllValues();
    assertEquals(2, solicitudes.size());
    assertEquals(100, solicitudes.get(0).getIdsDonaciones().size());
    assertEquals(50, solicitudes.get(1).getIdsDonaciones().size());

    // Verificar que se mandó a eliminar a todos los ítems procesados
    verify(itemPlanificacionRepository, times(1)).eliminarTodos(anyList());
  }

  @Test
  void balancea_flota_eligiendo_camion_y_chofer_con_menos_rutas_asignadas() {
    Camion camion1 = new Camion(UUID.randomUUID(), "AA999ZZ", 20.0, 3.0, 5000.0);
    Camion camion2 = new Camion(UUID.randomUUID(), "AB123CD", 20.0, 3.0, 5000.0);
    Chofer chofer1 = new Chofer(UUID.randomUUID(), "CH-901", "Carlos", "Gomez", "+54 9 11 1111-1111");
    Chofer chofer2 = new Chofer(UUID.randomUUID(), "CH-001", "Nicolas", "Perez", "+54 9 11 2222-2222");

    RutaDeReparto rutaPrevia = new RutaDeReparto();
    rutaPrevia.setId(UUID.randomUUID());
    rutaPrevia.setCamion(camion1);
    rutaPrevia.setChofer(chofer1);

    when(itemPlanificacionRepository.obtenerTodos()).thenReturn(List.of(crearItem()));
    when(camionRepository.obtenerTodos()).thenReturn(List.of(camion1, camion2));
    when(choferRepository.obtenerTodos()).thenReturn(List.of(chofer1, chofer2));
    when(rutaRepository.obtenerTodas()).thenReturn(List.of(rutaPrevia));

    useCase.procesarPlanificacionesPendientes();

    ArgumentCaptor<RutaDeReparto> rutaCaptor = ArgumentCaptor.forClass(RutaDeReparto.class);
    verify(rutaRepository, times(1)).guardar(rutaCaptor.capture());
    assertEquals("AB123CD", rutaCaptor.getValue().getCamion().getPatente());
    assertEquals("CH-001", rutaCaptor.getValue().getChofer().getLegajo());
  }

  @Test
  void agrupa_entregas_de_misma_direccion_en_una_sola_parada_y_separa_distintos_destinos() {
    Camion camion = new Camion(UUID.randomUUID(), "KLD580", 30.0, 3.0, 5000.0);
    Chofer chofer = new Chofer(UUID.randomUUID(), "CH-001", "Nicolas", "Martins", "+54 9 11 2222-2222");

    ItemPlanificacion i1 =
        new ItemPlanificacion(UUID.randomUUID(), 10.0, 0.5, new Direccion("Gascon", "123", "Buenos Aires"));
    ItemPlanificacion i2 =
        new ItemPlanificacion(UUID.randomUUID(), 15.0, 0.5, new Direccion("gascon", "123", "buenos aires"));
    ItemPlanificacion i3 =
        new ItemPlanificacion(UUID.randomUUID(), 20.0, 0.5, new Direccion("Mozart", "2300", "Buenos Aires"));

    when(itemPlanificacionRepository.obtenerTodos()).thenReturn(List.of(i1, i2, i3));
    when(camionRepository.obtenerTodos()).thenReturn(List.of(camion));
    when(choferRepository.obtenerTodos()).thenReturn(List.of(chofer));
    when(rutaRepository.obtenerTodas()).thenReturn(List.of());

    useCase.procesarPlanificacionesPendientes();

    ArgumentCaptor<RutaDeReparto> rutaCaptor = ArgumentCaptor.forClass(RutaDeReparto.class);
    verify(rutaRepository, times(1)).guardar(rutaCaptor.capture());
    RutaDeReparto ruta = rutaCaptor.getValue();
    assertEquals(2, ruta.getParadas().size());
    int totalEntregas = ruta.getParadas().stream().mapToInt(p -> p.getEntregas().size()).sum();
    assertEquals(3, totalEntregas);
  }

  private ItemPlanificacion crearItem() {
    return new ItemPlanificacion(
        UUID.randomUUID(), 10.0, 1.0, new Direccion("Calle", "123", "Ciudad"));
  }
}
