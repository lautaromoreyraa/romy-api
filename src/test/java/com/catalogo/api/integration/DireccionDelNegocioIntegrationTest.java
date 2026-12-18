package com.catalogo.api.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catalogo.api.domain.BusinessConfig;
import com.catalogo.api.fixture.FixtureDeMysql;
import com.catalogo.api.repository.BusinessConfigRepository;
import com.catalogo.api.service.verificacionHumana.VerificacionHumanaService;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

@Import(FixtureDeMysql.class)
@SpringBootTest(properties = {
        "app.jwt.secret=integration-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-hours=8",
        "app.admin.username=admin",
        "app.admin.password-hash=$2a$10$1lBUFJewmbH3jPlhO7yFEuCRUTSGxf26k7CByJ4HqBvVA2GVdb/xu"
})
@AutoConfigureMockMvc
class DireccionDelNegocioIntegrationTest {

    private static final String DIRECCION = "Av. 9 de Julio 1234, Resistencia";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VerificacionHumanaService verificacionHumana;

    @Autowired
    private BusinessConfigRepository businessConfigRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        if (businessConfigRepository.count() == 0) {
            businessConfigRepository.save(BusinessConfig.builder()
                    .name("Librería Romy")
                    .whatsappNumber("5493624123456")
                    .currency("ARS")
                    .margenPorcentaje(BigDecimal.ZERO)
                    .build());
        }
        jdbcTemplate.update("UPDATE business_config SET direccion = NULL");
        token = obtenerToken();
    }

    @Test
    void laMigracionV12SeAplico() {
        Integer aplicadas = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '12' AND success = 1",
                Integer.class);

        assertThat(aplicadas).isEqualTo(1);
    }

    @Test
    void laColumnaDireccionEsVarcharDeDoscientosYAceptaNulos() {
        Map<String, Object> columna = jdbcTemplate.queryForMap("""
                SELECT COLUMN_TYPE, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'business_config' AND COLUMN_NAME = 'direccion'
                """);

        assertThat(String.valueOf(columna.get("COLUMN_TYPE"))).isEqualToIgnoringCase("varchar(200)");
        assertThat(String.valueOf(columna.get("IS_NULLABLE"))).isEqualTo("YES");
    }

    @Test
    void laDireccionGuardadaDesdeElPanelSaleEnLaConfiguracionPublicaYEnLaDelPanel() throws Exception {
        actualizar("\"" + DIRECCION + "\"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(DIRECCION));

        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(DIRECCION));
        mockMvc.perform(get("/api/admin/business-config").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(DIRECCION));
        assertThat(direccionGuardada()).isEqualTo(DIRECCION);
    }

    @Test
    void actualizarSinDireccionConservaLaQueHabia() throws Exception {
        actualizar("\"" + DIRECCION + "\"").andExpect(status().isOk());

        actualizar(null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(DIRECCION));

        assertThat(direccionGuardada()).isEqualTo(DIRECCION);
    }

    @Test
    void actualizarConDireccionNullConservaLaQueHabia() throws Exception {
        actualizar("\"" + DIRECCION + "\"").andExpect(status().isOk());

        actualizar("null")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(DIRECCION));

        assertThat(direccionGuardada()).isEqualTo(DIRECCION);
    }

    @Test
    void actualizarConLaDireccionEnBlancoLaBorra() throws Exception {
        actualizar("\"" + DIRECCION + "\"").andExpect(status().isOk());

        actualizar("\"   \"")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(nullValue()));

        assertThat(direccionGuardada()).isNull();
        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(nullValue()));
    }

    @Test
    void unaDireccionDeMasDeDoscientosCaracteresDa400YNoSeGuarda() throws Exception {
        actualizar("\"" + DIRECCION + "\"").andExpect(status().isOk());

        actualizar("\"" + "a".repeat(201) + "\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.direccion").exists());

        assertThat(direccionGuardada()).isEqualTo(DIRECCION);
    }

    @Test
    void sinDireccionCargadaLaConfiguracionPublicaLaDevuelveNula() throws Exception {
        mockMvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccion").value(nullValue()));
    }

    private ResultActions actualizar(String direccionJson) throws Exception {
        String direccion = direccionJson == null ? "" : ",\"direccion\":" + direccionJson;
        String margen = jdbcTemplate.queryForObject(
                "SELECT margen_porcentaje FROM business_config ORDER BY id LIMIT 1", BigDecimal.class).toPlainString();
        return mockMvc.perform(put("/api/admin/business-config")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Librería Romy\",\"logoUrl\":null,\"whatsappNumber\":\"5493624123456\","
                        + "\"currency\":\"ARS\",\"margenPorcentaje\":" + margen + direccion + "}"));
    }

    private String direccionGuardada() {
        return jdbcTemplate.queryForObject(
                "SELECT direccion FROM business_config ORDER BY id LIMIT 1", String.class);
    }

    private String obtenerToken() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"admin","password":"test-password-123","turnstileToken":"turnstile-token"}"""))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
    }
}
