package com.eventify.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables scheduled jobs such as the event auto-complete job (PRD §6.1).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
