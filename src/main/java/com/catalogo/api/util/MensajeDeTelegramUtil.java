package com.catalogo.api.util;

import com.catalogo.api.domain.LineaDePedido;
import com.catalogo.api.domain.Pedido;
import com.catalogo.api.enumeration.FormaDeEntrega;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class MensajeDeTelegramUtil {

    private MensajeDeTelegramUtil() {
    }

    public static String pedidoNuevo(Pedido pedido, String urlDelPanel) {
        return "Pedido nuevo #" + pedido.getNumero() + "\n"
                + detalle(pedido)
                + "Ver y confirmar: " + enlace(pedido, urlDelPanel);
    }

    public static String pedidoPagado(Pedido pedido, String urlDelPanel) {
        return "Pedido #" + pedido.getNumero() + " pagado\n"
                + detalle(pedido)
                + "Ver el pedido: " + enlace(pedido, urlDelPanel);
    }

    public static String pagoQueNoCoincide(String pagoId, Long numero) {
        String pedido = numero == null ? "sin pedido asociado" : "del pedido #" + numero;
        return "Llegó un pago aprobado de Mercado Pago que no coincide con el pedido (pago " + pagoId + ", "
                + pedido + "). Revisalo en Mercado Pago antes de entregar.";
    }

    private static String detalle(Pedido pedido) {
        StringBuilder texto = new StringBuilder();
        texto.append(pedido.getNombreDelCliente()).append(" · ")
                .append(pedido.getFormaDeEntrega() == FormaDeEntrega.ENVIO ? "envío a domicilio" : "retira en el local")
                .append("\n\n");
        for (LineaDePedido linea : pedido.getLineas()) {
            texto.append(linea.getCantidad()).append(" x ").append(linea.getNombre())
                    .append(": ").append(pesos(linea.subtotal())).append('\n');
        }
        texto.append('\n');
        if (pedido.getCostoDeEnvio() != null && pedido.getCostoDeEnvio().signum() > 0) {
            texto.append("Envío: ").append(pesos(pedido.getCostoDeEnvio())).append('\n');
        }
        texto.append("Total: ").append(pesos(pedido.getTotal())).append('\n');
        return texto.toString();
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
