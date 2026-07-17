package com.finagent.platform.health;

import java.time.Instant;

public record HealthResponse(String service, String status, Instant timestamp) {
}

