package com.agent.core;

public interface AgentListener {
    void onTaskStarted(String task);
    void onIteration(int n);
    void onReason(String reason);
    void onAction(String description);
    void onApprovalRequested(String description);
    void onWarning(String warning);
    void onFinished(AgentResult result);
    default void onWaitingForModel(int elapsedSeconds) {}
    default void onError(String friendlyMessage, Throwable cause) {}
    /** The annotated screenshot (with the numbered grid) sent to the model for this step. */
    default void onFrame(int step, java.awt.image.BufferedImage annotated, int cols, int rows) {}
    /** Outcome of the action last reported by {@link #onAction}: ok, how long it took, and why it failed. */
    default void onActionResult(boolean ok, long millis, String detail) {}
}
