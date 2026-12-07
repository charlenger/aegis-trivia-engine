package com.aegis.trivia.gameplay;

public enum LifelineType {
    FIFTY_FIFTY(25),
    AUDIENCE(25),
    EXPERT(35);

    private final int penaltyPercent;

    LifelineType(int penaltyPercent) {
        this.penaltyPercent = penaltyPercent;
    }

    public int penaltyPercent() {
        return penaltyPercent;
    }
}
