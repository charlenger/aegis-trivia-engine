package com.aegis.trivia.stats.internal;

import com.aegis.trivia.stats.UserStatsResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class StatsController {

    private static final String DEFAULT_DEMO_USER = "Alex (Demo)";

    private final UserStatsProjectionService statsService;

    StatsController(UserStatsProjectionService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/users/me/stats")
    UserStatsResponse getMyStats(
            @RequestHeader(value = "X-Aegis-User", required = false) String userHeader) {
        String displayName = (userHeader == null || userHeader.isBlank())
                ? DEFAULT_DEMO_USER
                : userHeader.trim();
        String userId = displayName.toLowerCase().replaceAll("[^a-z0-9]+", "-");
        return statsService.getStatsForUser(userId, displayName);
    }
}
