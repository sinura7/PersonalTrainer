package com.sinura.personaltrainer.ui.home

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class MicroRoutineCardsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun eveningCardShowsAllFiveStillsIncludingCopenhagen() {
        compose.setContent {
            PersonalTrainerTheme {
                MicroRoutineCards(
                    ui = MicroRoutineHomeUi(
                        morning = slot(MicroRoutineSlot.MORNING, Phase1Copy.MORNING_TITLE, MicroRoutineCatalog.MORNING),
                        evening = slot(MicroRoutineSlot.EVENING, Phase1Copy.EVENING_TITLE, MicroRoutineCatalog.EVENING),
                        streakDays = 0,
                        streakLabel = Phase1Copy.STREAK_NONE,
                    ),
                    onOpenSlot = {},
                )
            }
        }
        compose.onNodeWithTag(MicroRoutineTags.EVENING).assertIsDisplayed()
        compose.onNodeWithText("Copenhagen plank").assertIsDisplayed()
        compose.onAllNodesWithText("0 of 5").fetchSemanticsNodes().let { nodes ->
            org.junit.Assert.assertTrue(nodes.isNotEmpty())
        }
        compose.onNodeWithText(Phase1Copy.EVENING_TITLE).assertIsDisplayed()
    }

    private fun slot(
        slot: MicroRoutineSlot,
        title: String,
        items: List<com.sinura.personaltrainer.domain.MicroRoutineItem>,
    ) = MicroRoutineSlotUi(
        slot = slot,
        title = title,
        items = items,
        completedIds = emptySet(),
        status = MicroRoutineStatus.PENDING,
    )
}
