package com.catalogo.api.domain;

import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "pedido")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long numero;

    @Column(name = "id_publico", nullable = false, unique = true, length = 36, columnDefinition = "CHAR(36)")
    private String idPublico;

    @Column(name = "nombre_del_cliente", nullable = false, length = 60)
    private String nombreDelCliente;

    @Column(nullable = false, length = 20)
    private String telefono;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_de_entrega", nullable = false, length = 10)
    private FormaDeEntrega formaDeEntrega;

    @Column(length = 200)
    private String direccion;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitud;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitud;

    @Column(length = 500)
    private String nota;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private EstadoDePedido estado;

    @Column(name = "costo_de_envio", nullable = false, precision = 10, scale = 2)
    @Builder.Default
    private BigDecimal costoDeEnvio = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "link_de_pago", length = 500)
    private String linkDePago;

    @Column(name = "preferencia_id", length = 100)
    private String preferenciaId;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<LineaDePedido> lineas = new ArrayList<>();

    @Version
    private Long version;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "confirmado_en")
    private Instant confirmadoEn;

    @Column(name = "vence_en")
    private Instant venceEn;

    @Column(name = "pagado_en")
    private Instant pagadoEn;

    @Column(name = "entregado_en")
    private Instant entregadoEn;

    @Column(name = "rechazado_en")
    private Instant rechazadoEn;

    @UpdateTimestamp
    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    public void agregarLinea(LineaDePedido linea) {
        linea.setPedido(this);
        lineas.add(linea);
    }
}
