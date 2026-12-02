package com.catalogo.api.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "articulo_de_proveedor")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ArticuloDeProveedor {

    @Id
    @Column(length = 20)
    private String codigo;

    @Column(nullable = false, length = 255)
    private String descripcion;

    @Column(length = 30)
    private String ean;

    @Column(name = "precio_con_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioConIva;
}
