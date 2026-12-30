package app.wavefold.player.data.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalHomeRankingTest {
    @Test fun emptyHistoryProducesNoShelf() {
        assertEquals(emptyList<LocalHomeSelection>(), localHomeRanking(emptyList()))
    }

    @Test fun separatesRecentRepeatsFromAllTimeFavorites() {
        val actual = localHomeRanking(listOf(
            LocalHomeScore("old-favorite", 1, 50, 0),
            LocalHomeScore("new-repeat", 3, 4, 4),
            LocalHomeScore("second-repeat", 2, 3, 3),
            LocalHomeScore("last-played", 4, 1, 1),
            LocalHomeScore("short-preview", 5, 0, 0),
        ))
        assertEquals(listOf(
            LocalHomeSelection(LocalHomeKind.ON_REPEAT, listOf("new-repeat", "second-repeat")),
            LocalHomeSelection(LocalHomeKind.RECENT, listOf("short-preview", "last-played", "new-repeat", "second-repeat", "old-favorite")),
            LocalHomeSelection(LocalHomeKind.TOP, listOf("old-favorite", "new-repeat", "second-repeat", "last-played")),
        ), actual)
    }

    @Test fun editorialRecentsIgnoreUnplayedAndRankOnlyByLastPlay() {
        val scores = listOf(
            LocalHomeScore("old-favorite", 1, 50, 30),
            LocalHomeScore("recent-b", 4, 1, 1),
            LocalHomeScore("unplayed", 0, 0, 0),
            LocalHomeScore("recent-a", 4, 0, 0),
        )
        assertEquals(listOf("recent-a", "recent-b", "old-favorite"), localRecentRanking(scores))
        assertEquals(listOf("recent-a"), localRecentRanking(scores, limit = 1))
        assertEquals(emptyList<String>(), localRecentRanking(scores, limit = 0))
    }

    @Test fun capsShelvesAndUsesIdAsDeterministicTieBreak() {
        val actual = localHomeRanking(listOf(
            LocalHomeScore("z", 1, 2, 2),
            LocalHomeScore("a", 1, 2, 2),
        ), limit = 1)
        assertEquals(LocalHomeKind.entries.map { LocalHomeSelection(it, listOf("a")) }, actual)
    }
}
