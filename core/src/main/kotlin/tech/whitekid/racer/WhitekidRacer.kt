package tech.whitekid.racer

import com.badlogic.gdx.Application
import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.Preferences
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.environment.PointLight
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Base64Coder
import com.badlogic.gdx.utils.ScreenUtils
import com.badlogic.gdx.utils.viewport.ExtendViewport
import java.util.Random
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class CarGfx(
    val model: Model, val outline: Model?, val glass: Model?,
    val kit: Model? = null, val shared: Boolean = false, val kind: Int = -1,
    paintId: String? = null, glassId: String? = null
) {
    val inst = ModelInstance(model)
    val oinst: ModelInstance? = if (outline != null) ModelInstance(outline) else null
    val ginst: ModelInstance? = if (glass != null) ModelInstance(glass) else null
    val kinst: ModelInstance? = if (kit != null) ModelInstance(kit) else null
    val paintMat: com.badlogic.gdx.graphics.g3d.Material? = if (paintId != null) inst.getMaterial(paintId) else null
    val glassMat: com.badlogic.gdx.graphics.g3d.Material? = if (glassId != null) inst.getMaterial(glassId) else null
    val glassBase = Color(0.03f, 0.03f, 0.04f, 1f)

    init {
        val gm = glassMat
        if (gm != null) {
            val ca = gm.get(ColorAttribute.Diffuse)
            if (ca is ColorAttribute) glassBase.set(ca.color)
        }
    }

    fun dispose() {
        if (!shared) {
            model.dispose()
            outline?.dispose()
        }
        glass?.dispose()
        kit?.dispose()
    }
}

class Racer(val name: String, val ai: Boolean, val gfx: CarGfx) {
    var x = 0f
    var z = 0f
    var yaw = 0f
    var prog = 0f
    var lap = 0
    var idx = 0
    var speed = 0f
    var offset = 0f
    var maxV = 55f
    var seed = 0f
    var finished = false
    var finishTime = 0f
    // adaptive AI behaviour
    var style = 0          // 0 balanced, 1 aggressive blocker, 2 cautious, 3 drifter
    var aggr = 0.3f
    var adapt = 0f         // -1 .. +1, how hard the AI is pushing right now
    var nitroT = 0f
    var nitroCd = 5f
    var mistakeT = 0f
    fun total(n: Int): Float = lap * n + (if (ai) prog else idx.toFloat())
}

class Mission(
    val id: Int, val title: String, val desc: String, val laps: Int,
    val ai: Int, val skill: Float, val reward: Int, val type: Int, val kind: Int = 0
)

class RaceCfg(val laps: Int, val ai: Int, val skill: Float, val mission: Mission?, val kind: Int = 0, val trial: Boolean = false)

enum class St { MENU, MISSIONS, GARAGE, SETTINGS, TRIAL, STATS, COUNTDOWN, RACING, PAUSED, RESULTS }

class WhitekidRacer : ApplicationAdapter() {

    companion object {
        val CYAN = Color(0.1f, 0.95f, 1f, 1f)
        val PINK = Color(1f, 0.3f, 0.72f, 1f)
        val YELLOW = Color(1f, 0.9f, 0.2f, 1f)
        val WHITE = Color(1f, 1f, 1f, 1f)
        val GREEN = Color(0.3f, 1f, 0.5f, 1f)
        val RED = Color(1f, 0.3f, 0.3f, 1f)
        val ORANGE = Color(1f, 0.6f, 0.2f, 1f)
        val BTN = Color(0.05f, 0.07f, 0.2f, 0.88f)
        val BTN_HI = Color(0.15f, 0.2f, 0.5f, 0.95f)
        val DIM = Color(0f, 0f, 0.05f, 1f)
    }

    // ---------- engine objects ----------
    private lateinit var cam: PerspectiveCamera
    private lateinit var mbatch: ModelBatch
    private lateinit var env: Environment
    private lateinit var sun: DirectionalLight
    private lateinit var fill: DirectionalLight
    private lateinit var sb: SpriteBatch
    private lateinit var font: BitmapFont
    private lateinit var white: Texture
    private lateinit var whiteReg: TextureRegion
    private lateinit var ui: ExtendViewport
    private lateinit var prefs: Preferences
    private lateinit var track: Track
    private var trackKind = 0
    private var world: World? = null
    private var worldInst: ModelInstance? = null
    private lateinit var flameModel: Model
    private lateinit var flameInst: ModelInstance
    private lateinit var pickupModel: Model
    private lateinit var pickupInst: ModelInstance
    private lateinit var repairModel: Model
    private lateinit var repairInst: ModelInstance
    private lateinit var shadowModel: Model
    private lateinit var shadowInst: ModelInstance
    private lateinit var puffModels: Array<Model>
    private lateinit var puffInsts: Array<ModelInstance>
    private lateinit var playerGfx: CarGfx
    private val aiGfx = ArrayList<CarGfx>()
    private val audio = SynthAudio()
    private val rnd = Random()
    private val curSky = Color(0.45f, 0.75f, 1f, 1f)

    // ---------- data ----------
    private val carColors = arrayOf(
        Color(0.95f, 0.15f, 0.2f, 1f), Color(0.1f, 0.5f, 1f, 1f), Color(1f, 0.85f, 0.1f, 1f),
        Color(0.2f, 0.95f, 0.6f, 1f), Color(1f, 0.45f, 0.8f, 1f), Color(0.5f, 0.25f, 0.95f, 1f)
    )
    private val colorPrice = intArrayOf(0, 600, 600, 800, 1000, 1200)
    private val engCost = intArrayOf(500, 1000, 1800)
    private val tankCost = intArrayOf(400, 900, 1500)
    private val aiNames = arrayOf("HARU", "SORA", "REN", "YUKI", "AOI")
    private val aiStyle = intArrayOf(1, 0, 2, 3, 1)
    private val aiColorIdx = intArrayOf(1, 2, 3, 4, 5)
    private val puffCols = arrayOf(
        floatArrayOf(0.78f, 0.68f, 0.5f), floatArrayOf(0.33f, 0.22f, 0.12f), floatArrayOf(0.92f, 0.92f, 0.95f),
        floatArrayOf(0.18f, 0.18f, 0.2f), floatArrayOf(1f, 0.75f, 0.2f), floatArrayOf(0.7f, 0.85f, 1f),
        floatArrayOf(0.75f, 0.95f, 1f), floatArrayOf(0.22f, 0.22f, 0.25f)
    )
    private val missions = arrayOf(
        Mission(0, "First Steps", "Finish a 1-lap race", 1, 3, 0.35f, 300, 0),
        Mission(1, "Podium Hunter", "Finish top 3 in a 2-lap race", 2, 4, 0.6f, 500, 1),
        Mission(2, "Speed Demon", "Reach 220 km/h (use nitro!)", 2, 3, 0.6f, 600, 2),
        Mission(3, "Nitro Addict", "Burn 12 seconds of nitro", 2, 3, 0.6f, 600, 3),
        Mission(4, "Lap Record", "Complete a lap under 50 seconds", 2, 2, 0.5f, 700, 4),
        Mission(5, "King of Sakura", "Win a 3-lap race vs 5 rivals", 3, 5, 0.95f, 1500, 5),
        Mission(6, "Mud Runner", "Mud Valley: finish top 3", 2, 4, 0.6f, 800, 1, 1),
        Mission(7, "Clean Rally", "Mud Valley: finish with 60%+ health", 2, 3, 0.55f, 900, 6, 1),
        Mission(8, "Drift King", "Score 500 drift points", 2, 3, 0.55f, 800, 7, 0),
        Mission(9, "Neon Rookie", "Neon Harbor: finish top 3", 2, 4, 0.6f, 900, 1, 2),
        Mission(10, "Harbor King", "Neon Harbor: win a 3-lap race", 3, 5, 0.9f, 1800, 5, 2),
        Mission(11, "Glass Jaw", "Finish a race with shattered windows", 2, 3, 0.55f, 1000, 8, 0)
    )
    private val todNames = arrayOf("DAY", "SUNSET", "NIGHT")
    private val skyC = arrayOf(Color(0.74f, 0.87f, 1f, 1f), Color(1f, 0.68f, 0.52f, 1f), Color(0.1f, 0.12f, 0.28f, 1f))
    private val skyTop = arrayOf(Color(0.16f, 0.4f, 0.82f, 1f), Color(0.2f, 0.22f, 0.5f, 1f), Color(0.01f, 0.02f, 0.09f, 1f))
    private val ambC = arrayOf(floatArrayOf(0.44f, 0.48f, 0.58f), floatArrayOf(0.55f, 0.42f, 0.45f), floatArrayOf(0.22f, 0.25f, 0.42f))
    private val sunC = arrayOf(floatArrayOf(1f, 0.95f, 0.8f), floatArrayOf(1f, 0.6f, 0.4f), floatArrayOf(0.25f, 0.3f, 0.55f))
    private val sunD = arrayOf(floatArrayOf(-0.5f, -1f, -0.3f), floatArrayOf(-1f, -0.35f, -0.4f), floatArrayOf(0.3f, -1f, 0.4f))
    private val surfNames = arrayOf("ASPHALT", "GRASS", "MUD WATER", "DIRT ROAD")

    // ---------- saved ----------
    private var coins = 0
    private var colorIdx = 0
    private var owned = 1
    private var engLvl = 0
    private var tankLvl = 0
    private var vol = 0.8f
    private var musicOn = true
    private var tod = 0
    private var rain = false
    private var quality = 1
    private val bestLaps = FloatArray(3)
    private val done = BooleanArray(12)

    // ---------- state ----------
    private var st = St.MENU
    private var time = 0f
    private var tap = false
    private val tp = Vector2()
    private val mp = Vector2()
    private val tv = Vector2()
    private val tmpV = Vector3()
    private val tmpF = FloatArray(3)
    private var touchUi = false
    private var toastText = ""
    private var toastT = 0f
    private var flash = 0f

    // player
    private lateinit var player: Racer
    private val racers = ArrayList<Racer>()
    private var px = 0f
    private var pz = 0f
    private var yaw = 0f
    private var vx = 0f
    private var vz = 0f
    private var steer = 0f
    private var gauge = 50f
    private var boosting = false
    private var fsNow = 0f
    private var roll = 0f
    private var latDist = 0f
    private var pIdx = 0
    private var pLap = 0
    private var maxLap = 0
    private var gas = 0f
    private var brake = 0f
    private var steerT = 0f
    private var nitroIn = false
    private var hand = 0f
    private var camYaw = 0f
    private var fov = 60f
    private var shake = 0f
    private var camMode = 0
    // off-road + damage + drift
    private var surface = 0
    private var prevSurface = 0
    private var rough = 0f
    private var damage = 0f
    private var pullDir = 1f
    private var dirtLvl = 0f
    private var tintDmg = -1f
    private var tintDirt = -1f
    private var hitCd = 0f
    private var driftNow = false
    private var driftTime = 0f
    private var driftPts = 0f
    private var driftSayCd = 0f
    private var surfSayCd = 0f
    private var emitAcc = 0f
    private var smokeAcc = 0f
    private var dmgBand = 0
    private val parts = ArrayList<FloatArray>()

    // v2.0: gearbox, tyres, breaking glass, skid marks, FPS tools, extra cars
    private var gear = 1
    private var rpmN = 0.2f
    private var shiftT = 0f
    private val gearTop = floatArrayOf(16f, 29f, 42f, 54f, 66f, 100f)
    private var tyre = 0f
    private var tyreWarned = false
    private var pitchBody = 0f
    private var fsPrev = 0f
    private var braking = false
    private var glassStage = 0
    private var glassApplied = -1
    private var raceTop = 0f
    private var raceCrashes = 0
    private var neonIdx = 0
    private var showFps = true
    private var fpsCap = 1
    private var vsync = true
    private var autoQ = true
    private var useMph = false
    private var camShake = true
    private var lowFx = false
    private val fpsHist = FloatArray(90)
    private var fpsHistI = 0
    private var fpsAvg = 60f
    private var fpsMin = 60f
    private var fpsTimer = 0f
    private var fpsLowT = 0f
    private var fpsHighT = 0f
    private var frameStartNs = 0L
    private val skids = FloatArray(64 * 5)
    private var skidN = 0
    private var skidHead = 0
    private var skidAcc = 0f
    private var statShatter = 0
    private var statHarbor = 0
    private lateinit var beamModel: Model
    private lateinit var beamInst: ModelInstance
    private lateinit var brakeModel: Model
    private lateinit var brakeInst: ModelInstance
    private lateinit var skidModels: Array<Model>
    private lateinit var skidInsts: Array<ModelInstance>
    private lateinit var crackModels: Array<Model>
    private lateinit var crackInsts: Array<ModelInstance>
    private lateinit var crackModelsM: Array<Model>
    private lateinit var crackInstsM: Array<ModelInstance>
    private lateinit var logoTex: Texture
    private val neonNames = arrayOf("CYAN", "PINK", "GREEN", "VIOLET", "ORANGE", "OFF")
    private val fpsCaps = intArrayOf(30, 60, 90, 120, 0)
    private val fpsCapNames = arrayOf("30", "60", "90", "120", "MAX")
    private val glassNames = arrayOf("intact", "cracked", "breaking", "shattered")
    private val harborCfg = RaceCfg(3, 4, 0.7f, null, 2)

    // v1.2: cars, air time, championship, stats, ghost
    private var diff = 1
    private var tiltMode = 0
    private var carIdx = 0
    private var carOwned = 1
    private var padT = 0f
    private var airY = 0f
    private var airV = 0f
    private var inAir = false
    private var airTime = 0f
    private var slip = false
    private var wrongWay = false
    private var wrongCd = 0f
    private var champ = false
    private var champRound = 0
    private val champPts = IntArray(6)
    private val champGain = IntArray(6)
    private val champNames = arrayOf("YOU", "HARU", "SORA", "REN", "YUKI", "AOI")
    private val champCfgs = arrayOf(
        RaceCfg(2, 5, 0.55f, null, 0), RaceCfg(2, 5, 0.65f, null, 1),
        RaceCfg(3, 5, 0.8f, null, 0), RaceCfg(3, 5, 0.9f, null, 1)
    )
    private var statRaces = 0
    private var statWins = 0
    private var statDist = 0f
    private var statTop = 0f
    private var statDrift = 0f
    private var statCrashes = 0
    private var statTrophies = 0
    private var statAir = 0f
    private var ach = 0
    private val achNames = arrayOf(
        "First Win", "Speed Freak 250 km/h", "Drift Master 3000 pts", "Wrecker 40 crashes",
        "Marathon 50 km", "Champion", "High Flyer 20 s air", "Collector all cars",
        "Glass Breaker", "Harbor Racer"
    )
    private val ghostData = arrayOfNulls<FloatArray>(3)
    private var recBuf = FloatArray(3600)
    private var recN = 0
    private var recAcc = 0f
    private lateinit var ghostModel: Model
    private lateinit var ghostInst: ModelInstance
    private lateinit var carLight: PointLight
    private val carNames = arrayOf("SAKURA SPRINTER", "DRIFT DEMON", "MUD BEAST", "THUNDER GT", "KITSUNE RX", "ONI HYPER")
    private val carSpeed = floatArrayOf(1f, 0.97f, 0.93f, 1.1f, 1.03f, 1.16f)
    private val carAcc = floatArrayOf(1f, 1.05f, 1f, 1.1f, 1.08f, 1.16f)
    private val carGrip = floatArrayOf(1f, 0.8f, 1.1f, 0.95f, 0.86f, 0.92f)
    private val carHp = floatArrayOf(1f, 1f, 1.4f, 0.8f, 0.9f, 0.7f)
    private val carPrice = intArrayOf(0, 2000, 2500, 4000, 3200, 7000)
    private val carSx = floatArrayOf(1f, 1f, 1.1f, 0.98f, 1f, 1.02f)
    private val carSy = floatArrayOf(1f, 0.92f, 1.18f, 0.95f, 0.9f, 0.88f)
    private val carSz = floatArrayOf(1f, 1.05f, 1f, 1.1f, 1.04f, 1.12f)
    private val diffNames = arrayOf("EASY", "NORMAL", "HARD")
    private val tiltNames = arrayOf("OFF", "ON", "INVERTED")
    private val tips = arrayOf(
        "Drifting (SPACE) refills your nitro and scores points.",
        "Green pickups repair 25% damage, blue ones add nitro.",
        "Cyan boost pads give a burst of speed. Yellow ramps launch you!",
        "Mud and water slow you down. Stay on the dirt road.",
        "Drive close behind a rival to get a slipstream speed boost.",
        "Stuck? Press R (or the R button) to reset onto the track.",
        "Aggressive rivals like HARU and AOI will try to block you.",
        "Buy new cars in the Garage: each one drives differently.",
        "Crashing cracks your windows. Hard hits shatter them completely!",
        "Hard braking and drifting wear your tyres out, repair kits give fresh rubber.",
        "Neon Harbor looks best at night. Watch the tight hairpins!",
        "Press F to show or hide the FPS counter. Settings has an FPS limit."
    )

    // race
    private var menuCfg = RaceCfg(3, 3, 0.65f, null, 0)
    private var rallyCfg = RaceCfg(2, 4, 0.65f, null, 1)
    private var cfg = menuCfg
    private var raceTime = 0f
    private var lapStart = 0f
    private var bestLapRace = 0f
    private var nitroUsed = 0f
    private var cdT = 3f
    private var lastCd = 99
    private var playerFinished = false
    private var finishTimer = 0f
    private var missionDone = false
    private var lastPos = 99
    private var posCd = 0f
    private var crashCd = 0f
    private var nitroSayCd = 0f
    private var said200 = false
    private var offCd = 0f
    private var adaptCd = 0f
    private var coinsEarned = 0
    private var finishPos = 1
    private var standings: List<Racer> = ArrayList()
    private var mapMinX = 0f
    private var mapMaxX = 0f
    private var mapMinZ = 0f
    private var mapMaxZ = 0f

    // commentary (two commentators)
    private var comA = ""
    private var comAName = "RIKA"
    private var comB = ""
    private var comBName = "KENJI"
    private var comT = 0f
    private var comAge = 0f
    private var comPrio = 0
    private var comWho = false

    // =====================================================================
    override fun create() {
        prefs = Gdx.app.getPreferences("whitekid_racer")
        loadPrefs()
        touchUi = Gdx.app.type == Application.ApplicationType.Android
        Gdx.input.setCatchKey(Input.Keys.BACK, true)

        sb = SpriteBatch()
        font = BitmapFont()
        font.region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        val pm = Pixmap(2, 2, Pixmap.Format.RGBA8888)
        pm.setColor(Color.WHITE)
        pm.fill()
        white = Texture(pm)
        pm.dispose()
        whiteReg = TextureRegion(white)
        ui = ExtendViewport(1280f, 720f)
        try {
            val bytes = Base64Coder.decode(LogoData.B64)
            val lp = Pixmap(bytes, 0, bytes.size)
            logoTex = Texture(lp)
            lp.dispose()
            logoTex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        } catch (e: Throwable) {
            logoTex = white
        }

        mbatch = ModelBatch()
        cam = PerspectiveCamera(60f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())
        cam.near = 1f
        cam.far = 1600f
        env = Environment()
        sun = DirectionalLight()
        env.add(sun)
        fill = DirectionalLight()
        fill.set(0.16f, 0.19f, 0.3f, 0.5f, -0.4f, 0.6f)
        env.add(fill)
        carLight = PointLight()
        carLight.set(1f, 0.95f, 0.8f, 0f, 2f, 0f, 0f)
        env.add(carLight)

        flameModel = Gfx.flame()
        flameInst = ModelInstance(flameModel)
        pickupModel = Gfx.pickup()
        pickupInst = ModelInstance(pickupModel)
        repairModel = Gfx.repair()
        repairInst = ModelInstance(repairModel)
        shadowModel = Gfx.shadow()
        shadowInst = ModelInstance(shadowModel)
        ghostModel = Gfx.car(0.2f, 0.9f, 1f, false)
        ghostInst = ModelInstance(ghostModel)
        for (m in ghostInst.materials) m.set(BlendingAttribute(0.35f))
        puffModels = Array(8) {
            if (it >= 6) Gfx.shard(puffCols[it][0], puffCols[it][1], puffCols[it][2], it == 6)
            else Gfx.puff(puffCols[it][0], puffCols[it][1], puffCols[it][2], it == 4)
        }
        puffInsts = Array(8) { ModelInstance(puffModels[it]) }
        beamModel = Gfx.beam()
        beamInst = ModelInstance(beamModel)
        brakeModel = Gfx.brakeGlow()
        brakeInst = ModelInstance(brakeModel)
        skidModels = Array(2) { Gfx.skid(it == 1) }
        skidInsts = Array(2) { ModelInstance(skidModels[it]) }
        crackModels = Array(3) { Gfx.cracks(it + 1) }
        crackInsts = Array(3) { ModelInstance(crackModels[it]) }
        crackModelsM = Array(6) { Gfx.cracksFor(it / 3, it % 3 + 1) }
        crackInstsM = Array(6) { ModelInstance(crackModelsM[it]) }

        playerGfx = makeCar(carColors[colorIdx], carIdx, neonIdx, true)
        for (i in 0 until 5) aiGfx.add(makeCar(carColors[aiColorIdx[i]], (i + 1) % 6, i % 5, false))

        setTrack(0)
        applyTod()
        audio.master = vol
        audio.musicOn = musicOn
        audio.start()
        applyFpsSettings()
        setupGrid(menuCfg)
        st = St.MENU
    }
    override fun resize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        ui.update(width, height, true)
        cam.viewportWidth = width.toFloat()
        cam.viewportHeight = height.toFloat()
    }

    override fun pause() {
        if (st == St.RACING) st = St.PAUSED
    }

    override fun dispose() {
        audio.dispose()
        if (logoTex !== white) logoTex.dispose()
        sb.dispose()
        font.dispose()
        white.dispose()
        mbatch.dispose()
        world?.model?.dispose()
        flameModel.dispose()
        pickupModel.dispose()
        repairModel.dispose()
        shadowModel.dispose()
        ghostModel.dispose()
        for (m in puffModels) m.dispose()
        beamModel.dispose()
        brakeModel.dispose()
        for (m in skidModels) m.dispose()
        for (m in crackModels) m.dispose()
        for (m in crackModelsM) m.dispose()
        playerGfx.dispose()
        for (g in aiGfx) g.dispose()
        Gfx.disposeAssets()
    }

    // =====================================================================
    /** Real 3D models (Kenney race car for styles 0-2, Quaternius sports car for 3-5); procedural car as a fallback. */
    private fun makeCar(c: Color, style: Int, neon: Int, player: Boolean): CarGfx {
        val asset = Gfx.carAsset(if (style < 3) 0 else 1)
        if (asset != null) {
            val g = CarGfx(
                asset.model, null, null, Gfx.kit(style, neon, if (asset.kind == 0) -0.35f else -0.2f),
                true, asset.kind, asset.paintId, asset.glassId
            )
            val pm = g.paintMat
            if (pm != null) pm.set(ColorAttribute.createDiffuse(c.r, c.g, c.b, 1f))
            return g
        }
        return CarGfx(
            Gfx.car(c.r, c.g, c.b, false, style, neon, !player),
            Gfx.car(c.r, c.g, c.b, true, style, neon, true),
            if (player) Gfx.cabinGlass() else null
        )
    }

    /** Neon Harbor is always lit like night; the other tracks follow the time-of-day setting. */
    private fun curTod(): Int = if (trackKind == 2 && tod == 0) 2 else tod

    private fun setTrack(kind: Int) {
        if (world != null && trackKind == kind) return
        trackKind = kind
        track = Track(kind)
        mapMinX = Float.MAX_VALUE
        mapMinZ = Float.MAX_VALUE
        mapMaxX = -Float.MAX_VALUE
        mapMaxZ = -Float.MAX_VALUE
        for (i in 0 until track.n) {
            mapMinX = min(mapMinX, track.xs[i])
            mapMaxX = max(mapMaxX, track.xs[i])
            mapMinZ = min(mapMinZ, track.zs[i])
            mapMaxZ = max(mapMaxZ, track.zs[i])
        }
        buildWorld()
        applyTod()
    }

    private fun buildWorld() {
        worldInst = null
        world?.model?.dispose()
        val w = World(track, quality == 1)
        world = w
        worldInst = ModelInstance(w.model)
    }

    private fun goMenu() {
        champ = false
        setTrack(0)
        setupGrid(menuCfg)
        parts.clear()
        st = St.MENU
    }

    private fun applyTod() {
        val td = curTod()
        val s0 = skyC[td]
        val a = ambC[td]
        val c = sunC[td]
        val d = sunD[td]
        val k = if (rain) 0.55f else 0f
        val gray = (s0.r + s0.g + s0.b) / 3f * 0.8f
        curSky.set(s0.r + (gray - s0.r) * k, s0.g + (gray - s0.g) * k, s0.b + (gray - s0.b) * k, 1f)
        val ak = 1f - 0.2f * k
        val sk = 1f - 0.5f * k
        env.set(ColorAttribute(ColorAttribute.AmbientLight, a[0] * ak, a[1] * ak, a[2] * ak, 1f))
        env.set(ColorAttribute(ColorAttribute.Fog, curSky.r, curSky.g, curSky.b, 1f))
        sun.set(c[0] * sk, c[1] * sk, c[2] * sk, d[0], d[1], d[2])
    }

    private fun loadPrefs() {
        coins = prefs.getInteger("coins", 0)
        colorIdx = prefs.getInteger("color", 0)
        owned = prefs.getInteger("owned", 1)
        engLvl = prefs.getInteger("eng", 0)
        tankLvl = prefs.getInteger("tank", 0)
        vol = prefs.getFloat("vol", 0.8f)
        musicOn = prefs.getBoolean("music", true)
        tod = prefs.getInteger("tod", 0)
        rain = prefs.getBoolean("rain", false)
        quality = prefs.getInteger("quality", 1)
        bestLaps[0] = prefs.getFloat("best0", 0f)
        bestLaps[1] = prefs.getFloat("best1", 0f)
        for (i in done.indices) done[i] = prefs.getBoolean("m$i", false)
        diff = prefs.getInteger("diff", 1)
        tiltMode = prefs.getInteger("tilt", 0)
        carIdx = prefs.getInteger("carIdx", 0)
        carOwned = prefs.getInteger("carOwned", 1)
        statRaces = prefs.getInteger("sRaces", 0)
        statWins = prefs.getInteger("sWins", 0)
        statDist = prefs.getFloat("sDist", 0f)
        statTop = prefs.getFloat("sTop", 0f)
        statDrift = prefs.getFloat("sDrift", 0f)
        statCrashes = prefs.getInteger("sCrash", 0)
        statTrophies = prefs.getInteger("sTroph", 0)
        statAir = prefs.getFloat("sAir", 0f)
        ach = prefs.getInteger("ach", 0)
        bestLaps[2] = prefs.getFloat("best2", 0f)
        neonIdx = prefs.getInteger("neon", 0)
        showFps = prefs.getBoolean("fpsShow", true)
        fpsCap = prefs.getInteger("fpsCap", 1).coerceIn(0, 4)
        vsync = prefs.getBoolean("vsync", true)
        autoQ = prefs.getBoolean("autoQ", true)
        useMph = prefs.getBoolean("mph", false)
        camShake = prefs.getBoolean("shake", true)
        statShatter = prefs.getInteger("sGlass", 0)
        statHarbor = prefs.getInteger("sHarbor", 0)
        for (k in 0..2) {
            val g = prefs.getString("ghost$k", "")
            ghostData[k] = if (g.length > 20) parseGhost(g) else null
        }
    }
    private fun savePrefs() {
        prefs.putInteger("coins", coins)
        prefs.putInteger("color", colorIdx)
        prefs.putInteger("owned", owned)
        prefs.putInteger("eng", engLvl)
        prefs.putInteger("tank", tankLvl)
        prefs.putFloat("vol", vol)
        prefs.putBoolean("music", musicOn)
        prefs.putInteger("tod", tod)
        prefs.putBoolean("rain", rain)
        prefs.putInteger("quality", quality)
        prefs.putFloat("best0", bestLaps[0])
        prefs.putFloat("best1", bestLaps[1])
        for (i in done.indices) prefs.putBoolean("m$i", done[i])
        prefs.putInteger("diff", diff)
        prefs.putInteger("tilt", tiltMode)
        prefs.putInteger("carIdx", carIdx)
        prefs.putInteger("carOwned", carOwned)
        prefs.putInteger("sRaces", statRaces)
        prefs.putInteger("sWins", statWins)
        prefs.putFloat("sDist", statDist)
        prefs.putFloat("sTop", statTop)
        prefs.putFloat("sDrift", statDrift)
        prefs.putInteger("sCrash", statCrashes)
        prefs.putInteger("sTroph", statTrophies)
        prefs.putFloat("sAir", statAir)
        prefs.putInteger("ach", ach)
        prefs.putFloat("best2", bestLaps[2])
        prefs.putInteger("neon", neonIdx)
        prefs.putBoolean("fpsShow", showFps)
        prefs.putInteger("fpsCap", fpsCap)
        prefs.putBoolean("vsync", vsync)
        prefs.putBoolean("autoQ", autoQ)
        prefs.putBoolean("mph", useMph)
        prefs.putBoolean("shake", camShake)
        prefs.putInteger("sGlass", statShatter)
        prefs.putInteger("sHarbor", statHarbor)
        prefs.flush()
    }
    private fun toast(s: String) {
        toastText = s
        toastT = 2.6f
    }

    // ---------- two-commentator system ----------
    private fun talk(prio: Int, a: String, b: String = "") {
        if (comT > 0f && prio < comPrio) return
        comWho = !comWho
        comAName = if (comWho) "RIKA" else "KENJI"
        comBName = if (comWho) "KENJI" else "RIKA"
        comA = a
        comB = b
        comAge = 0f
        comT = if (b.isEmpty()) 4f else 6.8f
        comPrio = prio
    }

    private fun talkPick(prio: Int, pairs: Array<Array<String>>) {
        val p = pairs[rnd.nextInt(pairs.size)]
        talk(prio, p[0], p[1])
    }

    private fun fmt(t: Float): String {
        val m = (t / 60f).toInt()
        val s = t - m * 60f
        return String.format(java.util.Locale.US, "%d:%05.2f", m, s)
    }

    private fun cap(): Float = 100f + 30f * tankLvl

    // =====================================================================
    // race setup
    private fun setupGrid(c: RaceCfg) {
        racers.clear()
        val slotP = min(2, c.ai)
        val sk = (c.skill + (diff - 1) * 0.2f).coerceIn(0.2f, 1f)
        var aiN = 0
        for (k in 0..c.ai) {
            val idx = track.n - 1 - k
            val off = if (k % 2 == 0) -3f else 3f
            track.place(idx.toFloat(), off, tmpF)
            val r: Racer
            if (k == slotP) {
                r = Racer("YOU", false, playerGfx)
                player = r
                px = tmpF[0]
                pz = tmpF[1]
                yaw = tmpF[2]
            } else {
                r = Racer(aiNames[aiN], true, aiGfx[aiN])
                r.style = aiStyle[aiN]
                r.aggr = when (r.style) {
                    1 -> 0.9f
                    3 -> 0.5f
                    2 -> 0.1f
                    else -> 0.35f
                }
                r.maxV = 44f + 18f * sk * (0.92f + rnd.nextFloat() * 0.14f)
                r.prog = idx.toFloat()
                r.seed = rnd.nextFloat() * 6.28f
                r.nitroCd = 3f + rnd.nextFloat() * 5f
                aiN++
            }
            r.x = tmpF[0]
            r.z = tmpF[1]
            r.yaw = tmpF[2]
            r.idx = idx
            r.offset = off
            racers.add(r)
        }
        vx = 0f
        vz = 0f
        steer = 0f
        fsNow = 0f
        gauge = cap() * 0.5f
        pIdx = track.n - 1 - slotP
        pLap = 0
        maxLap = 0
        boosting = false
        camYaw = yaw
        damage = 0f
        dirtLvl = 0f
        tintDmg = -1f
        tintDirt = -1f
        driftPts = 0f
        driftNow = false
        surface = 0
        prevSurface = 0
        padT = 0f
        airY = 0f
        airV = 0f
        inAir = false
        airTime = 0f
        slip = false
        wrongWay = false
        recN = 0
        recAcc = 0f
        tyre = 0f
        tyreWarned = false
        gear = 1
        rpmN = 0.2f
        shiftT = 0f
        pitchBody = 0f
        fsPrev = 0f
        braking = false
        glassStage = 0
        glassApplied = -1
        skidN = 0
        skidHead = 0
        skidAcc = 0f
        raceTop = 0f
        raceCrashes = 0
        tintDmg = -1f
        applyTint()
    }
    private fun startRace(c: RaceCfg) {
        setTrack(c.kind)
        cfg = c
        setupGrid(c)
        parts.clear()
        raceTime = 0f
        lapStart = 0f
        bestLapRace = 0f
        nitroUsed = 0f
        playerFinished = false
        finishTimer = 0f
        missionDone = false
        lastPos = rankOf(player)
        posCd = 0f
        crashCd = 0f
        nitroSayCd = 0f
        said200 = false
        offCd = 0f
        adaptCd = 20f
        hitCd = 0f
        driftSayCd = 5f
        surfSayCd = 0f
        wrongCd = 0f
        dmgBand = 0
        coinsEarned = 0
        comT = 0f
        comPrio = 0
        cdT = 3f
        lastCd = 99
        world?.pickups?.forEach { it[2] = 0f }
        world?.pads?.forEach { it[4] = 0f }
        val rr = Math.toRadians(yaw.toDouble())
        cam.position.set(px - sin(rr).toFloat() * 8f, track.hAt(px, pz) + 3.2f, pz - cos(rr).toFloat() * 8f)
        fov = 60f
        st = St.COUNTDOWN
        if (c.kind == 2) toast("NEON HARBOR - night street circuit")
        if (champ) {
            talk(3, "Round " + (champRound + 1) + " of the Whitekid Championship!", "Points are on the line, let's go!")
        } else if (c.trial) {
            talk(3, "Time trial! Chase the clock and your ghost!", "No rivals, just you and the perfect lap.")
        } else if (c.kind == 1) {
            talkPick(3, arrayOf(
                arrayOf("Welcome to Mud Valley! Rocks, mud and a river ford!", "Watch the damage, the rocks here bite back!"),
                arrayOf("Japanese mountains, dirt roads and pure rally!", "Grip is low, drift it and keep the nitro up!")
            ))
        } else {
            talkPick(3, arrayOf(
                arrayOf("Welcome to Sakura Circuit! Engines are roaring!", "Cherry blossoms, neon and HARU loves to block!"),
                arrayOf("Neon lights under Mount Fuji - let's race!", "Drift the corners to refill your nitro!")
            ))
        }
    }
    private fun better(o: Racer, r: Racer): Boolean {
        if (o.finished != r.finished) return o.finished
        if (o.finished) return o.finishTime < r.finishTime
        return o.total(track.n) > r.total(track.n)
    }

    private fun rankOf(r: Racer): Int {
        var k = 1
        for (o in racers) if (o !== r && better(o, r)) k++
        return k
    }

    private fun completeMission() {
        val m = cfg.mission ?: return
        if (missionDone) return
        missionDone = true
        if (!done[m.id]) {
            done[m.id] = true
            coins += m.reward
            toast("MISSION COMPLETE!  +" + m.reward + " coins")
        } else {
            toast("Mission complete (already claimed)")
        }
        talk(2, "Mission accomplished! Incredible driving!", "That's how it's done!")
        savePrefs()
    }

    // =====================================================================
    override fun render() {
        frameStartNs = System.nanoTime()
        trackFps(Gdx.graphics.deltaTime)
        var dt = Gdx.graphics.deltaTime
        if (dt > 0.05f) dt = 0.05f
        time += dt
        mp.set(Gdx.input.x.toFloat(), Gdx.input.y.toFloat())
        ui.unproject(mp)
        tap = Gdx.input.justTouched()
        if (tap) tp.set(mp)

        update(dt)

        ScreenUtils.clear(curSky.r, curSky.g, curSky.b, 1f, true)
        ui.apply()
        sb.projectionMatrix = ui.camera.combined
        sb.begin()
        drawSky(ui.worldWidth, ui.worldHeight)
        sb.end()
        render3D()
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        ui.apply()
        sb.projectionMatrix = ui.camera.combined
        sb.begin()
        drawUi(dt)
        if (showFps) drawFps(ui.worldWidth, ui.worldHeight)
        sb.end()
        limitFps()
    }

    /** Gradient sky from the fog-coloured horizon up to a deeper zenith, plus stars at night. */
    private fun drawSky(w: Float, h: Float) {
        val td = curTod()
        val top = skyTop[td]
        val gray = 0.5f
        val k = if (rain) 0.55f else 0f
        val tr = top.r + (gray - top.r) * k
        val tg = top.g + (gray - top.g) * k
        val tb = top.b + (gray - top.b) * k
        val hy = h * 0.42f
        val bands = 30
        val bh = (h - hy) / bands
        for (b in 0 until bands) {
            val f = Math.pow(((b + 0.5f) / bands).toDouble(), 0.8).toFloat()
            sb.setColor(curSky.r + (tr - curSky.r) * f, curSky.g + (tg - curSky.g) * f, curSky.b + (tb - curSky.b) * f, 1f)
            sb.draw(white, 0f, hy + b * bh, w, bh + 1f)
        }
        sb.setColor(curSky.r, curSky.g, curSky.b, 1f)
        sb.draw(white, 0f, 0f, w, hy + 1f)
        if (td == 2 && !rain) {
            for (i in 0 until 60) {
                val x = (i * 977f) % w
                val y = hy + 40f + (i * 613f) % (h - hy - 40f)
                sb.setColor(1f, 1f, 1f, 0.35f + 0.35f * sin(time * 2f + i))
                sb.draw(white, x, y, 2f, 2f)
            }
        }
        sb.setColor(1f, 1f, 1f, 1f)
    }

    // ---------- FPS tools ----------
    private fun trackFps(rawDt: Float) {
        fpsHist[fpsHistI] = rawDt * 1000f
        fpsHistI = (fpsHistI + 1) % fpsHist.size
        fpsTimer += rawDt
        if (fpsTimer >= 0.5f) {
            fpsTimer = 0f
            var sum = 0f
            var worst = 0f
            for (v in fpsHist) {
                sum += v
                if (v > worst) worst = v
            }
            fpsAvg = 1000f / max(0.1f, sum / fpsHist.size)
            fpsMin = 1000f / max(0.1f, worst)
        }
        if (autoQ && st != St.PAUSED) {
            if (fpsAvg < 28f) {
                fpsLowT += rawDt
                fpsHighT = 0f
            } else if (fpsAvg > 56f) {
                fpsHighT += rawDt
                fpsLowT = 0f
            } else {
                fpsLowT = 0f
                fpsHighT = 0f
            }
            if (!lowFx && fpsLowT > 4f) {
                lowFx = true
                fpsLowT = 0f
                toast("AUTO QUALITY: effects reduced for smoother FPS")
            }
            if (lowFx && fpsHighT > 12f) {
                lowFx = false
                fpsHighT = 0f
            }
        }
    }

    /** Desktop: engine-level frame cap. Android: simple sleep limiter for the 30 FPS option. */
    private fun limitFps() {
        if (!touchUi || fpsCap != 0) return
        val el = System.nanoTime() - frameStartNs
        val target = 33000000L
        if (el < target) {
            try {
                Thread.sleep((target - el) / 1000000L)
            } catch (e: InterruptedException) {
            }
        }
    }

    private fun applyFpsSettings() {
        if (touchUi) return
        try {
            Gdx.graphics.setVSync(vsync)
        } catch (e: Throwable) {
        }
        val n = fpsCaps[fpsCap.coerceIn(0, 4)]
        try {
            val m = Gdx.graphics.javaClass.getMethod("setForegroundFPS", Int::class.javaPrimitiveType)
            m.invoke(Gdx.graphics, n)
        } catch (e: Throwable) {
        }
    }

    private fun drawFps(w: Float, h: Float) {
        val inRace = st == St.COUNTDOWN || st == St.RACING || st == St.PAUSED
        val fps = Gdx.graphics.framesPerSecond
        val col = if (fps >= 55) GREEN else if (fps >= 30) YELLOW else RED
        if (!inRace) {
            text("FPS $fps", 20f, h - 14f, 1.2f, col)
            return
        }
        val x = 20f
        val y = h - 250f
        rect(x, y, 210f, 80f, DIM, 0.55f)
        text("FPS $fps", x + 10f, y + 72f, 1.7f, col)
        text("avg " + fpsAvg.toInt() + "  min " + fpsMin.toInt() + (if (lowFx) "  LOW FX" else ""), x + 10f, y + 44f, 1.0f, WHITE)
        for (k in 0 until 60) {
            val v = fpsHist[(fpsHistI + fpsHist.size - 60 + k) % fpsHist.size]
            val bh = min(22f, v / 40f * 22f)
            val c = if (v < 20f) GREEN else if (v < 34f) YELLOW else RED
            rect(x + 10f + k * 3f, y + 6f, 2f, max(1f, bh), c)
        }
    }

    // =====================================================================
    // update
    private fun update(dt: Float) {
        if (toastT > 0f) toastT -= dt
        if (flash > 0f) flash -= dt * 2.5f
        if (comT > 0f) {
            comT -= dt
            comAge += dt
            if (comT <= 0f) comPrio = 0
        }
        val kBack = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.BACK)
        when (st) {
            St.MENU -> {
                if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) {
                    champ = false
                    startRace(menuCfg)
                }
            }
            St.MISSIONS, St.GARAGE, St.SETTINGS, St.TRIAL, St.STATS -> {
                if (kBack) st = St.MENU
            }
            St.COUNTDOWN -> {
                cdT -= dt
                val n = ceil(cdT.toDouble()).toInt()
                if (n != lastCd) {
                    lastCd = n
                    if (n in 1..3) audio.beep(600f, 0.15f)
                }
                if (cdT <= 0f) {
                    st = St.RACING
                    raceTime = 0f
                    audio.beep(1000f, 0.5f)
                    talk(2, "And they're off!", "Clean start from the whole grid!")
                }
                if (kBack) st = St.PAUSED
                readInput(dt)
            }
            St.RACING -> {
                if (kBack || Gdx.input.isKeyJustPressed(Input.Keys.P)) st = St.PAUSED
                if (Gdx.input.isKeyJustPressed(Input.Keys.R)) resetCar()
                raceUpdate(dt)
            }
            St.PAUSED -> {
                if (kBack || Gdx.input.isKeyJustPressed(Input.Keys.P)) st = if (cdT > 0f) St.COUNTDOWN else St.RACING
            }
            St.RESULTS -> {
                gas = 0f
                brake = 0f
                updatePlayer(dt, false)
                updateAI(dt)
                syncPlayer()
                if (kBack) goMenu()
            }
        }
        if (st != St.PAUSED) updateParticles(dt)
        if (Gdx.input.isKeyJustPressed(Input.Keys.C)) camMode = (camMode + 1) % 3
        if (Gdx.input.isKeyJustPressed(Input.Keys.F)) {
            showFps = !showFps
            savePrefs()
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
            musicOn = !musicOn
            audio.musicOn = musicOn
            savePrefs()
        }
        val driving = st == St.RACING || st == St.COUNTDOWN
        val sp = abs(fsNow)
        audio.engineOn = driving
        audio.rpmHz = 52f + rpmN * 115f + gas * 10f + (if (boosting) 22f else 0f)
        audio.throttle = gas
        audio.nitro = boosting
        audio.skid = driftNow && st == St.RACING
        applyTint()
        applyGlassTint()
        updateCamera(dt)

        // headlights for sunset, night and rain
        val hr = Math.toRadians(yaw.toDouble())
        val inten = (if (curTod() == 2) 90f else if (curTod() == 1) 25f else 0f) + (if (rain) 20f else 0f)
        carLight.set(1f, 0.95f, 0.8f, px + sin(hr).toFloat() * 7f, track.hAt(px, pz) + 2f, pz + cos(hr).toFloat() * 7f, inten)
    }
    private fun readInput(dt: Float) {
        gas = 0f
        brake = 0f
        steerT = 0f
        nitroIn = false
        hand = 0f
        val k = Gdx.input
        if (k.isKeyPressed(Input.Keys.W) || k.isKeyPressed(Input.Keys.UP)) gas = 1f
        if (k.isKeyPressed(Input.Keys.S) || k.isKeyPressed(Input.Keys.DOWN)) brake = 1f
        if (k.isKeyPressed(Input.Keys.A) || k.isKeyPressed(Input.Keys.LEFT)) steerT -= 1f
        if (k.isKeyPressed(Input.Keys.D) || k.isKeyPressed(Input.Keys.RIGHT)) steerT += 1f
        if (k.isKeyPressed(Input.Keys.SHIFT_LEFT) || k.isKeyPressed(Input.Keys.SHIFT_RIGHT) || k.isKeyPressed(Input.Keys.N)) nitroIn = true
        if (k.isKeyPressed(Input.Keys.SPACE)) hand = 1f
        if (touchUi) {
            val w = ui.worldWidth
            for (i in 0..4) {
                if (!k.isTouched(i)) continue
                tv.set(k.getX(i).toFloat(), k.getY(i).toFloat())
                ui.unproject(tv)
                for (b in 0..5) {
                    val r = tRect(b, w)
                    if (tv.x >= r[0] && tv.x <= r[0] + r[2] && tv.y >= r[1] && tv.y <= r[1] + r[3]) {
                        when (b) {
                            0 -> steerT -= 1f
                            1 -> steerT += 1f
                            2 -> gas = 1f
                            3 -> brake = 1f
                            4 -> nitroIn = true
                            else -> hand = 1f
                        }
                    }
                }
            }
        }
        if (touchUi && tiltMode > 0) {
            val ay = Gdx.input.accelerometerY
            var tilt = if (Gdx.input.rotation == 270) -ay else ay
            if (tiltMode == 2) tilt = -tilt
            if (abs(tilt) > 0.6f) steerT += (tilt / 4f).coerceIn(-1f, 1f)
        }
        steerT = steerT.coerceIn(-1f, 1f)
        val sp = if (steerT == 0f) 12f else 8f
        steer += (steerT - steer) * min(1f, sp * dt)
    }

    private fun tRect(i: Int, w: Float): FloatArray = when (i) {
        0 -> floatArrayOf(30f, 30f, 170f, 170f)
        1 -> floatArrayOf(220f, 30f, 170f, 170f)
        2 -> floatArrayOf(w - 200f, 30f, 170f, 230f)
        3 -> floatArrayOf(w - 390f, 30f, 170f, 110f)
        4 -> floatArrayOf(w - 390f, 150f, 170f, 110f)
        else -> floatArrayOf(w - 390f, 270f, 170f, 90f)
    }

    // ---------- damage ----------
    private fun crashHit(type: Int, impact: Float) {
        if (hitCd > 0f || impact < 6f) return
        hitCd = 0.45f
        val coef = when (type) {
            1 -> 0.55f
            2 -> 0.5f
            0 -> 0.4f
            else -> 0.12f
        }
        damage = min(100f, damage + (impact - 5f) * coef / carHp[carIdx])
        statCrashes++
        raceCrashes++
        pullDir = if (rnd.nextBoolean()) 1f else -1f
        shake = 1f
        flash = 0.6f
        audio.thump()
        if (touchUi) Gdx.input.vibrate(80)
        val gy = track.hAt(px, pz)
        for (k in 0 until 8) {
            emit(4, px, gy + 1f, pz, (rnd.nextFloat() - 0.5f) * 14f, 3f + rnd.nextFloat() * 5f, (rnd.nextFloat() - 0.5f) * 14f, 0.6f, 0.35f)
        }
        for (k in 0 until 4) {
            emit(7, px, gy + 0.8f, pz, (rnd.nextFloat() - 0.5f) * 12f, 2f + rnd.nextFloat() * 4f, (rnd.nextFloat() - 0.5f) * 12f, 1.3f, 0.5f)
        }
        if (glassStage >= 1) glassShards(2 + glassStage * 3)
        if (crashCd <= 0f) {
            crashCd = 3f
            when (type) {
                1 -> talkPick(2, arrayOf(
                    arrayOf("Ouch! A boulder! That's going to hurt!", "Rocks don't move - the car does, sadly."),
                    arrayOf("Big hit on the rocks!", "Damage is stacking up, careful now!")
                ))
                0 -> talkPick(2, arrayOf(
                    arrayOf("Crash! Straight into a tree!", "Hope the chassis survived that."),
                    arrayOf("Ouch! That hit the scenery hard!", "Brake earlier next time!")
                ))
                else -> talkPick(2, arrayOf(arrayOf("Heavy contact with the barrier!", "That will leave a mark!")))
            }
        }
    }
    /** Colour and transparency of the cabin glass for the current damage stage. */
    private fun applyGlassTint() {
        val gmat = playerGfx.glassMat
        if (gmat != null) {
            // loaded car model: the window material lives inside the model
            if (glassApplied == glassStage) return
            glassApplied = glassStage
            val b = playerGfx.glassBase
            when (glassStage) {
                0 -> gmat.set(ColorAttribute.createDiffuse(b.r, b.g, b.b, 1f), ColorAttribute.createEmissive(0f, 0f, 0f, 1f), BlendingAttribute(1f))
                1 -> gmat.set(ColorAttribute.createDiffuse(b.r + (0.5f - b.r) * 0.35f, b.g + (0.58f - b.g) * 0.35f, b.b + (0.65f - b.b) * 0.35f, 1f), ColorAttribute.createEmissive(0.04f, 0.05f, 0.06f, 1f), BlendingAttribute(0.95f))
                2 -> gmat.set(ColorAttribute.createDiffuse(0.55f, 0.62f, 0.68f, 1f), ColorAttribute.createEmissive(0.15f, 0.16f, 0.18f, 1f), BlendingAttribute(0.8f))
                else -> gmat.set(ColorAttribute.createDiffuse(0.08f, 0.1f, 0.14f, 1f), ColorAttribute.createEmissive(0f, 0f, 0f, 1f), BlendingAttribute(0.28f))
            }
            return
        }
        if (glassApplied == glassStage) return
        val gi = playerGfx.ginst ?: return
        glassApplied = glassStage
        val m = gi.materials.get(0)
        val ca = m.get(ColorAttribute.Diffuse) as ColorAttribute
        val ea = m.get(ColorAttribute.Emissive) as ColorAttribute
        val ba = m.get(BlendingAttribute.Type) as BlendingAttribute
        when (glassStage) {
            0 -> {
                ca.color.set(0.45f, 0.85f, 1f, 1f)
                ea.color.set(0.05f, 0.2f, 0.3f, 1f)
                ba.opacity = 0.86f
            }
            1 -> {
                ca.color.set(0.62f, 0.9f, 1f, 1f)
                ea.color.set(0.08f, 0.2f, 0.28f, 1f)
                ba.opacity = 0.78f
            }
            2 -> {
                ca.color.set(0.82f, 0.93f, 0.98f, 1f)
                ea.color.set(0.2f, 0.22f, 0.24f, 1f)
                ba.opacity = 0.6f
            }
            else -> {
                ca.color.set(0.1f, 0.12f, 0.16f, 1f)
                ea.color.set(0f, 0f, 0f, 1f)
                ba.opacity = 0.3f
            }
        }
    }

    /** Burst of flying window glass around the cabin. */
    private fun glassShards(count: Int) {
        val gy = track.hAt(px, pz)
        val r = Math.toRadians(yaw.toDouble())
        val fx = sin(r).toFloat()
        val fz = cos(r).toFloat()
        val rx = cos(r).toFloat()
        val rz = -sin(r).toFloat()
        for (k in 0 until count) {
            val side = (rnd.nextFloat() - 0.5f) * 1.5f
            val fwd = (rnd.nextFloat() - 0.3f) * 1.8f
            emit(
                6, px + fx * fwd + rx * side, gy + 1.5f + airY, pz + fz * fwd + rz * side,
                (rnd.nextFloat() - 0.5f) * 10f + vx * 0.4f, 2f + rnd.nextFloat() * 5f, (rnd.nextFloat() - 0.5f) * 10f + vz * 0.4f,
                1.1f, 0.45f
            )
        }
    }

    private fun glassShatter(stage: Int) {
        glassShards(if (stage >= 3) 46 else if (stage == 2) 30 else 16)
        audio.glassBreak()
        shake = max(shake, 0.8f)
        flash = max(flash, 0.35f)
        if (touchUi) Gdx.input.vibrate(120)
        if (stage >= 3) {
            statShatter++
            checkAch()
        }
        when (stage) {
            1 -> talk(2, "The windscreen just cracked!", "One more hit and that glass is gone!")
            2 -> talk(2, "Windows are breaking up, glass everywhere!", "He can barely see through that windscreen.")
            else -> talk(3, "The windows have shattered completely!", "No glass left, you can hear the wind roaring in there!")
        }
        toast(if (stage >= 3) "WINDOWS SHATTERED!" else if (stage == 2) "WINDOWS BREAKING!" else "WINDSCREEN CRACKED")
    }

    private fun applyTint() {
        val d = (damage / 100f).coerceIn(0f, 1f)
        if (abs(d - tintDmg) < 0.02f && abs(dirtLvl - tintDirt) < 0.04f) return
        tintDmg = d
        tintDirt = dirtLvl
        val c = carColors[colorIdx]
        var r = c.r
        var g = c.g
        var b = c.b
        val m = dirtLvl * 0.65f
        r += (0.36f - r) * m
        g += (0.26f - g) * m
        b += (0.16f - b) * m
        val k = d * 0.6f
        r += (0.18f - r) * k
        g += (0.18f - g) * k
        b += (0.18f - b) * k
        val mat = playerGfx.paintMat ?: playerGfx.inst.materials.get(0)
        val ca = mat.get(ColorAttribute.Diffuse) as ColorAttribute
        ca.color.set(r, g, b, 1f)
    }

    // ---------- particles ----------
    private fun emit(type: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float) {
        if (parts.size >= (if (lowFx) 55 else 110)) return
        parts.add(floatArrayOf(x, y, z, vx, vy, vz, life, life, size, type.toFloat()))
    }

    private fun updateParticles(dt: Float) {
        var i = parts.size - 1
        while (i >= 0) {
            val p = parts[i]
            p[6] -= dt
            if (p[6] <= 0f) {
                parts.removeAt(i)
            } else {
                p[0] += p[3] * dt
                p[1] += p[4] * dt
                p[2] += p[5] * dt
                val ty = p[9].toInt()
                p[4] += (if (ty == 0 || ty == 2 || ty == 3) 0.8f else -9f) * dt
                if (ty >= 6) {
                    val floorY = track.hAt(p[0], p[2]) + 0.12f
                    if (p[1] < floorY) {
                        p[1] = floorY
                        p[4] = 0f
                        p[3] *= 0.5f
                        p[5] *= 0.5f
                    }
                }
                val damp = 1f - min(1f, 1.5f * dt)
                p[3] *= damp
                p[5] *= damp
            }
            i--
        }
    }

    // =====================================================================
    private fun raceUpdate(dt: Float) {
        raceTime += dt
        readInput(dt)
        if (crashCd > 0f) crashCd -= dt
        if (nitroSayCd > 0f) nitroSayCd -= dt
        if (posCd > 0f) posCd -= dt
        if (offCd > 0f) offCd -= dt
        if (hitCd > 0f) hitCd -= dt
        if (adaptCd > 0f) adaptCd -= dt
        if (driftSayCd > 0f) driftSayCd -= dt
        if (surfSayCd > 0f) surfSayCd -= dt
        if (wrongCd > 0f) wrongCd -= dt
        if (shake > 0f) shake = max(0f, shake - dt * 2f)

        updatePlayer(dt, !playerFinished)
        updateAI(dt)
        val w = world!!
        val kmh = abs(fsNow) * 3.6f
        statTop = max(statTop, kmh)
        raceTop = max(raceTop, kmh)
        statDist += abs(fsNow) * dt / 1000f

        // obstacles: trees, rocks, buildings
        for (o in w.obstacles) {
            val dx = px - o[0]
            val dz = pz - o[1]
            val rr = o[2] + 1.4f
            val d2 = dx * dx + dz * dz
            if (d2 < rr * rr && airY < 1.2f) {
                val d = max(sqrt(d2), 0.01f)
                px = o[0] + dx / d * rr
                pz = o[1] + dz / d * rr
                crashHit(o[3].toInt(), abs(fsNow))
                vx *= 0.35f
                vz *= 0.35f
            }
        }
        // rival contact
        for (r in racers) {
            if (!r.ai) continue
            val dx = px - r.x
            val dz = pz - r.z
            val d2 = dx * dx + dz * dz
            if (d2 < 9f) {
                val d = max(sqrt(d2), 0.01f)
                px += dx / d * (3f - d)
                pz += dz / d * (3f - d)
                vx *= 0.97f
                vz *= 0.97f
                r.speed *= 0.97f
                shake = max(shake, 0.3f)
                if (abs(fsNow) - r.speed > 14f) crashHit(3, abs(fsNow) - r.speed + 6f)
                if (r.style == 1 && crashCd <= 0f) {
                    crashCd = 4f
                    talk(1, r.name + " is playing rough, that's a block!", "Aggressive driver! Hold your line!")
                }
            }
        }
        if (latDist > 90f) {
            px += (track.xs[pIdx] - px) * 0.05f
            pz += (track.zs[pIdx] - pz) * 0.05f
            vx *= 0.9f
            vz *= 0.9f
        }
        // pickups
        for (p in w.pickups) {
            if (p[2] > 0f) {
                p[2] -= dt
                continue
            }
            val dx = px - p[0]
            val dz = pz - p[1]
            if (dx * dx + dz * dz < 9f && airY < 1.5f) {
                p[2] = 8f
                audio.beep(1400f, 0.12f)
                if (p[3] > 0.5f) {
                    if (damage > 0f) {
                        damage = max(0f, damage - 25f)
                        tyre = max(0f, tyre - 40f)
                        toast("REPAIR  -25% damage  +fresh tyres")
                        talk(1, "Repair kit collected, the car is healing!", "Smart pickup on the line.")
                    } else toast("Car is already perfect")
                } else {
                    gauge = min(cap(), gauge + 35f)
                    toast("NITRO +35")
                }
            }
        }
        // boost pads + jump ramps
        for (p in w.pads) {
            if (p[4] > 0f) {
                p[4] -= dt
                continue
            }
            val dx = px - p[0]
            val dz = pz - p[1]
            val isPad = p[3] < 0.5f
            val rr = if (isPad) 4.5f else 4.2f
            if (inAir || dx * dx + dz * dz > rr * rr) continue
            if (isPad) {
                padT = 1.6f
                val rad = Math.toRadians(yaw.toDouble())
                vx += sin(rad).toFloat() * 12f
                vz += cos(rad).toFloat() * 12f
                p[4] = 1f
                shake = max(shake, 0.3f)
                audio.beep(1700f, 0.15f)
                toast("BOOST PAD!")
            } else if (abs(fsNow) > 12f) {
                inAir = true
                airY = 0.05f
                airV = 4f + abs(fsNow) * 0.18f
                airTime = 0f
                p[4] = 2f
                audio.beep(900f, 0.1f)
                talkPick(1, arrayOf(
                    arrayOf("Air time! Look at him fly!", "Soaring over the valley!"),
                    arrayOf("What a jump!", "Stick the landing, please!")
                ))
            }
        }
        if (surface == 1 && abs(fsNow) > 15f && offCd <= 0f) {
            offCd = 9f
            talkPick(1, arrayOf(
                arrayOf("Off the track! Get back on the road!", "The grass is slowing the car right down."),
                arrayOf("Wide into the grass!", "Rough ride out there!")
            ))
        }
        if (surface == 2 && prevSurface != 2 && surfSayCd <= 0f) {
            surfSayCd = 10f
            talkPick(1, arrayOf(
                arrayOf("Splash! Into the muddy water!", "Water drags the car down - stay on the throttle!"),
                arrayOf("What a spray through the ford!", "The mud is coating the paint, look at that!")
            ))
        }

        // damage commentary
        val band = (damage / 25f).toInt()
        if (band > dmgBand) {
            dmgBand = band
            if (damage >= 75f) talk(2, "The car is smoking badly, engine in trouble!", "Find a repair kit or nurse it home!")
            else if (damage >= 50f) talk(2, "Serious damage now, the car is pulling to one side.", "Top speed is dropping, drive carefully.")
            else talk(1, "That damage is adding up.", "Watch those rocks and trees.")
        } else if (band < dmgBand) dmgBand = band

        // windows: crack at 20% damage, break up at 40%, shatter at 65% (they stay broken after repairs)
        val gs = if (damage >= 65f) 3 else if (damage >= 40f) 2 else if (damage >= 20f) 1 else 0
        if (gs > glassStage) {
            glassStage = gs
            glassShatter(gs)
        }

        // laps
        val n = track.n
        val prev = pIdx
        pIdx = track.nearest(px, pz, prev)
        if (prev > n * 3 / 4 && pIdx < n / 4) pLap++ else if (prev < n / 4 && pIdx > n * 3 / 4) pLap--
        val ddx = px - track.xs[pIdx]
        val ddz = pz - track.zs[pIdx]
        latDist = sqrt(ddx * ddx + ddz * ddz)
        player.lap = pLap
        player.idx = pIdx
        syncPlayer()

        // wrong way warning
        val dirDot = vx * track.tx[pIdx] + vz * track.tz[pIdx]
        wrongWay = dirDot < -4f && !playerFinished
        if (wrongWay && wrongCd <= 0f) {
            wrongCd = 15f
            talk(1, "Wrong way! Turn around!", "He's driving against the whole field!")
        }

        if (pLap > maxLap) {
            maxLap = pLap
            if (pLap >= 2 && pLap <= cfg.laps + 1) {
                val lt = raceTime - lapStart
                if (bestLapRace == 0f || lt < bestLapRace) bestLapRace = lt
                if (bestLaps[trackKind] == 0f || lt < bestLaps[trackKind]) {
                    bestLaps[trackKind] = lt
                    if (recN > 5) {
                        ghostData[trackKind] = recBuf.copyOf(recN * 3)
                        saveGhost(trackKind)
                    }
                    savePrefs()
                }
                if (cfg.mission != null && cfg.mission!!.type == 4 && lt < 50f) completeMission()
                if (pLap <= cfg.laps) talk(1, "Lap " + (pLap - 1) + " done in " + fmt(lt) + "!", "Good pace, keep it up.")
            }
            lapStart = raceTime
            recN = 0
            recAcc = 0f
            if (pLap == cfg.laps && cfg.laps > 1) talk(2, "Final lap! Everything is on the line!", "Nitro, drifts, everything - empty the tank!")
            if (pLap > cfg.laps && !playerFinished) finishRace()
        }
        // ghost recording (every 0.1 s of the current lap)
        if (pLap >= 1 && !playerFinished) {
            recAcc += dt
            while (recAcc >= 0.1f) {
                recAcc -= 0.1f
                if (recN < 1200) {
                    recBuf[recN * 3] = px
                    recBuf[recN * 3 + 1] = pz
                    recBuf[recN * 3 + 2] = yaw
                    recN++
                }
            }
        }

        // ranking + overtakes
        val pos = rankOf(player)
        if (pos != lastPos && posCd <= 0f && !playerFinished) {
            if (pos < lastPos) talkPick(1, arrayOf(
                arrayOf("What a move! Up to P$pos!", "Great overtake, clean and committed."),
                arrayOf("Overtake! Now running P$pos!", "The rivals have no answer there.")
            ))
            else talkPick(1, arrayOf(
                arrayOf("Lost a position, now P$pos.", "Push back, the gap is small!"),
                arrayOf("Passed! Down to P$pos.", "They're adapting - time to fight back!")
            ))
            posCd = 3f
        }
        lastPos = pos

        // AI adaptation commentary
        if (adaptCd <= 0f && pos <= 2) {
            for (r in racers) {
                if (r.ai && r.adapt > 0.85f) {
                    talkPick(1, arrayOf(
                        arrayOf(r.name + " has noticed you're ahead and is pushing hard!", "The rivals adapt, expect pressure from behind."),
                        arrayOf("The pack is closing in!", "They raise their pace when you lead.")
                    ))
                    adaptCd = 40f
                    break
                }
            }
        }

        // nitro + drift + speed commentary
        if (boosting && nitroSayCd <= 0f) {
            talkPick(1, arrayOf(
                arrayOf("Nitro engaged! Look at that flame!", "Flat out down the straight!"),
                arrayOf("Boost on!", "That's a rocket on wheels!")
            ))
            nitroSayCd = 12f
        }
        if (driftTime > 2f && driftSayCd <= 0f) {
            driftSayCd = 15f
            talkPick(1, arrayOf(
                arrayOf("Beautiful drift!", "And the nitro tank is refilling, drifting pays off!"),
                arrayOf("Sideways and smooth!", "Drift points and free nitro, perfect combo.")
            ))
        }
        if (kmh > 200f && !said200) {
            said200 = true
            talk(1, "Over 200 km/h! Incredible speed!", "Hold on tight!")
        }
        val m = cfg.mission
        if (m != null) {
            if (m.type == 2 && kmh >= 220f) completeMission()
            if (m.type == 3 && nitroUsed >= 12f) completeMission()
            if (m.type == 7 && driftPts >= 500f) completeMission()
        }

        if (playerFinished) {
            finishTimer += dt
            if (finishTimer > 3.5f) {
                standings = racers.sortedWith(Comparator<Racer> { a, b ->
                    if (better(a, b)) -1 else if (better(b, a)) 1 else 0
                })
                if (champ) applyChampPoints()
                st = St.RESULTS
            }
        }
    }
    private fun finishRace() {
        playerFinished = true
        player.finished = true
        player.finishTime = raceTime
        finishPos = rankOf(player)
        val base = intArrayOf(400, 250, 150, 80, 50, 30)
        val coinBase = if (cfg.trial) 120 else base[min(finishPos - 1, 5)]
        val rk = if (diff == 0) 0.8f else if (diff == 2) 1.3f else 1f
        coinsEarned = ((coinBase + driftPts / 10f) * rk).toInt()
        coins += coinsEarned
        statRaces++
        if (finishPos == 1 && !cfg.trial) statWins++
        statDrift += driftPts
        audio.beep(1000f, 0.6f)
        if (cfg.trial) talk(3, "Time trial complete! Best lap " + (if (bestLapRace > 0f) fmt(bestLapRace) else "--"), "Can you beat that ghost next time?")
        else if (finishPos == 1) talk(3, "Checkered flag! We have a WINNER!", "Absolutely masterful race!")
        else talk(3, "Checkered flag! Finished in P$finishPos!", "A solid result, better next time!")
        val m = cfg.mission
        if (m != null) {
            if (m.type == 0) completeMission()
            if (m.type == 1 && finishPos <= 3) completeMission()
            if (m.type == 5 && finishPos == 1) completeMission()
            if (m.type == 6 && damage < 40f) completeMission()
            if (m.type == 8 && glassStage >= 3) completeMission()
        }
        if (trackKind == 2) statHarbor++
        checkAch()
        savePrefs()
    }
    private fun syncPlayer() {
        player.x = px
        player.z = pz
        player.yaw = yaw
    }

    private fun updatePlayer(dt: Float, drive: Boolean) {
        val r0 = Math.toRadians(yaw.toDouble())
        val f0x = sin(r0).toFloat()
        val f0z = cos(r0).toFloat()
        val fs0 = vx * f0x + vz * f0z

        // air time (jump ramps)
        if (inAir) {
            airY += airV * dt
            airV -= 22f * dt
            airTime += dt
            if (airY <= 0f) {
                val impact = -airV
                airY = 0f
                inAir = false
                statAir += airTime
                airTime = 0f
                if (impact > 8f) {
                    shake = max(shake, 0.6f)
                    audio.thump()
                    val g0 = track.hAt(px, pz)
                    for (k in 0 until 8) {
                        emit(0, px, g0 + 0.4f, pz, (rnd.nextFloat() - 0.5f) * 8f, 1f + rnd.nextFloat() * 2f, (rnd.nextFloat() - 0.5f) * 8f, 0.9f, 1f)
                    }
                }
                if (impact > 18f) damage = min(100f, damage + (impact - 18f) * 0.8f / carHp[carIdx])
            }
        }
        val air = inAir

        // surface under the wheels
        prevSurface = surface
        surface = if (trackKind == 1) 3 else 0
        if (latDist > track.half + 1.3f) surface = 1
        val wd = world
        if (wd != null) {
            for (c in wd.water) {
                val dx = px - c[0]
                val dz = pz - c[1]
                if (dx * dx + dz * dz < c[2] * c[2]) {
                    surface = 2
                    break
                }
            }
        }
        var surfMax = 1f
        var grip = 7.5f
        var extraDrag = 0f
        var accK = 1f
        rough = 0f
        when (surface) {
            0 -> if (rain) grip = 6.2f
            3 -> {
                surfMax = 0.88f
                grip = if (rain) 3.8f else 5f
                accK = 0.92f
                rough = 0.08f
            }
            1 -> {
                surfMax = if (trackKind == 1) 0.6f else 0.5f
                grip = 4.5f
                extraDrag = 0.8f
                accK = 0.8f
                rough = 0.2f
            }
            else -> {
                surfMax = 0.42f
                grip = 3.2f
                extraDrag = 1.6f
                accK = 0.7f
                rough = 0.12f
            }
        }
        if (carIdx == 2 && surface != 0) surfMax = min(1f, surfMax * 1.18f)
        grip *= carGrip[carIdx]
        grip *= 1f - 0.22f * tyre / 100f
        if (surface == 2) dirtLvl = min(1f, dirtLvl + dt * 0.4f)
        else if (surface == 3 || surface == 1) dirtLvl = min(1f, dirtLvl + dt * 0.04f)

        // slipstream behind a rival
        slip = false
        if (drive && fs0 > 25f) {
            for (o in racers) {
                if (!o.ai) continue
                val dx = o.x - px
                val dz = o.z - pz
                val fwd = dx * f0x + dz * f0z
                val lat = dx * f0z - dz * f0x
                if (fwd >= 3f && fwd <= 26f && abs(lat) < 2.6f) {
                    slip = true
                    break
                }
            }
        }

        val dmgF = damage / 100f
        var maxV = 62f * (1f + 0.05f * engLvl) * surfMax * (1f - 0.35f * dmgF) * carSpeed[carIdx]
        var acc = 21f * (1f + 0.07f * engLvl) * accK * (1f - 0.25f * dmgF) * carAcc[carIdx]
        if (slip) {
            maxV *= 1.04f
            acc *= 1.1f
        }
        if (padT > 0f) {
            padT -= dt
            maxV *= 1.2f
            acc *= 1.6f
        }
        // automatic gearbox: rpm, shifts with a short power cut, and a torque curve
        val afs = abs(fs0)
        if (shiftT > 0f) shiftT -= dt
        if (fs0 < -1f) {
            gear = 0
        } else {
            if (gear == 0) gear = 1
            val rpmNow = afs / gearTop[gear - 1]
            if (shiftT <= 0f) {
                if (rpmNow > 0.93f && gear < 6) {
                    gear++
                    shiftT = 0.16f
                } else if (gear > 1 && afs < gearTop[gear - 2] * 0.7f) {
                    gear--
                    shiftT = 0.1f
                }
            }
        }
        rpmN = if (gear == 0) 0.25f + min(afs / 14f, 1f) * 0.5f else (afs / gearTop[gear - 1]).coerceIn(0.18f, 1f)
        val tq = 0.8f + 0.35f * (1f - abs(rpmN - 0.78f) * 2.2f).coerceIn(0f, 1f)
        acc *= tq * (if (shiftT > 0f) 0.15f else 1f)

        boosting = drive && nitroIn && gauge > 0.5f
        if (boosting) {
            maxV *= 1.28f
            acc *= 1.9f
            gauge -= 34f * dt
            nitroUsed += dt
        } else {
            gauge += 1.5f * dt
        }
        if (air) {
            acc = 0f
            extraDrag = 0f
            grip = 0.4f
        }

        val steerEff = if (drive) steer * (if (surface == 2) 0.75f else 1f) * (if (air) 0.2f else 1f) else 0f
        val rate = steerEff * 105f * (if (hand > 0.5f) 1.35f else 1f) / (1f + abs(fs0) / 38f)
        yaw -= rate * (fs0 / 7f).coerceIn(-1f, 1f) * dt
        if (damage > 35f) yaw += pullDir * (damage - 35f) / 65f * 4f * dt * (fs0 / 30f).coerceIn(0f, 1f)

        val r = Math.toRadians(yaw.toDouble())
        val fx = sin(r).toFloat()
        val fz = cos(r).toFloat()
        val rx = cos(r).toFloat()
        val rz = -sin(r).toFloat()
        var fs = vx * fx + vz * fz
        var ls = vx * rx + vz * rz

        if (drive && !air) {
            if (brake > 0.1f) {
                fs -= (if (fs > 1f) 42f else 12f) * dt
            } else if (gas > 0.1f || boosting) {
                if (fs < maxV) {
                    val room = (1f - fs / maxV).coerceIn(0f, 1f)
                    fs = min(maxV, fs + acc * (0.2f + 0.8f * room) * dt)
                }
            } else {
                val d = 3.5f * dt
                fs = if (fs > d) fs - d else if (fs < -d) fs + d else 0f
            }
        } else if (!drive) {
            val d = 20f * dt
            fs = if (fs > d) fs - d else if (fs < -d) fs + d else 0f
        }
        if (fs > maxV) fs -= (fs - maxV) * min(1f, 1.5f * dt)
        if (fs < -14f) fs = -14f
        if (extraDrag > 0f) fs -= fs * extraDrag * dt

        // drifting recharges nitro and scores points
        driftNow = drive && !air && abs(ls) > 5f && fs > 20f
        if (driftNow) {
            val driftK = if (carIdx == 1) 1.4f else if (carIdx == 4) 1.25f else 1f
            gauge += min(abs(ls), 14f) * 1.4f * driftK * dt
            driftPts += abs(ls) * fs * 0.12f * dt
            driftTime += dt
        } else driftTime = 0f

        if (hand > 0.5f && fs > 12f && !air) grip = min(grip, 1.6f)
        ls *= exp(-grip * dt)
        if (hand > 0.5f && !air) fs -= fs * 0.2f * dt
        gauge = gauge.coerceIn(0f, cap())

        // tyre wear + skid marks
        if (drive && !air) {
            var wear = 0f
            if (driftNow) wear += 1.6f
            if (hand > 0.5f && fs > 12f) wear += 2.2f
            if (brake > 0.1f && fs > 30f) wear += 0.8f
            wear += abs(steerEff) * min(abs(fs), 60f) / 60f * 0.3f
            if (surface == 3 || surface == 1) wear += 0.2f
            tyre = min(100f, tyre + wear * dt)
            if (tyre > 70f && !tyreWarned) {
                tyreWarned = true
                toast("TYRES WORN - grip reduced")
            }
            if (tyre < 45f) tyreWarned = false
            val sliding = driftNow || (hand > 0.5f && fs > 15f) || (brake > 0.6f && fs > 28f)
            if (sliding && surface != 2) {
                skidAcc += dt
                if (skidAcc > 0.05f) {
                    skidAcc = 0f
                    val ysk = track.hAt(px, pz) + 0.25f
                    val kind = if (trackKind == 1 || surface == 1) 1f else 0f
                    for (side in floatArrayOf(-1.05f, 1.05f)) {
                        val o = skidHead * 5
                        skids[o] = px - fx * 1.45f + rx * side
                        skids[o + 1] = ysk
                        skids[o + 2] = pz - fz * 1.45f + rz * side
                        skids[o + 3] = yaw
                        skids[o + 4] = kind
                        skidHead = (skidHead + 1) % 64
                        if (skidN < 64) skidN++
                    }
                }
            }
        }

        vx = fx * fs + rx * ls
        vz = fz * fs + rz * ls
        px += vx * dt
        pz += vz * dt
        fsNow = fs
        val lon = (fs - fsPrev) / max(dt, 0.001f)
        fsPrev = fs
        pitchBody += ((lon * 0.09f).coerceIn(-3.5f, 3.5f) - pitchBody) * min(1f, 7f * dt)
        braking = drive && brake > 0.1f && fs > 1f
        roll = -steerEff * min(abs(fs), 50f) / 50f * 4f
        fov += ((60f + abs(fs) * 0.12f + (if (boosting) 14f else 0f)) - fov) * min(1f, 5f * dt)
        if (rough > 0f && !air) shake = max(shake, rough * min(1f, abs(fs) / 40f))

        val sp = abs(fs)
        val gy = track.hAt(px, pz)
        if (surface == 2 && prevSurface != 2 && sp > 8f && !air) {
            audio.splash()
            shake = max(shake, 0.5f)
            for (k in 0 until 10) {
                emit(if (k % 2 == 0) 5 else 1, px, gy + 0.5f, pz, (rnd.nextFloat() - 0.5f) * 8f, 3f + rnd.nextFloat() * 4f, (rnd.nextFloat() - 0.5f) * 8f, 0.8f, 0.7f)
            }
        }
        // tyre smoke, dust and mud spray
        if (sp > 6f && !air) {
            val dusty = surface == 3 || surface == 1
            val rate2 = if (surface == 2) 45f else if (driftNow) 40f else if (dusty && sp > 12f) 26f else 0f
            if (rate2 > 0f) {
                emitAcc += rate2 * dt
                while (emitAcc >= 1f) {
                    emitAcc -= 1f
                    val side = if (rnd.nextBoolean()) 1f else -1f
                    val ex = px - fx * 1.7f + rx * side
                    val ez = pz - fz * 1.7f + rz * side
                    val back = -sp * 0.15f
                    val pvx = fx * back + rx * (rnd.nextFloat() - 0.5f) * 3f
                    val pvz = fz * back + rz * (rnd.nextFloat() - 0.5f) * 3f
                    if (surface == 2) emit(if (rnd.nextBoolean()) 5 else 1, ex, gy + 0.4f, ez, pvx, 2f + rnd.nextFloat() * 3.5f, pvz, 0.7f, 0.5f + rnd.nextFloat() * 0.5f)
                    else if (driftNow && surface == 0) emit(2, ex, gy + 0.3f, ez, pvx, 0.5f, pvz, 0.9f, 0.7f)
                    else emit(0, ex, gy + 0.3f, ez, pvx, 1f + rnd.nextFloat(), pvz, 0.9f, 0.7f + rnd.nextFloat() * 0.4f)
                }
            }
        }
        // damaged engine: smoke and fire
        if (damage > 55f) {
            smokeAcc += (if (damage > 85f) 14f else 7f) * dt
            while (smokeAcc >= 1f) {
                smokeAcc -= 1f
                emit(
                    if (damage > 85f && rnd.nextBoolean()) 4 else 3,
                    px + fx * 1.8f, gy + 1.1f + airY, pz + fz * 1.8f,
                    (rnd.nextFloat() - 0.5f), 1.8f, (rnd.nextFloat() - 0.5f), 1.1f, 0.6f
                )
            }
        }
    }
    // ---------- adaptive AI ----------
    private fun updateAI(dt: Float) {
        val n = track.n
        val playerTotal = player.lap * n + player.idx.toFloat()
        player.offset = (px - track.xs[pIdx]) * track.tz[pIdx] - (pz - track.zs[pIdx]) * track.tx[pIdx]
        val terrainK = if (trackKind == 1) 0.88f else 1f
        val wd = world
        for (r in racers) {
            if (!r.ai) continue
            if (st == St.COUNTDOWN) continue
            val me = r.lap * n + r.prog
            val i = r.prog.toInt() % n
            val cur = track.curv[track.wrap(i + 6)]
            val cornerK = when (r.style) {
                2 -> 0.62f
                3 -> 0.42f
                1 -> 0.45f
                else -> 0.5f
            }
            var target = r.maxV * terrainK * (1f - cornerK * cur)
            if (r.finished) target = 30f

            // adapt to how the player is doing: push harder when the player leads, ease off when far behind
            val want = ((playerTotal - me) / 40f).coerceIn(-1f, 1f)
            r.adapt += (want - r.adapt) * min(1f, dt * 0.6f)
            if (!r.finished) target *= 1f + (0.05f + 0.05f * r.aggr) * r.adapt

            // mistakes under pressure in corners
            if (r.mistakeT > 0f) {
                r.mistakeT -= dt
                target *= 0.75f
            } else if (cur > 0.55f && rnd.nextFloat() < dt * 0.25f * (1.1f - effSkill())) {
                r.mistakeT = 1.2f
            }

            // find the car ahead and behind
            var ahead: Racer? = null
            var aheadGap = 1e9f
            var behind: Racer? = null
            var behindGap = 1e9f
            for (o in racers) {
                if (o === r) continue
                val g = o.total(n) - me
                if (g > 0f) {
                    if (g < aheadGap) {
                        aheadGap = g
                        ahead = o
                    }
                } else if (-g < behindGap) {
                    behindGap = -g
                    behind = o
                }
            }
            var desired = sin(time * 0.35f + r.seed) * 3f
            if (ahead != null && aheadGap < 5f && abs(ahead.offset - r.offset) < 3.6f) {
                // overtake on the other side, aggressive drivers aim at the player instead
                desired = if (ahead.offset > 0f) ahead.offset - 4.8f else ahead.offset + 4.8f
                if (r.aggr > 0.7f && !ahead.ai && aheadGap < 3f) desired = ahead.offset
                target *= 1.03f
            }
            if (aheadGap < 4f) target *= 1.04f  // slipstream
            if (behind != null && behindGap < 4f && r.aggr > 0.5f && !behind.ai) desired = behind.offset  // block
            val lim = track.half - 2.5f
            desired = desired.coerceIn(-lim, lim)
            r.offset += (desired - r.offset) * min(1f, 2.5f * dt)

            // AI nitro on straights
            if (r.nitroT > 0f) {
                r.nitroT -= dt
                target *= 1.16f
            } else if (r.nitroCd > 0f) {
                r.nitroCd -= dt
            } else if (cur < 0.12f && !r.finished && (ahead != null || effSkill() > 0.8f) && rnd.nextFloat() < dt * 0.6f) {
                r.nitroT = 2.4f
                r.nitroCd = 11f
            }

            // water slows AI too
            if (wd != null) {
                for (c in wd.water) {
                    val dx = r.x - c[0]
                    val dz = r.z - c[1]
                    if (dx * dx + dz * dz < c[2] * c[2]) {
                        target *= 0.5f
                        break
                    }
                }
            }

            val dv = (target - r.speed).coerceIn(-25f * dt, 16f * dt)
            r.speed += dv
            r.prog += r.speed * dt / track.ds
            if (r.prog >= n) {
                r.prog -= n
                r.lap++
                if (!r.finished && r.lap > cfg.laps) {
                    r.finished = true
                    r.finishTime = raceTime
                }
            }
            track.place(r.prog, r.offset, tmpF)
            r.x = tmpF[0]
            r.z = tmpF[1]
            r.yaw = tmpF[2]
        }
    }

    private fun updateCamera(dt: Float) {
        val follow = st == St.COUNTDOWN || st == St.RACING || st == St.PAUSED
        val gy = track.hAt(px, pz)
        if (follow) {
            var d = yaw - camYaw
            while (d > 180f) d -= 360f
            while (d < -180f) d += 360f
            camYaw += d * min(1f, 6f * dt)
            val rr = Math.toRadians(camYaw.toDouble())
            val fx = sin(rr).toFloat()
            val fz = cos(rr).toFloat()
            when (camMode) {
                0 -> tmpV.set(px - fx * 8f, gy + 3.2f + airY * 0.5f, pz - fz * 8f)
                1 -> tmpV.set(px - fx * 14f, gy + 5.5f + airY * 0.5f, pz - fz * 14f)
                else -> tmpV.set(px + fx * 0.4f, gy + 1.4f + airY, pz + fz * 0.4f)
            }
            if (camMode != 2) tmpV.y = max(tmpV.y, track.hAt(tmpV.x, tmpV.z) + 1.8f)
            cam.position.lerp(tmpV, min(1f, 14f * dt))
            if (shake > 0f && camShake) {
                cam.position.add((rnd.nextFloat() - 0.5f) * shake, (rnd.nextFloat() - 0.5f) * shake * 0.6f, (rnd.nextFloat() - 0.5f) * shake)
            }
            cam.up.set(0f, 1f, 0f)
            val look = if (camMode == 2) 20f else 8f
            cam.lookAt(px + fx * look, gy + 1.2f + airY * 0.7f, pz + fz * look)
        } else {
            val ang = time * 0.35f
            val rad = if (st == St.GARAGE) 7f else 11f
            cam.position.set(px + sin(ang) * rad, gy + 3.2f, pz + cos(ang) * rad)
            cam.up.set(0f, 1f, 0f)
            cam.lookAt(px, gy + 1f, pz)
            fov += (60f - fov) * min(1f, 5f * dt)
        }
        cam.fieldOfView = fov
        cam.update()
    }
    // =====================================================================
    // 3D rendering
    private fun render3D() {
        mbatch.begin(cam)
        worldInst?.let { mbatch.render(it, env) }
        if (!lowFx && skidN > 0) {
            for (k in 0 until skidN) {
                val o = k * 5
                val si = skidInsts[skids[o + 4].toInt()]
                si.transform.setToRotation(Vector3.Y, skids[o + 3]).setTranslation(skids[o], skids[o + 1], skids[o + 2])
                mbatch.render(si, env)
            }
        }
        for (r in racers) {
            val gy = track.hAt(r.x, r.z)
            val rad = Math.toRadians(r.yaw.toDouble())
            val fx = sin(rad).toFloat()
            val fz = cos(rad).toFloat()
            val rx = cos(rad).toFloat()
            val rz = -sin(rad).toFloat()
            var pitch = 0f
            var slopeRoll = 0f
            if (trackKind == 1) {
                val hf = track.hAt(r.x + fx * 2f, r.z + fz * 2f)
                val hb = track.hAt(r.x - fx * 2f, r.z - fz * 2f)
                pitch = Math.toDegrees(atan2((hf - hb).toDouble(), 4.0)).toFloat()
                val hr = track.hAt(r.x + rx * 1.2f, r.z + rz * 1.2f)
                val hl = track.hAt(r.x - rx * 1.2f, r.z - rz * 1.2f)
                slopeRoll = Math.toDegrees(atan2((hr - hl).toDouble(), 2.4)).toFloat()
            }
            var bob = 0f
            var lift = 0f
            if (!r.ai) {
                if (rough > 0f && st == St.RACING && !inAir) bob = sin(time * 37f) * 0.04f * rough * 10f * min(1f, abs(fsNow) / 30f)
                if (inAir) {
                    lift = airY
                    pitch += (airV * 1.0f).coerceIn(-20f, 20f)
                }
                pitch += pitchBody
            }
            val tiltD = if (!r.ai && damage > 55f) (damage - 55f) / 45f * 3.5f * pullDir else 0f
            val t = r.gfx.inst.transform
            t.setToRotation(Vector3.Y, r.yaw)
            t.rotate(Vector3.X, -pitch)
            t.rotate(Vector3.Z, slopeRoll + (if (!r.ai) roll else 0f) + tiltD)
            t.setTranslation(r.x, gy + 0.14f + bob + lift, r.z)
            if (!r.ai) {
                val dm = damage / 100f
                t.scale(carSx[carIdx], carSy[carIdx] * (1f - 0.05f * dm), carSz[carIdx] * (1f - 0.04f * dm))
            }
            val oi = r.gfx.oinst
            if (oi != null) oi.transform.set(t)
            mbatch.render(r.gfx.inst, env)
            if (oi != null && quality == 1 && !(lowFx && r.ai)) mbatch.render(oi, env)
            val ki = r.gfx.kinst
            if (ki != null) {
                ki.transform.set(t)
                mbatch.render(ki, env)
            }
            if (!r.ai) {
                val gi = r.gfx.ginst
                if (gi != null) {
                    gi.transform.set(t)
                    mbatch.render(gi, env)
                    if (glassStage >= 1) {
                        val ci = crackInsts[min(glassStage, 3) - 1]
                        ci.transform.set(t)
                        mbatch.render(ci, env)
                    }
                }
                if (gi == null && r.gfx.kind >= 0 && glassStage >= 1) {
                    val ci = crackInstsM[r.gfx.kind * 3 + min(glassStage, 3) - 1]
                    ci.transform.set(t)
                    mbatch.render(ci, env)
                }
                if (braking) {
                    brakeInst.transform.set(t)
                    mbatch.render(brakeInst, env)
                }
                if ((curTod() != 0 || rain) && st != St.PAUSED) {
                    beamInst.transform.set(t)
                    mbatch.render(beamInst, env)
                }
            }
            shadowInst.transform.setToRotation(Vector3.Y, r.yaw).setTranslation(r.x, gy + 0.3f, r.z)
            mbatch.render(shadowInst, env)
        }
        // ghost of your best lap (time trial)
        val gd = ghostData[trackKind]
        if (cfg.trial && gd != null && st == St.RACING && pLap >= 1 && !playerFinished) {
            val gt = (raceTime - lapStart) / 0.1f
            val i0 = gt.toInt()
            val cnt = gd.size / 3
            if (i0 >= 0 && i0 + 1 < cnt) {
                val f = gt - i0
                val gx = gd[i0 * 3] + (gd[i0 * 3 + 3] - gd[i0 * 3]) * f
                val gz = gd[i0 * 3 + 1] + (gd[i0 * 3 + 4] - gd[i0 * 3 + 1]) * f
                var dy = gd[i0 * 3 + 5] - gd[i0 * 3 + 2]
                while (dy > 180f) dy -= 360f
                while (dy < -180f) dy += 360f
                val gyaw = gd[i0 * 3 + 2] + dy * f
                ghostInst.transform.setToRotation(Vector3.Y, gyaw).setTranslation(gx, track.hAt(gx, gz) + 0.14f, gz)
                mbatch.render(ghostInst, env)
            }
        }
        if (boosting && st != St.PAUSED) {
            flameInst.transform.set(player.gfx.inst.transform).scale(1f, 1f, 0.9f + rnd.nextFloat() * 0.3f)
            mbatch.render(flameInst, env)
        }
        val w = world
        if (w != null) {
            for (p in w.pickups) {
                if (p[2] > 0f) continue
                val inst = if (p[3] > 0.5f) repairInst else pickupInst
                inst.transform.setToRotation(Vector3.Y, time * 90f).setTranslation(p[0], track.hAt(p[0], p[1]) + 0.3f, p[1])
                mbatch.render(inst, env)
            }
        }
        for (p in parts) {
            val ty = p[9].toInt()
            val f = p[6] / p[7]
            val s = if (ty == 0 || ty == 2 || ty == 3) p[8] * (0.6f + 0.9f * (1f - f)) else p[8] * (0.4f + 0.6f * f)
            val inst = puffInsts[ty]
            if (ty >= 6) inst.transform.setToTranslation(p[0], p[1], p[2]).rotate(Vector3.X, p[6] * 620f + p[8] * 90f).rotate(Vector3.Z, p[6] * 410f).scale(s, s, s)
            else inst.transform.setToTranslation(p[0], p[1], p[2]).scale(s, s, s)
            mbatch.render(inst, env)
        }
        mbatch.end()
    }
    // =====================================================================
    // UI helpers
    private fun rect(x: Float, y: Float, w: Float, h: Float, c: Color, a: Float = c.a) {
        sb.setColor(c.r, c.g, c.b, a)
        sb.draw(white, x, y, w, h)
    }

    private fun text(s: String, x: Float, y: Float, scale: Float, c: Color, align: Int = Align.left, shadow: Boolean = true) {
        font.data.setScale(scale)
        val w = 1400f
        val xx = when (align) {
            Align.center -> x - w / 2f
            Align.right -> x - w
            else -> x
        }
        if (shadow) {
            font.setColor(0f, 0f, 0f, 0.6f)
            font.draw(sb, s, xx + 2f, y - 2f, w, align, false)
        }
        font.setColor(c.r, c.g, c.b, c.a)
        font.draw(sb, s, xx, y, w, align, false)
    }

    private fun inRect(p: Vector2, x: Float, y: Float, w: Float, h: Float): Boolean =
        p.x >= x && p.x <= x + w && p.y >= y && p.y <= y + h

    private fun button(label: String, x: Float, y: Float, w: Float, h: Float, accent: Color = CYAN, scale: Float = 1.8f): Boolean {
        val hover = inRect(mp, x, y, w, h)
        rect(x - 3f, y - 3f, w + 6f, h + 6f, accent, if (hover) 1f else 0.75f)
        rect(x, y, w, h, if (hover) BTN_HI else BTN)
        text(label, x + w / 2f, y + h / 2f + 7.5f * scale, scale, WHITE, Align.center)
        if (tap && inRect(tp, x, y, w, h)) {
            tap = false
            audio.beep(880f, 0.05f)
            return true
        }
        return false
    }

    private fun drawWeatherFx(w: Float, h: Float) {
        if (rain) {
            for (k in 0 until 100) {
                val sx = (k * 131f) % w
                val sy = (k * 57f + time * (700f + (k % 5) * 90f)) % (h + 60f)
                sb.setColor(0.8f, 0.9f, 1f, 0.35f)
                sb.draw(whiteReg, sx, h - sy, 0f, 0f, 2f, 22f, 1f, 1f, 10f)
            }
        } else if (trackKind == 0) {
            // drifting sakura petals
            for (k in 0 until 30) {
                val x = ((k * 83.7f + time * (20f + (k % 7) * 6f)) % (w + 80f)) - 40f + sin(time + k) * 20f
                val y = h - (((k * 61.3f + time * (35f + (k % 5) * 10f)) % (h + 60f)))
                sb.setColor(1f, 0.75f, 0.85f, 0.8f)
                sb.draw(whiteReg, x, y, 0f, 0f, 9f, 6f, 1f, 1f, time * 40f + k * 30f)
            }
        }
    }

    // =====================================================================
    private fun drawUi(dt: Float) {
        val w = ui.worldWidth
        val h = ui.worldHeight
        val cx = w / 2f
        if (st != St.PAUSED) drawWeatherFx(w, h)
        when (st) {
            St.MENU -> {
                text("WHITEKID RACER", 60f, h - 40f, 5f, CYAN)
                text("JAPAN EDITION 2.0 - ANIME RACING", 64f, h - 110f, 1.7f, PINK)
                text("COINS  $coins", w - 50f, h - 50f, 2.4f, YELLOW, Align.right)
                if (bestLaps[0] > 0f) text("BEST LAP  " + fmt(bestLaps[0]), w - 50f, h - 95f, 1.5f, WHITE, Align.right)
                if (bestLaps[1] > 0f) text("RALLY LAP  " + fmt(bestLaps[1]), w - 50f, h - 125f, 1.5f, WHITE, Align.right)
                val by = h * 0.6f
                sb.setColor(1f, 1f, 1f, 1f)
                sb.draw(logoTex, w - 380f, h * 0.2f + sin(time * 1.5f) * 6f, 320f, 320f)
                if (button("QUICK RACE", 40f, by, 260f, 62f, PINK, 1.5f)) {
                    champ = false
                    startRace(menuCfg)
                }
                if (button("OFF-ROAD RALLY", 320f, by, 260f, 62f, ORANGE, 1.5f)) {
                    champ = false
                    startRace(rallyCfg)
                }
                if (button("NEON HARBOR", 600f, by, 260f, 62f, PINK, 1.5f)) {
                    champ = false
                    startRace(harborCfg)
                }
                if (button("TIME TRIAL", 40f, by - 76f, 260f, 62f, CYAN, 1.5f)) st = St.TRIAL
                if (button("CHAMPIONSHIP", 320f, by - 76f, 260f, 62f, YELLOW, 1.5f)) startChamp()
                if (button("MISSIONS", 600f, by - 76f, 260f, 62f, CYAN, 1.5f)) st = St.MISSIONS
                if (button("GARAGE", 40f, by - 152f, 260f, 62f, CYAN, 1.5f)) st = St.GARAGE
                if (button("STATS", 320f, by - 152f, 260f, 62f, CYAN, 1.5f)) st = St.STATS
                if (button("SETTINGS", 600f, by - 152f, 260f, 62f, CYAN, 1.5f)) st = St.SETTINGS
                text(tips[(time / 6f).toInt() % tips.size], cx, 80f, 1.3f, CYAN, Align.center)
                text("t.me/whitekidtechzw  -  Whitekid Tech", cx, 40f, 1.3f, WHITE, Align.center)
            }
            St.MISSIONS -> {
                text("MISSIONS", cx, h - 30f, 4f, CYAN, Align.center)
                for (i in missions.indices) {
                    val m = missions[i]
                    val col = i / 6
                    val row = i % 6
                    val x = if (col == 0) cx - 600f else cx + 40f
                    val y = h - 190f - row * 88f
                    val hov = inRect(mp, x, y, 560f, 80f)
                    rect(x - 3f, y - 3f, 566f, 86f, if (done[i]) GREEN else if (m.kind == 1) ORANGE else PINK, 0.8f)
                    rect(x, y, 560f, 80f, if (hov) BTN_HI else BTN)
                    text(m.title, x + 15f, y + 72f, 1.8f, WHITE)
                    text(m.desc, x + 15f, y + 36f, 1.15f, CYAN)
                    if (done[i]) text("DONE", x + 545f, y + 55f, 1.8f, GREEN, Align.right)
                    else text("+" + m.reward, x + 545f, y + 55f, 1.8f, YELLOW, Align.right)
                    if (tap && inRect(tp, x, y, 560f, 80f)) {
                        tap = false
                        champ = false
                        startRace(RaceCfg(m.laps, m.ai, m.skill, m, m.kind))
                        return
                    }
                }
                if (button("BACK", 30f, h - 90f, 160f, 60f, PINK, 1.6f)) st = St.MENU
            }
            St.GARAGE -> drawGarage(w, h)
            St.SETTINGS -> drawSettings(w, h)
            St.TRIAL -> drawTrial(w, h)
            St.STATS -> drawStats(w, h)
            St.COUNTDOWN, St.RACING, St.PAUSED -> {
                drawHud(w, h)
                if (st == St.COUNTDOWN) text(tips[(time / 5f).toInt() % tips.size], cx, h * 0.3f, 1.5f, CYAN, Align.center)
                if (st == St.PAUSED) {
                    rect(0f, 0f, w, h, DIM, 0.55f)
                    text("PAUSED", cx, h * 0.8f, 5f, CYAN, Align.center)
                    if (button("RESUME", cx - 180f, h * 0.55f, 360f, 70f)) st = if (cdT > 0f) St.COUNTDOWN else St.RACING
                    if (button("RESTART", cx - 180f, h * 0.55f - 85f, 360f, 70f, PINK)) startRace(cfg)
                    if (button("QUIT TO MENU", cx - 180f, h * 0.55f - 170f, 360f, 70f, RED)) goMenu()
                }
            }
            St.RESULTS -> drawResults(w, h)
        }
        if (toastT > 0f) text(toastText, cx, h * 0.62f, 2.4f, YELLOW, Align.center)
        if (flash > 0f) rect(0f, 0f, w, h, WHITE, min(0.6f, flash))
        sb.setColor(1f, 1f, 1f, 1f)
    }
    private fun drawGarage(w: Float, h: Float) {
        text("GARAGE", 60f, h - 40f, 4f, CYAN)
        text("COINS  $coins", w - 50f, h - 50f, 2.4f, YELLOW, Align.right)
        for (k in 0 until 6) {
            val x = 60f + (k % 2) * 225f
            val y = h - 180f - (k / 2) * 70f
            val eq = k == carIdx
            val own = ((carOwned shr k) and 1) == 1
            if (button(carNames[k], x, y, 215f, 50f, if (eq) YELLOW else PINK, 1.0f)) {
                if (own) {
                    carIdx = k
                    swapCar()
                } else if (coins >= carPrice[k]) {
                    coins -= carPrice[k]
                    carOwned = carOwned or (1 shl k)
                    carIdx = k
                    swapCar()
                    toast("New car unlocked!")
                    checkAch()
                } else toast("Not enough coins")
                savePrefs()
            }
            text(if (eq) "EQUIPPED" else if (own) "OWNED" else "" + carPrice[k] + " coins", x + 4f, y - 6f, 0.9f, if (eq) YELLOW else WHITE)
        }
        val sx = w - 330f
        val labels = arrayOf("SPEED", "ACCEL", "GRIP", "HEALTH")
        val vals = floatArrayOf(carSpeed[carIdx], carAcc[carIdx], carGrip[carIdx], carHp[carIdx])
        text(carNames[carIdx], sx, h - 150f, 1.5f, YELLOW)
        for (j in 0 until 4) {
            val y = h - 200f - j * 50f
            text(labels[j], sx, y + 22f, 1.2f, WHITE)
            rect(sx, y - 6f, 260f, 12f, DIM, 0.6f)
            rect(sx, y - 6f, 260f * (vals[j] / 1.45f).coerceIn(0f, 1f), 12f, CYAN)
        }
        if (button("NEON: " + neonNames[neonIdx], sx, h - 440f, 260f, 54f, CYAN, 1.2f)) {
            neonIdx = (neonIdx + 1) % 6
            swapCar()
            savePrefs()
        }
        for (i in carColors.indices) {
            val x = 60f + i * 72f
            val y = 265f
            val c = carColors[i]
            val eq = i == colorIdx
            rect(x - 3f, y - 3f, 70f, 70f, if (eq) YELLOW else WHITE, if (eq) 1f else 0.4f)
            rect(x, y, 64f, 64f, c)
            val lab = if (eq) "EQUIPPED" else if (((owned shr i) and 1) == 1) "OWNED" else "" + colorPrice[i]
            text(lab, x + 32f, y - 6f, 0.9f, WHITE, Align.center)
            if (tap && inRect(tp, x, y, 64f, 64f)) {
                tap = false
                if (((owned shr i) and 1) == 1) {
                    colorIdx = i
                    swapCar()
                } else if (coins >= colorPrice[i]) {
                    coins -= colorPrice[i]
                    owned = owned or (1 shl i)
                    colorIdx = i
                    swapCar()
                    toast("New paint unlocked!")
                } else toast("Not enough coins")
                savePrefs()
            }
        }
        val eLab = if (engLvl >= 3) "ENGINE LV 3 (MAX)" else "ENGINE LV $engLvl  -  UPGRADE " + engCost[engLvl]
        if (button(eLab, 60f, 150f, 430f, 70f, PINK, 1.4f)) {
            if (engLvl < 3) {
                if (coins >= engCost[engLvl]) {
                    coins -= engCost[engLvl]
                    engLvl++
                    toast("Engine upgraded!")
                    savePrefs()
                } else toast("Not enough coins")
            }
        }
        val tLab = if (tankLvl >= 3) "NITRO TANK LV 3 (MAX)" else "NITRO TANK LV $tankLvl  -  UPGRADE " + tankCost[tankLvl]
        if (button(tLab, 60f, 65f, 430f, 70f, PINK, 1.4f)) {
            if (tankLvl < 3) {
                if (coins >= tankCost[tankLvl]) {
                    coins -= tankCost[tankLvl]
                    tankLvl++
                    toast("Nitro tank upgraded!")
                    savePrefs()
                } else toast("Not enough coins")
            }
        }
        if (button("BACK", w - 260f, 40f, 220f, 70f, CYAN)) st = St.MENU
    }
    private fun swapCar() {
        playerGfx.dispose()
        playerGfx = makeCar(carColors[colorIdx], carIdx, neonIdx, true)
        glassApplied = -1
        setupGrid(menuCfg)
    }

    private fun setRow(i: Int, label: String, value: String, w: Float, h: Float): Boolean {
        val lx = w / 2f - 620f + (i / 6) * 640f
        val y = h * 0.8f - (i % 6) * 74f
        text(label, lx, y + 38f, 1.7f, WHITE)
        return button(value, lx + 330f, y, 240f, 54f, PINK, 1.5f)
    }

    private fun drawSettings(w: Float, h: Float) {
        val cx = w / 2f
        text("SETTINGS", cx, h - 30f, 4f, CYAN, Align.center)
        val vy = h * 0.8f
        val vx = cx - 620f
        text("MASTER VOLUME", vx, vy + 38f, 1.7f, WHITE)
        if (button("-", vx + 330f, vy, 70f, 54f, CYAN, 1.8f)) {
            vol = (vol - 0.1f).coerceIn(0f, 1f)
            audio.master = vol
            savePrefs()
        }
        text((vol * 100f + 0.5f).toInt().toString() + "%", vx + 450f, vy + 38f, 1.7f, YELLOW, Align.center)
        if (button("+", vx + 500f, vy, 70f, 54f, CYAN, 1.8f)) {
            vol = (vol + 0.1f).coerceIn(0f, 1f)
            audio.master = vol
            savePrefs()
        }
        if (setRow(1, "MUSIC", if (musicOn) "ON" else "OFF", w, h)) {
            musicOn = !musicOn
            audio.musicOn = musicOn
            savePrefs()
        }
        if (setRow(2, "TIME OF DAY", todNames[tod], w, h)) {
            tod = (tod + 1) % 3
            applyTod()
            savePrefs()
        }
        if (setRow(3, "WEATHER", if (rain) "RAIN" else "CLEAR", w, h)) {
            rain = !rain
            applyTod()
            savePrefs()
        }
        if (setRow(4, "GRAPHICS", if (quality == 1) "HIGH" else "LOW", w, h)) {
            quality = 1 - quality
            buildWorld()
            savePrefs()
        }
        if (setRow(5, "DIFFICULTY", diffNames[diff], w, h)) {
            diff = (diff + 1) % 3
            savePrefs()
        }
        if (setRow(6, "FPS COUNTER", if (showFps) "ON" else "OFF", w, h)) {
            showFps = !showFps
            savePrefs()
        }
        val capLab = if (touchUi) (if (fpsCap == 0) "30" else "60") else fpsCapNames[fpsCap]
        if (setRow(7, "FPS LIMIT", capLab, w, h)) {
            fpsCap = if (touchUi) (if (fpsCap == 0) 1 else 0) else (fpsCap + 1) % 5
            applyFpsSettings()
            savePrefs()
        }
        if (setRow(8, "AUTO QUALITY", if (autoQ) "ON" else "OFF", w, h)) {
            autoQ = !autoQ
            if (!autoQ) lowFx = false
            savePrefs()
        }
        if (setRow(9, "SPEED UNITS", if (useMph) "MPH" else "KM/H", w, h)) {
            useMph = !useMph
            savePrefs()
        }
        if (setRow(10, "CAMERA SHAKE", if (camShake) "ON" else "OFF", w, h)) {
            camShake = !camShake
            savePrefs()
        }
        if (touchUi) {
            if (setRow(11, "TILT STEERING", tiltNames[tiltMode], w, h)) {
                tiltMode = (tiltMode + 1) % 3
                savePrefs()
            }
        } else if (setRow(11, "VSYNC", if (vsync) "ON" else "OFF", w, h)) {
            vsync = !vsync
            applyFpsSettings()
            savePrefs()
        }
        text("Keys: WASD/Arrows drive, SHIFT nitro, SPACE drift, C camera, R reset, P pause, M music, F fps", cx, 100f, 1.2f, WHITE, Align.center)
        if (button("BACK", cx - 110f, 20f, 220f, 56f, CYAN, 1.6f)) st = St.MENU
    }
    private fun drawResults(w: Float, h: Float) {
        val cx = w / 2f
        rect(cx - 380f, 60f, 760f, h - 120f, DIM, 0.75f)
        if (champ) {
            text("ROUND " + (champRound + 1) + "/4   -   P$finishPos", cx, h - 75f, 3.4f, YELLOW, Align.center)
            val order = (0 until champNames.size).sortedByDescending { champPts[it] }
            for (i in order.indices) {
                val k = order[i]
                val y = h - 170f - i * 42f
                val col = if (k == 0) YELLOW else WHITE
                text("" + (i + 1) + ".  " + champNames[k], cx - 330f, y, 1.9f, col)
                text("+" + champGain[k] + "   " + champPts[k] + " pts", cx + 330f, y, 1.9f, col, Align.right)
            }
        } else {
            val title = if (cfg.trial) "TIME TRIAL" else if (finishPos == 1) "VICTORY!" else "FINISHED  P$finishPos"
            text(title, cx, h - 75f, 4.5f, if (finishPos == 1) YELLOW else CYAN, Align.center)
            for (i in standings.indices) {
                val r = standings[i]
                val y = h - 170f - i * 42f
                val col = if (!r.ai) YELLOW else WHITE
                text("" + (i + 1) + ".  " + r.name, cx - 330f, y, 1.9f, col)
                text(if (r.finished) fmt(r.finishTime) else "racing", cx + 330f, y, 1.9f, col, Align.right)
            }
        }
        text("Reward: +$coinsEarned coins", cx, 290f, 2f, YELLOW, Align.center)
        text("Car health " + (100f - damage).toInt() + "%   |   Drift points " + driftPts.toInt(), cx, 252f, 1.5f, WHITE, Align.center)
        text("Top speed " + raceTop.toInt() + " km/h  |  Crashes $raceCrashes  |  Windows " + glassNames[glassStage], cx, 220f, 1.4f, WHITE, Align.center)
        if (bestLapRace > 0f) text("Best lap: " + fmt(bestLapRace), cx, 188f, 1.5f, CYAN, Align.center)
        if (missionDone) text("MISSION COMPLETE!", cx, 158f, 2f, GREEN, Align.center)
        if (champ) {
            if (champRound < 3) {
                if (button("NEXT ROUND", cx - 340f, 80f, 320f, 65f, PINK)) {
                    champRound++
                    startRace(champCfgs[champRound])
                }
            } else {
                if (button("FINISH", cx - 340f, 80f, 320f, 65f, YELLOW)) {
                    val order = (0 until champNames.size).sortedByDescending { champPts[it] }
                    val rank = order.indexOf(0) + 1
                    val bonus = when (rank) {
                        1 -> 2000
                        2 -> 1200
                        3 -> 800
                        else -> 300
                    }
                    coins += bonus
                    if (rank == 1) statTrophies++
                    checkAch()
                    savePrefs()
                    toast("Championship rank $rank  +$bonus coins")
                    goMenu()
                }
            }
        } else {
            if (button("RACE AGAIN", cx - 340f, 80f, 320f, 65f, PINK)) startRace(cfg)
        }
        if (button("MENU", cx + 20f, 80f, 320f, 65f, CYAN)) goMenu()
    }
    private fun drawHud(w: Float, h: Float) {
        val cx = w / 2f
        val kmh = abs(fsNow) * 3.6f

        // anime speed lines
        val intensity = if (boosting || padT > 0f) 1f else ((kmh - 150f) / 100f).coerceIn(0f, 0.5f)
        if (intensity > 0.01f) {
            for (k in 0 until 22) {
                val ph = (k * 0.37f + time * (1.5f + intensity)) % 1f
                val a = k * (360f / 22f) + (k % 3) * 3f
                val rad = Math.toRadians(a.toDouble())
                val r1 = 300f + ph * 300f
                val len = 60f + ph * 180f
                sb.setColor(1f, 1f, 1f, 0.35f * intensity * (1f - ph))
                sb.draw(
                    whiteReg, cx + cos(rad).toFloat() * r1, h / 2f + sin(rad).toFloat() * r1 * 0.7f,
                    0f, 0f, len, 3f, 1f, 1f, a
                )
            }
        }

        if (camMode == 2) drawCockpit(w, h)

        // top-left info
        val pos = rankOf(player)
        rect(20f, h - 135f, 235f, 115f, DIM, 0.5f)
        text("LAP " + max(1, min(pLap, cfg.laps)) + "/" + cfg.laps, 35f, h - 28f, 2f, YELLOW)
        text("POS $pos/" + racers.size, 35f, h - 63f, 2f, CYAN)
        text("TIME " + fmt(max(0f, raceTime)), 35f, h - 98f, 1.5f, WHITE)
        val m = cfg.mission
        if (champ) text("CHAMPIONSHIP ROUND " + (champRound + 1) + "/4", 35f, h - 150f, 1.2f, YELLOW)
        else if (cfg.trial) text("TIME TRIAL  best " + (if (bestLaps[trackKind] > 0f) fmt(bestLaps[trackKind]) else "--"), 35f, h - 150f, 1.2f, CYAN)
        else if (m != null) text("MISSION: " + m.title, 35f, h - 150f, 1.2f, PINK)

        drawCarStatus(20f, h - 370f)

        // pause, reset + minimap
        if (button("II", w - 90f, h - 90f, 70f, 70f, PINK, 2f)) st = St.PAUSED
        if (touchUi) {
            if (button("R", w - 170f, h - 90f, 70f, 70f, ORANGE, 2f)) resetCar()
        }
        drawMinimap(w - 250f, h - 280f, 230f, 170f)

        // two commentators
        if (comT > 0f) {
            val showB = comB.isNotEmpty() && comAge > 2.4f
            val bh = if (showB) 78f else 42f
            rect(270f, h - 25f - bh, w - 540f, bh, DIM, 0.6f)
            text("$comAName: $comA", 282f, h - 34f, 1.2f, if (comAName == "RIKA") PINK else CYAN)
            if (showB) text("$comBName: $comB", 282f, h - 68f, 1.2f, if (comBName == "RIKA") PINK else CYAN)
        }

        // surface, slipstream, drift, air, boost, wrong way
        if (slip) text("SLIPSTREAM", cx, 248f, 1.3f, CYAN, Align.center)
        if (surface != 0) text(surfNames[surface], cx, 222f, 1.4f, if (surface == 2) ORANGE else YELLOW, Align.center)
        if (driftNow) text("DRIFT  " + driftPts.toInt() + "   +NITRO", cx, h * 0.45f, 2.2f, PINK, Align.center)
        if (inAir) text("AIR TIME  " + String.format(java.util.Locale.US, "%.1f", airTime) + " s", cx, h * 0.52f, 2.2f, YELLOW, Align.center)
        if (padT > 0f) text("BOOST!", cx, h * 0.58f, 2.6f, CYAN, Align.center)
        if (wrongWay && (time * 4f).toInt() % 2 == 0) text("WRONG WAY!", cx, h * 0.62f, 4f, RED, Align.center)

        // speed, gear, nitro, health
        val gearS = if (gear == 0) "R" else gear.toString()
        val shown = if (useMph) kmh * 0.621371f else kmh
        text(shown.toInt().toString(), cx, 200f, 5f, WHITE, Align.center)
        text(if (useMph) "MPH" else "KM/H", cx, 133f, 1.4f, CYAN, Align.center)
        text("GEAR $gearS", cx - 205f, 133f, 1.3f, ORANGE)
        rect(cx - 200f, 104f, 400f, 9f, DIM, 0.6f)
        val redline = rpmN > 0.93f && (time * 14f).toInt() % 2 == 0
        rect(cx - 200f, 104f, 400f * rpmN, 9f, if (redline) WHITE else if (rpmN > 0.93f) RED else if (rpmN > 0.8f) YELLOW else GREEN)
        rect(cx - 200f, 84f, 400f, 14f, DIM, 0.6f)
        rect(cx - 200f, 84f, 400f * min(1f, kmh / 300f), 14f, if (boosting) PINK else CYAN)
        rect(cx - 200f, 60f, 400f, 14f, DIM, 0.6f)
        rect(cx - 200f, 60f, 400f * (gauge / cap()), 14f, YELLOW)
        text("NITRO", cx + 210f, 76f, 1.1f, YELLOW)
        val hp = ((100f - damage) / 100f).coerceIn(0f, 1f)
        rect(cx - 200f, 36f, 400f, 14f, DIM, 0.6f)
        rect(cx - 200f, 36f, 400f * hp, 14f, if (hp > 0.6f) GREEN else if (hp > 0.3f) YELLOW else RED)
        text("HEALTH", cx + 210f, 52f, 1.1f, GREEN)

        if (st == St.COUNTDOWN || raceTime < 1f) {
            val nn = ceil(cdT.toDouble()).toInt()
            for (k in 0 until 3) {
                val lit = st != St.COUNTDOWN || k < 4 - nn
                val c = if (st != St.COUNTDOWN) GREEN else RED
                rect(cx - 93f + k * 66f, h * 0.84f - 3f, 56f, 56f, WHITE, 0.4f)
                rect(cx - 90f + k * 66f, h * 0.84f, 50f, 50f, if (lit) c else DIM, if (lit) 1f else 0.7f)
            }
        }
        if (st == St.COUNTDOWN) text(ceil(cdT.toDouble()).toInt().toString(), cx, h * 0.72f, 10f, YELLOW, Align.center)
        else if (raceTime < 1f) text("GO!", cx, h * 0.72f, 10f, GREEN, Align.center)
        if (playerFinished) text("FINISH!", cx, h * 0.72f, 8f, YELLOW, Align.center)

        if (touchUi) {
            val names = arrayOf("<", ">", "GAS", "BRAKE", "NITRO", "DRIFT")
            for (i in 0..5) {
                val r = tRect(i, w)
                val on = when (i) {
                    0 -> steerT < 0f
                    1 -> steerT > 0f
                    2 -> gas > 0f
                    3 -> brake > 0f
                    4 -> nitroIn
                    else -> hand > 0f
                }
                rect(r[0], r[1], r[2], r[3], if (on) PINK else CYAN, if (on) 0.55f else 0.25f)
                text(names[i], r[0] + r[2] / 2f, r[1] + r[3] / 2f + 14f, 2.2f, WHITE, Align.center)
            }
        } else {
            text("WASD/Arrows drive  |  SHIFT nitro  |  SPACE drift  |  C camera  |  R reset  |  P pause", 20f, 28f, 1.1f, WHITE)
        }
    }
    private fun winCol(state: Int): Color = if (state == 0) CYAN else if (state == 1) YELLOW else RED

    private fun drawCarStatus(x: Float, y: Float) {
        rect(x, y, 210f, 110f, DIM, 0.5f)
        val dm = (damage / 100f).coerceIn(0f, 1f)
        val bodyC = if (dm < 0.35f) GREEN else if (dm < 0.7f) YELLOW else RED
        val tw = (tyre / 100f).coerceIn(0f, 1f)
        val tc = if (tw < 0.4f) GREEN else if (tw < 0.7f) YELLOW else RED
        val bx = x + 14f
        val by = y + 14f
        rect(bx + 8f, by, 34f, 82f, bodyC, 0.85f)
        rect(bx, by + 8f, 10f, 18f, tc)
        rect(bx + 40f, by + 8f, 10f, 18f, tc)
        rect(bx, by + 56f, 10f, 18f, tc)
        rect(bx + 40f, by + 56f, 10f, 18f, tc)
        val ws = if (glassStage >= 2) 2 else if (glassStage >= 1) 1 else 0
        val sd = if (glassStage >= 3) 2 else if (glassStage >= 2) 1 else 0
        rect(bx + 13f, by + 50f, 24f, 14f, winCol(ws))
        rect(bx + 10f, by + 32f, 5f, 14f, winCol(sd))
        rect(bx + 35f, by + 32f, 5f, 14f, winCol(sd))
        rect(bx + 13f, by + 14f, 24f, 10f, winCol(sd))
        val tx = x + 78f
        text("BODY " + (100f - damage).toInt() + "%", tx, y + 96f, 1.1f, bodyC)
        text("TYRES " + (100f - tyre).toInt() + "%", tx, y + 70f, 1.1f, tc)
        val gl = if (glassStage == 0) "GLASS OK" else if (glassStage == 1) "GLASS CRACKED" else if (glassStage == 2) "GLASS BREAKING" else "GLASS GONE"
        text(gl, tx, y + 44f, 1.0f, if (glassStage == 0) CYAN else if (glassStage < 3) YELLOW else RED)
        if (damage > 55f) text("ENGINE FAILING", tx, y + 18f, 1.0f, RED)
    }

    private fun drawCockpit(w: Float, h: Float) {
        val cx = w / 2f
        rect(0f, h - 60f, w, 60f, DIM, 0.96f)
        sb.setColor(0.03f, 0.03f, 0.08f, 0.96f)
        sb.draw(whiteReg, w * 0.04f, 0f, 0f, 0f, 90f, h * 1.05f, 1f, 1f, -9f)
        sb.draw(whiteReg, w * 0.96f - 90f, 0f, 90f, 0f, 90f, h * 1.05f, 1f, 1f, 9f)
        rect(0f, 0f, w, h * 0.17f, DIM, 0.97f)
        rect(0f, h * 0.17f, w, 5f, CYAN, 0.5f)
        // steering wheel turns with the steering input
        val wcx = cx + 420f
        val wcy = 20f
        val wr = 165f
        val rot = -steer * 100f
        for (k in 0 until 28) {
            val a = Math.toRadians((k * 360.0 / 28.0) + rot)
            if (k == 7) sb.setColor(1f, 0.3f, 0.7f, 1f) else sb.setColor(0.08f, 0.08f, 0.13f, 1f)
            sb.draw(whiteReg, wcx + cos(a).toFloat() * wr - 9f, wcy + sin(a).toFloat() * wr - 9f, 9f, 9f, 18f, 18f, 1f, 1f, Math.toDegrees(a).toFloat())
        }
        sb.setColor(0.08f, 0.08f, 0.13f, 1f)
        for (sp in 0..2) {
            val ang = rot + (if (sp == 0) 0f else if (sp == 1) 180f else 270f)
            sb.draw(whiteReg, wcx, wcy - 6f, 0f, 6f, wr, 12f, 1f, 1f, ang)
        }
        // wipers in the rain
        if (rain && glassStage < 3) {
            sb.setColor(0f, 0f, 0f, 0.8f)
            sb.draw(whiteReg, cx - 100f, h * 0.17f, 0f, 0f, 9f, h * 0.55f, 1f, 1f, sin(time * 3.2f) * 38f)
        }
        // cracked windscreen
        if (glassStage >= 1) {
            val lines = if (glassStage == 1) 7 else if (glassStage == 2) 16 else 26
            sb.setColor(1f, 1f, 1f, 0.55f)
            for (k in 0 until lines) {
                val ox = if (k % 3 == 0 || glassStage == 1) w * 0.64f else if (k % 3 == 1) w * 0.28f else w * 0.5f
                val oy = if (k % 3 == 0 || glassStage == 1) h * 0.66f else if (k % 3 == 1) h * 0.58f else h * 0.8f
                val ang = ((k * 47 + (k % 5) * 13) % 360).toFloat()
                val len = 90f + ((k * 37) % 170)
                sb.draw(whiteReg, ox, oy, 0f, 1.5f, len, 3f, 1f, 1f, ang)
                val bx = ox + cos(Math.toRadians(ang.toDouble())).toFloat() * len * 0.55f
                val by = oy + sin(Math.toRadians(ang.toDouble())).toFloat() * len * 0.55f
                sb.draw(whiteReg, bx, by, 0f, 1f, len * 0.35f, 2f, 1f, 1f, ang + 38f)
            }
            if (glassStage >= 2) rect(0f, h * 0.17f, w, h * 0.83f, WHITE, if (glassStage == 2) 0.07f else 0.12f)
        }
    }

    private fun effSkill(): Float = (cfg.skill + (diff - 1) * 0.2f).coerceIn(0.2f, 1f)

    private fun resetCar() {
        if (playerFinished) return
        val i = track.nearest(px, pz, pIdx)
        track.place(i.toFloat(), 0f, tmpF)
        px = tmpF[0]
        pz = tmpF[1]
        yaw = tmpF[2]
        camYaw = yaw
        vx = 0f
        vz = 0f
        steer = 0f
        airY = 0f
        airV = 0f
        inAir = false
        pIdx = i
        pitchBody = 0f
        toast("Car reset")
    }

    private fun saveGhost(k: Int) {
        val g = ghostData[k] ?: return
        val sbd = StringBuilder()
        for (i in g.indices) {
            if (i > 0) sbd.append(',')
            sbd.append(Math.round(g[i] * 10f))
        }
        prefs.putString("ghost$k", sbd.toString())
        prefs.flush()
    }

    private fun parseGhost(str: String): FloatArray? {
        return try {
            val p = str.split(",")
            if (p.size < 30 || p.size % 3 != 0) null else FloatArray(p.size) { p[it].trim().toFloat() / 10f }
        } catch (e: Exception) {
            null
        }
    }

    private fun checkAch() {
        val conds = booleanArrayOf(
            statWins >= 1, statTop >= 250f, statDrift >= 3000f, statCrashes >= 40,
            statDist >= 50f, statTrophies >= 1, statAir >= 20f, Integer.bitCount(carOwned) >= 6,
            statShatter >= 1, statHarbor >= 1
        )
        for (i in conds.indices) {
            if (conds[i] && ((ach shr i) and 1) == 0) {
                ach = ach or (1 shl i)
                coins += 250
                toast("ACHIEVEMENT: " + achNames[i] + "  +250")
            }
        }
    }

    private fun applyChampPoints() {
        val tbl = intArrayOf(10, 7, 5, 3, 2, 1)
        for (i in champGain.indices) champGain[i] = 0
        for (i in standings.indices) {
            val k = champNames.indexOf(standings[i].name)
            if (k >= 0) {
                val g = tbl[min(i, 5)]
                champGain[k] = g
                champPts[k] += g
            }
        }
    }

    private fun startChamp() {
        champ = true
        champRound = 0
        for (i in champPts.indices) {
            champPts[i] = 0
            champGain[i] = 0
        }
        startRace(champCfgs[0])
    }

    private fun drawTrial(w: Float, h: Float) {
        val cx = w / 2f
        text("TIME TRIAL", cx, h - 30f, 4f, CYAN, Align.center)
        text("Race the clock against your own ghost. Your best lap is saved automatically.", cx, h - 110f, 1.3f, WHITE, Align.center)
        val b0 = "SAKURA CIRCUIT   best " + (if (bestLaps[0] > 0f) fmt(bestLaps[0]) else "--")
        val b1 = "MUD VALLEY   best " + (if (bestLaps[1] > 0f) fmt(bestLaps[1]) else "--")
        if (button(b0, cx - 300f, h * 0.55f, 600f, 70f, PINK, 1.6f)) {
            champ = false
            startRace(RaceCfg(3, 0, 0.5f, null, 0, true))
        }
        if (button(b1, cx - 300f, h * 0.55f - 90f, 600f, 70f, ORANGE, 1.6f)) {
            champ = false
            startRace(RaceCfg(3, 0, 0.5f, null, 1, true))
        }
        val b2 = "NEON HARBOR   best " + (if (bestLaps[2] > 0f) fmt(bestLaps[2]) else "--")
        if (button(b2, cx - 300f, h * 0.55f - 180f, 600f, 70f, CYAN, 1.6f)) {
            champ = false
            startRace(RaceCfg(3, 0, 0.5f, null, 2, true))
        }
        if (button("BACK", cx - 110f, 40f, 220f, 60f, CYAN, 1.6f)) st = St.MENU
    }

    private fun drawStats(w: Float, h: Float) {
        val cx = w / 2f
        text("STATS", cx, h - 30f, 4f, CYAN, Align.center)
        val lines = arrayOf(
            "Races finished: $statRaces", "Wins: $statWins",
            "Distance: " + String.format(java.util.Locale.US, "%.1f", statDist) + " km",
            "Top speed: " + statTop.toInt() + " km/h", "Drift points: " + statDrift.toInt(),
            "Crashes: $statCrashes", "Air time: " + statAir.toInt() + " s", "Championships won: $statTrophies",
            "Windows shattered: $statShatter"
        )
        for (i in lines.indices) text(lines[i], cx - 600f, h - 150f - i * 56f, 1.8f, WHITE)
        text("ACHIEVEMENTS  (+250 coins each)", cx + 40f, h - 130f, 1.8f, YELLOW)
        for (i in achNames.indices) {
            val got = ((ach shr i) and 1) == 1
            text((if (got) "[X]  " else "[  ]  ") + achNames[i], cx + 40f, h - 185f - i * 48f, 1.5f, if (got) GREEN else WHITE)
        }
        if (button("BACK", 30f, h - 90f, 160f, 60f, PINK, 1.6f)) st = St.MENU
    }

    private fun drawMinimap(x: Float, y: Float, w: Float, h: Float) {
        rect(x, y, w, h, DIM, 0.5f)
        val sx = mapMaxX - mapMinX
        val sz = mapMaxZ - mapMinZ
        val sc = min((w - 20f) / sx, (h - 20f) / sz)
        val ox = x + w / 2f - sx * sc / 2f
        val oy = y + h / 2f - sz * sc / 2f
        var i = 0
        while (i < track.n) {
            rect(ox + (mapMaxX - track.xs[i]) * sc - 1.5f, oy + (track.zs[i] - mapMinZ) * sc - 1.5f, 3f, 3f, WHITE, 0.7f)
            i += 3
        }
        val wd = world
        if (wd != null) {
            for (c in wd.water) rect(ox + (mapMaxX - c[0]) * sc - 2f, oy + (c[1] - mapMinZ) * sc - 2f, 4f, 4f, CYAN, 0.6f)
        }
        for (r in racers) {
            val c = if (r.ai) PINK else YELLOW
            val s = if (r.ai) 7f else 10f
            rect(ox + (mapMaxX - r.x) * sc - s / 2f, oy + (r.z - mapMinZ) * sc - s / 2f, s, s, c)
        }
    }
}
