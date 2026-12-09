package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.adapter.out.mongo.VacancyDocument.AttrsDocument;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import org.junit.jupiter.api.Test;

class VacancyDocumentTest {

    @Test
    void attrsToDomain_salaryWithoutCurrency_readsItInFrancs() {
        AttrsDocument stored = new AttrsDocument(100000, 120000, null, "German", null, null);

        assertThat(stored.toDomain()).isEqualTo(new Attrs(100000, 120000, "CHF", "German", null, null));
    }

    @Test
    void attrsToDomain_salaryWithCurrency_keepsTheCurrency() {
        AttrsDocument stored = new AttrsDocument(null, 30000, "EUR", null, null, null);

        assertThat(stored.toDomain()).isEqualTo(new Attrs(null, 30000, "EUR", null, null, null));
    }

    @Test
    void attrsToDomain_noSalary_hasNoCurrency() {
        AttrsDocument stored = new AttrsDocument(null, null, null, "German", null, null);

        assertThat(stored.toDomain().currency()).isNull();
    }

    @Test
    void attrsToDomain_currencyWithoutSalary_isABrokenDocument() {
        AttrsDocument stored = new AttrsDocument(null, null, "EUR", null, null, null);

        assertThatThrownBy(stored::toDomain)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Stored attrs have a currency EUR without a salary");
    }

    @Test
    void attrsFrom_attrsWithCurrency_storesIt() {
        Attrs attrs = new Attrs(24000, 30000, "EUR", null, null, null);

        assertThat(AttrsDocument.from(attrs).toDomain()).isEqualTo(attrs);
    }
}
