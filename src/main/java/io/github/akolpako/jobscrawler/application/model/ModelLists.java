package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The models the providers give the keys of the user. A provider without a list was not asked: each of its models
 * counts as given.
 */
public record ModelLists(Map<ProviderKind, Offer> offers) {

    /** No provider was asked. */
    public static final ModelLists NOT_ASKED = new ModelLists(Map.of());

    public ModelLists {
        offers = Map.copyOf(offers);
    }

    public static ModelLists of(ProviderKind provider, List<OfferedModel> models, boolean searchesWeb) {
        return new ModelLists(Map.of(provider, new Offer(models, searchesWeb)));
    }

    boolean offers(ModelRef model) {
        Offer offer = offers.get(model.provider());
        return offer == null || offer.find(model.model()).isPresent();
    }

    /** The levels the provider names for the model; empty when it was not asked or names none. */
    List<Effort> efforts(ModelRef model) {
        Offer offer = offers.get(model.provider());
        return offer == null
                ? List.of()
                : offer.find(model.model()).map(OfferedModel::efforts).orElseGet(List::of);
    }

    /** Whether nothing says that the model cannot search the web. */
    boolean searchesWeb(ModelRef model) {
        Offer offer = offers.get(model.provider());
        return offer == null
                || offer.searchesWeb()
                        && offer.find(model.model())
                                .filter(found -> Boolean.FALSE.equals(found.webSearch()))
                                .isEmpty();
    }

    /**
     * What one provider gives the key.
     *
     * @param searchesWeb whether the provider has a web search at all
     */
    public record Offer(List<OfferedModel> models, boolean searchesWeb) {

        public Offer {
            models = List.copyOf(models);
        }

        private Optional<OfferedModel> find(String id) {
            return models.stream().filter(model -> model.id().equals(id)).findFirst();
        }
    }
}
