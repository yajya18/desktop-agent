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
}
