package com.colegioconnect.listings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ListingLifecycleRulesTest {
    private static final Map<ListingStatus, Map<ListingTransition, ListingStatus>> FIGURE_4 = Map.of(
            ListingStatus.DRAFT, Map.of(
                    ListingTransition.SUBMIT_FOR_REVIEW, ListingStatus.IN_REVIEW,
                    ListingTransition.PUBLISH_TRUSTED, ListingStatus.PUBLISHED),
            ListingStatus.IN_REVIEW, Map.of(
                    ListingTransition.APPROVE, ListingStatus.PUBLISHED,
                    ListingTransition.REJECT, ListingStatus.REJECTED),
            ListingStatus.REJECTED, Map.of(
                    ListingTransition.REOPEN_DRAFT, ListingStatus.DRAFT),
            ListingStatus.PUBLISHED, Map.of(
                    ListingTransition.CLOSE, ListingStatus.CLOSED,
                    ListingTransition.HIDE, ListingStatus.HIDDEN),
            ListingStatus.CLOSED, Map.of(
                    ListingTransition.RENEW, ListingStatus.PUBLISHED),
            ListingStatus.HIDDEN, Map.of(
                    ListingTransition.CLEAR, ListingStatus.PUBLISHED,
                    ListingTransition.REMOVE, ListingStatus.REMOVED),
            ListingStatus.REMOVED, Map.of());

    static Stream<Arguments> allStateAndActionPairs() {
        return Arrays.stream(ListingStatus.values()).flatMap(current ->
                Arrays.stream(ListingTransition.values()).map(action -> Arguments.of(current, action)));
    }

    @ParameterizedTest(name = "{0} with {1}")
    @MethodSource("allStateAndActionPairs")
    void appliesFigure4OrRejectsWithConflict(ListingStatus current, ListingTransition action) {
        ListingStatus expected = FIGURE_4.get(current).get(action);
        if (expected == null) {
            ResponseStatusException failure = assertThrows(ResponseStatusException.class, () -> action.apply(current));
            assertEquals(HttpStatus.CONFLICT, failure.getStatusCode());
        } else {
            assertEquals(expected, action.apply(current));
        }
    }
}
