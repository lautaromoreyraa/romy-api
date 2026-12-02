package com.catalogo.api.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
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

    @Provide
    Arbitrary<Celular> celulares() {
        return Arbitraries.integers().between(2, 4).flatMap(largo -> {
            Arbitrary<String> caracteristica = Combinators.combine(
                            Arbitraries.chars().range('1', '3'),
                            Arbitraries.strings().numeric().ofLength(largo - 1))
                    .as((primero, resto) -> primero + resto);
            Arbitrary<String> numero = Arbitraries.strings().numeric().ofLength(10 - largo);
            return Combinators.combine(caracteristica, numero).as(Celular::new);
        });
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
    void unCelularValidoQuedaNormalizadoEscritoComoSeaQueSeEscriba(@ForAll("celulares") Celular celular) {
        String esperado = "549" + celular.diezDigitos();

        assertThat(TelefonoUtil.normalizar(celular.diezDigitos())).contains(esperado);
        assertThat(TelefonoUtil.normalizar("0" + celular.caracteristica() + " " + celular.numero())).contains(esperado);
        assertThat(TelefonoUtil.normalizar("0" + celular.caracteristica() + " 15 " + celular.numero())).contains(esperado);
        assertThat(TelefonoUtil.normalizar(celular.caracteristica() + "15" + celular.numero())).contains(esperado);
        assertThat(TelefonoUtil.normalizar("+54 9 " + celular.caracteristica() + "-" + celular.numero())).contains(esperado);
        assertThat(TelefonoUtil.normalizar("+54 " + celular.caracteristica() + " " + celular.numero())).contains(esperado);
        assertThat(TelefonoUtil.normalizar("0054 9 (" + celular.caracteristica() + ") " + celular.numero())).contains(esperado);
    }
}
