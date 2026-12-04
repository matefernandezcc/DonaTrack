package com.donatrack.common.infrastructure.security;

import com.donatrack.common.infrastructure.observability.ObservabilityMdcFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.web.SecurityFilterChain;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ServiceSecurityAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean(SecurityFilterChain.class)
  public ServiceSecurityFilter serviceSecurityFilter() {
    return new ServiceSecurityFilter();
  }

  @Bean
  @ConditionalOnMissingBean(ObservabilityMdcFilter.class)
  public ObservabilityMdcFilter observabilityMdcFilter() {
    return new ObservabilityMdcFilter();
  }

  @Bean
  @ConditionalOnMissingBean(ApiRateLimitingFilter.class)
  public ApiRateLimitingFilter apiRateLimitingFilter() {
    return new ApiRateLimitingFilter();
  }
}
