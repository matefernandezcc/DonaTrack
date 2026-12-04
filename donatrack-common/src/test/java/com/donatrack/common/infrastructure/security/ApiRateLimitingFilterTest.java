package com.donatrack.common.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiRateLimitingFilterTest {

  private static final String INTERNAL_KEY = "clave-interna-m2m-super-segura-de-32-bytes";

  @Test
  @DisplayName("API Rate Limit: Permite solicitudes dentro de la cuota y bloquea la N+1 con HTTP 429")
  void debeBloquearSolicitudExcedenteEnApiYGraphql() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 3, 2, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    for (int i = 1; i <= 3; i++) {
      MockHttpServletRequest req = new MockHttpServletRequest("POST", "/graphql");
      req.setRemoteAddr("190.10.20.30");
      MockHttpServletResponse res = new MockHttpServletResponse();

      filter.doFilter(req, res, chain);

      assertEquals(200, res.getStatus());
      assertEquals("3", res.getHeader("X-Rate-Limit-Limit"));
      assertEquals(String.valueOf(3 - i), res.getHeader("X-Rate-Limit-Remaining"));
    }

    verify(chain, times(3)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());

    MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/graphql");
    blockedReq.setRemoteAddr("190.10.20.30");
    MockHttpServletResponse blockedRes = new MockHttpServletResponse();

    filter.doFilter(blockedReq, blockedRes, chain);

    assertEquals(429, blockedRes.getStatus());
    assertEquals("0", blockedRes.getHeader("X-Rate-Limit-Remaining"));
    assertNotNull(blockedRes.getHeader("Retry-After"));
    assertTrue(blockedRes.getContentAsString().contains("RATE_LIMIT_EXCEEDED"));
    verify(chain, times(3)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("API Rate Limit: Aplica cuota más estricta en /auth/login contra fuerza bruta")
  void debeAplicarCuotaEstrictaEnAuthLogin() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 100, 2, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    for (int i = 0; i < 2; i++) {
      MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
      req.addHeader("X-Forwarded-For", "200.1.2.3, 10.0.0.1");
      MockHttpServletResponse res = new MockHttpServletResponse();
      filter.doFilter(req, res, chain);
      assertEquals(200, res.getStatus());
      assertEquals("2", res.getHeader("X-Rate-Limit-Limit"));
    }

    MockHttpServletRequest thirdReq = new MockHttpServletRequest("POST", "/auth/login");
    thirdReq.addHeader("X-Forwarded-For", "200.1.2.3, 10.0.0.1");
    MockHttpServletResponse thirdRes = new MockHttpServletResponse();
    filter.doFilter(thirdReq, thirdRes, chain);

    assertEquals(429, thirdRes.getStatus());
    assertTrue(thirdRes.getContentAsString().contains("RATE_LIMIT_EXCEEDED"));
  }

  @Test
  @DisplayName("API Rate Limit: Exime tráfico M2M interno con X-Service-Key válido")
  void debeEximirTraficoInternoConServiceKeyValida() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 1, 1, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    for (int i = 0; i < 5; i++) {
      MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/donaciones");
      req.setRemoteAddr("172.18.0.5");
      req.addHeader("X-Service-Key", INTERNAL_KEY);
      MockHttpServletResponse res = new MockHttpServletResponse();

      filter.doFilter(req, res, chain);

      assertEquals(200, res.getStatus());
      assertNull(res.getHeader("X-Rate-Limit-Remaining"));
    }

    verify(chain, times(5)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("API Rate Limit: No exime tráfico con X-Service-Key inválida")
  void debeLimitarTraficoConServiceKeyInvalida() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 1, 1, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/donaciones");
    req1.setRemoteAddr("181.20.30.40");
    req1.addHeader("X-Service-Key", "clave-falsa");
    filter.doFilter(req1, new MockHttpServletResponse(), chain);

    MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/donaciones");
    req2.setRemoteAddr("181.20.30.40");
    req2.addHeader("X-Service-Key", "clave-falsa");
    MockHttpServletResponse res2 = new MockHttpServletResponse();
    filter.doFilter(req2, res2, chain);

    assertEquals(429, res2.getStatus());
    verify(chain, times(1)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("API Rate Limit: Exime actuator, swagger, graphiql y preflight OPTIONS")
  void debeEximirRutasDeObservabilidadDocsYOptions() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 1, 1, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    String[] exemptPaths = {
      "/actuator/prometheus",
      "/actuator/health",
      "/swagger-ui/index.html",
      "/v3/api-docs",
      "/graphiql"
    };

    for (String p : exemptPaths) {
      MockHttpServletRequest req = new MockHttpServletRequest("GET", p);
      req.setRemoteAddr("10.0.0.1");
      MockHttpServletResponse res = new MockHttpServletResponse();
      filter.doFilter(req, res, chain);
      assertEquals(200, res.getStatus());
      assertNull(res.getHeader("X-Rate-Limit-Remaining"));
    }

    MockHttpServletRequest optionsReq = new MockHttpServletRequest("OPTIONS", "/graphql");
    optionsReq.setRemoteAddr("10.0.0.1");
    MockHttpServletResponse optionsRes = new MockHttpServletResponse();
    filter.doFilter(optionsReq, optionsRes, chain);
    assertEquals(200, optionsRes.getStatus());
    assertNull(optionsRes.getHeader("X-Rate-Limit-Remaining"));

    verify(chain, times(exemptPaths.length + 1))
        .doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("API Rate Limit: Deshabilitado por configuración omite completamente el filtro")
  void debeOmitirFiltroCuandoEstaDeshabilitado() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(false, 1, 1, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    for (int i = 0; i < 3; i++) {
      MockHttpServletRequest req = new MockHttpServletRequest("POST", "/graphql");
      MockHttpServletResponse res = new MockHttpServletResponse();
      filter.doFilter(req, res, chain);
      assertEquals(200, res.getStatus());
    }

    assertEquals(0, filter.getBucketCache().estimatedSize());
    verify(chain, times(3)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
  }

  @Test
  @DisplayName("API Rate Limit: IPs distintas mantienen buckets independientes")
  void debeAislarBucketsPorIpCliente() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 1, 1, INTERNAL_KEY);
    FilterChain chain = mock(FilterChain.class);

    MockHttpServletRequest reqIp1 = new MockHttpServletRequest("GET", "/api/donaciones");
    reqIp1.setRemoteAddr("1.1.1.1");
    filter.doFilter(reqIp1, new MockHttpServletResponse(), chain);

    MockHttpServletRequest reqIp1Blocked = new MockHttpServletRequest("GET", "/api/donaciones");
    reqIp1Blocked.setRemoteAddr("1.1.1.1");
    MockHttpServletResponse resIp1Blocked = new MockHttpServletResponse();
    filter.doFilter(reqIp1Blocked, resIp1Blocked, chain);
    assertEquals(429, resIp1Blocked.getStatus());

    MockHttpServletRequest reqIp2 = new MockHttpServletRequest("GET", "/api/donaciones");
    reqIp2.setRemoteAddr("2.2.2.2");
    MockHttpServletResponse resIp2 = new MockHttpServletResponse();
    filter.doFilter(reqIp2, resIp2, chain);
    assertEquals(200, resIp2.getStatus());

    verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    verify(chain, never()).doFilter(reqIp1Blocked, resIp1Blocked);
  }
}
