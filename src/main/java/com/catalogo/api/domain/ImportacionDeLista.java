package com.catalogo.api.domain;

import com.catalogo.api.enumeration.EstadoDeImportacion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "importacion_de_lista")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ImportacionDeLista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private Proveedor proveedor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDeImportacion estado;

    @Column(name = "iniciada_en", nullable = false)
    private Instant iniciadaEn;

    @Column(name = "terminada_en")
    private Instant terminadaEn;

    @Column(name = "articulos_en_lista")
    private Integer articulosEnLista;

    @Column(name = "precios_actualizados")
    private Integer preciosActualizados;

    @Column(name = "precios_sin_cambios")
    private Integer preciosSinCambios;

    @Column(name = "productos_fuera_de_la_lista")
    private Integer productosFueraDeLaLista;

    @Column(name = "filas_invalidas", length = 2000)
    private String filasInvalidas;

    @Column(length = 500)
    private String error;
}
