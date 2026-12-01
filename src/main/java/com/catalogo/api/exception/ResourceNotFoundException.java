package com.catalogo.api.exception;

/**
 * Generic "the thing you asked for doesn't exist" exception, reused across
 * every domain (config, category, product, ...) so we don't grow one
 * not-found exception per entity.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
