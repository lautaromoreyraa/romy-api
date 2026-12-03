package com.catalogo.api.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NombreDeProductoUtil {

    private static final Locale ES = Locale.forLanguageTag("es-AR");

    private static final Set<String> CONECTORES = Set.of(
            "de", "del", "la", "las", "los", "el", "con", "y", "e", "o", "u", "para", "por", "sin", "en", "a", "al", "x");

    private static final Set<String> PALABRAS_CORTAS = Set.of("UN", "NO", "SI", "MI", "TU", "SU", "YO", "YA");

    private static final Set<String> SIGLAS = Set.of("EVA", "LED", "PVC", "MDF", "ABC", "USB", "HB", "UV", "DIY", "BIC", "A4", "A3", "A5");

    private static final String UNIDADES = "ML|MM|CM|CMS|MTS|MT|GR|GRS|GMS|GM|KG|HJ|HJS|HS|H|PZS|LTS|LT|MIC|CC";

    private static final Pattern NUMERO_CON_UNIDAD = Pattern.compile("(\\d+(?:[.,/]\\d+)*)(" + UNIDADES + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern LETRA_Y_NUMERO = Pattern.compile("(\\p{L})/(\\d.*)");
    private static final Pattern PUNTO_ENTRE_PALABRAS = Pattern.compile("(?<=\\p{L}{2})\\.(?=\\p{L})");
    private static final Pattern UNIDAD_SOLA = Pattern.compile(UNIDADES, Pattern.CASE_INSENSITIVE);
    private static final Pattern MEDIDAS = Pattern.compile("\\d+(?:[.,]\\d+)?(?:X\\d+(?:[.,]\\d+)?)+(?:" + UNIDADES + ")?", Pattern.CASE_INSENSITIVE);
    private static final Pattern POR_CANTIDAD = Pattern.compile("X(\\d[\\d/.,]*)(" + UNIDADES + ")?", Pattern.CASE_INSENSITIVE);
    private static final Pattern VOCAL = Pattern.compile("[AEIOUÁÉÍÓÚaeiouáéíóú]");
    private static final Pattern ESPACIOS = Pattern.compile("\\s+");

    private static final Map<String, String> ABREVIATURAS = Map.of("CUADER", "Cuaderno", "RIVAD", "Rivadavia");

    private static final Map<String, String> CON_TILDE = Map.ofEntries(
            Map.entry("LAPIZ", "lápiz"), Map.entry("LAPICES", "lápices"),
            Map.entry("BOLIGRAFO", "bolígrafo"), Map.entry("BOLIGRAFOS", "bolígrafos"),
            Map.entry("ACRILICO", "acrílico"), Map.entry("ACRILICA", "acrílica"), Map.entry("ACRILICOS", "acrílicos"),
            Map.entry("DIDACTICO", "didáctico"), Map.entry("DIDACTICA", "didáctica"),
            Map.entry("ILUSTRACION", "ilustración"), Map.entry("HOLOGRAFICO", "holográfico"),
            Map.entry("TERMICO", "térmico"), Map.entry("TERMICA", "térmica"),
            Map.entry("PLASTICO", "plástico"), Map.entry("PLASTICA", "plástica"), Map.entry("PLASTICOS", "plásticos"),
            Map.entry("CAMION", "camión"), Map.entry("AVION", "avión"), Map.entry("NUMERO", "número"), Map.entry("NUMEROS", "números"),
            Map.entry("CARTON", "cartón"), Map.entry("METALICO", "metálico"), Map.entry("METALICA", "metálica"),
            Map.entry("MAGNETICO", "magnético"), Map.entry("MAGNETICA", "magnética"),
            Map.entry("ARTISTICO", "artístico"), Map.entry("ARTISTICA", "artística"),
            Map.entry("FANTASIA", "fantasía"), Map.entry("COMPAS", "compás"), Map.entry("FUTBOL", "fútbol"),
            Map.entry("MARRON", "marrón"), Map.entry("ALGODON", "algodón"), Map.entry("BOTON", "botón"), Map.entry("CORAZON", "corazón"),
            Map.entry("LAMINA", "lámina"), Map.entry("LAMINAS", "láminas"), Map.entry("PAGINA", "página"), Map.entry("PAGINAS", "páginas"),
            Map.entry("TEMPERA", "témpera"), Map.entry("TEMPERAS", "témperas"), Map.entry("OLEO", "óleo"), Map.entry("OLEOS", "óleos"),
            Map.entry("PIZARRON", "pizarrón"), Map.entry("ESTANDAR", "estándar"), Map.entry("ECONOMICO", "económico"),
            Map.entry("ELASTICO", "elástico"), Map.entry("ELASTICA", "elástica"), Map.entry("ELECTRONICO", "electrónico"),
            Map.entry("MAGICO", "mágico"), Map.entry("MAGICA", "mágica"), Map.entry("CLASICO", "clásico"), Map.entry("CLASICA", "clásica"),
            Map.entry("BASICO", "básico"), Map.entry("BASICA", "básica"), Map.entry("GRAFICO", "gráfico"),
            Map.entry("MUSICA", "música"), Map.entry("MATEMATICA", "matemática"), Map.entry("GEOMETRIA", "geometría"),
            Map.entry("FOTOGRAFICO", "fotográfico"), Map.entry("FOTOGRAFICA", "fotográfica"), Map.entry("PELICULA", "película"),
            Map.entry("CRAYON", "crayón"), Map.entry("JABON", "jabón"), Map.entry("RATON", "ratón"), Map.entry("LEON", "león"),
            Map.entry("CANCION", "canción"), Map.entry("CAJON", "cajón"), Map.entry("LIBRERIA", "librería"), Map.entry("MERCERIA", "mercería"),
            Map.entry("BATERIA", "batería"), Map.entry("BATERIAS", "baterías"), Map.entry("ENERGIA", "energía"),
            Map.entry("TECNICO", "técnico"), Map.entry("TECNICA", "técnica"), Map.entry("CIENTIFICA", "científica"),
            Map.entry("VEHICULO", "vehículo"), Map.entry("CAPSULA", "cápsula"),
            Map.entry("DIAMETRO", "diámetro"), Map.entry("INDICE", "índice"), Map.entry("ABACO", "ábaco"),
            Map.entry("ESCOCES", "escocés"), Map.entry("AMERICA", "América"), Map.entry("OCEANIA", "Oceanía"),
            Map.entry("FRIO", "frío"), Map.entry("MAQUINA", "máquina"), 
            Map.entry("BEBE", "bebé"), Map.entry("GUIA", "guía"),
            Map.entry("DIA", "día"), Map.entry("DIAS", "días"), Map.entry("TECNOLOGIA", "tecnología"),
            Map.entry("INGLES", "inglés"), Map.entry("JAPONES", "japonés"), Map.entry("PERU", "Perú"),
            Map.entry("MEXICO", "México"), Map.entry("CANADA", "Canadá"), Map.entry("JAPON", "Japón"),
            Map.entry("ANGULO", "ángulo"), Map.entry("CIRCULO", "círculo"), Map.entry("RAPIDO", "rápido"),
            Map.entry("UNICO", "único"), Map.entry("PRACTICO", "práctico"), Map.entry("CERAMICA", "cerámica"),
            Map.entry("METRICO", "métrico"), Map.entry("TRIANGULO", "triángulo"), Map.entry("SOLIDA", "sólida"),
            Map.entry("SOLIDO", "sólido"), Map.entry("POLIESTER", "poliéster"), Map.entry("MALETIN", "maletín"),
            Map.entry("LIMON", "limón"), Map.entry("SALMON", "salmón"), Map.entry("LIQUIDA", "líquida"),
            Map.entry("LIQUIDO", "líquido"), Map.entry("CUADRICULA", "cuadrícula"));

    private NombreDeProductoUtil() {
    }

    public static String armonizar(String nombre) {
        if (nombre == null) {
            return null;
        }
        String limpio = ESPACIOS.matcher(nombre.strip()).replaceAll(" ");
        if (limpio.isEmpty() || !casiTodoEnMayusculas(limpio)) {
            return limpio;
        }
        limpio = PUNTO_ENTRE_PALABRAS.matcher(limpio).replaceAll(". ");
        String[] palabras = limpio.split(" ");
        List<String> resultado = new ArrayList<>(palabras.length);
        for (int i = 0; i < palabras.length; i++) {
            String anterior = i == 0 ? "" : palabras[i - 1];
            resultado.add(palabra(palabras[i], i == 0, anterior));
        }
        return String.join(" ", resultado);
    }

    private static boolean casiTodoEnMayusculas(String texto) {
        long letras = texto.codePoints().filter(Character::isLetter).count();
        long minusculas = texto.codePoints().filter(Character::isLowerCase).count();
        return letras > 0 && minusculas * 10 < letras;
    }

    private static String palabra(String palabra, boolean primera, String anterior) {
        if (palabra.chars().anyMatch(Character::isDigit)) {
            return conNumeros(palabra);
        }
        if (UNIDAD_SOLA.matcher(palabra).matches() && !anterior.isEmpty()
                && Character.isDigit(anterior.charAt(anterior.length() - 1))) {
            return palabra.toLowerCase(ES);
        }
        if (palabra.contains("/")) {
            return conBarra(palabra, primera);
        }
        return suelta(palabra, primera);
    }

    private static String conNumeros(String palabra) {
        Matcher letraYNumero = LETRA_Y_NUMERO.matcher(palabra);
        if (letraYNumero.matches()) {
            return letraYNumero.group(1).toLowerCase(ES) + "/" + conNumeros(letraYNumero.group(2));
        }
        Matcher unidad = NUMERO_CON_UNIDAD.matcher(palabra);
        if (unidad.matches()) {
            return unidad.group(1) + " " + unidad.group(2).toLowerCase(ES);
        }
        if (MEDIDAS.matcher(palabra).matches()) {
            return palabra.toLowerCase(ES);
        }
        Matcher cantidad = POR_CANTIDAD.matcher(palabra);
        if (cantidad.matches()) {
            return "x" + cantidad.group(1) + (cantidad.group(2) == null ? "" : " " + cantidad.group(2).toLowerCase(ES));
        }
        return palabra;
    }

    private static String conBarra(String palabra, boolean primera) {
        String[] partes = palabra.split("/", -1);
        boolean todasCortas = true;
        for (String parte : partes) {
            if (parte.replace(".", "").length() > 2) {
                todasCortas = false;
                break;
            }
        }
        if (todasCortas) {
            return palabra;
        }
        if (!primera && partes[0].length() == 1) {
            return palabra.toLowerCase(ES);
        }
        List<String> armadas = new ArrayList<>(partes.length);
        for (int i = 0; i < partes.length; i++) {
            armadas.add(suelta(partes[i], i == 0 && primera || i > 0));
        }
        return String.join("/", armadas);
    }

    private static String suelta(String palabra, boolean primera) {
        if (palabra.isEmpty()) {
            return palabra;
        }
        String sinPuntos = palabra.replace(".", "");
        if (SIGLAS.contains(sinPuntos)) {
            return palabra;
        }
        if (ABREVIATURAS.containsKey(sinPuntos)) {
            return ABREVIATURAS.get(sinPuntos);
        }
        String minuscula = palabra.toLowerCase(ES);
        if (!primera && CONECTORES.contains(minuscula)) {
            return minuscula;
        }
        if (sinPuntos.length() <= 2 && !CONECTORES.contains(minuscula) && !PALABRAS_CORTAS.contains(sinPuntos)) {
            return palabra;
        }
        if (!VOCAL.matcher(sinPuntos).find()) {
            return palabra;
        }
        String[] trozos = palabra.split("\\.", -1);
        List<String> armados = new ArrayList<>(trozos.length);
        for (String trozo : trozos) {
            armados.add(capitalizar(trozo));
        }
        return String.join(".", armados);
    }

    private static String conTildeFinal(String palabra) {
        if (palabra.length() > 4 && (palabra.endsWith("cion") || palabra.endsWith("sion"))) {
            return palabra.substring(0, palabra.length() - 3) + "ión";
        }
        return palabra;
    }

    private static String capitalizar(String trozo) {
        if (trozo.isEmpty()) {
            return trozo;
        }
        String base = CON_TILDE.getOrDefault(trozo.toUpperCase(ES), conTildeFinal(trozo.toLowerCase(ES)));
        int primero = base.codePointAt(0);
        return new String(Character.toChars(Character.toUpperCase(primero))) + base.substring(Character.charCount(primero));
    }
}
