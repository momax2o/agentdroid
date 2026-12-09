package com.mohabfawzy.agentdroid.ui.ai

import com.mohabfawzy.agentdroid.home.seams.OrbController
import com.mohabfawzy.agentdroid.home.seams.SearchOrbController

/**
 * The orb Home draws. While Claude is off it is the plain search orb and [claude] is never
 * called, so nothing AI-related (key store, settings collector, controller) is built at Home
 * start. Turning Claude on makes Home ask again, and only then is [claude] built.
 */
fun selectOrb(aiEnabled: Boolean, claude: () -> OrbController): OrbController =
    if (aiEnabled) claude() else SearchOrbController
