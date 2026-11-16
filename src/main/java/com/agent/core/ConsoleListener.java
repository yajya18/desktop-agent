package com.agent.core;

public class ConsoleListener implements AgentListener {
    @Override
    public void onTaskStarted(String task) {
        System.out.println("Starting task: " + task);
    }

    @Override
    public void onIteration(int n) {
        System.out.println("\n--- Iteration " + n + " ---");
    }

    @Override
    public void onReason(String reason) {
        System.out.println("Reason: " + reason);
    }

    @Override
    public void onAction(String description) {
        System.out.println("Executing: " + description);
    }

    @Override
    public void onApprovalRequested(String description) {
        // Handled by AgentController's Swing or Scanner logic, but we can log it here if needed
        System.out.println("Awaiting focus-free approval for: " + description);
    }

    @Override
    public void onWarning(String warning) {
        System.out.println(warning);
    }

    @Override
    public void onFinished(AgentResult result) {
        System.out.println("Task finished with result: " + result);
    }
}
