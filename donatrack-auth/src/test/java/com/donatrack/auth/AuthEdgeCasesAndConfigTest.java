package com.donatrack.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.donatrack.auth.application.service.AuthService;
import com.donatrack.auth.domain.entities.Rol;
import com.donatrack.auth.domain.entities.Usuario;
import com.donatrack.auth.infrastructure.adapters.in.api.dto.LoginRequest;
import com.donatrack.auth.infrastructure.adapters.in.api.dto.RegisterRequest;
import com.donatrack.auth.infrastructure.adapters.out.jwt.JwtService;
import com.donatrack.auth.infrastructure.adapters.out.persistence.UsuarioRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthEdgeCasesAndConfigTest {

  private static final String TEST_SECRET =
      "SuperSecretoDePruebaDonaTrack2026ConMasDe32BytesSeguro!";

  private UsuarioRepository usuarioRepository;
  private PasswordEncoder passwordEncoder;
  private JwtService jwtService;
  private AuthService authService;

  @BeforeEach
  void setUp() {
    usuarioRepository = mock(UsuarioRepository.class);
    passwordEncoder = new BCryptPasswordEncoder();
    jwtService = new JwtService(TEST_SECRET, 60);
    authService = new AuthService(usuarioRepository, jwtService, passwordEncoder);
  }

  @Test
  @DisplayName("Autorregistro público rechaza escalada directa a rol ADMIN")
  void registrarUsuarioRechazaRolAdmin() {
    when(usuarioRepository.existsByUsername("atacante")).thenReturn(false);
    when(usuarioRepository.existsByEmail("atacante@test.com")).thenReturn(false);

    RegisterRequest req =
        new RegisterRequest("atacante", "Password123!", "Atacante", "atacante@test.com", "ADMIN");

    IllegalArgumentException ex =
        assertThrows(IllegalArgumentException.class, () -> authService.registrarUsuario(req));
    assertTrue(ex.getMessage().contains("ADMIN"));
    verify(usuarioRepository, never()).save(any());
  }

  @Test
  @DisplayName("Login con entradas nulas o vacías devuelve IllegalArgumentException y nunca NPE")
  void loginConEntradasHumanasInvalidas() {
    assertThrows(IllegalArgumentException.class, () -> authService.login(null));
    assertThrows(
        IllegalArgumentException.class, () -> authService.login(new LoginRequest(null, "123")));
    assertThrows(
        IllegalArgumentException.class, () -> authService.login(new LoginRequest("   ", "123")));
    assertThrows(
        IllegalArgumentException.class, () -> authService.login(new LoginRequest("admin", "")));
    assertThrows(
        IllegalArgumentException.class, () -> authService.login(new LoginRequest("admin", null)));
  }

  @Test
  @DisplayName("Registro con campos obligatorios en blanco falla limpiamente sin NPE")
  void registroConCamposObligatoriosFaltantes() {
    assertThrows(IllegalArgumentException.class, () -> authService.registrarUsuario(null));
    assertThrows(
        IllegalArgumentException.class,
        () -> authService.registrarUsuario(new RegisterRequest(" ", "pwd", "Nom", "a@b.c", null)));
    assertThrows(
        IllegalArgumentException.class,
        () -> authService.registrarUsuario(new RegisterRequest("usr", " ", "Nom", "a@b.c", null)));
    assertThrows(
        IllegalArgumentException.class,
        () -> authService.registrarUsuario(new RegisterRequest("usr", "pwd", " ", "a@b.c", null)));
  }

  @Test
  @DisplayName("Exchange code nulo, vacío o reutilizado es rechazado limpiamente")
  void exchangeCodeNuloVacioOReutilizado() {
    assertThrows(IllegalArgumentException.class, () -> authService.exchangeCode(null));
    assertThrows(IllegalArgumentException.class, () -> authService.exchangeCode("   "));

    Usuario usuario =
        Usuario.builder()
            .id(UUID.randomUUID())
            .username("donante1")
            .password("hash")
            .nombre("Donante Uno")
            .email("d1@test.com")
            .rol(Rol.DONANTE)
            .personaId(UUID.randomUUID())
            .build();
    String code = authService.generarCodigoIntercambio(usuario);
    assertNotNull(authService.exchangeCode(code));
    // Segundo intento con el mismo código (doble clic / replay) debe fallar
    assertThrows(IllegalArgumentException.class, () -> authService.exchangeCode(code));
  }

  @Test
  @DisplayName("Cambio de config donatrack.jwt-ttl-minutes <= 0 sanea a 1 minuto y emite JWT válido")
  void jwtServiceConTtlCeroONegativoSaneaAMinimoSeguro() {
    JwtService jwtCero = new JwtService(TEST_SECRET, 0);
    JwtService jwtNegativo = new JwtService(TEST_SECRET, -30);

    Usuario usuario =
        Usuario.builder()
            .id(UUID.randomUUID())
            .username("examuser")
            .password("hash")
            .nombre("Exam User")
            .email("exam@test.com")
            .rol(Rol.DONANTE)
            .personaId(UUID.randomUUID())
            .build();

    String t1 = jwtCero.generarToken(usuario);
    String t2 = jwtNegativo.generarToken(usuario);

    assertTrue(jwtCero.validarToken(t1));
    assertTrue(jwtNegativo.validarToken(t2));
    assertEquals(60L, jwtCero.getExpiresInSeconds());
    assertEquals(60L, jwtNegativo.getExpiresInSeconds());
  }

  @Test
  @DisplayName("JwtService rechaza secreto vacío al inicializarse")
  void jwtServiceRechazaSecretoVacio() {
    assertThrows(IllegalArgumentException.class, () -> new JwtService("   ", 60));
    assertThrows(IllegalArgumentException.class, () -> new JwtService(null, 60));
  }
}
