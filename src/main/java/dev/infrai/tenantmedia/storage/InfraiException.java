package dev.infrai.tenantmedia.storage;

import com.fasterxml.jackson.databind.JsonNode;

public final class InfraiException extends RuntimeException {
    private final String code;
    private final int status;
    private final JsonNode detail;

    public InfraiException(String code, int status, JsonNode detail) {
        super(code);
        this.code = code;
        this.status = status;
        this.detail = detail;
    }

    public String code() { return code; }
    public int status() { return status; }
    public JsonNode detail() { return detail; }
}
