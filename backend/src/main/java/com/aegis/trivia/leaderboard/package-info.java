/**
 * Per-Quiz Leaderboard Projections bounded module (CQRS Read Model).
 * Reacts asynchronously to gameplay completion events to maintain first-run verified rankings.
 */
@org.springframework.lang.NonNullApi
@org.springframework.lang.NonNullFields
@org.springframework.modulith.ApplicationModule(
        displayName = "Per-Quiz Leaderboard Projections",
        allowedDependencies = {"gameplay"})
package com.aegis.trivia.leaderboard;
