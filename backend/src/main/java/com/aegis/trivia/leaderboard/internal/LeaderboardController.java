package com.aegis.trivia.leaderboard.internal;

import com.aegis.trivia.leaderboard.QuizLeaderboardResponse;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class LeaderboardController {

    private final LeaderboardProjectionService leaderboardService;

    LeaderboardController(LeaderboardProjectionService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    @GetMapping("/quizzes/{quizId}/leaderboard")
    QuizLeaderboardResponse getLeaderboard(@PathVariable UUID quizId) {
        return leaderboardService.getLeaderboard(quizId);
    }
}
