package com.catalogo.api.service.aviso.impl;

import com.catalogo.api.domain.Pedido;
import com.catalogo.api.service.aviso.AvisoService;
import com.catalogo.api.util.MensajeDeTelegramUtil;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
public class AvisoServiceImpl implements AvisoService {

    private static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(10);

    private final String api;
    private final String token;
    private final String chat;
    private final String urlDelPanel;
    private final Executor ejecutor;
    private final HttpClient cliente = HttpClient.newBuilder().connectTimeout(TIEMPO_MAXIMO).build();

    public AvisoServiceImpl(
            @Value("${app.telegram.api-url}") String api,
            @Value("${app.telegram.bot-token}") String token,
            @Value("${app.telegram.chat-id}") String chat,
            @Value("${app.panel.url}") String urlDelPanel,
            @Qualifier("ejecutorDeAvisos") Executor ejecutor) {
        this.api = api == null ? "" : api.strip();
        this.token = token == null ? "" : token.strip();
        this.chat = chat == null ? "" : chat.strip();
        this.urlDelPanel = urlDelPanel;
        this.ejecutor = ejecutor;
    }

    @Override
    public void pedidoNuevo(Pedido pedido) {
        avisarDespuesDelCommit(MensajeDeTelegramUtil.pedidoNuevo(pedido, urlDelPanel), pedido.getNumero());
    }

    @Override
    public void pedidoPagado(Pedido pedido) {
        avisarDespuesDelCommit(MensajeDeTelegramUtil.pedidoPagado(pedido, urlDelPanel), pedido.getNumero());
    }

    @Override
    public void pagoQueNoCoincide(String pagoId, Long numero) {
        avisarDespuesDelCommit(MensajeDeTelegramUtil.pagoQueNoCoincide(pagoId, numero), numero);
    }

    private void avisarDespuesDelCommit(String texto, Long numero) {
        if (token.isEmpty() || chat.isEmpty()) {
            log.info("Avisos por Telegram apagados: el pedido #{} no se avisó", numero);
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    ejecutor.execute(() -> enviar(texto, numero));
                }
            });
        } else {
            ejecutor.execute(() -> enviar(texto, numero));
        }
    }

    private void enviar(String texto, Long numero) {
        String formulario = "chat_id=" + URLEncoder.encode(chat, StandardCharsets.UTF_8)
                + "&text=" + URLEncoder.encode(texto, StandardCharsets.UTF_8)
                + "&link_preview_options=" + URLEncoder.encode("{\"is_disabled\":true}", StandardCharsets.UTF_8);
        HttpRequest pedido = HttpRequest.newBuilder(URI.create(api + "/bot" + token + "/sendMessage"))
                .timeout(TIEMPO_MAXIMO)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulario))
                .build();
        try {
            int estado = cliente.send(pedido, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (estado / 100 != 2) {
                log.warn("Telegram respondió {} al avisar el pedido #{}", estado, numero);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("No se pudo avisar por Telegram el pedido #{}: {}", numero, e.getClass().getSimpleName());
        }
    }
}
