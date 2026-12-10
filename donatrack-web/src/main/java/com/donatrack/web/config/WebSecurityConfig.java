package com.donatrack.web.config;

import com.donatrack.web.security.WebObservabilityMdcFilter;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfig {

  @Value("${donatrack.jwt-secret}")
  private String jwtSecret;

  @Bean
  public SecurityFilterChain filterChain(
      HttpSecurity http, WebObservabilityMdcFilter webObservabilityMdcFilter) throws Exception {
    http.csrf(
            csrf ->
                csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
        .securityContext(sc -> sc.securityContextRepository(securityContextRepository()))
        .addFilterAfter(webObservabilityMdcFilter, SecurityContextHolderFilter.class)
        .headers(
            headers ->
                headers
                    .contentSecurityPolicy(
                        csp ->
                            csp.policyDirectives(
                                "default-src 'self'; "
                                    + "script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://unpkg.com https://cdn.c360a.salesforce.com https://*.my.site.com https://*.salesforce.com https://*.salesforce-scrt.com; "
                                    + "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://unpkg.com https://fonts.googleapis.com https://*.my.site.com https://*.salesforce.com; "
                                    + "img-src 'self' data: blob: https:; "
                                    + "font-src 'self' data: https://fonts.gstatic.com https://cdn.jsdelivr.net https://*.my.site.com; "
                                    + "frame-src 'self' https://*.my.site.com https://*.salesforce.com https://*.salesforce-scrt.com; "
                                    + "connect-src 'self' https://blobatar.dev https://cdn.c360a.salesforce.com https://*.salesforce.com https://*.my.site.com https://*.salesforce-scrt.com https://*.tile.openstreetmap.org; "
                                    + "frame-ancestors 'none';"))
                    .httpStrictTransportSecurity(
                        hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
                    .frameOptions(frame -> frame.deny())
                    .contentTypeOptions(ct -> {})
                    .referrerPolicy(
                        ref ->
                            ref.policy(
                                org.springframework.security.web.header.writers
                                    .ReferrerPolicyHeaderWriter.ReferrerPolicy
                                    .STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/",
                        "/novedades",
                        "/novedades/**",
                        "/privacidad",
                        "/terminos",
                        "/login",
                        "/registro",
                        "/auth/**",
                        "/oauth2/**",
                        "/api/public/**",
                        "/css/**",
                        "/js/**",
                        "/img/**",
                        "/remitos/**",
                        "/fotos/**",
                        "/assets/**",
                        "/favicon.svg",
                        "/healthcheck",
                        "/actuator/health",
                        "/actuator/info",
                        "/actuator/prometheus",
                        "/error")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/notificaciones/mis-alertas")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(
            logout ->
                logout
                    .logoutUrl("/logout")
                    .logoutSuccessUrl("/login?logout=true")
                    .invalidateHttpSession(true)
                    .deleteCookies("JSESSIONID"));

    return http.build();
  }

  @Bean
  public JwtDecoder jwtDecoder() {
    SecretKey key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
  }

  @Bean
  public SecurityContextRepository securityContextRepository() {
    return new HttpSessionSecurityContextRepository();
  }

  /** Evita doble registro en el contenedor Servlet al estar integrado en SecurityFilterChain. */
  @Bean
  public FilterRegistrationBean<WebObservabilityMdcFilter> webObservabilityMdcFilterRegistration(
      WebObservabilityMdcFilter filter) {
    FilterRegistrationBean<WebObservabilityMdcFilter> registration =
        new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }
}
