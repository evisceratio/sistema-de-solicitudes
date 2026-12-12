package com.ms.flota.service;

import com.ms.flota.dto.MovimientoRequest;
import com.ms.flota.model.MovimientoModel;
import com.ms.flota.model.VehiculoModel;
import com.ms.flota.repository.MovimientoRepository;
import com.ms.flota.repository.VehiculoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FlotaServiceTest {

    @Mock
    private VehiculoRepository vehiculos;

    @Mock
    private MovimientoRepository movimientos;

    @InjectMocks
    private FlotaService flotaService;

    @Test
    void crearVehiculoExitosoGuardaConIdNulo() {
        VehiculoModel nuevo = new VehiculoModel();
        nuevo.setId(99L);
        nuevo.setPatente("ABCD12");
        nuevo.setModelo("Camion Recolector");
        nuevo.setEstado("DISPONIBLE");

        when(vehiculos.existsByPatente("ABCD12")).thenReturn(false);
        when(vehiculos.save(any(VehiculoModel.class))).thenAnswer(invocation -> {
            VehiculoModel v = invocation.getArgument(0);
            assertNull(v.getId());
            v.setId(1L);
            return v;
        });

        VehiculoModel guardado = flotaService.crearVehiculo(nuevo);

        assertEquals(1L, guardado.getId());
        assertEquals("ABCD12", guardado.getPatente());
    }

    @Test
    void crearVehiculoConPatenteDuplicadaLanzaConflict() {
        VehiculoModel nuevo = new VehiculoModel();
        nuevo.setPatente("ABCD12");
        when(vehiculos.existsByPatente("ABCD12")).thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> flotaService.crearVehiculo(nuevo)
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(vehiculos, never()).save(any());
    }

    @Test
    void eliminarVehiculoConMovimientosAsociadosLanzaConflict() {
        VehiculoModel vehiculo = new VehiculoModel();
        vehiculo.setId(1L);

        when(vehiculos.findById(1L)).thenReturn(Optional.of(vehiculo));
        when(movimientos.existsByVehiculoId(1L)).thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> flotaService.eliminarVehiculo(1L)
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(vehiculos, never()).delete(any());
    }

    @Test
    void registrarDesdeEventoNoDuplicaSiSolicitudYaExiste() {
        MovimientoRequest request = mock(MovimientoRequest.class);
        when(movimientos.existsBySolicitudId(any())).thenReturn(true);

        flotaService.registrarDesdeEvento(request);

        verify(movimientos, never()).save(any());
        verify(vehiculos, never()).findById(any());
    }

    @Test
    void registrarDesdeEventoCreaMovimientoCuandoNoExiste() {
        MovimientoRequest request = mock(MovimientoRequest.class);
        when(request.vehiculoId()).thenReturn(1L);
        when(movimientos.existsBySolicitudId(any())).thenReturn(false);

        VehiculoModel vehiculo = new VehiculoModel();
        vehiculo.setId(1L);
        when(vehiculos.findById(1L)).thenReturn(Optional.of(vehiculo));
        when(movimientos.save(any(MovimientoModel.class))).thenAnswer(i -> i.getArgument(0));

        flotaService.registrarDesdeEvento(request);

        verify(movimientos).save(any(MovimientoModel.class));
    }
}