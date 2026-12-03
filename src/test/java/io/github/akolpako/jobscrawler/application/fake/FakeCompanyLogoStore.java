package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.LogoPng;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class FakeCompanyLogoStore implements CompanyLogoStore {

    private final Map<String, LogoPng> logos = new HashMap<>();

    @Override
    public void save(String companyId, LogoPng logo) {
        logos.put(companyId, logo);
    }

    @Override
    public Optional<LogoPng> find(String companyId) {
        return Optional.ofNullable(logos.get(companyId));
    }

    @Override
    public void delete(String companyId) {
        logos.remove(companyId);
    }
}
