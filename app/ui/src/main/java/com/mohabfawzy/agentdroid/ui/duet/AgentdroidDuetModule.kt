package com.mohabfawzy.agentdroid.ui.duet

import com.mohabfawzy.agentdroid.core.NotificationTap
import com.mohabfawzy.agentdroid.duet.DuetActions
import com.mohabfawzy.agentdroid.duet.DuetStore
import com.mohabfawzy.agentdroid.home.seams.DuetSource
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

/** Duet's bindings. The store is also the notification tap the listener forwards to. */
val agentdroidDuetModule = module {
    single { DuetStore() } bind NotificationTap::class
    single { DuetActions(androidContext(), get()) }
    single { DuetSheetController() }
    single<DuetSource> { NotificationDuetSource(androidContext(), get(), get()) }
}
