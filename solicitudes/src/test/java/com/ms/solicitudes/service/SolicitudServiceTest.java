package com.ms.solicitudes.service;

import com.ms.solicitudes.messaging.SolicitudEventProducer;
import com.ms.solicitudes.model.SolicitudModel;
import com.ms.solicitudes.repository.SolicitudRepository;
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
class SolicitudServiceTest {

    @Mock
    private SolicitudRepository repository;

    @Mock
    private SolicitudEventProducer eventProducer;

    @InjectMocks
    private SolicitudService solicitudService;

    @Test
    void crearSolicitudGuardaComoPendienteYPublicaEventoEnSqs() {
        SolicitudModel entrada = new SolicitudModel();
        entrada.setId("id-previo");
        entrada.setDireccion("Av. Alemania 123");

        when(repository.save(any(SolicitudModel.class))).thenAnswer(invocation -> {
            SolicitudModel s = invocation.getArgument(0);
            assertNull(s.getId());
            s.setId("sol-001");
            return s;
        });

        SolicitudModel resultado = solicitudService.crear(entrada);

        assertEquals("sol-001", resultado.getId());
        assertEquals("PENDIENTE", resultado.getEstado());
        assertEquals("En cola SQS pendiente de confirmacion", resultado.getDetalleProcesamiento());
        verify(repository).save(entrada);
        verify(eventProducer).publicarSolicitudCreada(resultado);
    }

    @Test
    void buscarSolicitudInexistenteLanzaNotFound() {
        when(repository.findById("no-existe")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> solicitudService.buscar("no-existe")
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void actualizarSolicitudModificaEstadoYDireccion() {
        SolicitudModel existente = new SolicitudModel();
        existente.setId("sol-001");
        existente.setDireccion("Direccion Antigua");
        existente.setEstado("PENDIENTE");

        SolicitudModel cambios = new SolicitudModel();
        cambios.setDireccion("Av. Caupolican 456");
        cambios.setEstado("CONFIRMADA");

        when(repository.findById("sol-001")).thenReturn(Optional.of(existente));
        when(repository.save(any(SolicitudModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SolicitudModel actualizada = solicitudService.actualizar("sol-001", cambios);

        assertEquals("Av. Caupolican 456", actualizada.getDireccion());
        assertEquals("CONFIRMADA", actualizada.getEstado());
    }

    @Test
    void eliminarSolicitudExistenteLaBorraDelRepositorio() {
        SolicitudModel existente = new SolicitudModel();
        existente.setId("sol-001");
        when(repository.findById("sol-001")).thenReturn(Optional.of(existente));

        solicitudService.eliminar("sol-001");

        verify(repository).delete(existente);
    }
}