package com.pico.theelectricfactory.vibelab

import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.theelectricfactory.vibelab.content.HomeVolume
import com.pico.theelectricfactory.vibelab.theme.VibeLabTheme

fun mainApp(scope: SpatialAppScope) =
    with(scope) { DefaultWindowContainer { VibeLabTheme { HomeVolume() } } }
