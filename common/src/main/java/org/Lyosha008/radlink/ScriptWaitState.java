package org.Lyosha008.radlink;

final class ScriptWaitState {
    enum Result {
        WAITING,
        CONTINUE,
        CANCEL
    }

    private final boolean hasTimer;
    private final boolean waitForCondition;
    private int ticksRemaining;

    ScriptWaitState(int ticks, boolean waitForCondition) {
        this.hasTimer = ticks > 0;
        this.ticksRemaining = Math.max(0, ticks);
        this.waitForCondition = waitForCondition;
    }

    Result tick(boolean stopConditionMet, boolean continueConditionMet) {
        if (stopConditionMet) return Result.CANCEL;
        if (continueConditionMet) return Result.CONTINUE;

        if (ticksRemaining > 0) {
            ticksRemaining--;
            return Result.WAITING;
        }
        if (hasTimer) return Result.CONTINUE;
        return waitForCondition ? Result.WAITING : Result.CONTINUE;
    }
}