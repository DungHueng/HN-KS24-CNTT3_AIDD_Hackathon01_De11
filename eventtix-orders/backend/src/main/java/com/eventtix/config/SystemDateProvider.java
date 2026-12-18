package com.eventtix.config;

import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Centralized provider for the configured system date (EVENTTIX_TODAY). */
@Component
public class SystemDateProvider {
  private final LocalDate today;

  public SystemDateProvider(@Value("${eventtix.today:2026-12-19}") String configuredToday) {
    this.today = LocalDate.parse(configuredToday.trim());
  }

  public LocalDate getToday() {
    return today;
  }
}
