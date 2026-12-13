package tech.whitekid.racer

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute
import com.badlogic.gdx.graphics.g3d.loader.ObjLoader
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.ConeShapeBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.CylinderShapeBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Procedural cartoon-style 3D models. Everything is generated in code, no asset files needed. */
/** A car loaded from an .obj file (shared between all cars that use it). */
class CarAsset(val model: Model, val paintId: String, val glassId: String, val kind: Int)

object Gfx {
    val ATTR: Long = (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
    private var uid = 0

    /** Underglow / rim colours. Index 5 (NEON_OFF) switches the underglow off. */
    val NEON = arrayOf(
        floatArrayOf(0.1f, 0.9f, 1f), floatArrayOf(1f, 0.3f, 0.72f), floatArrayOf(0.3f, 1f, 0.5f),
        floatArrayOf(0.7f, 0.4f, 1f), floatArrayOf(1f, 0.6f, 0.2f)
    )
    const val NEON_OFF = 5

    fun mat(r: Float, g: Float, b: Float): Material =
        Material(ColorAttribute.createDiffuse(r, g, b, 1f), IntAttribute.createCullFace(GL20.GL_NONE))

    /** Glossy paint / glass: specular highlight from the sun. */
    fun matShiny(r: Float, g: Float, b: Float, shine: Float = 48f): Material =
        Material(
            ColorAttribute.createDiffuse(r, g, b, 1f),
            ColorAttribute.createSpecular(0.9f, 0.9f, 0.95f, 1f),
            FloatAttribute.createShininess(shine),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )

    /** Soft dark patch under houses and trees. */
    fun shadowMat(): Material = Material(
        ColorAttribute.createDiffuse(0f, 0f, 0f, 1f),
        BlendingAttribute(0.3f),
        IntAttribute.createCullFace(GL20.GL_NONE)
    )

    fun glow(r: Float, g: Float, b: Float): Material =
        Material(
            ColorAttribute.createDiffuse(r, g, b, 1f),
            ColorAttribute.createEmissive(r, g, b, 1f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )

    /** Black inflated hull drawn with front-face culling = anime style outline. */
    fun outlineMat(): Material =
        Material(ColorAttribute.createDiffuse(0.02f, 0.02f, 0.06f, 1f), IntAttribute.createCullFace(GL20.GL_FRONT))

    fun tm(x: Float, y: Float, z: Float, yaw: Float = 0f): Matrix4 =
        Matrix4().setToTranslation(x, y, z).rotate(Vector3.Y, yaw)

    fun local(x: Float, z: Float, yaw: Float, lx: Float, ly: Float, lz: Float, by: Float = 0f): Matrix4 =
        Matrix4().setToTranslation(x, by, z).rotate(Vector3.Y, yaw).translate(lx, ly, lz)

    fun water(): Material = Material(
        ColorAttribute.createDiffuse(0.4f, 0.32f, 0.2f, 1f),
        BlendingAttribute(0.78f),
        IntAttribute.createCullFace(GL20.GL_NONE)
    )

    fun np(mb: ModelBuilder, m: Material): MeshPartBuilder =
        mb.part("p" + (uid++), GL20.GL_TRIANGLES, ATTR, m)

    fun boxIn(p: MeshPartBuilder, t: Matrix4, w: Float, h: Float, d: Float) {
        p.setVertexTransform(t)
        BoxShapeBuilder.build(p, w, h, d)
    }

    fun ellIn(p: MeshPartBuilder, t: Matrix4, w: Float, h: Float, d: Float, du: Int = 14, dv: Int = 10) {
        p.setVertexTransform(t)
        SphereShapeBuilder.build(p, w, h, d, du, dv)
    }

    fun cylIn(p: MeshPartBuilder, t: Matrix4, w: Float, h: Float, d: Float, div: Int = 12) {
        p.setVertexTransform(t)
        CylinderShapeBuilder.build(p, w, h, d, div)
    }

    fun coneIn(p: MeshPartBuilder, t: Matrix4, w: Float, h: Float, d: Float, div: Int = 8) {
        p.setVertexTransform(t)
        ConeShapeBuilder.build(p, w, h, d, div)
    }

    private val assets = arrayOfNulls<CarAsset>(2)
    private val assetTried = BooleanArray(2)

    /**
     * kind 0 = Kenney race car (models/raceCarRed.obj), kind 1 = Quaternius sports car (models/SportsCar2.obj).
     * Returns null when the file cannot be loaded, so the game falls back to the built-in procedural cars.
     */
    fun carAsset(kind: Int): CarAsset? {
        if (!assetTried[kind]) {
            assetTried[kind] = true
            try {
                val path = if (kind == 0) "models/raceCarRed.obj" else "models/SportsCar2.obj"
                val m = ObjLoader().loadModel(Gdx.files.internal(path))
                val s = if (kind == 0) 3.4f else 1.18f
                val dy = if (kind == 0) 0.068f else 0.0236f
                for (n in m.nodes) {
                    n.scale.set(s, s, s)
                    n.translation.set(0f, dy, 0f)
                    if (kind == 0) n.rotation.setFromAxis(Vector3.Y, 180f) else n.rotation.idt()
                }
                m.calculateTransforms()
                for (mt in m.materials) mt.remove(ColorAttribute.Ambient)
                val paintId = if (kind == 0) "red" else "White"
                val glassId = if (kind == 0) "glass" else "Windows"
                val paint = m.materials.firstOrNull { it.id == paintId }
                if (paint != null) paint.set(ColorAttribute.createSpecular(0.6f, 0.6f, 0.65f, 1f), FloatAttribute.createShininess(56f))
                assets[kind] = CarAsset(m, paintId, glassId, kind)
            } catch (e: Throwable) {
                assets[kind] = null
            }
        }
        return assets[kind]
    }

    fun disposeAssets() {
        for (i in 0..1) {
            val a = assets[i]
            if (a != null) a.model.dispose()
            assets[i] = null
        }
    }

    /** Body kit that rides on top of a loaded car: wings, ears, horns, splitters and the neon underglow. */
    fun kit(style: Int, neon: Int, dy: Float): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val dark = mat(0.07f, 0.07f, 0.1f)
        val nc = if (neon in 0..4) NEON[neon] else NEON[0]
        when (style) {
            1 -> {
                boxIn(np(mb, mat(0.9f, 0.15f, 0.4f)), tm(0f, 1.85f + dy, -2.2f), 2.7f, 0.1f, 0.9f)
                for (sx in floatArrayOf(-1.3f, 1.3f)) boxIn(np(mb, dark), tm(sx, 1.65f + dy, -2.2f), 0.08f, 0.7f, 1.0f)
            }
            2 -> {
                boxIn(np(mb, dark), tm(0f, 1.9f + dy, -0.4f), 1.5f, 0.1f, 1.8f)
                boxIn(np(mb, dark), tm(0f, 0.6f, 2.35f), 1.8f, 0.25f, 0.2f)
                for (sx in floatArrayOf(-0.5f, -0.17f, 0.17f, 0.5f)) boxIn(np(mb, glow(1f, 0.95f, 0.7f)), tm(sx, 2.0f + dy, 0.2f), 0.24f, 0.14f, 0.2f)
            }
            3 -> {
                boxIn(np(mb, dark), tm(0f, 0.3f, 2.4f), 2.0f, 0.08f, 0.5f)
                boxIn(np(mb, dark), tm(0f, 0.38f, -2.3f), 1.8f, 0.25f, 0.4f)
            }
            4 -> {
                val orange = mat(1f, 0.55f, 0.15f)
                val cream = mat(1f, 0.95f, 0.85f)
                for (sx in floatArrayOf(-0.5f, 0.5f)) {
                    coneIn(np(mb, orange), Matrix4().setToTranslation(sx, 2.0f + dy, 0.5f), 0.45f, 0.7f, 0.3f, 4)
                }
                ellIn(np(mb, orange), tm(0f, 1.55f + dy, -2.3f), 0.6f, 0.45f, 1.2f, 8, 6)
                ellIn(np(mb, orange), tm(0f, 1.75f + dy, -2.75f), 0.55f, 0.4f, 1.1f, 8, 6)
                ellIn(np(mb, cream), tm(0f, 1.9f + dy, -3.2f), 0.45f, 0.35f, 0.8f, 8, 6)
            }
            5 -> {
                val horn = mat(0.95f, 0.1f, 0.12f)
                for (sx in floatArrayOf(-1f, 1f)) {
                    val t = Matrix4().setToTranslation(sx * 0.5f, 1.75f + dy, 0.9f).rotate(Vector3.Z, -sx * 22f)
                    coneIn(np(mb, horn), t, 0.32f, 1.0f, 0.32f, 8)
                }
                boxIn(np(mb, dark), tm(0f, 0.3f, 2.4f), 2.0f, 0.08f, 0.5f)
            }
        }
        if (neon < NEON_OFF) boxIn(np(mb, glow(nc[0], nc[1], nc[2])), tm(0f, 0.12f, 0f), 1.9f, 0.05f, 4.0f)
        boxIn(np(mb, dark), tm(0f, -5f, 0f), 0.01f, 0.01f, 0.01f)
        return mb.end()
    }

    /** Crack lines that sit on the real window surface of a loaded car (see CrackData). */
    fun cracksFor(kind: Int, level: Int): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val p = np(mb, glow(0.95f, 0.98f, 1f))
        val d = CrackData.SEGS[kind]
        var i = 0
        while (i + 6 < d.size) {
            if (d[i].toInt() <= level) {
                val dx = d[i + 4] - d[i + 1]
                val dy = d[i + 5] - d[i + 2]
                val dz = d[i + 6] - d[i + 3]
                val hyp = sqrt(dx * dx + dz * dz)
                val len = sqrt(dx * dx + dy * dy + dz * dz)
                if (len > 0.01f) {
                    val yaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
                    val pitch = Math.toDegrees(atan2((-dy).toDouble(), hyp.toDouble())).toFloat()
                    val t = Matrix4()
                        .setToTranslation((d[i + 1] + d[i + 4]) / 2f, (d[i + 2] + d[i + 5]) / 2f, (d[i + 3] + d[i + 6]) / 2f)
                        .rotate(Vector3.Y, yaw)
                        .rotate(Vector3.X, pitch)
                    boxIn(p, t, 0.04f, 0.04f, len)
                }
            }
            i += 7
        }
        boxIn(p, tm(0f, -5f, 0f), 0.01f, 0.01f, 0.01f)
        return mb.end()
    }

    /**
     * Chunky anime-style car. Front of the car points to +Z.
     * style: 0 Sakura Sprinter, 1 Drift Demon, 2 Mud Beast, 3 Thunder GT, 4 Kitsune RX, 5 Oni Hyper.
     * glass = false leaves the cabin glass out (the player car draws it as a separate, breakable model).
     */
    fun car(r: Float, g: Float, b: Float, outline: Boolean, style: Int = 0, neon: Int = 0, glass: Boolean = true): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val gg = if (outline) 0.09f else 0f
        val body = if (outline) outlineMat() else matShiny(r, g, b, 56f)
        val dark = if (outline) body else mat(0.07f, 0.07f, 0.1f)
        val accent = if (outline) body else mat(r * 0.55f, g * 0.55f, b * 0.55f)
        val glassM = if (outline) body else Material(
            ColorAttribute.createDiffuse(0.45f, 0.85f, 1f, 1f),
            ColorAttribute.createEmissive(0.05f, 0.2f, 0.3f, 1f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )
        val nc = if (neon in 0..4) NEON[neon] else NEON[0]

        ellIn(np(mb, body), tm(0f, 0.78f, 0f), 2.1f + gg, 1.0f + gg, 4.6f + gg)
        boxIn(np(mb, body), tm(0f, 0.5f, 0f), 2.1f + gg, 0.5f + gg, 4.3f + gg)
        if (glass || outline) ellIn(np(mb, glassM), tm(0f, 1.28f, -0.3f), 1.7f + gg, 0.8f + gg, 2.2f + gg)
        ellIn(np(mb, body), tm(0f, 1.58f, -0.4f), 1.3f + gg, 0.3f + gg, 1.7f + gg, 10, 6)
        // spoiler
        boxIn(np(mb, dark), tm(-0.7f, 1.2f, -2.0f), 0.12f + gg, 0.55f + gg, 0.15f + gg)
        boxIn(np(mb, dark), tm(0.7f, 1.2f, -2.0f), 0.12f + gg, 0.55f + gg, 0.15f + gg)
        boxIn(np(mb, accent), tm(0f, 1.5f, -2.15f), 2.2f + gg, 0.12f + gg, 0.7f + gg)

        // per-car body kit
        when (style) {
            1 -> {
                // Drift Demon: twin wing + side skirts
                boxIn(np(mb, accent), tm(0f, 1.85f, -2.2f), 2.7f + gg, 0.1f + gg, 0.9f + gg)
                for (sx in floatArrayOf(-1.3f, 1.3f)) boxIn(np(mb, dark), tm(sx, 1.65f, -2.2f), 0.08f + gg, 0.7f + gg, 1.0f + gg)
                for (sx in floatArrayOf(-1.12f, 1.12f)) boxIn(np(mb, dark), tm(sx, 0.34f, 0f), 0.12f + gg, 0.2f + gg, 3.0f + gg)
            }
            2 -> {
                // Mud Beast: roof rack, bull bar, exhaust stack
                boxIn(np(mb, dark), tm(0f, 1.9f, -0.4f), 1.5f + gg, 0.1f + gg, 1.8f + gg)
                boxIn(np(mb, dark), tm(0f, 0.6f, 2.35f), 1.8f + gg, 0.25f + gg, 0.2f + gg)
                cylIn(np(mb, dark), tm(0.9f, 1.7f, -1.2f), 0.18f + gg, 1.0f + gg, 0.18f + gg, 6)
                if (!outline) for (sx in floatArrayOf(-0.5f, -0.17f, 0.17f, 0.5f)) {
                    boxIn(np(mb, glow(1f, 0.95f, 0.7f)), tm(sx, 2.0f, 0.2f), 0.24f, 0.14f, 0.2f)
                }
            }
            3 -> {
                // Thunder GT: splitter, diffuser, mirrors
                boxIn(np(mb, dark), tm(0f, 0.3f, 2.3f), 2.0f + gg, 0.08f + gg, 0.5f + gg)
                boxIn(np(mb, dark), tm(0f, 0.38f, -2.25f), 1.8f + gg, 0.25f + gg, 0.4f + gg)
                for (sx in floatArrayOf(-1.12f, 1.12f)) boxIn(np(mb, accent), tm(sx, 1.2f, 0.7f), 0.25f + gg, 0.12f + gg, 0.2f + gg)
                if (!outline) for (sx in floatArrayOf(-0.45f, 0.45f)) {
                    boxIn(np(mb, glow(1f, 0.55f, 0.1f)), tm(sx, 0.5f, -2.3f), 0.28f, 0.28f, 0.12f)
                }
            }
            4 -> {
                // Kitsune RX: fox ears and a fluffy fox-tail wing
                val orange = if (outline) body else mat(1f, 0.55f, 0.15f)
                val cream = if (outline) body else mat(1f, 0.95f, 0.85f)
                for (sx in floatArrayOf(-0.5f, 0.5f)) {
                    coneIn(np(mb, orange), Matrix4().setToTranslation(sx, 2.0f, 0.5f), 0.45f + gg, 0.7f + gg, 0.3f + gg, 4)
                }
                ellIn(np(mb, orange), tm(0f, 1.55f, -2.3f), 0.6f + gg, 0.45f + gg, 1.2f + gg, 8, 6)
                ellIn(np(mb, orange), tm(0f, 1.75f, -2.75f), 0.55f + gg, 0.4f + gg, 1.1f + gg, 8, 6)
                ellIn(np(mb, cream), tm(0f, 1.9f, -3.2f), 0.45f + gg, 0.35f + gg, 0.8f + gg, 8, 6)
            }
            5 -> {
                // Oni Hyper: horns, wide fender flares, front lip
                val horn = if (outline) body else mat(0.95f, 0.1f, 0.12f)
                for (sx in floatArrayOf(-1f, 1f)) {
                    val t = Matrix4().setToTranslation(sx * 0.5f, 1.75f, 0.9f).rotate(Vector3.Z, -sx * 22f)
                    coneIn(np(mb, horn), t, 0.32f + gg, 1.0f + gg, 0.32f + gg, 8)
                }
                for (sx in floatArrayOf(-1.15f, 1.15f)) {
                    for (sz in floatArrayOf(1.45f, -1.45f)) boxIn(np(mb, dark), tm(sx, 0.72f, sz), 0.22f + gg, 0.38f + gg, 1.2f + gg)
                }
                boxIn(np(mb, dark), tm(0f, 0.3f, 2.3f), 2.0f + gg, 0.08f + gg, 0.5f + gg)
            }
        }

        // wheels
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sz in floatArrayOf(1.45f, -1.45f)) {
                val t = Matrix4().setToTranslation(sx * 1.05f, 0.48f, sz).rotate(Vector3.Z, 90f)
                cylIn(np(mb, dark), t, 0.96f + gg, 0.42f + gg, 0.96f + gg, 14)
                if (!outline) cylIn(np(mb, glow(nc[0], nc[1], nc[2])), t, 0.55f, 0.46f, 0.55f, 10)
            }
        }
        if (!outline) {
            // big anime eyes as headlights (Oni Hyper has angry red ones)
            for (sx in floatArrayOf(-0.65f, 0.65f)) {
                val eye = if (style == 5) glow(1f, 0.2f, 0.25f) else glow(1f, 1f, 0.85f)
                ellIn(np(mb, eye), tm(sx, 0.85f, 2.15f), 0.55f, 0.45f, 0.3f, 10, 8)
                ellIn(np(mb, mat(0.05f, 0.05f, 0.1f)), tm(sx, 0.85f, 2.3f), 0.22f, 0.28f, 0.1f, 8, 6)
            }
            for (sx in floatArrayOf(-0.7f, 0.7f)) {
                boxIn(np(mb, glow(1f, 0.1f, 0.15f)), tm(sx, 0.85f, -2.28f), 0.5f, 0.22f, 0.1f)
            }
            // realistic details: grille, number plate, door seams, mirrors
            boxIn(np(mb, dark), tm(0f, 0.72f, 2.27f), 1.1f, 0.28f, 0.08f)
            boxIn(np(mb, mat(0.95f, 0.95f, 0.9f)), tm(0f, 0.7f, -2.3f), 0.55f, 0.2f, 0.04f)
            for (sx in floatArrayOf(-1.045f, 1.045f)) {
                boxIn(np(mb, dark), tm(sx, 0.85f, 0.45f), 0.03f, 0.5f, 0.03f)
                boxIn(np(mb, dark), tm(sx, 0.85f, -0.75f), 0.03f, 0.5f, 0.03f)
                if (style != 3) boxIn(np(mb, accent), tm(sx * 1.07f, 1.2f, 0.7f), 0.2f, 0.12f, 0.2f)
            }
            // neon underglow
            if (neon < NEON_OFF) boxIn(np(mb, glow(nc[0], nc[1], nc[2])), tm(0f, 0.14f, 0f), 1.9f, 0.05f, 4.0f)
        }
        return mb.end()
    }

    /** Cabin glass of the player car. Drawn on its own so it can crack, frost over and shatter. */
    fun cabinGlass(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val m = Material(
            ColorAttribute.createDiffuse(0.45f, 0.85f, 1f, 1f),
            ColorAttribute.createEmissive(0.05f, 0.2f, 0.3f, 1f),
            ColorAttribute.createSpecular(1f, 1f, 1f, 1f),
            FloatAttribute.createShininess(90f),
            BlendingAttribute(0.86f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )
        ellIn(np(mb, m), tm(0f, 1.28f, -0.3f), 1.7f, 0.8f, 2.2f)
        return mb.end()
    }

    private fun glassPoint(phi: Float, psi: Float, out: FloatArray) {
        val cp = cos(psi)
        out[0] = cp * sin(phi) * 0.88f
        out[1] = 1.28f + sin(psi) * 0.42f
        out[2] = -0.3f + cp * cos(phi) * 1.14f
    }

    /** White crack lines laid over the cabin glass. level 1 = a few cracks, 3 = spider-webbed everywhere. */
    fun cracks(level: Int): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val p = np(mb, glow(0.95f, 0.98f, 1f))
        val rnd = java.util.Random(7L)
        val impacts = arrayOf(
            floatArrayOf(0.35f, 0.62f), floatArrayOf(1.45f, 0.45f),
            floatArrayOf(-1.4f, 0.5f), floatArrayOf(3.0f, 0.55f)
        )
        val nImp = if (level >= 3) 4 else if (level == 2) 3 else 1
        val lines = 5 + level * 2
        val a0 = FloatArray(3)
        val a1 = FloatArray(3)
        for (i in 0 until nImp) {
            for (l in 0 until lines) {
                var ang = l * 6.2832f / lines + rnd.nextFloat() * 0.4f
                var phi = impacts[i][0]
                var psi = impacts[i][1]
                glassPoint(phi, psi, a0)
                for (seg in 0 until 4) {
                    val step = 0.12f + rnd.nextFloat() * 0.1f
                    phi += cos(ang) * step
                    psi = (psi + sin(ang) * step * 0.7f).coerceIn(0.05f, 1.3f)
                    ang += (rnd.nextFloat() - 0.5f) * 0.5f
                    glassPoint(phi, psi, a1)
                    val dx = a1[0] - a0[0]
                    val dy = a1[1] - a0[1]
                    val dz = a1[2] - a0[2]
                    val hyp = sqrt(dx * dx + dz * dz)
                    val len = sqrt(dx * dx + dy * dy + dz * dz)
                    if (len > 0.01f) {
                        val yaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
                        val pitch = Math.toDegrees(atan2((-dy).toDouble(), hyp.toDouble())).toFloat()
                        val t = Matrix4()
                            .setToTranslation((a0[0] + a1[0]) / 2f, (a0[1] + a1[1]) / 2f, (a0[2] + a1[2]) / 2f)
                            .rotate(Vector3.Y, yaw)
                            .rotate(Vector3.X, pitch)
                        boxIn(p, t, 0.045f, 0.045f, len)
                    }
                    a0[0] = a1[0]
                    a0[1] = a1[1]
                    a0[2] = a1[2]
                }
            }
        }
        return mb.end()
    }

    /** Soft translucent headlight cones (night, sunset and rain). */
    fun beam(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val m = Material(
            ColorAttribute.createDiffuse(1f, 0.97f, 0.8f, 1f),
            ColorAttribute.createEmissive(1f, 0.95f, 0.7f, 1f),
            BlendingAttribute(0.14f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )
        for (sx in floatArrayOf(-0.65f, 0.65f)) {
            val t = Matrix4().setToTranslation(sx, 0.9f, 11.4f).rotate(Vector3.X, -90f)
            coneIn(np(mb, m), t, 5.5f, 18f, 5.5f, 10)
        }
        return mb.end()
    }

    /** Bright red tail lights shown while braking. */
    fun brakeGlow(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        for (sx in floatArrayOf(-0.7f, 0.7f)) {
            boxIn(np(mb, glow(1f, 0.05f, 0.1f)), tm(sx, 0.85f, -2.36f), 0.78f, 0.34f, 0.12f)
        }
        boxIn(np(mb, glow(1f, 0.1f, 0.1f)), tm(0f, 1.5f, -2.52f), 1.3f, 0.12f, 0.1f)
        return mb.end()
    }

    /** One tyre mark on the road. */
    fun skid(dirt: Boolean): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val c = if (dirt) floatArrayOf(0.26f, 0.18f, 0.1f) else floatArrayOf(0.04f, 0.04f, 0.06f)
        val m = Material(
            ColorAttribute.createDiffuse(c[0], c[1], c[2], 1f),
            BlendingAttribute(0.55f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )
        boxIn(np(mb, m), tm(0f, 0f, 0f), 0.42f, 0.02f, 1.3f)
        return mb.end()
    }

    /** Flat sharp-looking fragment: window glass and body panels. */
    fun shard(r: Float, g: Float, b: Float, glowing: Boolean): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        boxIn(np(mb, if (glowing) glow(r, g, b) else mat(r, g, b)), tm(0f, 0f, 0f), 0.9f, 0.08f, 0.55f)
        return mb.end()
    }

    fun flame(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        for (sx in floatArrayOf(-0.6f, 0.6f)) {
            val t = Matrix4().setToTranslation(sx, 0.7f, -3.3f).rotate(Vector3.X, -90f)
            coneIn(np(mb, glow(1f, 0.45f, 0.05f)), t, 0.6f, 2.0f, 0.6f, 8)
            val t2 = Matrix4().setToTranslation(sx, 0.7f, -3.0f).rotate(Vector3.X, -90f)
            coneIn(np(mb, glow(1f, 0.95f, 0.5f)), t2, 0.3f, 1.4f, 0.3f, 8)
        }
        return mb.end()
    }

    fun pickup(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        cylIn(np(mb, glow(0.1f, 0.85f, 1f)), tm(0f, 1.3f, 0f), 0.8f, 1.7f, 0.8f, 10)
        ellIn(np(mb, glow(0.9f, 1f, 1f)), tm(0f, 2.3f, 0f), 0.9f, 0.9f, 0.9f, 10, 8)
        cylIn(np(mb, glow(1f, 0.3f, 0.75f)), tm(0f, 0.3f, 0f), 1.8f, 0.12f, 1.8f, 14)
        return mb.end()
    }

    fun shadow(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val m = Material(
            ColorAttribute.createDiffuse(0f, 0f, 0f, 1f),
            BlendingAttribute(0.35f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )
        cylIn(np(mb, m), tm(0f, 0f, 0f), 2.9f, 0.02f, 5.4f, 16)
        return mb.end()
    }

    /** Small blob used for dust, mud, smoke, sparks and water spray particles. */
    fun puff(r: Float, g: Float, b: Float, glowing: Boolean): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        ellIn(np(mb, if (glowing) glow(r, g, b) else mat(r, g, b)), tm(0f, 0f, 0f), 1f, 1f, 1f, 6, 4)
        return mb.end()
    }

    fun repair(): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        cylIn(np(mb, glow(0.2f, 1f, 0.4f)), tm(0f, 0.3f, 0f), 1.8f, 0.12f, 1.8f, 14)
        boxIn(np(mb, glow(0.3f, 1f, 0.5f)), tm(0f, 1.6f, 0f), 1.5f, 0.45f, 0.45f)
        boxIn(np(mb, glow(0.3f, 1f, 0.5f)), tm(0f, 1.6f, 0f), 0.45f, 1.5f, 0.45f)
        return mb.end()
    }
}
