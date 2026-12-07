/**
 * Personal Analytics & Spaced Repetition bounded module (CQRS Read Model).
 * Reacts asynchronously to gameplay completion events to update personal mastery,
 * replay speed-run history, and SM-2 review schedules.
 */
@org.springframework.lang.NonNullApi
@org.springframework.lang.NonNullFields
@org.springframework.modulith.ApplicationModule(
        displayName = "Personal Analytics & Spaced Repetition",
        allowedDependencies = {"config", "gameplay"})
package com.aegis.trivia.stats;
