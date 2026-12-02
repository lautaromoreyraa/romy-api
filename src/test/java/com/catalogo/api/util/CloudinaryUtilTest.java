package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CloudinaryUtilTest {

    @Test
    void firmaComoElEjemploDeLaDocumentacionDeCloudinary() {
        assertThat(CloudinaryUtil.firmar(Map.of("public_id", "sample_image", "timestamp", "1315060510"), "abcd"))
                .isEqualTo("b4ad47fb4e25c7bf5f92a20089f9db59bc302313");
    }

    @Test
    void firmaLosParametrosOrdenadosPorNombreSinImportarElOrdenEnQueLlegan() {
        Map<String, String> desordenados = Map.of("timestamp", "1", "folder", "romy", "public_id", "proveedor-1", "overwrite", "false");

        assertThat(CloudinaryUtil.firmar(desordenados, "s"))
                .isEqualTo(CloudinaryUtil.firmar(Map.of("folder", "romy", "overwrite", "false", "public_id", "proveedor-1", "timestamp", "1"), "s"));
    }

    @Test
    void leeLaDireccionSeguraDeLaRespuestaDeCloudinary() {
        String respuesta = """
                {"public_id":"romy/proveedor-56791","secure_url":"https:\\/\\/res.cloudinary.com\\/minube\\/image\\/upload\\/v1\\/romy\\/proveedor-56791.jpg"}""";

        assertThat(CloudinaryUtil.direccionSegura(respuesta, "minube"))
                .contains("https://res.cloudinary.com/minube/image/upload/v1/romy/proveedor-56791.jpg");
    }

    @Test
    void rechazaUnaDireccionQueNoEsDeLaNubePropia() {
        assertThat(CloudinaryUtil.direccionSegura("{\"secure_url\":\"https://res.cloudinary.com/otra/image/upload/x.jpg\"}", "minube")).isEmpty();
        assertThat(CloudinaryUtil.direccionSegura("{\"secure_url\":\"https://ejemplo.com/res.cloudinary.com/minube/x.jpg\"}", "minube")).isEmpty();
    }

    @Test
    void sinDireccionEnLaRespuestaDevuelveVacio() {
        assertThat(CloudinaryUtil.direccionSegura("{\"error\":{\"message\":\"Resource not found\"}}", "minube")).isEmpty();
        assertThat(CloudinaryUtil.direccionSegura(null, "minube")).isEmpty();
    }
}
