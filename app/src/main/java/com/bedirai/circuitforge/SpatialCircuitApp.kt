package com.bedirai.circuitforge

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch

class SpatialCircuitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::circuitMainApp)
    }
}
