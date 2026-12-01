package com.catalogo.api.exception;

/**
 * The request is well-formed and the target exists, but completing it
 * would violate a business invariant (e.g. deleting a category that still
 * has products). Distinct from ResourceNotFoundException (404: nothing
 * there) and validation errors (400: the payload itself is malformed).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
