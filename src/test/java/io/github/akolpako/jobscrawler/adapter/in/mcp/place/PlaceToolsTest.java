package io.github.akolpako.jobscrawler.adapter.in.mcp.place;

import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class PlaceToolsTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ManagePlacesUseCase places;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void merge_twoPlaces_mergesIntoTheKeptOneAndReturnsIt() {
        given(places.merge(PlaceFixture.ZUG, "place-zug-2"))
                .willReturn(PlaceFixture.city().build());

        ToolCallAssert.assertThat(mcp.call("place_merge", Map.of("id", "place-zug-2", "into", PlaceFixture.ZUG)))
                .isJson("""
                        {"id": "place-zug", "kind": "city", "name": "Zug", "parentId": "place-ch-zg"}""");
    }

    @Test
    void merge_unknownPlace_isAnErrorWithItsMessage() {
        given(places.merge(PlaceFixture.ZUG, "place-unknown")).willThrow(new UnknownPlaceException("place-unknown"));

        ToolCallAssert.assertThat(mcp.call("place_merge", Map.of("id", "place-unknown", "into", PlaceFixture.ZUG)))
                .isError("Unbekannter Ort „place-unknown“");
    }

    @Test
    void merge_placesOfDifferentKinds_isAnErrorWithItsMessage() {
        given(places.merge(PlaceFixture.ZUG, PlaceFixture.ZUG_REGION))
                .willThrow(new InvalidValueException(PlaceRefusal.MERGE_KINDS.with("Zug", "region", "Zug", "city")));

        ToolCallAssert.assertThat(
                        mcp.call("place_merge", Map.of("id", PlaceFixture.ZUG_REGION, "into", PlaceFixture.ZUG)))
                .isError(
                        "Zug ist von der Art „region“ und Zug von der Art „city“: nur Orte einer Art werden zusammengeführt");
    }
}
