package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class TelefonoUtilPropiedadesTest {

    record Celular(String caracteristica, String numero) {

        String diezDigitos() {
            return caracteristica + numero;
        }
    }

    private static final List<BiFunction<String, String, String>> FORMATOS = List.of(
            (caracteristica, numero) -> caracteristica + numero,
            (caracteristica, numero) -> "0" + caracteristica + " " + numero,
            (caracteristica, numero) -> "0" + caracteristica + " 15 " + numero,
            (caracteristica, numero) -> caracteristica + "15" + numero,
            (caracteristica, numero) -> "+54 9 " + caracteristica + "-" + numero,
            (caracteristica, numero) -> "+54 " + caracteristica + " " + numero,
            (caracteristica, numero) -> "0054 9 (" + caracteristica + ") " + numero);

    @Provide
    Arbitrary<Celular> celulares() {
        return Arbitraries.of(
                new Celular("362", "4632790"),
                new Celular("362", "4582937"),
                new Celular("362", "5491736"),
                new Celular("362", "4987123"),
                new Celular("379", "4256718"),
                new Celular("379", "4826153"),
                new Celular("379", "4582613"),
                new Celular("11", "58234917"),
                new Celular("11", "67293854"),
                new Celular("11", "45872391"),
                new Celular("351", "6234987"),
                new Celular("351", "7394826"),
                new Celular("351", "6482937"),
                new Celular("341", "6723845"),
                new Celular("341", "5738264"),
                new Celular("341", "6592847"),
                new Celular("3756", "412345"));
    }

    @Provide
    Arbitrary<Celular> rellenosDeSeisIguales() {
        Arbitrary<String> comienzo = Arbitraries.of("3624", "3794", "1158", "3516", "3416");
        Arbitrary<Character> digito = Arbitraries.chars().range('0', '9');
        return Combinators.combine(comienzo, digito)
                .as((inicio, repetido) -> new Celular(
                        inicio.substring(0, inicio.startsWith("11") ? 2 : 3),
                        inicio.substring(inicio.startsWith("11") ? 2 : 3) + String.valueOf(repetido).repeat(6)));
    }

    @Provide
    Arbitrary<Celular> escalerasDeSeis() {
        Arbitrary<String> escalera = Arbitraries.of(
                "012345", "123456", "234567", "345678", "456789", "987654", "876543", "765432", "654321", "543210");
        Arbitrary<String> comienzo = Arbitraries.of("5", "4");
        return Combinators.combine(comienzo, escalera)
                .as((inicio, digitos) -> new Celular("362", inicio + digitos));
    }

    @Provide
    Arbitrary<BiFunction<String, String, String>> formatos() {
        return Arbitraries.of(FORMATOS);
    }

    @Provide
    Arbitrary<String> textosCualesquiera() {
        return Arbitraries.strings().withChars("0123456789 +-()abc").ofMaxLength(30);
    }

    @Property(tries = 1000)
    void todoResultadoTieneTreceDigitosYEmpiezaCon549(@ForAll("textosCualesquiera") String texto) {
        Optional<String> normalizado = TelefonoUtil.normalizar(texto);

        normalizado.ifPresent(telefono -> assertThat(telefono).matches("549\\d{10}"));
    }

    @Property(tries = 1000)
    void normalizarDosVecesDaLoMismoQueUna(@ForAll("textosCualesquiera") String texto) {
        Optional<String> normalizado = TelefonoUtil.normalizar(texto);

        normalizado.ifPresent(telefono -> assertThat(TelefonoUtil.normalizar(telefono)).contains(telefono));
    }

    @Property(tries = 1000)
    void todoResultadoNoTerminaEnSeisDigitosIgualesNiEnUnaEscaleraDeSeis(
            @ForAll("textosCualesquiera") String texto) {
        Optional<String> normalizado = TelefonoUtil.normalizar(texto);

        normalizado.ifPresent(telefono -> {
            assertThat(telefono).doesNotMatch(".*(\\d)\\1{5}");
            assertThat(List.of("012345", "123456", "234567", "345678", "456789", "987654", "876543", "765432", "654321", "543210"))
                    .noneMatch(telefono::endsWith);
        });
    }

    @Property(tries = 300)
    void unCelularRealQuedaNormalizadoEscritoComoSeaQueSeEscriba(
            @ForAll("celulares") Celular celular,
            @ForAll("formatos") BiFunction<String, String, String> formato) {
        String escrito = formato.apply(celular.caracteristica(), celular.numero());

        assertThat(TelefonoUtil.normalizar(escrito)).contains("549" + celular.diezDigitos());
    }

    @Property(tries = 300)
    void unRellenoDeSeisDigitosIgualesDaVacioEscritoComoSeaQueSeEscriba(
            @ForAll("rellenosDeSeisIguales") Celular relleno,
            @ForAll("formatos") BiFunction<String, String, String> formato) {
        String escrito = formato.apply(relleno.caracteristica(), relleno.numero());

        assertThat(TelefonoUtil.normalizar(escrito)).isEmpty();
    }

    @Property(tries = 300)
    void unaEscaleraDeSeisDigitosDaVacioEscritaComoSeaQueSeEscriba(
            @ForAll("escalerasDeSeis") Celular escalera,
            @ForAll("formatos") BiFunction<String, String, String> formato) {
        String escrito = formato.apply(escalera.caracteristica(), escalera.numero());

        assertThat(TelefonoUtil.normalizar(escrito)).isEmpty();
    }
}
