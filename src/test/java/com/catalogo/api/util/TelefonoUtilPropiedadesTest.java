package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.catalogo.api.fixture.DatosAleatorios;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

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

    private static final List<String> ESCALERAS = List.of(
            "012345", "123456", "234567", "345678", "456789", "987654", "876543", "765432", "654321", "543210");

    private static final List<Celular> CELULARES = List.of(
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

    private static Stream<Arguments> celularesEscritos() {
        return CELULARES.stream()
                .flatMap(celular -> escritos(celular).map(escrito -> Arguments.of(escrito, "549" + celular.diezDigitos())));
    }

    private static Stream<String> rellenosEscritos() {
        return Stream.of("3624", "3794", "1158", "3516", "3416")
                .flatMap(inicio -> IntStream.rangeClosed(0, 9).mapToObj(digito -> celular(inicio + String.valueOf(digito).repeat(6))))
                .flatMap(TelefonoUtilPropiedadesTest::escritos);
    }

    private static Stream<String> escalerasEscritas() {
        return Stream.of("3625", "3624")
                .flatMap(inicio -> ESCALERAS.stream().map(escalera -> celular(inicio + escalera)))
                .flatMap(TelefonoUtilPropiedadesTest::escritos);
    }

    private static Celular celular(String diezDigitos) {
        int largo = diezDigitos.startsWith("11") ? 2 : 3;
        return new Celular(diezDigitos.substring(0, largo), diezDigitos.substring(largo));
    }

    private static Stream<String> escritos(Celular celular) {
        return FORMATOS.stream().map(formato -> formato.apply(celular.caracteristica(), celular.numero()));
    }

    private static Stream<String> textosCualesquiera() {
        return Stream.concat(
                Stream.of(""),
                Stream.generate(() -> DatosAleatorios.texto("0123456789 +-()abc", 0, 30)).limit(DatosAleatorios.CASOS));
    }

    @ParameterizedTest
    @MethodSource("textosCualesquiera")
    void todoResultadoTieneTreceDigitosYEmpiezaCon549(String texto) {
        Optional<String> normalizado = TelefonoUtil.normalizar(texto);

        normalizado.ifPresent(telefono -> assertThat(telefono).matches("549\\d{10}"));
    }

    @ParameterizedTest
    @MethodSource("textosCualesquiera")
    void normalizarDosVecesDaLoMismoQueUna(String texto) {
        Optional<String> normalizado = TelefonoUtil.normalizar(texto);

        normalizado.ifPresent(telefono -> assertThat(TelefonoUtil.normalizar(telefono)).contains(telefono));
    }

    @ParameterizedTest
    @MethodSource("textosCualesquiera")
    void todoResultadoNoTerminaEnSeisDigitosIgualesNiEnUnaEscaleraDeSeis(String texto) {
        Optional<String> normalizado = TelefonoUtil.normalizar(texto);

        normalizado.ifPresent(telefono -> {
            assertThat(telefono).doesNotMatch(".*(\\d)\\1{5}");
            assertThat(ESCALERAS).noneMatch(telefono::endsWith);
        });
    }

    @ParameterizedTest
    @MethodSource("celularesEscritos")
    void unCelularRealQuedaNormalizadoEscritoComoSeaQueSeEscriba(String escrito, String esperado) {
        assertThat(TelefonoUtil.normalizar(escrito)).contains(esperado);
    }

    @ParameterizedTest
    @MethodSource("rellenosEscritos")
    void unRellenoDeSeisDigitosIgualesDaVacioEscritoComoSeaQueSeEscriba(String escrito) {
        assertThat(TelefonoUtil.normalizar(escrito)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("escalerasEscritas")
    void unaEscaleraDeSeisDigitosDaVacioEscritaComoSeaQueSeEscriba(String escrito) {
        assertThat(TelefonoUtil.normalizar(escrito)).isEmpty();
    }
}
