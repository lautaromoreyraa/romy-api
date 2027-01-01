package com.catalogo.api.mapper.product.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.dto.request.ProductRequest;
import com.catalogo.api.dto.response.AdminProductResponse;
import com.catalogo.api.dto.response.ProductResponse;
import com.catalogo.api.domain.Category;
import com.catalogo.api.domain.Product;
import com.catalogo.api.domain.Proveedor;
import com.catalogo.api.domain.ProductVariant;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductMapperImplTest {

    private final ProductMapperImpl mapper = new ProductMapperImpl();

    private static final Category PIZZAS = Category.builder().id(1L).name("Pizzas").displayOrder(0).active(true).build();

    @Test
    void laEdicionDelPanelEnviaLaVersionDelProducto() {
        assertThat(Arrays.stream(ProductRequest.class.getRecordComponents()).map(RecordComponent::getName))
                .contains("version");
    }

    @Test
    void elPanelRecibeLaVersionElCostoYLaMarcaDePrecioManual() {
        assertThat(Arrays.stream(AdminProductResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .contains("version", "costo", "precioEditadoAMano");
    }

    @Test
    void laRespuestaPublicaMapeaLasVariantesQueEntregaElServicio() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();
        product.setVariants(List.of(
                ProductVariant.builder().id(100L).product(product).name("Extra queso").price(new BigDecimal("800.00")).active(true).build(),
                ProductVariant.builder().id(101L).product(product).name("Discontinuada").price(new BigDecimal("400.00")).active(false).build()));

        ProductResponse response = mapper.toResponse(product, List.of(product.getVariants().getFirst()));

        assertThat(response.price()).isEqualByComparingTo("8000.00");
        assertThat(response.variants()).extracting(v -> v.name()).containsExactly("Extra queso");
        assertThat(product.getVariants()).hasSize(2);
    }

    @Test
    void toAdminResponse_includesEveryVariant_activeAndInactive() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();
        product.setVariants(List.of(
                ProductVariant.builder().id(100L).product(product).name("Extra queso").price(new BigDecimal("800.00")).active(true).build(),
                ProductVariant.builder().id(101L).product(product).name("Discontinuada").price(new BigDecimal("400.00")).active(false).build()));

        AdminProductResponse response = mapper.toAdminResponse(product);

        assertThat(response.price()).isEqualByComparingTo("8000.00");
        assertThat(response.variants()).hasSize(2);
        assertThat(response.variants()).extracting(v -> v.name()).containsExactlyInAnyOrder("Extra queso", "Discontinuada");
    }

    @Test
    void laRespuestaPublicaNoTieneElCodigoDelProveedor() {
        assertThat(Arrays.stream(ProductResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .doesNotContain("code", "codigo");
    }

    @Test
    void toAdminResponseExponeElCodigoDelProducto() {
        Product product = Product.builder().id(10L).code("PIZ-01").category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();

        assertThat(mapper.toAdminResponse(product).code()).isEqualTo("PIZ-01");
    }

    @Test
    void unProductoSinCodigoSeExponeConCodigoNull() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();

        assertThat(mapper.toAdminResponse(product).code()).isNull();
    }

    @Test
    void elCodigoVaInmediatamenteDespuesDelIdEnLaRespuestaDelPanel() {
        assertThat(Arrays.stream(AdminProductResponse.class.getRecordComponents()).map(RecordComponent::getName).limit(2))
                .containsExactly("id", "code");
        assertThat(AdminProductResponse.class.getRecordComponents()[1].getType()).isEqualTo(String.class);
    }

    @Test
    void elCodigoEsElPrimerCampoDelPedido() {
        assertThat(ProductRequest.class.getRecordComponents()[0].getName()).isEqualTo("code");
        assertThat(ProductRequest.class.getRecordComponents()[0].getType()).isEqualTo(String.class);
    }

    @Test
    void toResponseExponeQueElProductoEstaSinStock() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).sinStock(true).displayOrder(0).build();

        assertThat(mapper.toResponse(product, List.of()).sinStock()).isTrue();
    }

    @Test
    void toAdminResponseExponeQueElProductoEstaSinStock() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).sinStock(true).displayOrder(0).build();

        assertThat(mapper.toAdminResponse(product).sinStock()).isTrue();
    }

    @Test
    void unProductoConStockSeExponeConSinStockFalseEnLasDosRespuestas() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).sinStock(false).displayOrder(0).build();

        assertThat(mapper.toResponse(product, List.of()).sinStock()).isFalse();
        assertThat(mapper.toAdminResponse(product).sinStock()).isFalse();
    }

    @Test
    void unProductoNuevoNaceConStock() {
        Product product = Product.builder().id(10L).category(PIZZAS).name("Muzzarella").price(new BigDecimal("8000.00")).active(true).displayOrder(0).build();

        assertThat(product.isSinStock()).isFalse();
    }

    @Test
    void sinStockEsElUltimoCampoBooleanoDeLasDosRespuestas() {
        RecordComponent[] publico = ProductResponse.class.getRecordComponents();
        RecordComponent[] admin = AdminProductResponse.class.getRecordComponents();

        assertThat(publico[publico.length - 1].getName()).isEqualTo("sinStock");
        assertThat(publico[publico.length - 1].getType()).isEqualTo(boolean.class);
        assertThat(admin[admin.length - 1].getName()).isEqualTo("sinStock");
        assertThat(admin[admin.length - 1].getType()).isEqualTo(boolean.class);
    }

    @Test
    void sinStockEsElUltimoCampoDelPedidoYAdmiteNull() {
        RecordComponent[] pedido = ProductRequest.class.getRecordComponents();

        assertThat(pedido[pedido.length - 1].getName()).isEqualTo("sinStock");
        assertThat(pedido[pedido.length - 1].getType()).isEqualTo(Boolean.class);
    }

    @Test
    void elPanelIdentificaAlProveedorPeroElContratoPublicoLoOmite() {
        var proveedor = Proveedor.builder().id(8L).nombre("Norte").build();
        var producto = Product.builder().category(PIZZAS).proveedor(proveedor).build();

        var respuesta = mapper.toAdminResponse(producto);

        assertThat(respuesta.proveedorId()).isEqualTo(8L);
        assertThat(respuesta.proveedorNombre()).isEqualTo("Norte");
        assertThat(Arrays.stream(ProductResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .doesNotContain("proveedor", "proveedorId", "proveedorNombre");
    }

    @Test
    void elPanelDejaAmbosDatosNulosParaUnProductoManual() {
        var respuesta = mapper.toAdminResponse(Product.builder().category(PIZZAS).build());

        assertThat(respuesta.proveedorId()).isNull();
        assertThat(respuesta.proveedorNombre()).isNull();
    }

    @Test
    void noPermiteMapearUnProductoPublicoSinIndicarLasVariantesVisibles() {
        assertThat(com.catalogo.api.mapper.product.ProductMapper.class.getMethods())
                .noneMatch(m -> m.getName().equals("toResponse") && m.getParameterCount() == 1);
    }
}
