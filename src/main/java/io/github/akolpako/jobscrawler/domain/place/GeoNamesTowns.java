package io.github.akolpako.jobscrawler.domain.place;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.Character.UnicodeScript;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads the populated places (feature class {@code P}) of a GeoNames dump: {@code cities5000.zip} or the file of one
 * country ({@code CH.zip}). Other names, the ASCII spelling ({@code Maegenwil}) first, are kept in Latin script and
 * without codes and romanised spellings written in lower case ({@code ZRH}, {@code lu sai en}). For the towns of a
 * country whose users type another script, names in that script are kept too ({@code Москва}); the rest would only
 * add noise to a search.
 */
public final class GeoNamesTowns {

    private static final Pattern TAB = Pattern.compile("\t");
    private static final Pattern COMMA = Pattern.compile(",");
    private static final int COLUMNS = 15;
    private static final int MAX_CODE = 4;
    private static final Map<String, UnicodeScript> LOCAL_SCRIPTS = Map.of("RU", UnicodeScript.CYRILLIC);

    private GeoNamesTowns() {}

    /**
     * Hands the towns of the zipped dump to {@code batches}, at most {@code size} at a time.
     *
     * @return how many towns there were
     * @throws IOException when the stream is no zip with a dump in it
     */
    public static int read(InputStream zip, int size, Consumer<List<Town>> batches) throws IOException {
        ZipInputStream entries = new ZipInputStream(zip, StandardCharsets.UTF_8);
        ZipEntry entry;
        while ((entry = entries.getNextEntry()) != null) {
            String name = entry.getName().toLowerCase(Locale.ROOT);
            if (name.endsWith(".txt") && !name.startsWith("readme")) {
                return readRows(entries, size, batches);
            }
        }
        throw new IOException("The file has no list of places");
    }

    private static int readRows(InputStream rows, int size, Consumer<List<Town>> batches) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(rows, StandardCharsets.UTF_8));
        List<Town> batch = new ArrayList<>(size);
        int count = 0;
        String line;
        while ((line = reader.readLine()) != null) {
            Optional<Town> town = parse(line);
            if (town.isEmpty()) {
                continue;
            }
            batch.add(town.get());
            count++;
            if (batch.size() == size) {
                batches.accept(List.copyOf(batch));
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            batches.accept(List.copyOf(batch));
        }
        return count;
    }

    /** A row of a dump; empty for a row of another feature class or one without a name. */
    static Optional<Town> parse(String line) {
        String[] columns = TAB.split(line, -1);
        if (columns.length < COLUMNS
                || !"P".equals(columns[6])
                || PlaceKey.of(columns[1]).isEmpty()) {
            return Optional.empty();
        }
        String name = columns[1].strip();
        String country = columns[8].strip();
        if (name.length() >= Place.MAX_NAME || country.length() != 2) {
            return Optional.empty();
        }
        return Optional.of(new Town(
                columns[0],
                name,
                country,
                Regions.ofAdmin1(country, columns[10].strip()).orElse(null),
                population(columns[14]),
                otherNames(country, name, columns[2] + "," + columns[3])));
    }

    private static List<String> otherNames(String country, String name, String column) {
        Set<String> keys = new LinkedHashSet<>();
        PlaceKey.of(name).ifPresent(keys::add);
        List<String> names = new ArrayList<>();
        for (String other : COMMA.split(column)) {
            String strip = other.strip();
            if (strip.isEmpty()
                    || strip.length() >= Place.MAX_NAME
                    || !Character.isUpperCase(strip.codePointAt(0))
                    || isCode(strip)
                    || !(writtenIn(strip, UnicodeScript.LATIN) || inLocalScript(strip, country))) {
                continue;
            }
            PlaceKey.of(strip).filter(keys::add).ifPresent(key -> names.add(strip));
        }
        return names;
    }

    private static boolean isCode(String name) {
        return name.length() <= MAX_CODE && name.equals(name.toUpperCase(Locale.ROOT));
    }

    private static boolean inLocalScript(String name, String country) {
        UnicodeScript script = LOCAL_SCRIPTS.get(country);
        return script != null && writtenIn(name, script);
    }

    private static boolean writtenIn(String name, UnicodeScript script) {
        return name.codePoints().filter(Character::isLetter).allMatch(c -> UnicodeScript.of(c) == script);
    }

    private static long population(String column) {
        try {
            return Long.parseLong(column.strip());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
