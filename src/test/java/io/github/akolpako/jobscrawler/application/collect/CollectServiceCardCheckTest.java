package io.github.akolpako.jobscrawler.application.collect;

import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.cardDownload;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.cardLater;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.cardReject;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.cardsAnswered;
import static io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel.malformedCards;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.SourceRequestsAssert;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CardReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CollectServiceCardCheckTest extends CollectHarness {

    private static final String HAIKU = ModelTableFixture.HAIKU;
    private static final String UNPRICED = "claude-haiku-5-9";
    private static final OfferedModel HAIKU_OFFERED =
            OfferedModelFixture.of(HAIKU, "Claude Haiku 5.5", "haiku").build();
    private static final CriteriaVersion FIRST_CRITERIA =
            CriteriaFixture.create().firstVersion(NOW);
    private static final TokenUsage SIX_CENTS_OF_INPUT = new TokenUsage(600_000, 0, 0, 0, 0);
    private static final String USAGE_COST = "0.0002";

    @BeforeEach
    void switchTheCardCheckOn() {
        sourceConfigs.replace(
                SourceConfigFixture.create().withId("jobsch").withCardCheck().build());
        criteria.insert(FIRST_CRITERIA);
        catalog.offers(List.of(HAIKU_OFFERED));
    }

    private Vacancy waiting(String role, int dayOfNovember) {
        return waiting(VacancyFixture.create()
                .discovered()
                .withRole(role)
                .withPostedAt(LocalDate.of(2026, 11, dayOfNovember)));
    }

    private Vacancy waiting(VacancyFixture fixture) {
        Vacancy stored = StoredVacancies.store(vacancies, fixture);
        jobsch.withText(stored.id(), "Java and Spring.");
        return stored;
    }

    private void decidedToGetNoPlace(String spelling) {
        places.insertAlias(
                PlaceAliasFixture.create().unsaved().withRaw(spelling).noPlace().build());
    }

    private Vacancy waitingInATown(String spelling) {
        Place town = places.insert(PlaceFixture.country().unsaved().build());
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw(spelling)
                .resolved(town.id())
                .build());
        return waiting(VacancyFixture.create()
                .discovered()
                .withCity(spelling)
                .withPlaceIds(town.id())
                .withPostedAt(LocalDate.of(2026, 10, 1)));
    }

    private void changedToGetNoPlace(String spelling) {
        String key = PlaceKey.of(spelling).orElseThrow();
        places.updateAlias(places.getAlias(key).marked(new AliasState.NoPlace(), Actor.USER, NOW));
        vacancies.clearPlaces(List.of(key));
    }

    private List<Vacancy> waitingCards(int count) {
        return IntStream.range(0, count)
                .mapToObj(n -> waiting("Senior Engineer " + n, 1 + n % 28))
                .toList();
    }

    private RunsAssert collect() {
        return RunsAssert.assertThat(runsOf(service().start(CollectCommand.ALL)));
    }

    private CardReply slowDownloading(CardCall call) {
        clock.advance(Duration.ofSeconds(61));
        return FakeEvaluationModel.downloadingAll(call);
    }

    private CardReply silentToTheEnd(CardCall call) {
        clock.advance(call.timeout());
        throw new ProviderException(ProviderFailure.UNAVAILABLE, "Anthropic gave no answer");
    }

    private void chooseTheUnpricedModel() {
        catalog.offers(List.of(
                OfferedModelFixture.of(UNPRICED, "Claude Haiku 5.9", "haiku").build()));
        modelSettings.save(AiSettingsFixture.create()
                .withModel(AiTask.CARD_CHECK, UNPRICED, null)
                .build());
    }

    @Nested
    class WithKey {

        @BeforeEach
        void saveTheKey() {
            keys.save(ModelKeyFixture.create().build());
        }

        @Test
        void start_cardFailsAHardRule_filtersItWithoutItsText() {
            Vacancy junior = waiting("Junior Java Engineer", 13);
            Vacancy senior = waiting("Senior Java Engineer", 12);
            model.thenScreens(
                    call -> cardsAnswered(List.of(cardReject(junior, "level", "Junior"), cardDownload(senior))));

            service().start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(junior)).isFilteredByCard(new RuleBreach("level", "Junior"));
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(senior.id());
        }

        @Test
        void start_cardWithARecognisedCity_asksTheModelWithItsPlaces() {
            Place country = places.insert(PlaceFixture.country().unsaved().build());
            Vacancy card = waiting(VacancyFixture.create().discovered().withPlaceIds(country.id()));

            service().start(CollectCommand.ALL);

            assertThat(model.cardCalls())
                    .singleElement()
                    .extracting(call -> call.placesOf(card))
                    .isEqualTo(new CityPlaces.Located(List.of(new CityPlaces.PlacePath(country, List.of()))));
        }

        @Test
        void start_cardPutOff_fetchesItAfterTheOthers() {
            Vacancy fresh = waiting("Senior Java Engineer", 13);
            Vacancy older = waiting("Staff Java Engineer", 10);
            model.thenScreens(call -> cardsAnswered(List.of(cardLater(fresh), cardDownload(older))));

            service().start(CollectCommand.ALL);

            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(older.id(), fresh.id());
        }

        @Test
        void start_rejectQuotingWhatTheCardLacks_putsItOff() {
            Vacancy card = waiting("Senior Java Engineer", 13);
            model.thenScreens(call -> cardsAnswered(List.of(cardReject(card, "level", "Mid-level"))));

            collect().singleElement().hasCardCounters(new CardCheckCounters(1, 0, 1, 0));
            VacancyAssert.assertThat(vacancies.get(card)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void start_rejectQuotingACityThatGetsNoPlace_putsItOff() {
            decidedToGetNoPlace("Opportunity");
            Vacancy card = waiting(VacancyFixture.create().discovered().withCity("Opportunity"));
            model.thenScreens(call -> cardsAnswered(List.of(cardReject(card, "level", "Opportunity"))));

            collect().singleElement().hasCardCounters(new CardCheckCounters(1, 0, 1, 0));
            VacancyAssert.assertThat(vacancies.get(card)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void start_userDecidesDuringTheCallThatTheCityGetsNoPlace_putsItOff() {
            Vacancy card = waiting(VacancyFixture.create().discovered().withCity("Opportunity"));
            model.thenScreens(call -> {
                decidedToGetNoPlace("Opportunity");
                return cardsAnswered(List.of(cardReject(card, "level", "Opportunity")));
            });

            service().start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(card)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void start_userTakesThePlaceFromTheCityDuringTheCall_putsItOff() {
            Vacancy card = waitingInATown("Nice");
            model.thenScreens(call -> {
                changedToGetNoPlace("Nice");
                return cardsAnswered(List.of(cardReject(card, "level", "Nice")));
            });

            service().start(CollectCommand.ALL);

            VacancyAssert.assertThat(vacancies.get(card)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void start_userTakesThePlaceFromTheCityDuringAnEarlierBatch_asksWithoutThePlace() {
            waitingCards(40);
            Vacancy card = waitingInATown("Nice");
            model.thenScreens(call -> {
                changedToGetNoPlace("Nice");
                return FakeEvaluationModel.downloadingAll(call);
            });

            service().start(CollectCommand.ALL);

            assertThat(model.cardCalls())
                    .hasSize(2)
                    .last()
                    .extracting(call -> call.placesOf(card))
                    .isEqualTo(new CityPlaces.NoPlace("nice"));
        }

        @Test
        void start_judgedCards_recordsTheCheckInTheRun() {
            Vacancy junior = waiting("Junior Java Engineer", 13);
            Vacancy fresh = waiting("Senior Java Engineer", 12);
            Vacancy older = waiting("Staff Java Engineer", 11);
            waiting("Lead Java Engineer", 10);
            model.thenScreens(call -> cardsAnswered(
                    List.of(cardReject(junior, "level", "Junior"), cardLater(fresh), cardDownload(older))));

            collect()
                    .singleElement()
                    .hasCardModel(HAIKU)
                    .hasCardCounters(new CardCheckCounters(3, 1, 1, 1))
                    .hasCardUsage(HAIKU, FakeEvaluationModel.USAGE, USAGE_COST)
                    .hasCardCheckEnded(CardCheckOutcome.DONE)
                    .hasErrors();
        }

        @Test
        void start_providerFails_fetchesTheTextsAsWithoutTheCheck() {
            Vacancy fresh = waiting("Senior Java Engineer", 13);
            Vacancy older = waiting("Staff Java Engineer", 10);
            model.thenScreeningFails(ProviderFailure.RATE_LIMITED);

            collect()
                    .singleElement()
                    .hasCardCounters(new CardCheckCounters(0, 0, 0, 2))
                    .hasCardCheckEnded(CardCheckOutcome.PROVIDER_ERROR)
                    .hasErrors("jobsch card check: Anthropic answered with RATE_LIMITED");
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(fresh.id(), older.id());
        }

        @Test
        void start_malformedReply_asksOnceMoreWithTheProblem() {
            waiting("Senior Java Engineer", 13);
            model.thenScreens(call -> malformedCards("no tool call"));

            collect()
                    .singleElement()
                    .hasCardCounters(new CardCheckCounters(1, 0, 0, 0))
                    .hasCardCheckEnded(CardCheckOutcome.DONE);
            assertThat(model.cardCalls())
                    .last()
                    .extracting(CardCall::corrections)
                    .asInstanceOf(InstanceOfAssertFactories.LIST)
                    .singleElement()
                    .hasFieldOrPropertyWithValue("problem", "no tool call");
        }

        @Test
        void start_malformedTwice_endsTheCheckAndFetchesTheTexts() {
            Vacancy card = waiting("Senior Java Engineer", 13);
            model.thenScreens(call -> malformedCards("no tool call"))
                    .thenScreens(call -> malformedCards("no tool call"));

            collect()
                    .singleElement()
                    .hasCardCounters(new CardCheckCounters(0, 0, 0, 1))
                    .hasCardCheckEnded(CardCheckOutcome.MALFORMED_REPLY)
                    .hasErrors(
                            "jobsch card check: the answer of the model was not in the shape asked for: no tool call");
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(card.id());
        }

        @Test
        void start_cardLeftUnanswered_countsItAndFetchesItsText() {
            Vacancy fresh = waiting("Senior Java Engineer", 13);
            Vacancy older = waiting("Staff Java Engineer", 10);
            model.thenScreens(call -> cardsAnswered(List.of(cardDownload(older))));

            collect().singleElement().hasCardCounters(new CardCheckCounters(1, 0, 0, 1));
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(fresh.id(), older.id());
        }

        @Test
        void start_moreCardsThanTheLimit_sendsTwoHundred() {
            waitingCards(201);

            collect()
                    .singleElement()
                    .hasCardCounters(new CardCheckCounters(200, 0, 0, 0))
                    .hasCardCheckEnded(CardCheckOutcome.LIMIT_CARDS);
            assertThat(model.screenedCards())
                    .hasSize(5)
                    .allSatisfy(batch -> assertThat(batch).hasSize(40));
        }

        @Test
        void start_costPastTheLimit_stopsBeforeTheNextBatch() {
            waitingCards(41);
            model.thenScreens(
                    call -> cardsAnswered(List.of(cardDownload(call.cards().getFirst())), SIX_CENTS_OF_INPUT));

            collect().singleElement().hasCardCheckEnded(CardCheckOutcome.LIMIT_COST);
            assertThat(model.screenedCards()).hasSize(1);
        }

        @Test
        void start_timePastTheLimit_stopsBeforeTheNextBatch() {
            waitingCards(41);
            model.thenScreens(CollectServiceCardCheckTest.this::slowDownloading);

            collect().singleElement().hasCardCheckEnded(CardCheckOutcome.LIMIT_TIME);
            assertThat(model.screenedCards()).hasSize(1);
        }

        @Test
        void start_everyBatch_getsWhatIsLeftOfTheMinute() {
            waitingCards(41);
            model.thenScreens(call -> {
                clock.advance(Duration.ofSeconds(45));
                return FakeEvaluationModel.downloadingAll(call);
            });

            service().start(CollectCommand.ALL);

            assertThat(model.cardCalls())
                    .extracting(CardCall::timeout)
                    .containsExactly(Duration.ofSeconds(60), Duration.ofSeconds(15));
        }

        @Test
        void start_callTakesTheRestOfTheMinute_endsByTime() {
            Vacancy card = waiting("Senior Java Engineer", 13);
            model.thenScreens(CollectServiceCardCheckTest.this::silentToTheEnd);

            collect()
                    .singleElement()
                    .hasCardCounters(new CardCheckCounters(0, 0, 0, 1))
                    .hasCardCheckEnded(CardCheckOutcome.LIMIT_TIME)
                    .hasErrors();
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(card.id());
        }

        @Test
        void start_malformedReplyAtTheEndOfTheMinute_asksNoMore() {
            waiting("Senior Java Engineer", 13);
            model.thenScreens(call -> {
                clock.advance(Duration.ofSeconds(60));
                return malformedCards("no tool call");
            });

            collect().singleElement().hasCardCheckEnded(CardCheckOutcome.MALFORMED_REPLY);
            assertThat(model.cardCalls()).hasSize(1);
        }

        @Test
        void start_modelWithoutPrice_screensTheCardsUpToTheLimit() {
            chooseTheUnpricedModel();
            waitingCards(201);

            collect()
                    .singleElement()
                    .hasCardModel(UNPRICED)
                    .hasCardCounters(new CardCheckCounters(200, 0, 0, 0))
                    .hasCardCheckEnded(CardCheckOutcome.LIMIT_CARDS)
                    .hasErrors();
        }

        @Test
        void start_modelWithoutPricePastTheTime_stopsBeforeTheNextBatch() {
            chooseTheUnpricedModel();
            waitingCards(41);
            model.thenScreens(CollectServiceCardCheckTest.this::slowDownloading);

            collect().singleElement().hasCardCheckEnded(CardCheckOutcome.LIMIT_TIME);
            assertThat(model.screenedCards()).hasSize(1);
        }

        @Test
        void start_checkSwitchedOff_callsNoModel() {
            sourceConfigs.replace(SourceConfigFixture.create().withId("jobsch").build());
            Vacancy card = waiting("Senior Java Engineer", 13);

            collect().singleElement().hasNoCardCheck();
            assertThat(model.cardCalls()).isEmpty();
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(card.id());
        }

        @Test
        void start_dryRun_callsNoModel() {
            waiting("Senior Java Engineer", 13);

            RunsAssert.assertThat(runsOf(service().start(DRY_RUN)))
                    .singleElement()
                    .hasNoCardCheck();
            assertThat(model.cardCalls()).isEmpty();
        }

        @Test
        void start_returnedByUser_fetchesTheTextWithoutSendingTheCard() {
            Vacancy returned = waiting(VacancyFixture.create()
                    .discovered()
                    .withRole("Junior Java Engineer")
                    .withCardMark(new CardMark.UserReturned(NOW)));
            Vacancy other = waiting("Senior Java Engineer", 1);

            service().start(CollectCommand.ALL);

            assertThat(model.screenedCards()).containsExactly(List.of(other.id()));
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(returned.id(), other.id());
        }

        @Test
        void start_sameCriteriaOnTwoCollects_judgesTheCardOnce() {
            sourceConfigs.replace(SourceConfigFixture.create()
                    .withId("jobsch")
                    .withCardCheck()
                    .withTextsPerRun(1)
                    .build());
            waiting("Senior Java Engineer", 13);
            waiting("Staff Java Engineer", 10);
            service().start(CollectCommand.ALL);

            serviceAt(LATER).start(CollectCommand.ALL);

            assertThat(model.screenedCards()).hasSize(1);
        }

        @Test
        void start_hardRulesChanged_judgesTheCardAgain() {
            Vacancy card = waiting(judgedUnderFirstCriteria());
            criteria.insert(FIRST_CRITERIA.next(
                    CriteriaFixture.create().withNotes("No agencies").build(), NOW));

            service().start(CollectCommand.ALL);

            assertThat(model.screenedCards()).containsExactly(List.of(card.id()));
        }

        @Test
        void start_onlyPlusesChanged_keepsTheMark() {
            waiting(judgedUnderFirstCriteria());
            criteria.insert(FIRST_CRITERIA.next(
                    CriteriaFixture.create().withPlusWeight(1, 3).build(), NOW));

            service().start(CollectCommand.ALL);

            assertThat(model.cardCalls()).isEmpty();
        }

        private static VacancyFixture judgedUnderFirstCriteria() {
            return VacancyFixture.create()
                    .discovered()
                    .withCardMark(new CardMark.Judged(CardAdvice.DOWNLOAD, FIRST_CRITERIA.version(), NOW));
        }
    }

    @Nested
    class WithoutKey {

        @Test
        void start_noKey_endsTheCheckAndFetchesTheTexts() {
            Vacancy card = waiting("Senior Java Engineer", 13);

            collect()
                    .singleElement()
                    .hasCardCheckEnded(CardCheckOutcome.NO_KEY)
                    .hasNoCardUsage()
                    .hasErrors();
            assertThat(model.cardCalls()).isEmpty();
            SourceRequestsAssert.assertThat(jobsch).hasFetchedTexts(card.id());
        }
    }
}
