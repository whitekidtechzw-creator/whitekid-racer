package tech.whitekid.racer

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class AndroidLauncher : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = AndroidApplicationConfiguration()
        cfg.useImmersiveMode = true
        cfg.useWakelock = true
        cfg.numSamples = 2
        cfg.depth = 24
        initialize(WhitekidRacer(), cfg)
    }
}
