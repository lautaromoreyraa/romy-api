package com.catalogo.api.exception;

public class CloudinaryNoConfiguradoException extends RuntimeException {

    public CloudinaryNoConfiguradoException() {
        super("Cloudinary no está configurado");
    }
}
