package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class FirmaDeMercadoPagoUtilTest {

    private static final String SECRETO = "secreto-del-webhook";
    private static final String REQUEST_ID = "bb56a2f1-6aae-46ac-982e-9dcd3581d08e";
    private static final String DATA_ID = "123456789";
    private static final String TS = "1742505638683";

    static String hmac(String manifiesto, String secreto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(manifiesto.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String firma(String dataId, String requestId, String ts, String secreto) {
        return hmac("id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";", secreto);
    }

    private static String v1() {
        return firma(DATA_ID, REQUEST_ID, TS, SECRETO);
    }

    @Test
    void unaFirmaCalculadaConElSecretoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + v1(), REQUEST_ID, DATA_ID, SECRETO)).isTrue();
    }

    @Test
    void aceptaLasPartesDeLaFirmaEnCualquierOrden() {
        assertThat(FirmaDeMercadoPagoUtil.valida("v1=" + v1() + ",ts=" + TS, REQUEST_ID, DATA_ID, SECRETO)).isTrue();
    }

    @Test
    void aceptaEspaciosAlrededorDeLasPartesDeLaFirma() {
        assertThat(FirmaDeMercadoPagoUtil.valida(" ts=" + TS + " , v1=" + v1() + " ", REQUEST_ID, DATA_ID, SECRETO)).isTrue();
    }

    @Test
    void elIdDelDatoSeFirmaEnMinusculas() {
        String firmada = firma("abc123def", REQUEST_ID, TS, SECRETO);

        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + firmada, REQUEST_ID, "ABC123DEF", SECRETO)).isTrue();
    }

    @Test
    void conOtroSecretoLaFirmaNoEsValida() {
        String ajena = firma(DATA_ID, REQUEST_ID, TS, "otro-secreto");

        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + ajena, REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void siCambiaElIdDelDatoLaFirmaNoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + v1(), REQUEST_ID, "987654321", SECRETO)).isFalse();
    }

    @Test
    void siCambiaElRequestIdLaFirmaNoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + v1(), "otro-request-id", DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void siCambiaElTimestampLaFirmaNoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida("ts=1742505638684,v1=" + v1(), REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void unaFirmaAlteradaNoEsValida() {
        String alterada = v1().substring(0, v1().length() - 1) + (v1().endsWith("0") ? "1" : "0");

        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + alterada, REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void sinHeaderDeFirmaNoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida(null, REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void unaFirmaSinTimestampNoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida("v1=" + v1(), REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void unaFirmaSinV1NoEsValida() {
        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS, REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void unHeaderSinFormatoNoEsValido() {
        assertThat(FirmaDeMercadoPagoUtil.valida("cualquier cosa", REQUEST_ID, DATA_ID, SECRETO)).isFalse();
    }

    @Test
    void conElSecretoVacioNingunaFirmaEsValida() {
        String conSecretoVacio = hmac("id:" + DATA_ID + ";request-id:" + REQUEST_ID + ";ts:" + TS + ";", "x");

        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + conSecretoVacio, REQUEST_ID, DATA_ID, "")).isFalse();
        assertThat(FirmaDeMercadoPagoUtil.valida("ts=" + TS + ",v1=" + v1(), REQUEST_ID, DATA_ID, "")).isFalse();
    }
}
