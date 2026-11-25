package com.pico.theelectricfactory.vibelab.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.theelectricfactory.vibelab.content.IntroNotice
import com.pico.theelectricfactory.vibelab.content.LanguageSettings
import com.pico.theelectricfactory.vibelab.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any panel is composed: the first frame is already in the right language.
        LanguageSettings.init(this)
        IntroNotice.init(this)
        launch(::mainApp)
    }
}
