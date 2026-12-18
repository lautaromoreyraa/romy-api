package com.catalogo.api.util;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import java.util.Optional;
import java.util.Set;

public final class TelefonoUtil {

    private static final String PREFIJO_DE_CELULAR = "549";
    private static final int DIGITOS_NACIONALES = 10;
    private static final int DIGITOS_CON_QUINCE = 12;
    private static final int IGUALES_DE_RELLENO = 6;
    private static final int LARGO_DE_ESCALERA = 6;
    private static final String ESCALERA = "0123456789";
    private static final Set<PhoneNumberType> TIPOS_DE_CELULAR =
            Set.of(PhoneNumberType.MOBILE, PhoneNumberType.FIXED_LINE_OR_MOBILE);
    private static final PhoneNumberUtil TELEFONOS = PhoneNumberUtil.getInstance();

    private TelefonoUtil() {
    }

    public static Optional<String> normalizar(String telefono) {
        if (telefono == null) {
            return Optional.empty();
        }
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.startsWith("00")) {
            digitos = digitos.substring(2);
        }
        if (digitos.startsWith(PREFIJO_DE_CELULAR) && digitos.length() == PREFIJO_DE_CELULAR.length() + DIGITOS_NACIONALES) {
            return celularReal(digitos.substring(PREFIJO_DE_CELULAR.length()));
        }
        if (digitos.startsWith("54")) {
            digitos = digitos.substring(2);
            if (digitos.startsWith("9")) {
                digitos = digitos.substring(1);
            }
        }
        if (digitos.startsWith("0")) {
            digitos = digitos.substring(1);
        }
        if (digitos.length() == DIGITOS_CON_QUINCE) {
            digitos = sinQuince(digitos);
        }
        if (digitos.length() != DIGITOS_NACIONALES) {
            return Optional.empty();
        }
        return celularReal(digitos);
    }

    private static Optional<String> celularReal(String nacional) {
        if (esDeRelleno(nacional) || !esCelularArgentino(nacional)) {
            return Optional.empty();
        }
        return Optional.of(PREFIJO_DE_CELULAR + nacional);
    }

    private static boolean esCelularArgentino(String nacional) {
        try {
            PhoneNumber numero = TELEFONOS.parse("+" + PREFIJO_DE_CELULAR + nacional, "AR");
            return TELEFONOS.isValidNumberForRegion(numero, "AR")
                    && TIPOS_DE_CELULAR.contains(TELEFONOS.getNumberType(numero));
        } catch (NumberParseException e) {
            return false;
        }
    }

    private static boolean esDeRelleno(String nacional) {
        String final6 = nacional.substring(nacional.length() - IGUALES_DE_RELLENO);
        if (final6.chars().distinct().count() == 1) {
            return true;
        }
        String finalEnEscalera = nacional.substring(nacional.length() - LARGO_DE_ESCALERA);
        String alReves = new StringBuilder(ESCALERA).reverse().toString();
        return ESCALERA.contains(finalEnEscalera) || alReves.contains(finalEnEscalera);
    }

    private static String sinQuince(String digitos) {
        for (int posicion = 2; posicion <= 4; posicion++) {
            if (digitos.startsWith("15", posicion)) {
                return digitos.substring(0, posicion) + digitos.substring(posicion + 2);
            }
        }
        return digitos;
    }
}
