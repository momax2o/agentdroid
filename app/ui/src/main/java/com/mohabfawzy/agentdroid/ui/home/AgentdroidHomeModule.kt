package com.mohabfawzy.agentdroid.ui.home

import android.webkit.CookieManager
import com.mohabfawzy.agentdroid.data.AgentdroidPrefs
import com.mohabfawzy.agentdroid.home.R
import com.mohabfawzy.agentdroid.home.artifacts.PrefsArtifactSource
import com.mohabfawzy.agentdroid.home.seams.AgentSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSource
import com.mohabfawzy.agentdroid.home.seams.ArtifactSurface
import com.mohabfawzy.agentdroid.home.seams.NoAgentSource
import com.mohabfawzy.agentdroid.home.seams.NoPinnedChatCard
import com.mohabfawzy.agentdroid.home.seams.PinnedChatCard
import com.mohabfawzy.agentdroid.home.seams.WaitingSource
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSelection
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSession
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactSnapshots
import com.mohabfawzy.agentdroid.ui.artifacts.ArtifactWebHost
import com.mohabfawzy.agentdroid.ui.artifacts.ClaudeOrigin
import com.mohabfawzy.agentdroid.ui.artifacts.CookieArtifactSession
import com.mohabfawzy.agentdroid.ui.artifacts.SnapshotClearingArtifactSource
import com.mohabfawzy.agentdroid.ui.artifacts.WebArtifactSurface
import com.mohabfawzy.agentdroid.ui.artifacts.activeNetworkOnline
import com.mohabfawzy.agentdroid.ui.duet.DuetWaitingSource
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Home's bindings: its settings store and the seams later plans replace. */
val agentdroidHomeModule = module {
    single { AgentdroidPrefs.create(androidContext(), CoroutineScope(SupervisorJob() + Dispatchers.IO)) }

    single<AgentSource> { NoAgentSource } // Plan 5 replaces
    single<WaitingSource> {
        DuetWaitingSource(
            get(),
            get(),
            androidContext().getString(R.string.duet_source),
            androidContext().getString(R.string.duet_claude),
        )
    }
    single { PrefsArtifactSource(get(), { System.currentTimeMillis() }, { UUID.randomUUID().toString() }) }
    single { ArtifactSnapshots(ArtifactSnapshots.dirFor(androidContext())) }
    single<ArtifactSource> { SnapshotClearingArtifactSource(get<PrefsArtifactSource>(), get()) }
    single { ArtifactSelection() }
    single<ArtifactSession> {
        CookieArtifactSession { CookieManager.getInstance().getCookie(ClaudeOrigin) }
    }
    single { ArtifactWebHost(androidContext()) }
    single<ArtifactSurface> {
        WebArtifactSurface(get(), get(), get()) { activeNetworkOnline(androidContext()) }
    }
    single<PinnedChatCard> { NoPinnedChatCard } // Plan 5 replaces
}
