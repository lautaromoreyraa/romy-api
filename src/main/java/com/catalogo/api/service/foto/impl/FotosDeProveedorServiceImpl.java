package com.catalogo.api.service.foto.impl;

import com.catalogo.api.domain.Product;
import com.catalogo.api.repository.ProductRepository;
import com.catalogo.api.service.foto.FotosDeProveedorService;
import com.catalogo.api.service.foto.SubidaACloudinaryService;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class FotosDeProveedorServiceImpl implements FotosDeProveedorService {

    private static final String FOTOS_DEL_PROVEEDOR = "https://efrenlopezonline.com.ar/Images/Productos/L/";

    private final SubidaACloudinaryService subida;
    private final ProductRepository productRepository;
    private final Executor ejecutor;
    private final Set<String> enCola = ConcurrentHashMap.newKeySet();

    public FotosDeProveedorServiceImpl(
            SubidaACloudinaryService subida,
            ProductRepository productRepository,
            @Qualifier("ejecutorDeFotos") Executor ejecutor) {
        this.subida = subida;
        this.productRepository = productRepository;
        this.ejecutor = ejecutor;
    }

    @Override
    public int encolar(Collection<String> codigos) {
        if (!subida.configurada()) {
            return 0;
        }
        int encolados = 0;
        for (String codigo : new LinkedHashSet<>(codigos)) {
            String limpio = codigo == null ? "" : codigo.strip();
            if (limpio.isEmpty() || !enCola.add(limpio)) {
                continue;
            }
            encolados++;
            ejecutor.execute(() -> {
                try {
                    procesar(limpio);
                } finally {
                    enCola.remove(limpio);
                }
            });
        }
        return encolados;
    }

    private void procesar(String codigo) {
        if (sinFoto(codigo).isEmpty()) {
            return;
        }
        String foto;
        try {
            foto = subida.subirDesdeUrl(FOTOS_DEL_PROVEEDOR + codigo + ".jpg", "proveedor-" + codigo);
        } catch (RuntimeException e) {
            log.warn("No se pudo traer la foto del proveedor para el código {}: {}", codigo, e.getMessage());
            return;
        }
        sinFoto(codigo).ifPresent(producto -> {
            producto.setImageUrl(foto);
            productRepository.save(producto);
        });
    }

    private Optional<Product> sinFoto(String codigo) {
        return productRepository.findByCodeIgnoreCase(codigo)
                .filter(producto -> producto.getImageUrl() == null || producto.getImageUrl().isBlank());
    }
}
