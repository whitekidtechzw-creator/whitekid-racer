package tech.whitekid.racer

import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.math.Vector3
import java.util.Random
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * kind 0 = Sakura Circuit (asphalt, flat, Japanese town).
 * kind 1 = Mud Valley (dirt rally in the Japanese mountains, hills, rocks, mud, river ford).
 */
class Track(val kind: Int) {
    val half: Float = if (kind == 0) 8f else 9f
    val n: Int
    val xs: FloatArray
    val zs: FloatArray
    val tx: FloatArray
    val tz: FloatArray
    val curv: FloatArray
    val ds: Float
    val length: Float

    init {
        val cp = if (kind == 0) arrayOf(
            floatArrayOf(0f, -200f), floatArrayOf(150f, -220f), floatArrayOf(300f, -150f),
            floatArrayOf(340f, 0f), floatArrayOf(260f, 120f), floatArrayOf(120f, 100f),
            floatArrayOf(40f, 180f), floatArrayOf(-100f, 260f), floatArrayOf(-250f, 200f),
            floatArrayOf(-320f, 60f), floatArrayOf(-260f, -80f), floatArrayOf(-150f, -120f)
        ) else arrayOf(
            floatArrayOf(0f, -250f), floatArrayOf(180f, -270f), floatArrayOf(330f, -190f),
            floatArrayOf(380f, -40f), floatArrayOf(300f, 90f), floatArrayOf(330f, 220f),
            floatArrayOf(210f, 300f), floatArrayOf(60f, 250f), floatArrayOf(-60f, 330f),
            floatArrayOf(-220f, 300f), floatArrayOf(-330f, 190f), floatArrayOf(-300f, 40f),
            floatArrayOf(-370f, -90f), floatArrayOf(-260f, -200f), floatArrayOf(-120f, -180f)
        )
        val m = cp.size
        val s = 24
        n = m * s
        xs = FloatArray(n)
        zs = FloatArray(n)
        for (i in 0 until m) {
            val p0 = cp[(i + m - 1) % m]
            val p1 = cp[i]
            val p2 = cp[(i + 1) % m]
            val p3 = cp[(i + 2) % m]
            for (k in 0 until s) {
                val t = k / s.toFloat()
                val t2 = t * t
                val t3 = t2 * t
                xs[i * s + k] = cr(p0[0], p1[0], p2[0], p3[0], t, t2, t3)
                zs[i * s + k] = cr(p0[1], p1[1], p2[1], p3[1], t, t2, t3)
            }
        }
        tx = FloatArray(n)
        tz = FloatArray(n)
        curv = FloatArray(n)
        var len = 0f
        for (i in 0 until n) {
            val a = (i + n - 1) % n
            val b = (i + 1) % n
            val dx = xs[b] - xs[a]
            val dz = zs[b] - zs[a]
            val l = sqrt(dx * dx + dz * dz)
            tx[i] = dx / l
            tz[i] = dz / l
            val ex = xs[b] - xs[i]
            val ez = zs[b] - zs[i]
            len += sqrt(ex * ex + ez * ez)
        }
        length = len
        ds = len / n
        for (i in 0 until n) {
            val j = (i + 8) % n
            val dot = tx[i] * tx[j] + tz[i] * tz[j]
            curv[i] = min(1f, acos(dot.coerceIn(-1f, 1f)) / 0.5f)
        }
    }

    private fun cr(p0: Float, p1: Float, p2: Float, p3: Float, t: Float, t2: Float, t3: Float): Float =
        0.5f * ((2f * p1) + (-p0 + p2) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 + (-p0 + 3f * p1 - 3f * p2 + p3) * t3)

    /** Terrain height. Flat for the circuit, rolling hills for Mud Valley. */
    fun hAt(x: Float, z: Float): Float {
        if (kind == 0) return 0f
        val e = max(abs(x), abs(z))
        val fade = ((740f - e) / 120f).coerceIn(0f, 1f)
        return (5f * sin(x * 0.009f + 1f) * cos(z * 0.011f) + 3f * sin(z * 0.017f - x * 0.006f) +
            1.2f * sin(x * 0.03f) * sin(z * 0.027f)) * fade
    }

    fun wrap(i: Int): Int = ((i % n) + n) % n

    fun yawAt(i: Int): Float {
        val k = wrap(i)
        return Math.toDegrees(atan2(tx[k].toDouble(), tz[k].toDouble())).toFloat()
    }

    fun nearest(px: Float, pz: Float, hint: Int): Int {
        var best = hint
        var bd = Float.MAX_VALUE
        for (k in -30..30) {
            val i = wrap(hint + k)
            val dx = px - xs[i]
            val dz = pz - zs[i]
            val d = dx * dx + dz * dz
            if (d < bd) {
                bd = d
                best = i
            }
        }
        return best
    }

    /** out[0]=x, out[1]=z, out[2]=yaw (deg) at a fractional progress with a lateral offset. */
    fun place(prog: Float, off: Float, out: FloatArray) {
        val fl = Math.floor(prog.toDouble()).toFloat()
        val f = prog - fl
        val i0 = wrap(fl.toInt())
        val i1 = wrap(i0 + 1)
        val x = xs[i0] + (xs[i1] - xs[i0]) * f
        val z = zs[i0] + (zs[i1] - zs[i0]) * f
        var dx = tx[i0] + (tx[i1] - tx[i0]) * f
        var dz = tz[i0] + (tz[i1] - tz[i0]) * f
        val l = sqrt(dx * dx + dz * dz)
        dx /= l
        dz /= l
        out[0] = x + dz * off
        out[1] = z - dx * off
        out[2] = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
    }

    /** A quad with a normal computed from its corners (so hills get shaded). */
    fun quadN(
        p: MeshPartBuilder,
        ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float, dx: Float, dy: Float, dz: Float
    ) {
        val ux = cx - ax
        val uy = cy - ay
        val uz = cz - az
        val vx = dx - bx
        val vy = dy - by
        val vz = dz - bz
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        if (ny < 0f) {
            nx = -nx
            ny = -ny
            nz = -nz
        }
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-4f) {
            nx = 0f
            ny = 1f
            nz = 0f
        } else {
            nx /= l
            ny /= l
            nz /= l
        }
        p.rect(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx, ny, nz)
    }

    fun strip(p: MeshPartBuilder, i: Int, j: Int, o1: Float, o2: Float, y: Float) {
        val ax = xs[i] + tz[i] * o1
        val az = zs[i] - tx[i] * o1
        val bx = xs[j] + tz[j] * o1
        val bz = zs[j] - tx[j] * o1
        val cx = xs[j] + tz[j] * o2
        val cz = zs[j] - tx[j] * o2
        val dx = xs[i] + tz[i] * o2
        val dz = zs[i] - tx[i] * o2
        quadN(p, ax, hAt(ax, az) + y, az, bx, hAt(bx, bz) + y, bz, cx, hAt(cx, cz) + y, cz, dx, hAt(dx, dz) + y, dz)
    }
}

/**
 * Everything static: terrain, road, torii gates, pagodas, lanterns, houses, trees, rocks, mud water,
 * Mount Fuji, mountains and clouds baked into one model.
 */
class World(private val t: Track, high: Boolean) {
    val model: Model
    val obstacles = ArrayList<FloatArray>()   // x, z, radius, type (0 tree, 1 rock, 2 building)
    val pickups = ArrayList<FloatArray>()     // x, z, respawn timer, type (0 nitro, 1 repair)
    val water = ArrayList<FloatArray>()       // x, z, radius
    val pads = ArrayList<FloatArray>()        // x, z, yaw, type (0 boost pad, 1 jump ramp), cooldown
    private var cid = 0

    private fun chunk(mb: ModelBuilder, mat: Material, items: List<FloatArray>, f: (MeshPartBuilder, FloatArray) -> Unit) {
        var i = 0
        while (i < items.size) {
            val p = mb.part("c" + (cid++), GL20.GL_TRIANGLES, Gfx.ATTR, mat)
            val e = minOf(i + 40, items.size)
            for (k in i until e) f(p, items[k])
            i = e
        }
    }

    private fun obs(x: Float, z: Float, r: Float, type: Int) {
        obstacles.add(floatArrayOf(x, z, r, type.toFloat()))
    }

    private fun scatter(
        rnd: Random, count: Int, minOff: Float, maxOff: Float, minDist: Float,
        avoid: List<FloatArray>, avoidR: Float, spacing: Float
    ): ArrayList<FloatArray> {
        val out = ArrayList<FloatArray>()
        var tries = 0
        while (out.size < count && tries < count * 12) {
            tries++
            val i = rnd.nextInt(t.n)
            val side = if (rnd.nextBoolean()) 1f else -1f
            val off = side * (minOff + rnd.nextFloat() * (maxOff - minOff))
            val x = t.xs[i] + t.tz[i] * off
            val z = t.zs[i] - t.tx[i] * off
            var ok = true
            var k = 0
            while (k < t.n) {
                val dx = x - t.xs[k]
                val dz = z - t.zs[k]
                if (dx * dx + dz * dz < minDist * minDist) {
                    ok = false
                    break
                }
                k++
            }
            if (ok) for (o in avoid) {
                val dx = x - o[0]
                val dz = z - o[1]
                if (dx * dx + dz * dz < avoidR * avoidR) {
                    ok = false
                    break
                }
            }
            if (ok) for (o in out) {
                val dx = x - o[0]
                val dz = z - o[1]
                if (dx * dx + dz * dz < spacing * spacing) {
                    ok = false
                    break
                }
            }
            if (ok) out.add(floatArrayOf(x, z, 0.8f + rnd.nextFloat() * 0.7f, rnd.nextFloat() * 360f, rnd.nextInt(3).toFloat()))
        }
        return out
    }

    init {
        val rnd = Random(if (t.kind == 0) 7L else 11L)
        val mb = ModelBuilder()
        mb.begin()
        mb.node()
        val n = t.n
        val rally = t.kind == 1

        // ---------------- ground ----------------
        if (!rally) {
            val g = mb.part("ground", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.36f, 0.78f, 0.30f))
            g.setVertexTransform(null)
            g.rect(-3000f, 0f, -3000f, -3000f, 0f, 3000f, 3000f, 0f, 3000f, 3000f, 0f, -3000f, 0f, 1f, 0f)
        } else {
            val cell = 24f
            val ext = 720f
            val cnt = (2f * ext / cell).toInt()
            for (pass in 0..1) {
                val gc = if (pass == 0) floatArrayOf(0.33f, 0.62f, 0.25f) else floatArrayOf(0.38f, 0.68f, 0.28f)
                val gp = mb.part("g$pass", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(gc[0], gc[1], gc[2]))
                gp.setVertexTransform(null)
                for (ix in 0 until cnt) for (iz in 0 until cnt) {
                    if ((ix + iz) % 2 != pass) continue
                    val x0 = -ext + ix * cell
                    val z0 = -ext + iz * cell
                    val x1 = x0 + cell
                    val z1 = z0 + cell
                    t.quadN(gp, x0, t.hAt(x0, z0), z0, x0, t.hAt(x0, z1), z1, x1, t.hAt(x1, z1), z1, x1, t.hAt(x1, z0), z0)
                }
            }
            val og = mb.part("outer", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.33f, 0.62f, 0.25f))
            og.setVertexTransform(null)
            og.rect(-3000f, -0.3f, -3000f, -3000f, -0.3f, 3000f, 3000f, -0.3f, 3000f, 3000f, -0.3f, -3000f, 0f, 1f, 0f)
        }

        // ---------------- road ----------------
        val roadCol = if (rally) floatArrayOf(0.56f, 0.42f, 0.27f) else floatArrayOf(0.22f, 0.24f, 0.30f)
        val road = mb.part("road", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(roadCol[0], roadCol[1], roadCol[2]))
        road.setVertexTransform(null)
        for (i in 0 until n) t.strip(road, i, (i + 1) % n, -t.half, t.half, 0.15f)

        if (rally) {
            val ruts = mb.part("ruts", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.42f, 0.3f, 0.2f))
            ruts.setVertexTransform(null)
            for (i in 0 until n) {
                val j = (i + 1) % n
                t.strip(ruts, i, j, -2.6f, -1.8f, 0.18f)
                t.strip(ruts, i, j, 1.8f, 2.6f, 0.18f)
            }
        } else {
            val curbR = mb.part("curbR", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.95f, 0.15f, 0.2f))
            curbR.setVertexTransform(null)
            for (i in 0 until n) if ((i / 2) % 2 == 0) {
                val j = (i + 1) % n
                t.strip(curbR, i, j, t.half, t.half + 1.3f, 0.2f)
                t.strip(curbR, i, j, -t.half - 1.3f, -t.half, 0.2f)
            }
            val curbW = mb.part("curbW", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.97f, 0.97f, 1f))
            curbW.setVertexTransform(null)
            for (i in 0 until n) {
                val j = (i + 1) % n
                if ((i / 2) % 2 == 1) {
                    t.strip(curbW, i, j, t.half, t.half + 1.3f, 0.2f)
                    t.strip(curbW, i, j, -t.half - 1.3f, -t.half, 0.2f)
                }
                if (i % 4 < 2) t.strip(curbW, i, j, -0.2f, 0.2f, 0.17f)
            }
        }

        val chB = mb.part("chkB", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.05f, 0.05f, 0.08f))
        chB.setVertexTransform(null)
        for (k in 0 until 8) {
            val o1 = -t.half + k * (2f * t.half / 8f)
            val o2 = o1 + 2f * t.half / 8f
            if (k % 2 == 0) t.strip(chB, 0, 1, o1, o2, 0.22f) else t.strip(chB, 1, 2, o1, o2, 0.22f)
        }
        val chW = mb.part("chkW", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.98f, 0.98f, 0.98f))
        chW.setVertexTransform(null)
        for (k in 0 until 8) {
            val o1 = -t.half + k * (2f * t.half / 8f)
            val o2 = o1 + 2f * t.half / 8f
            if (k % 2 == 0) t.strip(chW, 1, 2, o1, o2, 0.22f) else t.strip(chW, 0, 1, o1, o2, 0.22f)
        }

        // ---------------- start gantry ----------------
        val yaw0 = t.yawAt(0)
        val gx = t.xs[0]
        val gz = t.zs[0]
        val gy = t.hAt(gx, gz)
        val gOff = t.half + 2.5f
        val gp = Gfx.np(mb, Gfx.mat(0.95f, 0.95f, 1f))
        Gfx.boxIn(gp, Gfx.local(gx, gz, yaw0, -gOff, 3.2f, 0f, gy), 1.2f, 6.4f, 1.2f)
        Gfx.boxIn(gp, Gfx.local(gx, gz, yaw0, gOff, 3.2f, 0f, gy), 1.2f, 6.4f, 1.2f)
        val gb = Gfx.np(mb, Gfx.glow(1f, 0.25f, 0.7f))
        Gfx.boxIn(gb, Gfx.local(gx, gz, yaw0, 0f, 6.6f, 0f, gy), 2f * gOff + 1.2f, 1.4f, 1.2f)
        obs(gx + t.tz[0] * gOff, gz - t.tx[0] * gOff, 1.1f, 2)
        obs(gx - t.tz[0] * gOff, gz + t.tx[0] * gOff, 1.1f, 2)

        // ---------------- torii gates ----------------
        val toriiP = Gfx.np(mb, Gfx.mat(0.9f, 0.12f, 0.15f))
        for (ti in intArrayOf(n / 5, 3 * n / 5)) {
            val cx = t.xs[ti]
            val cz = t.zs[ti]
            val cy = t.hAt(cx, cz)
            val yw = t.yawAt(ti)
            val off = t.half + 2.2f
            Gfx.cylIn(toriiP, Gfx.local(cx, cz, yw, -off, 3.5f, 0f, cy), 1.0f, 12f, 1.0f, 10)
            Gfx.cylIn(toriiP, Gfx.local(cx, cz, yw, off, 3.5f, 0f, cy), 1.0f, 12f, 1.0f, 10)
            Gfx.boxIn(toriiP, Gfx.local(cx, cz, yw, 0f, 8.6f, 0f, cy), 2f * off + 3.5f, 0.7f, 1.0f)
            Gfx.boxIn(toriiP, Gfx.local(cx, cz, yw, 0f, 9.4f, 0f, cy), 2f * off + 6f, 0.6f, 1.4f)
            Gfx.boxIn(toriiP, Gfx.local(cx, cz, yw, 0f, 7.2f, 0f, cy), 2f * off, 0.5f, 0.6f)
            obs(cx + t.tz[ti] * off, cz - t.tx[ti] * off, 1.0f, 2)
            obs(cx - t.tz[ti] * off, cz + t.tx[ti] * off, 1.0f, 2)
        }

        // ---------------- houses ----------------
        val nHouses = if (rally) (if (high) 9 else 4) else (if (high) 26 else 12)
        val nTrees = if (high) (if (rally) 300 else 260) else (if (rally) 130 else 110)
        val rawHouses = scatter(rnd, nHouses, 22f, 60f, 20f, ArrayList<FloatArray>(), 0f, 18f)
        val houses = ArrayList<FloatArray>()
        for (a in rawHouses) {
            var best = 0
            var bd = Float.MAX_VALUE
            for (k in 0 until n) {
                val dx = t.xs[k] - a[0]
                val dz = t.zs[k] - a[1]
                val d = dx * dx + dz * dz
                if (d < bd) {
                    bd = d
                    best = k
                }
            }
            val yw = Math.toDegrees(atan2((t.xs[best] - a[0]).toDouble(), (t.zs[best] - a[1]).toDouble())).toFloat()
            houses.add(floatArrayOf(a[0], a[1], yw, rnd.nextInt(4).toFloat()))
            obs(a[0], a[1], 6.5f, 2)
        }
        val wallCols = if (rally) arrayOf(
            floatArrayOf(0.55f, 0.38f, 0.22f), floatArrayOf(0.62f, 0.46f, 0.3f),
            floatArrayOf(0.5f, 0.35f, 0.25f), floatArrayOf(0.66f, 0.5f, 0.34f)
        ) else arrayOf(
            floatArrayOf(1f, 0.95f, 0.85f), floatArrayOf(0.9f, 0.95f, 1f),
            floatArrayOf(1f, 0.9f, 0.9f), floatArrayOf(0.92f, 1f, 0.92f)
        )
        for (c in 0 until 4) {
            val list = houses.filter { it[3].toInt() == c }
            val wc = wallCols[c]
            chunk(mb, Gfx.mat(wc[0], wc[1], wc[2]), list) { p, a ->
                Gfx.boxIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 2.5f, a[1], a[2]), 8f, 5f, 8f)
            }
        }
        for (c in 0 until 2) {
            val list = houses.filter { it[3].toInt() % 2 == c }
            val rc = if (c == 0) floatArrayOf(0.25f, 0.3f, 0.45f) else floatArrayOf(0.7f, 0.3f, 0.2f)
            chunk(mb, Gfx.mat(rc[0], rc[1], rc[2]), list) { p, a ->
                val hy = t.hAt(a[0], a[1])
                Gfx.coneIn(p, Gfx.tm(a[0], hy + 6.6f, a[1], a[2] + 45f), 11.4f, 3.2f, 11.4f, 4)
                Gfx.coneIn(p, Gfx.tm(a[0], hy + 5.2f, a[1], a[2] + 45f), 12.6f, 1.2f, 12.6f, 4)
            }
        }
        chunk(mb, Gfx.glow(1f, 0.9f, 0.5f), houses) { p, a ->
            val hy = t.hAt(a[0], a[1])
            Gfx.boxIn(p, Gfx.local(a[0], a[1], a[2], -2f, 3f, 4.02f, hy), 1.6f, 1.6f, 0.2f)
            Gfx.boxIn(p, Gfx.local(a[0], a[1], a[2], 2f, 3f, 4.02f, hy), 1.6f, 1.6f, 0.2f)
        }
        chunk(mb, Gfx.mat(0.4f, 0.25f, 0.15f), houses) { p, a ->
            Gfx.boxIn(p, Gfx.local(a[0], a[1], a[2], 0f, 1.2f, 4.02f, t.hAt(a[0], a[1])), 1.4f, 2.4f, 0.2f)
        }

        // ---------------- pagodas + stone lanterns (Japanese circuit) ----------------
        if (!rally) {
            val pagodas = scatter(rnd, 2, 40f, 75f, 32f, houses, 25f, 60f)
            for (a in pagodas) obs(a[0], a[1], 6f, 2)
            chunk(mb, Gfx.mat(0.85f, 0.2f, 0.2f), pagodas) { p, a ->
                val hy = t.hAt(a[0], a[1])
                for (k in 0..4) {
                    val w = 8f - 1.3f * k
                    Gfx.boxIn(p, Gfx.tm(a[0], hy + 1.5f + k * 4.2f, a[1], a[3]), w, 3f, w)
                }
            }
            chunk(mb, Gfx.mat(0.25f, 0.3f, 0.4f), pagodas) { p, a ->
                val hy = t.hAt(a[0], a[1])
                for (k in 0..4) {
                    val w = 8f - 1.3f * k + 4f
                    Gfx.coneIn(p, Gfx.tm(a[0], hy + 3.6f + k * 4.2f, a[1], a[3] + 45f), w * 1.2f, 2.2f, w * 1.2f, 4)
                }
            }
            chunk(mb, Gfx.glow(1f, 0.8f, 0.2f), pagodas) { p, a ->
                Gfx.cylIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 24.5f, a[1]), 0.4f, 5f, 0.4f, 6)
            }
            val lanterns = ArrayList<FloatArray>()
            var li = 0
            while (li < n) {
                val side = if ((li / 12) % 2 == 0) 1f else -1f
                val off = side * (t.half + 3.4f)
                val lx = t.xs[li] + t.tz[li] * off
                val lz = t.zs[li] - t.tx[li] * off
                lanterns.add(floatArrayOf(lx, lz, 0f, 0f, 0f))
                obs(lx, lz, 0.7f, 2)
                li += 12
            }
            chunk(mb, Gfx.mat(0.62f, 0.62f, 0.65f), lanterns) { p, a ->
                Gfx.cylIn(p, Gfx.tm(a[0], 1.1f, a[1]), 0.5f, 2.2f, 0.5f, 6)
                Gfx.coneIn(p, Gfx.tm(a[0], 3.45f, a[1]), 1.5f, 0.7f, 1.5f, 6)
            }
            chunk(mb, Gfx.glow(1f, 0.85f, 0.5f), lanterns) { p, a ->
                Gfx.boxIn(p, Gfx.tm(a[0], 2.6f, a[1]), 0.9f, 0.9f, 0.9f)
            }
        }

        // ---------------- trees ----------------
        val trees = scatter(rnd, nTrees, 11.5f, 90f, 11f, houses, 9f, 3.5f)
        for (a in trees) {
            a[4] = if (!rally) (if (rnd.nextFloat() < 0.5f) 2f else rnd.nextInt(2).toFloat())
            else (if (rnd.nextFloat() < 0.75f) 0f else 1f)
            obs(a[0], a[1], 1.3f * a[2], 0)
        }
        chunk(mb, Gfx.mat(0.45f, 0.28f, 0.16f), trees) { p, a ->
            val s = a[2]
            Gfx.cylIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 1.25f * s, a[1]), 0.7f * s, 2.5f * s, 0.7f * s, 6)
        }
        val pines = trees.filter { it[4].toInt() == 0 }
        val rounds = trees.filter { it[4].toInt() == 1 }
        val sakura = trees.filter { it[4].toInt() == 2 }
        chunk(mb, Gfx.mat(0.1f, 0.55f, 0.3f), pines) { p, a ->
            val s = a[2]
            val hy = t.hAt(a[0], a[1])
            Gfx.coneIn(p, Gfx.tm(a[0], hy + 4.2f * s, a[1]), 3.6f * s, 4.2f * s, 3.6f * s, 7)
            Gfx.coneIn(p, Gfx.tm(a[0], hy + 6.4f * s, a[1]), 2.5f * s, 3.4f * s, 2.5f * s, 7)
        }
        chunk(mb, Gfx.mat(0.25f, 0.75f, 0.25f), rounds) { p, a ->
            val s = a[2]
            Gfx.ellIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 4.4f * s, a[1]), 4.2f * s, 3.8f * s, 4.2f * s, 8, 6)
        }
        chunk(mb, Gfx.mat(1f, 0.6f, 0.78f), sakura) { p, a ->
            val s = a[2]
            val hy = t.hAt(a[0], a[1])
            Gfx.ellIn(p, Gfx.tm(a[0], hy + 4.6f * s, a[1]), 5.4f * s, 4.2f * s, 5.4f * s, 8, 6)
            Gfx.ellIn(p, Gfx.tm(a[0] + 1.4f * s, hy + 5.6f * s, a[1] + 0.6f * s), 3.5f * s, 3f * s, 3.5f * s, 8, 6)
        }

        // ---------------- rocks, stones, mud water (off-road) ----------------
        if (rally) {
            val rocks = scatter(rnd, if (high) 38 else 18, 7f, 45f, 7f, houses, 12f, 10f)
            for (a in rocks) obs(a[0], a[1], 1.5f * a[2], 1)
            chunk(mb, Gfx.mat(0.52f, 0.5f, 0.5f), rocks) { p, a ->
                val s = a[2] * 1.3f
                Gfx.ellIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 0.7f * s, a[1], a[3]), 2.6f * s, 1.9f * s, 2.2f * s, 6, 4)
            }
            chunk(mb, Gfx.mat(0.3f, 0.6f, 0.25f), rocks) { p, a ->
                val s = a[2] * 1.3f
                Gfx.ellIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 1.35f * s, a[1], a[3]), 1.6f * s, 0.6f * s, 1.4f * s, 6, 4)
            }
            val pebbles = ArrayList<FloatArray>()
            val nPeb = if (high) 160 else 60
            for (k in 0 until nPeb) {
                val i = rnd.nextInt(n)
                val off = (rnd.nextFloat() * 2f - 1f) * (t.half + 5f)
                pebbles.add(floatArrayOf(t.xs[i] + t.tz[i] * off, t.zs[i] - t.tx[i] * off, 0.5f + rnd.nextFloat() * 0.8f, rnd.nextFloat() * 360f, 0f))
            }
            chunk(mb, Gfx.mat(0.6f, 0.57f, 0.5f), pebbles) { p, a ->
                Gfx.ellIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 0.2f, a[1], a[3]), a[2], a[2] * 0.5f, a[2] * 0.8f, 5, 4)
            }

            // river ford across the road + muddy puddles
            val ford = 3 * n / 8
            var off = -24f
            while (off <= 24.1f) {
                water.add(floatArrayOf(t.xs[ford] + t.tz[ford] * off, t.zs[ford] - t.tx[ford] * off, 8.5f))
                off += 12f
            }
            val nPud = if (high) 9 else 5
            var placed = 0
            var tries = 0
            while (placed < nPud && tries < 100) {
                tries++
                val i = rnd.nextInt(n)
                if (abs(i - ford) < 25 || i < 20 || i > n - 20) continue
                val po = (rnd.nextFloat() * 2f - 1f) * 5f
                water.add(floatArrayOf(t.xs[i] + t.tz[i] * po, t.zs[i] - t.tx[i] * po, 3.5f + rnd.nextFloat() * 2.5f))
                placed++
            }
            val wp = mb.part("water", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.water())
            for (c in water) Gfx.cylIn(wp, Gfx.tm(c[0], t.hAt(c[0], c[1]) + 0.24f, c[1]), c[2] * 2f, 0.06f, c[2] * 2f, 16)
        }

        // ---------------- Mt. Fuji, mountains, clouds ----------------
        val fuji = mb.part("fuji", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.42f, 0.5f, 0.82f))
        Gfx.coneIn(fuji, Gfx.tm(-300f, 225f, 900f), 800f, 450f, 800f, 16)
        val fujiSnow = mb.part("fujiSnow", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.98f, 0.98f, 1f))
        Gfx.coneIn(fujiSnow, Gfx.tm(-300f, 348f, 900f), 360f, 205f, 360f, 16)

        val mount = ArrayList<FloatArray>()
        for (k in 0 until 14) {
            val ang = Math.toRadians((k * (360.0 / 14.0)) + rnd.nextInt(12))
            val rad = 950f + rnd.nextFloat() * 150f
            mount.add(
                floatArrayOf(
                    (Math.cos(ang) * rad).toFloat(), (Math.sin(ang) * rad).toFloat(),
                    350f + rnd.nextFloat() * 150f, 150f + rnd.nextFloat() * 150f
                )
            )
        }
        val mp = mb.part("mount", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.45f, 0.55f, 0.85f))
        for (a in mount) Gfx.coneIn(mp, Gfx.tm(a[0], a[3] / 2f, a[1]), a[2], a[3], a[2], 10)
        val sp = mb.part("snow", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.mat(0.97f, 0.97f, 1f))
        for (a in mount) Gfx.coneIn(sp, Gfx.tm(a[0], a[3] * 0.85f, a[1]), a[2] * 0.3f, a[3] * 0.3f, a[2] * 0.3f, 10)

        val cp = mb.part("cloud", GL20.GL_TRIANGLES, Gfx.ATTR, Gfx.glow(0.9f, 0.95f, 1f))
        for (k in 0 until 14) {
            val cx = (rnd.nextFloat() - 0.5f) * 1400f
            val cz = (rnd.nextFloat() - 0.5f) * 1400f
            val cy = 130f + rnd.nextFloat() * 70f
            Gfx.ellIn(cp, Gfx.tm(cx, cy, cz), 70f, 26f, 40f, 10, 6)
            Gfx.ellIn(cp, Gfx.tm(cx + 28f, cy + 8f, cz), 50f, 24f, 34f, 10, 6)
            Gfx.ellIn(cp, Gfx.tm(cx - 30f, cy + 4f, cz + 6f), 46f, 20f, 32f, 10, 6)
        }

        // ---------------- boost pads + jump ramps ----------------
        val padItems = ArrayList<FloatArray>()
        val padIdx = intArrayOf(n / 10, 4 * n / 10, 7 * n / 10, 9 * n / 10)
        for ((k, i) in padIdx.withIndex()) {
            val off = if (k % 2 == 0) -3f else 3f
            padItems.add(floatArrayOf(t.xs[i] + t.tz[i] * off, t.zs[i] - t.tx[i] * off, t.yawAt(i), 0f, 0f))
        }
        if (rally) {
            val rampIdx = intArrayOf(2 * n / 10 + 5, 5 * n / 10 + 5, 8 * n / 10 + 5)
            for ((k, i) in rampIdx.withIndex()) {
                val off = if (k % 2 == 0) 6.2f else -6.2f
                padItems.add(floatArrayOf(t.xs[i] + t.tz[i] * off, t.zs[i] - t.tx[i] * off, t.yawAt(i), 1f, 0f))
            }
        }
        pads.addAll(padItems)
        val padOnly = padItems.filter { it[3] < 0.5f }
        val rampOnly = padItems.filter { it[3] > 0.5f }
        chunk(mb, Gfx.glow(0.1f, 0.9f, 1f), padOnly) { p, a ->
            Gfx.boxIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 0.26f, a[1], a[2]), 5.5f, 0.06f, 8f)
        }
        chunk(mb, Gfx.glow(1f, 1f, 1f), padOnly) { p, a ->
            Gfx.boxIn(p, Gfx.tm(a[0], t.hAt(a[0], a[1]) + 0.3f, a[1], a[2]), 0.6f, 0.06f, 6.5f)
        }
        chunk(mb, Gfx.mat(1f, 0.78f, 0.1f), rampOnly) { p, a ->
            Gfx.boxIn(p, Gfx.local(a[0], a[1], a[2], 0f, 0.7f, 0f, t.hAt(a[0], a[1])).rotate(Vector3.X, -12f), 4.6f, 0.5f, 9f)
        }

        model = mb.end()

        // ---------------- pickups: nitro + repair ----------------
        for (k in 0 until 14) {
            val i = (k * n / 14 + 10) % n
            val off = if (k % 2 == 0) -4f else 4f
            pickups.add(floatArrayOf(t.xs[i] + t.tz[i] * off, t.zs[i] - t.tx[i] * off, 0f, if (k % 3 == 2) 1f else 0f))
        }
    }
}
