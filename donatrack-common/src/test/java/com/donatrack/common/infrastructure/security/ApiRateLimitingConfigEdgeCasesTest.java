package com.donatrack.common.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiRateLimitingConfigEdgeCasesTest {

  @Test
  @DisplayName("Cambio de config RPM=0 o negativo en API/Auth sanea a 1 rpm y refleja header correcto")
  void apiRateLimitConConfigInvalidaSaneaA1() throws Exception {
    ApiRateLimitingFilter filter = new ApiRateLimitingFilter(true, 0, -5, "secret-key");
    FilterChain passThrough = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

    MockHttpServletRequest apiReq = new MockHttpServletRequest("GET", "/api/donaciones");
    apiReq.setRemoteAddr("190.50.1.1");
    MockHttpServletResponse r1 = new MockHttpServletResponse();
    filter.doFilter(apiReq, r1, passThrough);
    assertEquals(200, r1.getStatus());
    assertEquals("1", r1.getHeader("X-Rate-Limit-Limit"));

    MockHttpServletResponse r2 = new MockHttpServletResponse();
    filter.doFilter(apiReq, r2, passThrough);
    assertEquals(429, r2.getStatus());

    MockHttpServletRequest authReq = new MockHttpServletRequest("POST", "/auth/login");
    authReq.setRemoteAddr("190.50.1.2");
    MockHttpServletResponse a1 = new MockHttpServletResponse();
    filter.doFilter(authReq, a1, passThrough);
    assertEquals(200, a1.getStatus());
    assertEquals("1", a1.getHeader("X-Rate-Limit-Limit"));
  }
}
