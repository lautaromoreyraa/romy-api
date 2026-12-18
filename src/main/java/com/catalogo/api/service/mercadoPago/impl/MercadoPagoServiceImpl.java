package com.catalogo.api.service.mercadoPago.impl;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.exception.MercadoPagoException;
import com.catalogo.api.service.mercadoPago.MercadoPagoService;
import com.catalogo.api.service.mercadoPago.PagoConsultado;
import com.catalogo.api.service.mercadoPago.PreferenciaDePago;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Service
public class MercadoPagoServiceImpl implements MercadoPagoService {

    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(15);
    private static final Pattern ID_DE_PAGO = Pattern.compile("\\d{1,30}");
    private static final Pattern ID_DE_PREFERENCIA = Pattern.compile("[0-9A-Za-z-]{1,100}");
    private static final ZoneOffset HORA_ARGENTINA = ZoneOffset.ofHours(-3);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");

    private final String api;
    private final String token;
    private final String secretoDelWebhook;
    private final String urlDelSitio;
    private final String urlDeLaApi;
    private final ObjectMapper json;
    private final HttpClient cliente = HttpClient.newBuilder().connectTimeout(TIEMPO_MAXIMO).build();

    public MercadoPagoServiceImpl(
            @Value("${app.mercadopago.api-url}") String api,
            @Value("${app.mercadopago.access-token}") String token,
            @Value("${app.mercadopago.webhook-secret}") String secretoDelWebhook,
            @Value("${app.sitio.url}") String urlDelSitio,
            @Value("${app.api.url}") String urlDeLaApi,
            ObjectMapper json) {
        this.api = sinBarraFinal(api);
        this.token = token == null ? "" : token.strip();
        this.secretoDelWebhook = secretoDelWebhook == null ? "" : secretoDelWebhook.strip();
        this.urlDelSitio = sinBarraFinal(urlDelSitio);
        this.urlDeLaApi = sinBarraFinal(urlDeLaApi);
        this.json = json;
    }

    @Override
    public boolean configurado() {
        return !token.isEmpty() && !secretoDelWebhook.isEmpty();
    }

    @Override
    public PreferenciaDePago crearPreferencia(Pedido pedido) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (LineaDePedido linea : pedido.getLineas()) {
            items.add(item(linea.getNombre(), linea.getCantidad(), linea.getPrecioUnitario()));
        }
        if (pedido.getCostoDeEnvio() != null && pedido.getCostoDeEnvio().signum() > 0) {
            items.add(item("Envío", 1, pedido.getCostoDeEnvio().setScale(2, RoundingMode.HALF_UP)));
        }
        String vuelta = urlDelSitio + "/pedido/" + pedido.getIdPublico();
        Map<String, Object> preferencia = new LinkedHashMap<>();
        preferencia.put("items", items);
        preferencia.put("external_reference", pedido.getIdPublico());
        preferencia.put("expires", true);
        preferencia.put("expiration_date_from", fecha(pedido.getConfirmadoEn()));
        preferencia.put("expiration_date_to", fecha(pedido.getVenceEn()));
        preferencia.put("payment_methods", Map.of("excluded_payment_types", List.of(Map.of("id", "ticket"), Map.of("id", "atm"))));
        preferencia.put("notification_url", urlDeLaApi + "/api/webhooks/mercadopago");
        preferencia.put("back_urls", Map.of("success", vuelta, "failure", vuelta, "pending", vuelta));
        preferencia.put("auto_return", "approved");

        HttpRequest pedidoHttp = HttpRequest.newBuilder(URI.create(api + "/checkout/preferences"))
                .timeout(TIEMPO_MAXIMO)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("X-Idempotency-Key", claveDeIdempotencia(pedido))
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(preferencia)))
                .build();
        HttpResponse<String> respuesta = enviar(pedidoHttp);
        if (respuesta.statusCode() / 100 != 2) {
            log.warn("Mercado Pago rechazó la preferencia del pedido #{} con estado {}", pedido.getNumero(), respuesta.statusCode());
            throw new MercadoPagoException();
        }
        JsonNode cuerpo = json.readTree(respuesta.body());
        String id = texto(cuerpo, "id");
        String link = texto(cuerpo, "init_point");
        if (id == null || link == null) {
            throw new MercadoPagoException();
        }
        return new PreferenciaDePago(id, link);
    }

    @Override
    public Optional<PagoConsultado> consultarPago(String pagoId) {
        if (pagoId == null || !ID_DE_PAGO.matcher(pagoId).matches()) {
            return Optional.empty();
        }
        HttpRequest pedidoHttp = HttpRequest.newBuilder(URI.create(api + "/v1/payments/" + pagoId))
                .timeout(TIEMPO_MAXIMO)
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<String> respuesta = enviar(pedidoHttp);
        if (respuesta.statusCode() == 404) {
            return Optional.empty();
        }
        if (respuesta.statusCode() / 100 != 2) {
            log.warn("Mercado Pago respondió {} al consultar un pago", respuesta.statusCode());
            throw new MercadoPagoException();
        }
        JsonNode cuerpo = json.readTree(respuesta.body());
        JsonNode monto = cuerpo.get("transaction_amount");
        return Optional.of(new PagoConsultado(
                texto(cuerpo, "id"),
                texto(cuerpo, "status"),
                texto(cuerpo, "currency_id"),
                monto == null || monto.isNull() ? null : monto.decimalValue(),
                texto(cuerpo, "external_reference")));
    }

    @Override
    public void vencerPreferencia(String preferenciaId) {
        if (preferenciaId == null || !ID_DE_PREFERENCIA.matcher(preferenciaId).matches()) {
            throw new MercadoPagoException();
        }
        Map<String, Object> vencimiento = Map.of(
                "expires", true,
                "expiration_date_to", fecha(Instant.now()));
        HttpRequest pedidoHttp = HttpRequest.newBuilder(URI.create(api + "/checkout/preferences/" + preferenciaId))
                .timeout(TIEMPO_MAXIMO)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(vencimiento)))
                .build();
        HttpResponse<String> respuesta = enviar(pedidoHttp);
        if (respuesta.statusCode() / 100 != 2) {
            throw new MercadoPagoException();
        }
    }

    private static String claveDeIdempotencia(Pedido pedido) {
        String datos = pedido.getIdPublico() + ":" + pedido.getVersion() + ":"
                + pedido.getTotal().setScale(2, RoundingMode.HALF_UP).toPlainString();
        return UUID.nameUUIDFromBytes(datos.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private HttpResponse<String> enviar(HttpRequest pedidoHttp) {
        try {
            return cliente.send(pedidoHttp, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MercadoPagoException(e);
        } catch (Exception e) {
            log.warn("No se pudo hablar con Mercado Pago: {}", e.getClass().getSimpleName());
            throw new MercadoPagoException(e);
        }
    }

    private static Map<String, Object> item(String titulo, int cantidad, BigDecimal precio) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("title", titulo);
        item.put("quantity", cantidad);
        item.put("unit_price", precio);
        item.put("currency_id", "ARS");
        return item;
    }

    private static String fecha(Instant instante) {
        return instante.atOffset(HORA_ARGENTINA).format(FECHA);
    }

    private static String texto(JsonNode nodo, String campo) {
        JsonNode valor = nodo.get(campo);
        return valor == null || valor.isNull() ? null : valor.asString();
    }

    private static String sinBarraFinal(String url) {
        String limpia = url == null ? "" : url.strip();
        return limpia.endsWith("/") ? limpia.substring(0, limpia.length() - 1) : limpia;
    }
}
