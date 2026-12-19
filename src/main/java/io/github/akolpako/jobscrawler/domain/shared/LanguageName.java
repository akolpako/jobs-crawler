package io.github.akolpako.jobscrawler.domain.shared;

/** The name of a main language in the language of a message, a value of a refusal that names the one needed. */
public enum LanguageName implements MessageKey {
    EN("language.en"),
    RU("language.ru"),
    DE("language.de");

    private final String key;

    LanguageName(String key) {
        this.key = key;
    }

    @Override
    public String key() {
        return key;
    }

    public static Message of(MainLanguage language) {
        return valueOf(language.name()).with();
    }
}
