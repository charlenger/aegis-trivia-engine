/**
 * Server-Authoritative Gameplay Engine bounded module.
 * Owns quiz attempts, Redis TTL timers, atomic GETDEL anti-replay, server-signed roundTokens,
 * penalized lifelines (50:50, Audience, Expert), scoring, and publishes completion events.
 */
@org.springframework.lang.NonNullApi
@org.springframework.lang.NonNullFields
@org.springframework.modulith.ApplicationModule(
        displayName = "Server-Authoritative Gameplay Engine",
        allowedDependencies = {"config", "quiz"})
package com.aegis.trivia.gameplay;
