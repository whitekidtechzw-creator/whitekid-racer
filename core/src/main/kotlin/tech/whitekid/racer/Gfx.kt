package tech.whitekid.racer

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.ConeShapeBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.CylinderShapeBuilder
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3

/** Procedural cartoon-style 3D models. Everything is generated in code, no asset files needed. */
object Gfx {
    val ATTR: Long = (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
    private var uid = 0

    fun mat(r: Float, g: Float, b: Float): Material =
        Material(ColorAttribute.createDiffuse(r, g, b, 1f), IntAttribute.createCullFace(GL20.GL_NONE))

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

    /** Chunky anime-style car. Front of the car points to +Z. */
    fun car(r: Float, g: Float, b: Float, outline: Boolean): Model {
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val gg = if (outline) 0.17f else 0f
        val body = if (outline) outlineMat() else mat(r, g, b)
        val dark = if (outline) body else mat(0.07f, 0.07f, 0.1f)
        val accent = if (outline) body else mat(r * 0.55f, g * 0.55f, b * 0.55f)
        val glass = if (outline) body else Material(
            ColorAttribute.createDiffuse(0.45f, 0.85f, 1f, 1f),
            ColorAttribute.createEmissive(0.05f, 0.2f, 0.3f, 1f),
            IntAttribute.createCullFace(GL20.GL_NONE)
        )

        ellIn(np(mb, body), tm(0f, 0.78f, 0f), 2.1f + gg, 1.0f + gg, 4.6f + gg)
        boxIn(np(mb, body), tm(0f, 0.5f, 0f), 2.1f + gg, 0.5f + gg, 4.3f + gg)
        ellIn(np(mb, glass), tm(0f, 1.28f, -0.3f), 1.7f + gg, 0.8f + gg, 2.2f + gg)
        ellIn(np(mb, body), tm(0f, 1.58f, -0.4f), 1.3f + gg, 0.3f + gg, 1.7f + gg, 10, 6)
        // spoiler
        boxIn(np(mb, dark), tm(-0.7f, 1.2f, -2.0f), 0.12f + gg, 0.55f + gg, 0.15f + gg)
        boxIn(np(mb, dark), tm(0.7f, 1.2f, -2.0f), 0.12f + gg, 0.55f + gg, 0.15f + gg)
        boxIn(np(mb, accent), tm(0f, 1.5f, -2.15f), 2.2f + gg, 0.12f + gg, 0.7f + gg)
        // wheels
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sz in floatArrayOf(1.45f, -1.45f)) {
                val t = Matrix4().setToTranslation(sx * 1.05f, 0.48f, sz).rotate(Vector3.Z, 90f)
                cylIn(np(mb, dark), t, 0.96f + gg, 0.42f + gg, 0.96f + gg, 14)
                if (!outline) cylIn(np(mb, glow(0.1f, 0.9f, 1f)), t, 0.55f, 0.46f, 0.55f, 10)
            }
        }
        if (!outline) {
            // big anime eyes as headlights
            for (sx in floatArrayOf(-0.65f, 0.65f)) {
                ellIn(np(mb, glow(1f, 1f, 0.85f)), tm(sx, 0.85f, 2.15f), 0.55f, 0.45f, 0.3f, 10, 8)
                ellIn(np(mb, mat(0.05f, 0.05f, 0.1f)), tm(sx, 0.85f, 2.3f), 0.22f, 0.28f, 0.1f, 8, 6)
            }
            for (sx in floatArrayOf(-0.7f, 0.7f)) {
                boxIn(np(mb, glow(1f, 0.1f, 0.15f)), tm(sx, 0.85f, -2.28f), 0.5f, 0.22f, 0.1f)
            }
            // neon underglow
            boxIn(np(mb, glow(0.1f, 0.9f, 1f)), tm(0f, 0.14f, 0f), 1.9f, 0.05f, 4.0f)
        }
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
