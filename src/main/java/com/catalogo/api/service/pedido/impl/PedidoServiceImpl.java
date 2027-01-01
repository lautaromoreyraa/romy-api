package com.catalogo.api.service.pedido.impl;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.ProductVariant;
import com.catalogo.api.dto.request.ConfirmacionDePedidoRequest;
import com.catalogo.api.dto.request.LineaDePedidoRequest;
import com.catalogo.api.dto.request.LineaQueQuedaRequest;
import com.catalogo.api.dto.request.PedidoRequest;
import com.catalogo.api.dto.response.PedidoAdminResponse;
import com.catalogo.api.dto.response.PedidoCreadoResponse;
import com.catalogo.api.dto.response.PedidoPublicoResponse;
import com.catalogo.api.dto.response.PedidoResumenResponse;
import com.catalogo.api.enumeration.EstadoDePedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import com.catalogo.api.exception.CampoInvalidoException;
import com.catalogo.api.exception.ConflictException;
import com.catalogo.api.exception.InvalidReferenceException;
import com.catalogo.api.exception.MercadoPagoException;
import com.catalogo.api.exception.ResourceNotFoundException;
import com.catalogo.api.mapper.pedido.PedidoMapper;
import com.catalogo.api.repository.PedidoRepository;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import com.catalogo.api.service.aviso.AvisoService;
import com.catalogo.api.service.mercadoPago.MercadoPagoService;
import com.catalogo.api.service.mercadoPago.PreferenciaDePago;
import com.catalogo.api.service.pedido.LimiteDePedidosService;
import com.catalogo.api.service.pedido.PedidoService;
import com.catalogo.api.util.TelefonoUtil;
import com.catalogo.api.util.ZonaDeEnvioUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PedidoServiceImpl implements PedidoService {

    private static final Duration PLAZO_PARA_PAGAR = Duration.ofHours(24);
    private static final BigDecimal ENVIO_MAXIMO = new BigDecimal("100000");
    private static final int DECIMALES_DE_COORDENADA = 6;

    private final PedidoRepository pedidoRepository;
    private final ProductRepository productRepository;
    private final PedidoMapper pedidoMapper;
    private final LimiteDePedidosService limiteDePedidos;
    private final VerificacionHumanaService verificacionHumana;
    private final MercadoPagoService mercadoPago;
    private final AvisoService avisos;
    private final Clock reloj;

    @Override
    public PedidoCreadoResponse crear(PedidoRequest request, String ip) {
        limiteDePedidos.registrar(ip);
        verificacionHumana.verificar(request.turnstileToken(), ip, "pedido");

        String telefono = TelefonoUtil.normalizar(request.telefono())
                .orElseThrow(() -> new CampoInvalidoException(
                        "telefono", "Escribí un celular argentino con la característica, por ejemplo 362 4632790."));
        String direccion = request.formaDeEntrega() == FormaDeEntrega.ENVIO ? textoOpcional(request.direccion()) : null;
        if (request.formaDeEntrega() == FormaDeEntrega.ENVIO && direccion == null) {
            throw new CampoInvalidoException("direccion", "Escribí la dirección de entrega.");
        }
        boolean conEnvio = request.formaDeEntrega() == FormaDeEntrega.ENVIO;
        if (conEnvio) {
            validarCoordenadas(request.latitud(), request.longitud());
        }

        Pedido pedido = Pedido.builder()
                .idPublico(UUID.randomUUID().toString())
                .nombreDelCliente(request.nombre().strip())
                .telefono(telefono)
                .formaDeEntrega(request.formaDeEntrega())
                .direccion(direccion)
                .latitud(conEnvio ? coordenada(request.latitud()) : null)
                .longitud(conEnvio ? coordenada(request.longitud()) : null)
                .nota(textoOpcional(request.nota()))
                .estado(EstadoDePedido.NUEVO)
                .costoDeEnvio(BigDecimal.ZERO)
                .creadoEn(reloj.instant())
                .build();
        for (LineaDePedidoRequest lineaPedida : request.lineas()) {
            if (lineaPedida == null) {
                throw new InvalidReferenceException("Las líneas del pedido no pueden estar vacías.");
            }
            pedido.agregarLinea(linea(lineaPedida));
        }
        pedido.setTotal(total(pedido));

        Pedido guardado = pedidoRepository.save(pedido);
        avisos.pedidoNuevo(guardado);
        return new PedidoCreadoResponse(guardado.getNumero(), guardado.getIdPublico(), guardado.getTotal());
    }

    @Override
    @Transactional(readOnly = true)
    public PedidoPublicoResponse consultarPublico(String idPublico) {
        Pedido pedido = pedidoRepository.findConLineasPorIdPublico(idPublico)
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado"));
        return pedidoMapper.toPublicoResponse(pedido, linkDePagoVisible(pedido));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PedidoResumenResponse> listar(EstadoDePedido estado) {
        return pedidoRepository.listar(estado).stream().map(pedidoMapper::toResumenResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PedidoAdminResponse detalle(Long numero) {
        Pedido pedido = buscar(numero);
        return pedidoMapper.toAdminResponse(pedido, linkDePagoVisible(pedido));
    }

    private String linkDePagoVisible(Pedido pedido) {
        boolean puedePagar = pedido.getEstado() == EstadoDePedido.CONFIRMADO
                && pedido.getConfirmadoEn() != null
                && reloj.instant().isBefore(pedido.getConfirmadoEn().plus(PLAZO_PARA_PAGAR));
        return puedePagar ? pedido.getLinkDePago() : null;
    }

    @Override
    public PedidoAdminResponse confirmar(Long numero, ConfirmacionDePedidoRequest request) {
        Pedido pedido = buscar(numero);
        if (pedido.getEstado() != EstadoDePedido.NUEVO) {
            throw new ConflictException("El pedido #" + numero + " ya no está nuevo: está " + estadoEnTexto(pedido) + ".");
        }

        Map<Long, LineaDePedido> lineasDelPedido = pedido.getLineas().stream()
                .collect(Collectors.toMap(LineaDePedido::getId, linea -> linea));
        Map<Long, Integer> quedan = new HashMap<>();
        for (LineaQueQuedaRequest queda : request.lineas()) {
            if (queda == null || queda.lineaId() == null || queda.cantidad() == null) {
                throw new InvalidReferenceException("Las líneas de la confirmación tienen que estar completas.");
            }
            if (quedan.containsKey(queda.lineaId())) {
                throw new InvalidReferenceException("Una línea del pedido no puede repetirse.");
            }
            LineaDePedido linea = lineasDelPedido.get(queda.lineaId());
            if (linea == null) {
                throw new InvalidReferenceException("La línea " + queda.lineaId() + " no es de este pedido.");
            }
            if (queda.cantidad() > linea.getCantidad()) {
                throw new InvalidReferenceException("No se puede pedir más de " + linea.getCantidad() + " de "
                        + linea.getNombre() + ": sólo se pueden bajar cantidades.");
            }
            quedan.put(queda.lineaId(), queda.cantidad());
        }

        BigDecimal costoDeEnvio = costoDeEnvio(pedido.getFormaDeEntrega(), request.costoDeEnvio());

        if (!mercadoPago.configurado()) {
            throw new ConflictException("Mercado Pago no está configurado");
        }

        pedido.getLineas().removeIf(linea -> !quedan.containsKey(linea.getId()));
        pedido.getLineas().forEach(linea -> linea.setCantidad(quedan.get(linea.getId())));
        pedido.setCostoDeEnvio(costoDeEnvio);
        pedido.setTotal(total(pedido).add(costoDeEnvio).setScale(2, RoundingMode.HALF_UP));
        Instant ahora = reloj.instant();
        pedido.setConfirmadoEn(ahora);
        pedido.setVenceEn(ahora.plus(PLAZO_PARA_PAGAR));
        pedido.setEstado(EstadoDePedido.CONFIRMADO);

        PreferenciaDePago preferencia = mercadoPago.crearPreferencia(pedido);
        pedido.setPreferenciaId(preferencia.id());
        pedido.setLinkDePago(preferencia.linkDePago());

        try {
            Pedido guardado = pedidoRepository.saveAndFlush(pedido);
            return pedidoMapper.toAdminResponse(guardado, linkDePagoVisible(guardado));
        } catch (OptimisticLockingFailureException e) {
            String preferenciaGuardada = pedidoRepository.findById(numero)
                    .map(Pedido::getPreferenciaId).orElse(null);
            if (!preferencia.id().equals(preferenciaGuardada)) {
                vencerPreferencia(numero, preferencia.id());
            }
            throw new ConflictException("El pedido #" + numero + " cambió mientras lo confirmabas. Volvé a abrirlo.");
        }
    }

    @Override
    public PedidoAdminResponse rechazar(Long numero) {
        Pedido pedido = buscar(numero);
        if (pedido.getEstado() != EstadoDePedido.NUEVO && pedido.getEstado() != EstadoDePedido.CONFIRMADO) {
            throw new ConflictException("El pedido #" + numero + " no se puede rechazar: está " + estadoEnTexto(pedido) + ".");
        }
        String preferenciaId = pedido.getEstado() == EstadoDePedido.CONFIRMADO ? pedido.getPreferenciaId() : null;
        pedido.setEstado(EstadoDePedido.RECHAZADO);
        pedido.setRechazadoEn(reloj.instant());
        Pedido guardado = pedidoRepository.saveAndFlush(pedido);
        if (preferenciaId != null) {
            vencerPreferencia(numero, preferenciaId);
        }
        return pedidoMapper.toAdminResponse(guardado, linkDePagoVisible(guardado));
    }

    @Override
    @Transactional
    public PedidoAdminResponse entregar(Long numero) {
        Pedido pedido = buscar(numero);
        if (pedido.getEstado() != EstadoDePedido.PAGADO) {
            throw new ConflictException("Sólo se entrega un pedido pagado: el #" + numero + " está " + estadoEnTexto(pedido) + ".");
        }
        pedido.setEstado(EstadoDePedido.ENTREGADO);
        pedido.setEntregadoEn(reloj.instant());
        return pedidoMapper.toAdminResponse(pedido, linkDePagoVisible(pedido));
    }

    @Override
    @Transactional
    @Scheduled(initialDelayString = "PT1H", fixedDelayString = "PT1H")
    public int vencerConfirmadosViejos() {
        List<Pedido> vencidos = pedidoRepository.findByEstadoAndVenceEnLessThanEqual(EstadoDePedido.CONFIRMADO, reloj.instant());
        vencidos.forEach(pedido -> pedido.setEstado(EstadoDePedido.VENCIDO));
        return vencidos.size();
    }

    private void vencerPreferencia(Long numero, String preferenciaId) {
        try {
            mercadoPago.vencerPreferencia(preferenciaId);
        } catch (MercadoPagoException e) {
            log.warn("No se pudo vencer la preferencia del pedido #{}", numero, e);
        }
    }

    private Pedido buscar(Long numero) {
        return pedidoRepository.findConLineas(numero)
                .orElseThrow(() -> new ResourceNotFoundException("Pedido no encontrado: " + numero));
    }

    private LineaDePedido linea(LineaDePedidoRequest pedida) {
        Product producto = productRepository.findByIdWithVariants(pedida.productoId())
                .filter(Product::isActive)
                .orElseThrow(() -> new InvalidReferenceException("Uno de los productos ya no está en el catálogo."));
        if (producto.isSinStock()) {
            throw new InvalidReferenceException(producto.getName() + " está sin stock.");
        }
        Set<Long> idsPedidos = new LinkedHashSet<>(pedida.varianteIds());
        Map<Long, ProductVariant> variantesDelProducto = producto.getVariants().stream()
                .collect(Collectors.toMap(ProductVariant::getId, variante -> variante));
        BigDecimal precio = producto.getPrice();
        StringBuilder nombres = new StringBuilder();
        for (Long id : idsPedidos) {
            ProductVariant variante = variantesDelProducto.get(id);
            if (variante == null || !variante.isActive()) {
                throw new InvalidReferenceException("La variante elegida no es de " + producto.getName() + ".");
            }
            precio = precio.add(variante.getPrice());
            nombres.append(nombres.isEmpty() ? "" : ", ").append(variante.getName());
        }
        String nombre = nombres.isEmpty() ? producto.getName() : producto.getName() + " (" + nombres + ")";
        if (nombre.length() > 400) {
            int corte = Character.isHighSurrogate(nombre.charAt(398)) ? 398 : 399;
            nombre = nombre.substring(0, corte) + "…";
        }
        return LineaDePedido.builder()
                .productoId(producto.getId())
                .codigo(producto.getCode())
                .nombre(nombre)
                .precioUnitario(precio)
                .cantidad(pedida.cantidad())
                .build();
    }

    private static BigDecimal costoDeEnvio(FormaDeEntrega formaDeEntrega, BigDecimal pedido) {
        if (formaDeEntrega != FormaDeEntrega.ENVIO) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (pedido == null || pedido.signum() < 0 || pedido.compareTo(ENVIO_MAXIMO) > 0) {
            throw new CampoInvalidoException("costoDeEnvio", "El costo de envío tiene que estar entre 0 y 100.000.");
        }
        return pedido.setScale(2, RoundingMode.HALF_UP);
    }

    private static void validarCoordenadas(Double latitud, Double longitud) {
        if (latitud == null || longitud == null) {
            throw new CampoInvalidoException("direccion", "Elegí tu dirección de la lista de sugerencias.");
        }
        if (!ZonaDeEnvioUtil.dentroDelGranResistencia(latitud, longitud)) {
            throw new CampoInvalidoException("direccion", "Por ahora sólo enviamos dentro del Gran Resistencia.");
        }
    }

    private static BigDecimal coordenada(Double valor) {
        return BigDecimal.valueOf(valor).setScale(DECIMALES_DE_COORDENADA, RoundingMode.HALF_UP);
    }

    private static BigDecimal total(Pedido pedido) {
        return pedido.getLineas().stream().map(LineaDePedido::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String textoOpcional(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    private static String estadoEnTexto(Pedido pedido) {
        return pedido.getEstado().name().toLowerCase();
    }
}
