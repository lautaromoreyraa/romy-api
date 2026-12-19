package com.catalogo.api.service.precio.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catalogo.api.exception.PlanillaDePreciosException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DescargaDePlanillaServiceImplTest {

    private static final int DOS_MB = 2 * 1024 * 1024;

    private HttpServer servidor;
    private ExecutorService hilos;
    private DescargaDePlanillaServiceImpl descarga;

    @BeforeEach
    void setUp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        hilos = Executors.newCachedThreadPool(tarea -> {
            Thread hilo = new Thread(tarea);
            hilo.setDaemon(true);
            return hilo;
        });
        servidor.setExecutor(hilos);
        servidor.start();
        descarga = new DescargaDePlanillaServiceImpl(direccion -> true);
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
        hilos.shutdownNow();
    }

    private String url(String ruta) {
        return "http://127.0.0.1:" + servidor.getAddress().getPort() + ruta;
    }

    private void responder(String ruta, HttpHandler handler) {
        servidor.createContext(ruta, handler);
    }

    private static void enviar(HttpExchange intercambio, int estado, byte[] cuerpo) throws IOException {
        intercambio.getResponseHeaders().add("Content-Type", "text/csv; charset=utf-8");
        intercambio.sendResponseHeaders(estado, cuerpo.length == 0 ? -1 : cuerpo.length);
        try (OutputStream salida = intercambio.getResponseBody()) {
            salida.write(cuerpo);
        }
    }

    private static void enviarSinLargo(HttpExchange intercambio, byte[] cuerpo) throws IOException {
        intercambio.getResponseHeaders().add("Content-Type", "text/csv; charset=utf-8");
        intercambio.sendResponseHeaders(200, 0);
        try (OutputStream salida = intercambio.getResponseBody()) {
            int desde = 0;
            while (desde < cuerpo.length) {
                int hasta = Math.min(desde + 64 * 1024, cuerpo.length);
                salida.write(cuerpo, desde, hasta - desde);
                desde = hasta;
            }
        } catch (IOException cortado) {
            intercambio.close();
        }
    }

    private static byte[] csvDe(int bytes) {
        byte[] cuerpo = new byte[bytes];
        Arrays.fill(cuerpo, (byte) 'a');
        byte[] encabezado = "codigo,precio\n".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(encabezado, 0, cuerpo, 0, encabezado.length);
        return cuerpo;
    }

    @Test
    void devuelveElTextoDeLaPlanillaCuandoLaRespuestaEs200() {
        String csv = "Código,Precio,Producto\nPIZ-01,\"$ 8.500,00\",Muzzarella con jamón\n";
        responder("/planilla.csv", intercambio -> enviar(intercambio, 200, csv.getBytes(StandardCharsets.UTF_8)));

        String texto = descarga.descargar(url("/planilla.csv"));

        assertThat(texto).isEqualTo(csv);
    }

    @Test
    void devuelveUnaPlanillaDeCasiDosMegas() {
        byte[] cuerpo = csvDe(DOS_MB - 1024);
        responder("/grande.csv", intercambio -> enviar(intercambio, 200, cuerpo));

        String texto = descarga.descargar(url("/grande.csv"));

        assertThat(texto).hasSize(cuerpo.length);
    }

    @Test
    void fallaSiElServidorRespondeError500() {
        responder("/planilla.csv", intercambio -> enviar(intercambio, 500, "error".getBytes(StandardCharsets.UTF_8)));

        assertThatThrownBy(() -> descarga.descargar(url("/planilla.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void fallaSiElServidorResponde404() {
        responder("/planilla.csv", intercambio -> enviar(intercambio, 404, new byte[0]));

        assertThatThrownBy(() -> descarga.descargar(url("/planilla.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void fallaSiElServidorRespondeUnEstadoExitosoDistintoDe200() {
        responder("/planilla.csv", intercambio -> enviar(intercambio, 204, new byte[0]));

        assertThatThrownBy(() -> descarga.descargar(url("/planilla.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void fallaSiLaRespuestaPasaLosDosMegasConLargoDeclarado() {
        byte[] cuerpo = csvDe(DOS_MB + 1024 * 1024);
        responder("/enorme.csv", intercambio -> enviar(intercambio, 200, cuerpo));

        assertThatThrownBy(() -> descarga.descargar(url("/enorme.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void fallaSiLaRespuestaPasaLosDosMegasAunqueNoDeclareElLargo() {
        byte[] cuerpo = csvDe(DOS_MB + 1024 * 1024);
        responder("/enorme.csv", intercambio -> enviarSinLargo(intercambio, cuerpo));

        assertThatThrownBy(() -> descarga.descargar(url("/enorme.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void fallaSiElServidorNoContestaEnCincoSegundos() {
        responder("/lenta.csv", intercambio -> {
            try {
                Thread.sleep(Duration.ofSeconds(15));
            } catch (InterruptedException interrumpido) {
                Thread.currentThread().interrupt();
            }
            enviar(intercambio, 200, "codigo,precio\n".getBytes(StandardCharsets.UTF_8));
        });

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> descarga.descargar(url("/lenta.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
        Duration demora = Duration.ofNanos(System.nanoTime() - inicio);

        assertThat(demora).isGreaterThanOrEqualTo(Duration.ofMillis(4500));
        assertThat(demora).isLessThan(Duration.ofSeconds(10));
    }

    @Test
    void fallaSiNoSePuedeConectar() throws IOException {
        int puertoLibre;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            puertoLibre = socket.getLocalPort();
        }

        assertThatThrownBy(() -> descarga.descargar("http://127.0.0.1:" + puertoLibre + "/planilla.csv"))
                .isInstanceOf(PlanillaDePreciosException.class);
    }

    @Test
    void sigueLaRedireccionPorqueGooglePublicaLaPlanillaDetrasDeUn307() {
        responder("/pub", intercambio -> {
            intercambio.getResponseHeaders().add("Location", url("/real.csv"));
            intercambio.sendResponseHeaders(307, -1);
            intercambio.close();
        });
        responder("/real.csv", intercambio -> enviar(intercambio, 200, "codigo,precio\nA,1\n".getBytes(StandardCharsets.UTF_8)));

        assertThat(descarga.descargar(url("/pub"))).isEqualTo("codigo,precio\nA,1\n");
    }

    @Test
    void fallaSiElCuerpoLlegaDeAGotasMasAllaDeLaEspera() {
        responder("/gotea.csv", intercambio -> {
            intercambio.sendResponseHeaders(200, 0);
            try (OutputStream salida = intercambio.getResponseBody()) {
                for (int i = 0; i < 30; i++) {
                    salida.write('x');
                    salida.flush();
                    Thread.sleep(Duration.ofMillis(500));
                }
            } catch (IOException | InterruptedException cortado) {
                intercambio.close();
            }
        });

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> descarga.descargar(url("/gotea.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
        Duration demora = Duration.ofNanos(System.nanoTime() - inicio);

        assertThat(demora).isLessThan(Duration.ofSeconds(9));
    }

    @Test
    void laReglaDeProduccionNoDescargaDeUnaDireccionLocal() {
        java.util.concurrent.atomic.AtomicInteger pedidos = new java.util.concurrent.atomic.AtomicInteger();
        responder("/planilla.csv", intercambio -> {
            pedidos.incrementAndGet();
            enviar(intercambio, 200, "Código,Precio\nA,1\n".getBytes(StandardCharsets.UTF_8));
        });

        assertThatThrownBy(() -> new DescargaDePlanillaServiceImpl().descargar(url("/planilla.csv")))
                .isInstanceOf(PlanillaDePreciosException.class);
        assertThat(pedidos.get()).isZero();
    }
}
