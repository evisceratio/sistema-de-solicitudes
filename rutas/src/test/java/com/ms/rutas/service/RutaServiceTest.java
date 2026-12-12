package com.ms.rutas.service;

import com.ms.rutas.model.ParadaModel;
import com.ms.rutas.model.RutaModel;
import com.ms.rutas.repository.RutaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RutaServiceTest {

    @Mock
    private RutaRepository repository;

    @InjectMocks
    private RutaService rutaService;

    @Test
    void crearRutaAsignaRelacionBidireccionalConParadas() {
        ParadaModel parada = new ParadaModel();
        parada.setId(50L);
        parada.setNombre("Av. Alemania 123");
        parada.setOrden(1);

        RutaModel ruta = new RutaModel();
        ruta.setId(10L);
        ruta.setNombre("Ruta Centro");
        ruta.setOrigen("Base Norte");
        ruta.setDestino("Vertedero Sur");
        ruta.setParadas(List.of(parada));

        when(repository.save(any(RutaModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RutaModel resultado = rutaService.crear(ruta);

        assertNull(resultado.getId());
        assertEquals(1, resultado.getParadas().size());
        assertNull(resultado.getParadas().get(0).getId());
        assertSame(resultado, resultado.getParadas().get(0).getRuta());
    }

    @Test
    void crearRutaConParadasNulasInicializaListaVacia() {
        RutaModel ruta = new RutaModel();
        ruta.setNombre("Ruta Sin Paradas");
        ruta.setParadas(null);

        when(repository.save(any(RutaModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RutaModel resultado = rutaService.crear(ruta);

        assertNotNull(resultado.getParadas());
        assertTrue(resultado.getParadas().isEmpty());
    }

    @Test
    void actualizarRutaReemplazaDatosYParadas() {
        RutaModel existente = new RutaModel();
        existente.setId(1L);
        existente.setNombre("Ruta Vieja");
        existente.setParadas(new ArrayList<>());

        ParadaModel nuevaParada = new ParadaModel();
        nuevaParada.setNombre("Plaza Anibal Pinto");
        nuevaParada.setOrden(1);

        RutaModel cambios = new RutaModel();
        cambios.setNombre("Ruta Renovada");
        cambios.setOrigen("Sector Poniente");
        cambios.setDestino("Planta Tratamiento");
        cambios.setParadas(List.of(nuevaParada));

        when(repository.findById(1L)).thenReturn(Optional.of(existente));
        when(repository.save(any(RutaModel.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RutaModel actualizada = rutaService.actualizar(1L, cambios);

        assertEquals("Ruta Renovada", actualizada.getNombre());
        assertEquals("Sector Poniente", actualizada.getOrigen());
        assertEquals(1, actualizada.getParadas().size());
        assertEquals("Plaza Anibal Pinto", actualizada.getParadas().get(0).getNombre());
        assertSame(existente, actualizada.getParadas().get(0).getRuta());
    }

    @Test
    void buscarRutaInexistenteLanzaNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> rutaService.buscar(99L)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}