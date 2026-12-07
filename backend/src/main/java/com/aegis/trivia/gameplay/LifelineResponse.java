package com.aegis.trivia.gameplay;

import java.util.List;
import org.springframework.lang.Nullable;

public record LifelineResponse(
        LifelineType type,
        int penaltyPercent,
        List<LifelineType> lifelinesUsed,
        @Nullable List<Integer> eliminatedIndices,
        @Nullable List<Integer> audiencePercentages,
        @Nullable String expertHint) {

    public LifelineResponse {
        lifelinesUsed = List.copyOf(lifelinesUsed);
        eliminatedIndices = eliminatedIndices == null ? null : List.copyOf(eliminatedIndices);
        audiencePercentages = audiencePercentages == null ? null : List.copyOf(audiencePercentages);
    }
}
