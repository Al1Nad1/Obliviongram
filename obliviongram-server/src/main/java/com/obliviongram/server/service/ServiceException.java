package com.obliviongram.server.service;

/**
 * Domain-level exception carrying a machine-readable error code for the NDJSON protocol.
 */
public class ServiceException extends Exception {
    private final String code;

    public ServiceException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
