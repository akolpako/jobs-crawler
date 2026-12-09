package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.onboarding.CountryPreset;
import java.util.List;

/** The presets of the build: {@link #ch()} and {@link #es()} hold what {@code countries/CH.json} and {@code ES.json} do. */
public final class CountryPresetFixture {

    private String code;
    private String zone;
    private String currency;
    private List<String> languages;
    private List<String> searchWords;
    private List<String> passWords;
    private List<String> levelFailWords;
    private List<String> firstFail;
    private List<String> companySuffixes;
    private List<String> dedupLevelWords;
    private List<String> dedupReferenceLabels;

    private CountryPresetFixture() {}

    public static CountryPresetFixture ch() {
        CountryPresetFixture fixture = new CountryPresetFixture();
        fixture.code = "CH";
        fixture.zone = "Europe/Zurich";
        fixture.currency = "CHF";
        fixture.languages = List.of("de", "fr", "it");
        fixture.searchWords =
                List.of("Entwickler", "Softwareentwickler", "Informatiker", "développeur", "ingénieur logiciel");
        fixture.passWords = List.of("entwickler", "ingenieur", "ingénieur", "développeur", "architekt");
        fixture.levelFailWords = List.of("praktik*", "werkstudent*", "lehrstelle", "stagiaire", "apprenti*");
        fixture.firstFail = List.of("praktik*");
        fixture.companySuffixes = List.of("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)");
        fixture.dedupLevelWords = List.of();
        fixture.dedupReferenceLabels = List.of();
        return fixture;
    }

    public static CountryPresetFixture es() {
        CountryPresetFixture fixture = new CountryPresetFixture();
        fixture.code = "ES";
        fixture.zone = "Europe/Madrid";
        fixture.currency = "EUR";
        fixture.languages = List.of("es");
        fixture.searchWords = List.of("desarrollador", "programador", "ingeniero de software", "desarrollador backend");
        fixture.passWords = List.of(
                "desarrollador",
                "desarrolladora",
                "programador",
                "programadora",
                "ingeniero",
                "ingeniera",
                "arquitecto",
                "arquitecta");
        fixture.levelFailWords = List.of("prácticas", "practicas", "becari*");
        fixture.firstFail = List.of("prácticas", "practicas");
        fixture.companySuffixes = List.of("S.L.", "S.L.U.", "S.A.", "SL", "SLU", "SA", "Ltd", "Inc");
        fixture.dedupLevelWords = List.of("becario", "becaria", "practicas");
        fixture.dedupReferenceLabels = List.of("Referencia", "Código de oferta", "Ref.");
        return fixture;
    }

    public CountryPresetFixture withCode(String code) {
        this.code = code;
        return this;
    }

    public CountryPresetFixture withZone(String zone) {
        this.zone = zone;
        return this;
    }

    public CountryPresetFixture withCurrency(String currency) {
        this.currency = currency;
        return this;
    }

    public CountryPresetFixture withLanguages(String... languages) {
        this.languages = List.of(languages);
        return this;
    }

    public CountryPresetFixture withPassWords(String... passWords) {
        this.passWords = List.of(passWords);
        return this;
    }

    public CountryPresetFixture withFirstFail(String... firstFail) {
        this.firstFail = List.of(firstFail);
        return this;
    }

    public CountryPresetFixture withCompanySuffixes(String... companySuffixes) {
        this.companySuffixes = List.of(companySuffixes);
        return this;
    }

    public CountryPresetFixture withDedupLevelWords(String... dedupLevelWords) {
        this.dedupLevelWords = List.of(dedupLevelWords);
        return this;
    }

    public CountryPreset build() {
        return new CountryPreset(
                code,
                zone,
                currency,
                languages,
                searchWords,
                passWords,
                levelFailWords,
                firstFail,
                companySuffixes,
                dedupLevelWords,
                dedupReferenceLabels);
    }
}
