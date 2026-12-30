package ke.ac.strathmore.pathfinder.ui.journey

import ke.ac.strathmore.pathfinder.data.SavedFamilyEntity

/** Where Journey leads. The fragment navigates; the screen only reports. */
internal class JourneyActions(
    val openFamily: (String) -> Unit = {},
    val compareFamily: (String) -> Unit = {},
    val removeFamily: (SavedFamilyEntity) -> Unit = {},
    val openRun: (String) -> Unit = {},
    val updateSkills: () -> Unit = {},
    val buildProfile: () -> Unit = {}
)
