package com.catalogo.api.service.foto.impl;

import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.foto.FotosDeProveedorService;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
public class FotosDeProveedorServiceImpl implements FotosDeProveedorService {

    private record Foto(Long proveedorId, String codigo) {
    }

    private final SubidaACloudinaryService subida;
    private final ProductRepository productRepository;
    private final Executor ejecutor;
    private final Set<Foto> enCola = ConcurrentHashMap.newKeySet();

    public FotosDeProveedorServiceImpl(
            SubidaACloudinaryService subida,
            ProductRepository productRepository,
            @Qualifier("ejecutorDeFotos") Executor ejecutor) {
        this.subida = subida;
        this.productRepository = productRepository;
        this.ejecutor = ejecutor;
    }

    @Override
    public int encolar(Proveedor proveedor, Collection<String> codigos) {
        String base = proveedor.getUrlDeFotos();
        if (base == null || base.isBlank() || !subida.configurada()) {
            return 0;
        }
        List<Foto> nuevos = new ArrayList<>();
        for (String codigo : new LinkedHashSet<>(codigos)) {
            String limpio = codigo == null ? "" : codigo.strip();
            Foto foto = new Foto(proveedor.getId(), limpio);
            if (!limpio.isEmpty() && enCola.add(foto)) {
                nuevos.add(foto);
            }
        }
        if (nuevos.isEmpty()) {
            return 0;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int estado) {
                    if (estado == STATUS_COMMITTED) {
                        enviar(base, nuevos);
                    } else {
                        nuevos.forEach(enCola::remove);
                    }
                }
            });
        } else {
            enviar(base, nuevos);
        }
        return nuevos.size();
    }

    private void enviar(String base, List<Foto> nuevos) {
        for (Foto pendiente : nuevos) {
            ejecutor.execute(() -> {
                try {
                    procesar(base, pendiente);
                } finally {
                    enCola.remove(pendiente);
                }
            });
        }
    }

    private void procesar(String base, Foto solicitud) {
        Optional<Product> pendiente = sinFoto(solicitud);
        if (pendiente.isEmpty()) {
            return;
        }
        Long id = pendiente.get().getId();
        String foto;
        try {
            String directorio = base.endsWith("/") ? base : base + "/";
            foto = subida.subirDesdeUrl(directorio + solicitud.codigo() + ".jpg", "producto-" + id);
        } catch (RuntimeException e) {
            log.warn("No se pudo traer la foto del proveedor para el código {}: {}", solicitud.codigo(), e.getMessage());
            return;
        }
        if (sinFoto(solicitud).filter(actual -> actual.getId().equals(id)).isEmpty()) {
            return;
        }
        productRepository.guardarImagenSiFalta(id, foto);
    }

    private Optional<Product> sinFoto(Foto solicitud) {
        return productRepository.findByProveedorIdAndCodeIgnoreCase(solicitud.proveedorId(), solicitud.codigo())
                .filter(producto -> producto.getProveedor() != null
                        && solicitud.proveedorId().equals(producto.getProveedor().getId()))
                .filter(producto -> producto.getCode() != null
                        && producto.getCode().strip().equalsIgnoreCase(solicitud.codigo()))
                .filter(producto -> producto.getImageUrl() == null || producto.getImageUrl().isBlank());
    }
}
