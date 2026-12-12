package com.naaledu.app

import android.app.Application
import com.naaledu.app.data.FirestoreConfig
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class NaaleduApp : Application() {

    @Inject
    lateinit var firestoreConfig: FirestoreConfig

    override fun onCreate() {
        super.onCreate()
        firestoreConfig.initializeFirebase()
    }
}
