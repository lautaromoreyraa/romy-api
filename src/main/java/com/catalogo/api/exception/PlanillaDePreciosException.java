package com.catalogo.api.exception;

public class PlanillaDePreciosException extends RuntimeException {

    public PlanillaDePreciosException(String message) {
        super(message);
    }

    public PlanillaDePreciosException(String message, Throwable cause) {
        super(message, cause);
    }
}
