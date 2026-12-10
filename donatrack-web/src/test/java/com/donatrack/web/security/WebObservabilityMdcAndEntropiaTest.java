package com.donatrack.web.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class WebObservabilityMdcAndEntropiaTest {

  @AfterEach
  void cleanUp() {
    SecurityContextHolder.clearContext();
    MDC.clear();
  }

  @Test
  @DisplayName("WebObservabilityMdcFilter: Registra el username del JWT autenticado en MDC y limpia al finalizar")
  void debeRegistrarUsernameRealEnMdcParaUsuarioAutenticado() throws Exception {
    Jwt jwt =
        Jwt.withTokenValue("mock-jwt")
            .header("alg", "HS256")
            .subject(UUID.randomUUID().toString())
            .claim("username", "maria_donante")
            .claim("roles", List.of("DONANTE"))
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_DONANTE"))));

    WebObservabilityMdcFilter filter = new WebObservabilityMdcFilter();
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/app/donante");
    req.addHeader("X-Request-Id", "req-abc-123");
    MockHttpServletResponse res = new MockHttpServletResponse();

    AtomicReference<String> capturedUser = new AtomicReference<>();
    AtomicReference<String> capturedReqId = new AtomicReference<>();
    FilterChain chain =
        (request, response) -> {
          capturedUser.set(MDC.get("user"));
          capturedReqId.set(MDC.get("requestId"));
        };

    filter.doFilter(req, res, chain);

    assertEquals("maria_donante", capturedUser.get());
    assertEquals("req-abc-123", capturedReqId.get());
    assertEquals("req-abc-123", res.getHeader("X-Request-Id"));
    assertNull(MDC.get("user"));
    assertNull(MDC.get("requestId"));
  }

  @Test
  @DisplayName("WebObservabilityMdcFilter: Usa anonymous cuando no hay sesión autenticada")
  void debeUsarAnonymousCuandoNoHayAutenticacion() throws Exception {
    WebObservabilityMdcFilter filter = new WebObservabilityMdcFilter();
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/");
    MockHttpServletResponse res = new MockHttpServletResponse();

    AtomicReference<String> capturedUser = new AtomicReference<>();
    filter.doFilter(req, res, (request, response) -> capturedUser.set(MDC.get("user")));

    assertEquals("anonymous", capturedUser.get());
    assertNotNull(res.getHeader("X-Request-Id"));
  }

  @Test
  @DisplayName("WebCredencialesEntropiaValidator: Bloquea arranque en prod con claves por defecto o cortas")
  void debeRechazarClavesInsegurasEnProd() {
    MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
    prodEnv.setActiveProfiles("prod");

    WebCredencialesEntropiaValidator defaultInternal =
        new WebCredencialesEntropiaValidator(
            prodEnv,
            WebCredencialesEntropiaValidator.DEFAULT_INTERNAL_KEY,
            "UnaClaveJwtProductivaMuySeguraDeMasDe32Caracteres2026!");
    assertThrows(IllegalStateException.class, defaultInternal::validarCredenciales);

    WebCredencialesEntropiaValidator defaultJwt =
        new WebCredencialesEntropiaValidator(
            prodEnv,
            "UnaClaveInternaProductivaMuySeguraDeMasDe32Caracteres2026!",
            WebCredencialesEntropiaValidator.DEFAULT_JWT_SECRET);
    assertThrows(IllegalStateException.class, defaultJwt::validarCredenciales);

    WebCredencialesEntropiaValidator validProd =
        new WebCredencialesEntropiaValidator(
            prodEnv,
            "UnaClaveInternaProductivaMuySeguraDeMasDe32Caracteres2026!",
            "UnaClaveJwtProductivaMuySeguraDeMasDe32Caracteres2026!");
    assertDoesNotThrow(validProd::validarCredenciales);
  }

  @Test
  @DisplayName("WebCredencialesEntropiaValidator: Permite claves por defecto en perfil local")
  void debePermitirClavesPorDefectoEnLocal() {
    MockEnvironment localEnv = new MockEnvironment();
    localEnv.setActiveProfiles("local");

    WebCredencialesEntropiaValidator localValidator =
        new WebCredencialesEntropiaValidator(
            localEnv,
            WebCredencialesEntropiaValidator.DEFAULT_INTERNAL_KEY,
            WebCredencialesEntropiaValidator.DEFAULT_JWT_SECRET);
    assertDoesNotThrow(localValidator::validarCredenciales);
  }
}
