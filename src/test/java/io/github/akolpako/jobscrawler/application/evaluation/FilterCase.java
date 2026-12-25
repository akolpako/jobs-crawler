package io.github.akolpako.jobscrawler.application.evaluation;

/**
 * A made-up vacancy with what the filter should make of it.
 *
 * @param rule the hard rule the vacancy breaks, or the one a wrong rejection would rest on
 */
record FilterCase(String name, Group group, String rule, Town town, String company, String role, String text) {

    /** What the filter should make of a case. */
    enum Group {
        MUST_PASS("must pass"),
        MUST_REJECT("must be rejected"),
        BORDERLINE("borderline, must pass");

        private final String title;

        Group(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }
    }

    /** Where the vacancy is published. */
    enum Town {
        ZURICH("Zürich", "Switzerland", "CH"),
        VIENNA("Wien", "Austria", "AT"),
        LINZ("Linz", "Austria", "AT"),
        ROTTERDAM("Rotterdam", "Netherlands", "NL");

        private final String city;
        private final String country;
        private final String code;

        Town(String city, String country, String code) {
            this.city = city;
            this.country = country;
            this.code = code;
        }

        String city() {
            return city;
        }

        String country() {
            return country;
        }

        String code() {
            return code;
        }
    }
}
