package com.ms.auth.service;

import com.ms.auth.dto.LoginRequest;
import com.ms.auth.dto.TokenResponse;
import com.ms.auth.dto.UsuarioRequest;
import com.ms.auth.dto.UsuarioResponse;
import com.ms.auth.model.UsuarioModel;
import com.ms.auth.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository repository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    @InjectMocks
    private UsuarioService usuarioService;

    @Test
    void crearUsuarioExitosoAsignaRolVecinoYEncriptaClave() {
        UsuarioRequest request = new UsuarioRequest("Ana Perez", "ana@test.cl", "Clave123");
        when(repository.existsByCorreo("ana@test.cl")).thenReturn(false);
        when(passwordEncoder.encode("Clave123")).thenReturn("$2a$hash");
        when(repository.save(any(UsuarioModel.class))).thenAnswer(invocation -> {
            UsuarioModel u = invocation.getArgument(0);
            u.setId(1L);
            return u;
        });

        UsuarioResponse response = usuarioService.crear(request);

        assertEquals(1L, response.id());
        assertEquals("Ana Perez", response.nombre());
        assertEquals("ana@test.cl", response.correo());
        assertEquals("VECINO", response.rol());
        verify(passwordEncoder).encode("Clave123");
        verify(repository).save(any(UsuarioModel.class));
    }

    @Test
    void crearUsuarioConCorreoDuplicadoLanzaConflict() {
        UsuarioRequest request = new UsuarioRequest("Ana Perez", "ana@test.cl", "Clave123");
        when(repository.existsByCorreo("ana@test.cl")).thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> usuarioService.crear(request)
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(repository, never()).save(any());
    }

    @Test
    void loginExitosoDevuelveTokenJwt() {
        UsuarioModel usuario = new UsuarioModel();
        usuario.setId(1L);
        usuario.setCorreo("ana@test.cl");
        usuario.setClaveHash("$2a$hash");
        usuario.setRol("VECINO");

        Jwt jwt = new Jwt(
                "token-jwt-prueba",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                Map.of("alg", "HS256"),
                Map.of("sub", "ana@test.cl")
        );

        when(repository.findByCorreo("ana@test.cl")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("Clave123", "$2a$hash")).thenReturn(true);
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(jwt);

        TokenResponse response = usuarioService.login(new LoginRequest("ana@test.cl", "Clave123"));

        assertNotNull(response);
        assertEquals("token-jwt-prueba", response.token());
    }

    @Test
    void loginConClaveIncorrectaLanzaUnauthorized() {
        UsuarioModel usuario = new UsuarioModel();
        usuario.setCorreo("ana@test.cl");
        usuario.setClaveHash("$2a$hash");

        when(repository.findByCorreo("ana@test.cl")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("mala", "$2a$hash")).thenReturn(false);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> usuarioService.login(new LoginRequest("ana@test.cl", "mala"))
        );

        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    @Test
    void buscarUsuarioInexistenteLanzaNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> usuarioService.buscar(99L)
        );

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}