package de.perrzes.quadrocloud.shield.engine;

public record Decision(Action action, String message) {
    public enum Action {
        ALLOW,
        DROP,
        KICK
    }

    private static final Decision ALLOWED = new Decision(Action.ALLOW, "");

    public static Decision allow() {
        return ALLOWED;
    }

    public static Decision drop(String reason) {
        return new Decision(Action.DROP, reason);
    }

    public static Decision kick(String message) {
        return new Decision(Action.KICK, message);
    }

    public boolean allowed() {
        return action == Action.ALLOW;
    }
}
