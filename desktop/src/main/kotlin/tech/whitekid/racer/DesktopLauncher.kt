package tech.whitekid.racer

import com.badlogic.gdx.Files
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration

fun main() {
    val cfg = Lwjgl3ApplicationConfiguration()
    cfg.setTitle("Whitekid Racer")
    cfg.setWindowIcon(Files.FileType.Classpath, "icon128.png")
    cfg.setWindowedMode(1280, 720)
    cfg.useVsync(true)
    cfg.setForegroundFPS(60)
    cfg.setBackBufferConfig(8, 8, 8, 8, 24, 0, 4)
    Lwjgl3Application(WhitekidRacer(), cfg)
}
