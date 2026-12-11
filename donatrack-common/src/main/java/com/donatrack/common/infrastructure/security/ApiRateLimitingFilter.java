package com.donatrack.common.infrastructure.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro transversal de Rate Limiting para todos los microservicios backend expuestos vía API
 * Gateway (api.donatrack.social), GraphQL (graphql.donatrack.social) y Auth. Utiliza Token Bucket
 * (Bucket4j) respaldado por caché Caffeine con TTL/LRU.
 *
 * <p>Exime tráfico M2M interno autenticado con X-Service-Key válido (ej. donatrack-web, que ya
 * limita por IP cliente) y rutas de observabilidad/documentación.
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class ApiRateLimitingFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(ApiRateLimitingFilter.class);

  private static final String ERROR_PAYLOAD =
      "{\"status\":429,\"error\":\"RATE_LIMIT_EXCEEDED\","
          + "\"message\":\"Demasiadas solicitudes a la API. Por favor, reintente en unos instantes.\","
          + "\"mensaje\":\"Demasiadas solicitudes a la API. Por favor, reintente en unos instantes.\"}";

  @Value("${donatrack.api.rate-limit.enabled:${API_RATE_LIMIT_ENABLED:true}}")
  private boolean enabled = true;

  @Value("${donatrack.api.rate-limit.requests-per-minute:${API_RATE_LIMIT_RPM:120}}")
  private int requestsPerMinute = 120;

  @Value("${donatrack.api.rate-limit.auth-requests-per-minute:${API_AUTH_RATE_LIMIT_RPM:20}}")
  private int authRequestsPerMinute = 20;

  @Value("${INTERNAL_API_KEY:${donatrack.internal-api-key:donatrack-internal-key-change-in-prod}}")
  private String internalApiKey = "donatrack-internal-key-change-in-prod";

  private final Cache<String, Bucket> bucketCache =
      Caffeine.newBuilder().expireAfterAccess(10, TimeUnit.MINUTES).maximumSize(10_000).build();

  public ApiRateLimitingFilter() {}

  public ApiRateLimitingFilter(
      boolean enabled, int requestsPerMinute, int authRequestsPerMinute, String internalApiKey) {
    this.enabled = enabled;
    this.requestsPerMinute = requestsPerMinute;
    this.authRequestsPerMinute = authRequestsPerMinute;
    this.internalApiKey = internalApiKey;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    if (!enabled) {
      return true;
    }
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
      return true;
    }
    if (hasValidInternalServiceKey(request)) {
      return true;
    }
    String path = resolvePath(request);
    return isExemptPath(path);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    String path = resolvePath(request);
    boolean isAuthEndpoint = isAuthSensitivePath(path);
    int limitRpm = Math.max(1, isAuthEndpoint ? authRequestsPerMinute : requestsPerMinute);
    String clientIp = resolveClientIp(request);
    String bucketKey = (isAuthEndpoint ? "auth:" : "api:") + clientIp;

    Bucket bucket = bucketCache.get(bucketKey, key -> createNewBucket(limitRpm));
    ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

    response.setHeader("X-Rate-Limit-Limit", String.valueOf(limitRpm));

    if (probe.isConsumed()) {
      response.setHeader("X-Rate-Limit-Remaining", String.valueOf(probe.getRemainingTokens()));
      filterChain.doFilter(request, response);
    } else {
      log.warn(
          "API Rate limit excedido ({} rpm) para IP [{}] en endpoint [{} {}]",
          limitRpm,
          clientIp,
          request.getMethod(),
          path);
      long waitSeconds =
          Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
      response.setHeader("X-Rate-Limit-Remaining", "0");
      response.setHeader("Retry-After", String.valueOf(waitSeconds));
      response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.setCharacterEncoding(StandardCharsets.UTF_8.name());
      response.getWriter().write(ERROR_PAYLOAD);
      response.getWriter().flush();
    }
  }

  private Bucket createNewBucket(int rpm) {
    int safeRpm = Math.max(1, rpm);
    Bandwidth limit =
        Bandwidth.builder()
            .capacity(safeRpm)
            .refillGreedy(safeRpm, Duration.ofMinutes(1))
            .build();
    return Bucket.builder().addLimit(limit).build();
  }

  private boolean hasValidInternalServiceKey(HttpServletRequest request) {
    String serviceKey = request.getHeader("X-Service-Key");
    if (serviceKey == null || internalApiKey == null || internalApiKey.isBlank()) {
      return false;
    }
    return MessageDigest.isEqual(
        serviceKey.getBytes(StandardCharsets.UTF_8),
        internalApiKey.getBytes(StandardCharsets.UTF_8));
  }

  private String resolvePath(HttpServletRequest request) {
    String path = request.getServletPath();
    if (path == null || path.isEmpty()) {
      path = request.getRequestURI();
    }
    return path != null ? path : "";
  }

  private boolean isAuthSensitivePath(String path) {
    return path.equals("/auth/login")
        || path.equals("/auth/register")
        || path.equals("/auth/token/exchange")
        || path.startsWith("/api/auth/sso/");
  }

  private boolean isExemptPath(String path) {
    return path.equals("/")
        || path.equals("/index.html")
        || path.startsWith("/actuator")
        || path.startsWith("/swagger-ui")
        || path.startsWith("/v3/api-docs")
        || path.startsWith("/api-docs")
        || path.startsWith("/graphiql")
        || path.startsWith("/healthcheck")
        || path.startsWith("/error")
        || path.equals("/favicon.ico");
  }

  private String resolveClientIp(HttpServletRequest request) {
    String xForwardedFor = request.getHeader("X-Forwarded-For");
    if (xForwardedFor != null && !xForwardedFor.isBlank()) {
      String firstIp = xForwardedFor.split(",")[0].trim();
      if (!firstIp.isEmpty()) {
        return firstIp;
      }
    }
    String remoteAddr = request.getRemoteAddr();
    return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "unknown";
  }

  Cache<String, Bucket> getBucketCache() {
    return bucketCache;
  }
}
