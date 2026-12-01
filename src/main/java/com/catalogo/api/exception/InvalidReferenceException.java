package com.catalogo.api.exception;

/**
 * The request references something by id (e.g. a product's categoryId, or
 * a variant id in a reconciliation payload) that doesn't exist, or doesn't
 * belong where the request claims it does. This is a client input problem
 * (400), not "the resource you asked for isn't there" (404, the URL's own
 * target) or a business-rule conflict (409).
 */
public class InvalidReferenceException extends RuntimeException {

    public InvalidReferenceException(String message) {
        super(message);
    }
}
