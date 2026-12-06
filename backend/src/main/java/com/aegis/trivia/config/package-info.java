/**
 * Shared platform configuration (OpenApi, typed fail-fast {@code AegisProperties}).
 * Marked {@code OPEN} so domain modules can access cross-cutting platform settings
 * without introducing tight business coupling.
 */
@org.springframework.lang.NonNullApi
@org.springframework.lang.NonNullFields
@org.springframework.modulith.ApplicationModule(
        displayName = "Shared Platform Configuration",
        type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package com.aegis.trivia.config;
