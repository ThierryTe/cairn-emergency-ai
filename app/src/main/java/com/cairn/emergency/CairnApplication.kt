package com.cairn.emergency

import android.app.Application
import com.cairn.emergency.ai.AiRemoteConfig
import com.cairn.emergency.ai.installFirebaseAppCheck
import com.google.firebase.FirebaseApp

class CairnApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val firebase = FirebaseApp.initializeApp(this) ?: return
        installFirebaseAppCheck(firebase)
        AiRemoteConfig.initialize(firebase)
    }
}
