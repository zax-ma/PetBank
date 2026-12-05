package by.petbank.antifraud.gateway.model;

public record GatewayOutcome(Status status, String message) {
    public enum Status {
        OK,
        ACCEPTED,
        BAD_REQUEST,
        TOO_MANY_REQUESTS,
        SERVICE_UNAVAILABLE,
        INTERNAL_ERROR
    }

    public static GatewayOutcome ok(String msg) { return new GatewayOutcome(Status.OK, msg); }
    public static GatewayOutcome accepted(String msg) { return new GatewayOutcome(Status.ACCEPTED, msg); }
    public static GatewayOutcome badRequest(String msg) { return new GatewayOutcome(Status.BAD_REQUEST, msg); }
    public static GatewayOutcome rateLimited(String msg) { return new GatewayOutcome(Status.TOO_MANY_REQUESTS, msg); }
    public static GatewayOutcome unavailable(String msg) { return new GatewayOutcome(Status.SERVICE_UNAVAILABLE, msg); }
    public static GatewayOutcome error(String msg) { return new GatewayOutcome(Status.INTERNAL_ERROR, msg); }

}
