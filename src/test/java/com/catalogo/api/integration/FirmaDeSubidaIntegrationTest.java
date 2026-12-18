package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.cloudinary.cloud-name=nube",
        "app.cloudinary.api-key=clave",
        "app.cloudinary.api-secret=secreto-ficticio",
        "app.cloudinary.carpeta=romy/fotos",
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class FirmaDeSubidaIntegrationTest {


    private static final String RUTA = "/api/admin/imagenes/firma";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void pedirLaFirmaSinTokenDevuelve401() throws Exception {
        mockMvc.perform(post(RUTA)).andExpect(status().isUnauthorized());
    }

    @Test
    void elAdministradorRecibeLaFirmaYLosFormatosPermitidosSinElSecreto() throws Exception {
        MvcResult resultado = mockMvc.perform(post(RUTA).header("Authorization", "Bearer " + obtenerToken(mockMvc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cloudName").value("nube"))
                .andExpect(jsonPath("$.apiKey").value("clave"))
                .andExpect(jsonPath("$.timestamp").isNumber())
                .andExpect(jsonPath("$.carpeta").value("romy/fotos"))
                .andExpect(jsonPath("$.formatosPermitidos").value("jpg,jpeg,png,webp"))
                .andExpect(jsonPath("$.firma").value(org.hamcrest.Matchers.matchesPattern("[0-9a-f]{40}")))
                .andReturn();

        String cuerpo = resultado.getResponse().getContentAsString();
        assertThat(cuerpo).doesNotContain("secreto-ficticio");
        assertThat(objectMapper.readTree(cuerpo).propertyNames())
                .containsExactlyInAnyOrder("cloudName", "apiKey", "timestamp", "carpeta", "formatosPermitidos", "firma");
    }

    @Nested
    class SinSecreto {

        @DynamicPropertySource
        static void sinSecreto(DynamicPropertyRegistry propiedades) {
            propiedades.add("app.cloudinary.api-secret", () -> "");
        }

        @Autowired
        private MockMvc mvcSinSecreto;

        @Test
        void sinCloudinaryConfiguradoDevuelve503YExplicaElMotivo() throws Exception {
            MvcResult resultado = mvcSinSecreto.perform(post(RUTA).header("Authorization", "Bearer " + obtenerToken(mvcSinSecreto)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").isNotEmpty())
                    .andReturn();

            String mensaje = objectMapper.readTree(resultado.getResponse().getContentAsString()).get("message").asString();
            assertThat(mensaje).containsIgnoringCase("Cloudinary");
        }
    }

    private String obtenerToken(MockMvc cliente) throws Exception {
        MvcResult login = cliente.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asString();
    }
}
