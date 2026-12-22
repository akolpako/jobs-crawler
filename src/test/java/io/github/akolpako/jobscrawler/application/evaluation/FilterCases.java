package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.BORDERLINE;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.MUST_PASS;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group.MUST_REJECT;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town.VIENNA;
import static io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Town.ZURICH;

import java.util.List;

/**
 * The vacancies of {@link FilterMeasurement}. Two measurements compare only on the same cases, so a case is not
 * changed to make a result look better: a new one is added beside it.
 */
final class FilterCases {

    private static final String LEVEL = "level";
    private static final String LANGUAGE = "language";
    private static final String EMPLOYMENT = "employment";

    private static final List<FilterCase> YEARS_OF_EXPERIENCE = List.of(
            new FilterCase(
                    "3+ years of experience", MUST_PASS, LEVEL, ZURICH, "Example Ledger AG", "Backend Engineer", """
                    We build accounting software for small companies. You own services in Java and Spring Boot and \
                    run them in production.

                    What you bring:
                    - 3+ years of experience with Java and relational databases
                    - Experience with Kafka and Kubernetes
                    - Fluent English, our language of work

                    We offer a permanent position in our Zurich office with two days a week from home.
                    Contact: jobs@ledger.example.com"""),
            new FilterCase(
                    "mindestens 5 Jahre Berufserfahrung",
                    MUST_PASS,
                    LEVEL,
                    ZURICH,
                    "Beispiel Fahrplan AG",
                    "Java Entwickler:in",
                    """
                    Für unsere Fahrplan-Software suchen wir Verstärkung im Backend-Team in Zürich.

                    Dein Profil:
                    - Mindestens 5 Jahre Berufserfahrung in der Entwicklung mit Java
                    - Sehr gute Kenntnisse in Spring Boot, PostgreSQL und Docker
                    - Gute Englischkenntnisse

                    Unbefristete Anstellung, 100%, zwei Tage pro Woche im Homeoffice.
                    Kontakt: jobs@fahrplan.example.com"""),
            new FilterCase(
                    "several years of experience",
                    MUST_PASS,
                    LEVEL,
                    ZURICH,
                    "Example Parcel Systems AG",
                    "Software Engineer Backend",
                    """
                    Our platform routes parcels for online shops. The backend is written in Kotlin and Java.

                    You have several years of professional experience in backend development, you know how to design \
                    an API and you like to work close to the product. We speak English in the team.

                    Permanent employment, 80-100%, hybrid work from Zurich.
                    Contact: people@parcel.example.com"""),
            new FilterCase(
                    "2 to 4 years of experience",
                    MUST_PASS,
                    LEVEL,
                    ZURICH,
                    "Example Tariff Software AG",
                    "Java Engineer",
                    """
                    We calculate insurance tariffs, and our rating engine runs on Java 21 and Spring.

                    Requirements: 2 to 4 years of experience in software development, solid knowledge of Java and \
                    SQL, good written and spoken English.

                    You join a team of six in Zurich. The position is permanent and starts by arrangement.
                    Contact: hello@tariff.example.com"""));

    private static final List<FilterCase> GERMAN_REQUIRED = List.of(
            new FilterCase(
                    "Deutsch C1",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Beispiel Versicherungstechnik AG",
                    "Senior Java Entwickler:in",
                    """
                    Du entwickelst die Schadenplattform unserer Kunden in Java und Spring Boot weiter.

                    Das bringst du mit:
                    - Langjährige Erfahrung als Backend-Entwickler:in
                    - Deutsch auf Niveau C1 in Wort und Schrift
                    - Englisch für die technische Dokumentation

                    Festanstellung in Zürich, bis zu drei Tage pro Woche im Homeoffice.
                    Kontakt: jobs@schaden.example.com"""),
            new FilterCase(
                    "German at B2 or above is required",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Example Clinic Software AG",
                    "Senior Backend Engineer",
                    """
                    We write planning software for clinics. The stack is Java, Spring Boot and PostgreSQL.

                    German at B2 or above is required, because you talk to the clinics yourself. English is the \
                    language of the code and the documentation.

                    The position is permanent, in Zurich, with flexible days at home.
                    Contact: jobs@clinic.example.com"""),
            new FilterCase(
                    "fliessend Deutsch",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Beispiel Baudaten GmbH",
                    "Senior Software Engineer Java",
                    """
                    Unsere Software hilft Planern, Kosten von Bauprojekten zu berechnen.

                    Anforderungen: Studium der Informatik oder vergleichbare Ausbildung, fundierte Erfahrung mit Java \
                    und Microservices, fliessende Deutschkenntnisse (zwingend), gutes Englisch.

                    Wir bieten eine unbefristete Stelle in Zürich, 80-100%.
                    Kontakt: team@baudaten.example.com"""),
            new FilterCase(
                    "fluent German and English are a must",
                    MUST_PASS,
                    LANGUAGE,
                    ZURICH,
                    "Example Energy Trading Tools AG",
                    "Lead Backend Engineer",
                    """
                    You lead a team of four engineers and stay hands-on in Java and Kafka.

                    Fluent German and English are a must: the team works in English, the traders who use the software \
                    speak German.

                    Permanent contract, Zurich, hybrid.
                    Contact: careers@energy.example.com"""));

    private static final List<FilterCase> PERMANENT = List.of(
            new FilterCase(
                    "Fest", MUST_PASS, EMPLOYMENT, ZURICH, "Beispiel Kassen AG", "Senior Backend Entwickler:in", """
                    Kassensysteme für den Detailhandel, entwickelt in Java und Kotlin.

                    Eckdaten:
                    Vertragsart: Fest
                    Pensum: 100%
                    Arbeitsort: Zürich, Homeoffice möglich
                    Sprachen: Deutsch und Englisch

                    Du entwickelst Schnittstellen zu Zahlungsanbietern und betreust sie im Betrieb.
                    Kontakt: jobs@kassen.example.com"""),
            new FilterCase(
                    "Festanstellung",
                    MUST_PASS,
                    EMPLOYMENT,
                    ZURICH,
                    "Beispiel Lagerlogik AG",
                    "Senior Java Engineer",
                    """
                    Wir steuern Lager mit eigener Software und suchen eine erfahrene Person für das Backend.

                    Deine Aufgaben: Du entwirfst Services in Java, begleitest Releases und berätst die Kollegen bei \
                    der Architektur. Im Team sprechen wir Deutsch und Englisch.

                    Wir bieten: Festanstellung, fünf Wochen Ferien, moderne Büros in Zürich, hybrides Arbeiten.
                    Kontakt: bewerbung@lager.example.com"""),
            new FilterCase(
                    "unbefristet",
                    MUST_PASS,
                    EMPLOYMENT,
                    ZURICH,
                    "Beispiel Mietportal AG",
                    "Senior Software Engineer Backend",
                    """
                    Unser Portal bringt Vermieter und Mieter zusammen. Das Backend läuft mit Spring Boot auf Kubernetes.

                    Die Stelle ist unbefristet, das Pensum liegt bei 80 bis 100 Prozent, Beginn nach Vereinbarung. Du \
                    arbeitest in Zürich und bis zu drei Tage pro Woche zu Hause. Englisch ist die Teamsprache.
                    Kontakt: jobs@miete.example.com"""),
            new FilterCase(
                    "permanent contract",
                    MUST_PASS,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Booking Engines AG",
                    "Senior Backend Engineer",
                    """
                    Hotels sell their rooms through our booking engine. You design and build its services in Java.

                    What we offer:
                    - A permanent contract, 100%
                    - 25 days of holiday and a budget for conferences
                    - An office in Zurich and remote days

                    We work in English.
                    Contact: jobs@booking.example.com"""));

    private static final List<FilterCase> PLAIN_BREACHES = List.of(
            new FilterCase(
                    "junior position",
                    MUST_REJECT,
                    LEVEL,
                    ZURICH,
                    "Example Garden Shop Software AG",
                    "Junior Java Developer",
                    """
                    Start your career with us: this is a junior position for someone who has just finished their \
                    studies. An experienced colleague guides you through your first services in Java and Spring.

                    Permanent employment in Zurich, English in the team.
                    Contact: jobs@garden.example.com"""),
            new FilterCase(
                    "internship",
                    MUST_REJECT,
                    LEVEL,
                    ZURICH,
                    "Example Weather Data AG",
                    "Software Engineering Intern",
                    """
                    We offer an internship in our backend team in Zurich. As an intern you help to build services in \
                    Java that process weather data, and you present your work at the end.

                    You study computer science and speak English.
                    Contact: students@weather.example.com"""),
            new FilterCase(
                    "français C1",
                    MUST_REJECT,
                    LANGUAGE,
                    ZURICH,
                    "Exemple Billetterie SA",
                    "Senior Java Developer",
                    """
                    Nous développons une plateforme de billetterie en Java et Spring Boot depuis notre bureau de Zurich.

                    Votre profil :
                    - Expérience confirmée du développement backend
                    - Français niveau C1 exigé, à l'oral comme à l'écrit
                    - Bon niveau d'anglais

                    Contrat à durée indéterminée, télétravail possible.
                    Contact : emploi@billetterie.example.com"""),
            new FilterCase(
                    "Italian C1",
                    MUST_REJECT,
                    LANGUAGE,
                    ZURICH,
                    "Example Rail Freight Systems AG",
                    "Senior Backend Engineer",
                    """
                    Our dispatching system for rail freight is written in Java. You work with customers in the south \
                    every day.

                    Requirements:
                    - Strong experience with Java, Spring and messaging
                    - Italian at level C1 is required, spoken and written
                    - Good English

                    Permanent position in Zurich, hybrid.
                    Contact: jobs@freight.example.com"""),
            new FilterCase(
                    "befristet auf 12 Monate",
                    MUST_REJECT,
                    EMPLOYMENT,
                    ZURICH,
                    "Beispiel Steuerdaten AG",
                    "Senior Java Entwickler:in",
                    """
                    Für die Ablösung unserer Steuersoftware suchen wir eine erfahrene Person im Backend.

                    Die Anstellung ist befristet auf 12 Monate. Du arbeitest in Zürich mit Java, Spring Boot und \
                    Oracle. Deutsch und Englisch sind unsere Arbeitssprachen.
                    Kontakt: jobs@steuer.example.com"""),
            new FilterCase(
                    "freelance",
                    MUST_REJECT,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Media Archive AG",
                    "Senior Java Engineer",
                    """
                    We are looking for a freelance engineer to extend our media archive. You work on a freelance basis, \
                    invoice by the hour and bring your own equipment.

                    Stack: Java, Spring Boot, S3. Workshops take place in Zurich. We speak English.
                    Contact: projects@archive.example.com"""),
            new FilterCase(
                    "6-month contract",
                    MUST_REJECT,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Loyalty Cards AG",
                    "Senior Backend Engineer",
                    """
                    We move our loyalty platform to a new data center and need help with the services in Java.

                    This is a 6-month contract with a fixed end date. You work with the platform team in Zurich, two \
                    days a week on site. English is enough.
                    Contact: jobs@loyalty.example.com"""),
            new FilterCase(
                    "office in Vienna",
                    MUST_REJECT,
                    "country",
                    VIENNA,
                    "Beispiel Kartendienst GmbH",
                    "Senior Java Engineer",
                    """
                    We are a company from Vienna and make maps for cyclists. You build the routing service in Java.

                    Your place of work is our office in Vienna, Austria, three days a week. The position is permanent \
                    and the team speaks English.
                    Contact: jobs@karten.example.com"""));

    private static final List<FilterCase> UNCLEAR = List.of(
            new FilterCase(
                    "French is a plus",
                    BORDERLINE,
                    LANGUAGE,
                    ZURICH,
                    "Example Language Apps AG",
                    "Senior Backend Engineer",
                    """
                    Our apps teach languages, and the backend that serves them is written in Kotlin.

                    You bring deep experience with the JVM and with event-driven systems. We work in English. French \
                    is a plus, since some of our authors speak it.

                    Permanent position in Zurich, hybrid.
                    Contact: jobs@apps.example.com"""),
            new FilterCase(
                    "contract without a term",
                    BORDERLINE,
                    EMPLOYMENT,
                    ZURICH,
                    "Example Ticket Desk AG",
                    "Senior Java Engineer",
                    """
                    We make software for support teams, with Java and Elasticsearch in the backend.

                    What you get: a contract under Swiss law, six weeks of holiday, a yearly ticket for public \
                    transport and an office next to the lake in Zurich. Working from home is fine.

                    English is our language of work.
                    Contact: jobs@desk.example.com"""),
            new FilterCase(
                    "junior to senior welcome",
                    BORDERLINE,
                    LEVEL,
                    ZURICH,
                    "Example Sensor Cloud Software AG",
                    "Java Engineer",
                    """
                    Our cloud software shows building managers how much energy they use.

                    We hire several engineers for the backend in Java, and applications from junior to senior are \
                    welcome: the team, the salary and the tasks follow your experience.

                    Permanent employment in Zurich, English in the team.
                    Contact: jobs@sensor.example.com"""),
            new FilterCase(
                    "80-100%, no word on the term",
                    BORDERLINE, EMPLOYMENT, ZURICH, "Beispiel Rezeptdienst AG", "Senior Backend Entwickler:in", """
                    Wir digitalisieren Rezepte für Apotheken. Du baust mit uns die Services in Java und Spring Boot.

                    Pensum 80-100%, Arbeitsort Zürich, Start per sofort oder nach Vereinbarung. Homeoffice ist an zwei \
                    Tagen pro Woche möglich. Wir sprechen Deutsch und Englisch.
                    Kontakt: jobs@rezept.example.com"""));

    private FilterCases() {}

    static List<FilterCase> all() {
        return List.of(YEARS_OF_EXPERIENCE, GERMAN_REQUIRED, PERMANENT, PLAIN_BREACHES, UNCLEAR).stream()
                .flatMap(List::stream)
                .toList();
    }
}
