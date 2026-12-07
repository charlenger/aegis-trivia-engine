/**
 * Quiz Catalog & Sharing bounded module.
 * Owns immutable quiz persistence, canonical SHA-256 fingerprinting,
 * and high-entropy Share Code lookup. Independent of all other domain modules.
 */
@org.springframework.lang.NonNullApi
@org.springframework.lang.NonNullFields
@org.springframework.modulith.ApplicationModule(
        displayName = "Quiz Catalog & Sharing",
        allowedDependencies = {"config"})
package com.aegis.trivia.quiz;
