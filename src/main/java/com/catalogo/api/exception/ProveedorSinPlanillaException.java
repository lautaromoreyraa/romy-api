package com.catalogo.api.exception;

public class ProveedorSinPlanillaException extends PlanillaNoConfiguradaException {

    public ProveedorSinPlanillaException() {
        super("Ese proveedor no tiene planilla de precios");
    }
}
