package com.f1chatter.backend.controller

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Liveness endpoint. Deliberately touches no repositories: the keep-alive cron hits this every
 * few minutes to stop Render from spinning the service down, and a database query here would
 * also keep Neon's compute awake around the clock.
 */
@RestController
class HealthController {

    /**
     * Reachable at `/api/health` in every environment, since the servlet context path is `/api`.
     */
    @GetMapping("/health")
    fun health(): Map<String, String> {
        return mapOf("status" to "UP")
    }

    /**
     * Legacy mapping, reachable at `/api/api/health` in deployed environments. Kept so existing
     * Render health checks and bookmarks keep working.
     */
    @GetMapping("/api/health")
    fun healthCheck(): Map<String, String> {
        return health()
    }
}
