package com.catalogo.api.util;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

public final class MensajeDeTelegramUtil {

    private static final int LARGO_MAXIMO = 4000;

    private MensajeDeTelegramUtil() {
    }

    public static String pedidoNuevo(Pedido pedido, String urlDelPanel) {
        return armar("Pedido nuevo #" + pedido.getNumero() + "\n", pedido,
                "Ver y confirmar: " + enlace(pedido, urlDelPanel));
    }

    public static String pedidoPagado(Pedido pedido, String urlDelPanel) {
        return armar("Pedido #" + pedido.getNumero() + " pagado\n", pedido,
                "Ver el pedido: " + enlace(pedido, urlDelPanel));
    }

    public static String pagoQueNoCoincide(String pagoId, Long numero) {
        String pedido = numero == null ? "sin pedido asociado" : "del pedido #" + numero;
        return "Llegó un pago aprobado de Mercado Pago que no coincide con el pedido (pago " + pagoId + ", "
                + pedido + "). Revisalo en Mercado Pago antes de entregar.";
    }

    private static String armar(String titulo, Pedido pedido, String pie) {
        String encabezado = titulo + enUnaLinea(pedido.getNombreDelCliente()) + " · "
                + (pedido.getFormaDeEntrega() == FormaDeEntrega.ENVIO ? "envío a domicilio" : "retira en el local")
                + "\n\n";
        StringBuilder cierre = new StringBuilder("\n");
        if (pedido.getCostoDeEnvio() != null && pedido.getCostoDeEnvio().signum() > 0) {
            cierre.append("Envío: ").append(pesos(pedido.getCostoDeEnvio())).append('\n');
        }
        cierre.append("Total: ").append(pesos(pedido.getTotal())).append('\n').append(pie);

        List<LineaDePedido> lineas = pedido.getLineas();
        StringBuilder cuerpo = new StringBuilder();
        int mostradas = 0;
        for (LineaDePedido linea : lineas) {
            String renglon = linea.getCantidad() + " x " + enUnaLinea(linea.getNombre())
                    + ": " + pesos(linea.subtotal()) + "\n";
            int restantes = lineas.size() - mostradas - 1;
            int reserva = restantes > 0 ? restoDe(restantes).length() : 0;
            if (encabezado.length() + cuerpo.length() + renglon.length() + reserva + cierre.length() > LARGO_MAXIMO) {
                break;
            }
            cuerpo.append(renglon);
            mostradas++;
        }
        if (mostradas < lineas.size()) {
            cuerpo.append(restoDe(lineas.size() - mostradas));
        }
        return encabezado + cuerpo + cierre;
    }

    private static String restoDe(int cantidad) {
        return cantidad == 1 ? "y 1 producto más\n" : "y " + cantidad + " productos más\n";
    }

    private static String enUnaLinea(String texto) {
        if (texto == null) {
            return "";
        }
        StringBuilder limpio = new StringBuilder();
        texto.codePoints().forEach(caracter -> {
            int tipo = Character.getType(caracter);
            boolean separador = Character.isISOControl(caracter)
                    || tipo == Character.LINE_SEPARATOR
                    || tipo == Character.PARAGRAPH_SEPARATOR
                    || tipo == Character.FORMAT;
            limpio.appendCodePoint(separador ? ' ' : caracter);
        });
        return limpio.toString().replaceAll(" {2,}", " ").strip();
    }

    private static String enlace(Pedido pedido, String urlDelPanel) {
        return sinBarraFinal(urlDelPanel) + "/admin/pedidos/" + pedido.getNumero();
    }

    private static String pesos(BigDecimal monto) {
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.ROOT);
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        BigDecimal redondeado = monto.setScale(2, RoundingMode.HALF_UP);
        String patron = redondeado.stripTrailingZeros().scale() <= 0 ? "#,##0" : "#,##0.00";
        return "$ " + new DecimalFormat(patron, simbolos).format(redondeado);
    }

    private static String sinBarraFinal(String url) {
        String limpia = url == null ? "" : url.strip();
        return limpia.endsWith("/") ? limpia.substring(0, limpia.length() - 1) : limpia;
    }
}
