package io.github.akolpako.jobscrawler.application.port.out.company;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

public abstract class CompanyLogoStoreContract {

    private static final String COMPANY_ID = "65a1f0c2e4b0a1b2c3d4e5f6";
    private static final LogoPng LOGO = new LogoPng(new byte[] {(byte) 0x89, 'P', 'N', 'G', 1});
    private static final LogoPng OTHER_LOGO = new LogoPng(new byte[] {(byte) 0x89, 'P', 'N', 'G', 2});

    protected abstract CompanyLogoStore store();

    @Test
    void find_saved_givesIt() {
        store().save(COMPANY_ID, LOGO);

        assertThat(store().find(COMPANY_ID)).contains(LOGO);
    }

    @Test
    void find_nothingSaved_isEmpty() {
        assertThat(store().find(COMPANY_ID)).isEmpty();
    }

    @Test
    void save_twice_keepsTheLater() {
        store().save(COMPANY_ID, LOGO);

        store().save(COMPANY_ID, OTHER_LOGO);

        assertThat(store().find(COMPANY_ID)).contains(OTHER_LOGO);
    }

    @Test
    void delete_saved_removesIt() {
        store().save(COMPANY_ID, LOGO);

        store().delete(COMPANY_ID);

        assertThat(store().find(COMPANY_ID)).isEmpty();
    }

    @Test
    void delete_nothingSaved_changesNothing() {
        store().delete(COMPANY_ID);

        assertThat(store().find(COMPANY_ID)).isEmpty();
    }
}
