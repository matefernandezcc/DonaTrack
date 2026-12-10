package com.donatrack.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DonatrackAuthApplication {
  public static void main(String[] args) {
    SpringApplication.run(DonatrackAuthApplication.class, args);
  }
}
