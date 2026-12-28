package it.muro.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.PorterDuff
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.PixelFormat
import android.graphics.ColorFilter
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View

/** Fiamma gigante e sfumata dietro la serie: piu' giorni hai, piu' grande e luminosa. */
class FlameBg(private val fire: Boolean, private val n: Int, private val radius: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val clip = Path()
    private val m = Matrix()

    private fun flame(p: Path) {
        p.reset()
        p.moveTo(0.5f, 0f)
        p.cubicTo(0.55f, 0.20f, 0.86f, 0.32f, 0.88f, 0.62f)
        p.cubicTo(0.90f, 0.86f, 0.72f, 1.0f, 0.5f, 1.0f)
        p.cubicTo(0.28f, 1.0f, 0.10f, 0.86f, 0.12f, 0.62f)
        p.cubicTo(0.14f, 0.45f, 0.30f, 0.38f, 0.36f, 0.22f)
        p.cubicTo(0.42f, 0.32f, 0.47f, 0.30f, 0.5f, 0f)
        p.close()
    }

    private fun layer(cv: Canvas, cx: Float, bottom: Float, fh: Float, colors: IntArray) {
        val fw = fh * 0.80f
        flame(path)
        m.reset()
        m.setScale(fw, fh)
        m.postTranslate(cx - fw / 2f, bottom - fh)
        path.transform(m)
        paint.shader = RadialGradient(cx, bottom - fh * 0.12f, fh * 0.78f, colors, floatArrayOf(0f, 0.38f, 0.72f, 1f), Shader.TileMode.CLAMP)
        cv.drawPath(path, paint)
        paint.shader = null
    }

    override fun draw(cv: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        cv.save()
        clip.reset()
        clip.addRoundRect(RectF(b), radius, radius, Path.Direction.CW)
        cv.clipPath(clip)
        val k = 0.55f + 0.45f * Math.min(n, 100) / 100f
        val cx = b.left + w * 0.76f
        val bottom = b.bottom + h * 0.18f
        val fh = h * 1.7f * k
        if (fire) {
            layer(cv, cx, bottom, fh, intArrayOf(Color.argb(190, 255, 120, 20), Color.argb(150, 235, 70, 20), Color.argb(80, 180, 40, 10), Color.argb(0, 120, 20, 0)))
            layer(cv, cx, bottom, fh * 0.66f, intArrayOf(Color.argb(230, 255, 210, 80), Color.argb(190, 255, 150, 30), Color.argb(90, 255, 100, 20), Color.argb(0, 255, 90, 0)))
            layer(cv, cx, bottom, fh * 0.34f, intArrayOf(Color.argb(240, 255, 250, 200), Color.argb(190, 255, 220, 110), Color.argb(70, 255, 170, 50), Color.argb(0, 255, 150, 0)))
        } else {
            layer(cv, cx, bottom, fh, intArrayOf(Color.argb(170, 63, 169, 245), Color.argb(130, 40, 120, 220), Color.argb(70, 30, 80, 180), Color.argb(0, 20, 60, 140)))
            layer(cv, cx, bottom, fh * 0.64f, intArrayOf(Color.argb(210, 150, 225, 255), Color.argb(170, 90, 190, 255), Color.argb(80, 60, 150, 240), Color.argb(0, 40, 120, 230)))
        }
        cv.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Il cammino dei premi visto dall'alto: ogni zona (prato, bosco, montagna, deserto, ghiaccio, vulcano, cielo, cosmo)
 * e' un pezzo di strada. Argi cammina sul sentiero fino al giorno in cui sei.
 */
class MapView(private val ctx: Context, private val n: Int, private val onNode: (Int) -> Unit) : View(ctx) {

    private class Deco(val t: Int, val x: Float, val y: Float, val s: Float, val v: Int)

    private val d = ctx.resources.displayMetrics.density
    private val nodes = intArrayOf(0) + Streak.steps
    private val m = nodes.size
    private val bio = intArrayOf(0, 0, 0, 0, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 6, 6, 7)
    private val stepPx = 250f * d
    private val topPad = 190f * d
    private val botPad = 190f * d
    private val px = FloatArray(m)
    private val py = FloatArray(m)
    private val decos = ArrayList<Deco>()
    private val path = Path()
    private val done = Path()
    private val pm = PathMeasure()
    private var pathLen = 0f
    private var doneLen = 0f
    private var bg: Paint? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmp = Path()
    private val rf = RectF()
    private val clipR = Rect()
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)
    private var running = false
    private var introT0 = 0L
    private val gray: ColorMatrixColorFilter
    private val names = arrayOf(L.t("Prato"), L.t("Bosco"), L.t("Montagna"), L.t("Deserto"), L.t("Ghiacciaio"), L.t("Vulcano"), L.t("Cielo"), L.t("Cosmo"))
    private val ground = intArrayOf(
        Color.parseColor("#86CF63"), Color.parseColor("#3A9150"), Color.parseColor("#A09D95"), Color.parseColor("#EBC97E"),
        Color.parseColor("#E4F1FA"), Color.parseColor("#4A2E2E"), Color.parseColor("#BFE3FF"), Color.parseColor("#151A44")
    )
    private val ink = Color.parseColor("#1F3347")
    private val soft = Color.parseColor("#6F859B")
    private val gold = Color.parseColor("#FFC83D")
    private val goldLip = Color.parseColor("#C99300")
    private class Patch(val x: Float, val y: Float, val r: Float, val c: Int, val v: Int)
    private val patches = ArrayList<Patch>()
    private val riverA = Path()
    private val riverB = Path()
    private var vig: Paint? = null
    private val pebbles = ArrayList<FloatArray>()
    private class Leaf(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, var vr: Float, var life: Float, val kind: Int, val sz: Float, val col: Int) {
        var spr: Bitmap? = null
    }
    private val leaves = ArrayList<Leaf>()
    private val rnd = java.util.Random()
    private var lastDraw = 0L
    private var lastTop = Int.MIN_VALUE
    private var ambient = 0f
    private val vis = Rect()
    private var tx = 0f
    private var ty = 0f
    private var markerX = 0f
    private var markerY = 0f

    init {
        val cm = ColorMatrix()
        cm.setSaturation(0f)
        gray = ColorMatrixColorFilter(cm)
        tp.typeface = Kit.bold(ctx)
        isClickable = true
    }

    fun markerY(): Int = markerY.toInt()

    private fun biome(i: Int): Int = bio[Math.min(i, bio.size - 1)]

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        setMeasuredDimension(w, (topPad + botPad + stepPx * (m - 1)).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val W = w.toFloat()
        val H = h.toFloat()
        for (i in 0 until m) {
            py[i] = H - botPad - i * stepPx
            px[i] = if (i == m - 1) W / 2f else W / 2f + Math.sin(i * 1.25 + 0.4).toFloat() * W * 0.26f
        }
        path.reset()
        path.moveTo(px[0], py[0])
        for (i in 0 until m - 1) {
            val my = (py[i] + py[i + 1]) / 2f
            path.cubicTo(px[i], my, px[i + 1], my, px[i + 1], py[i + 1])
        }
        pm.setPath(path, false)
        pathLen = pm.length

        // quanto sei avanti sul sentiero
        var k = 0
        for (i in 0 until m - 1) if (n >= nodes[i]) k = i
        val span = Math.max(1, nodes[k + 1] - nodes[k])
        val f = ((n - nodes[k]).toFloat() / span).coerceIn(0f, 1f)
        val frac = if (n >= nodes[m - 1]) 1f else (k + f) / (m - 1)
        doneLen = pathLen * frac
        done.reset()
        pm.getSegment(0f, doneLen, done, true)
        pm.getPosTan(doneLen, pos, tan)
        markerX = pos[0]
        markerY = pos[1]

        // sfondo: un solo gradiente con un colore per ogni tappa
        val cols = IntArray(m)
        val ps = FloatArray(m)
        for (i in 0 until m) {
            cols[i] = ground[biome(i)]
            ps[i] = ((H - py[i]) / H).coerceIn(0f, 1f)
        }
        for (i in 1 until m) if (ps[i] < ps[i - 1]) ps[i] = ps[i - 1]
        val g = Paint()
        g.shader = LinearGradient(0f, H, 0f, 0f, cols, ps, Shader.TileMode.CLAMP)
        bg = g

        buildBands(W, H)
        makeDecos(W, H)
        makeExtras(W, H)
    }

    private class Band(val top: Float, val bottom: Float, val ground: Paint, val road: Paint, val edge: Paint)
    private val tbands = ArrayList<Band>()
    private val gTex = arrayOf("tex_grass", "tex_forest", "tex_rock", "tex_sand", "tex_snow", "tex_ash", "tex_clouds", "tex_space")
    private val pTex = arrayOf("path_dirt", "path_dirt", "path_stone", "path_sand", "path_snow", "path_lava", "path_cloud", "path_space")
    private val eCol = intArrayOf(
        Color.parseColor("#5E7F2A"), Color.parseColor("#2C5A33"), Color.parseColor("#6E5238"), Color.parseColor("#C99A2E"),
        Color.parseColor("#6C9BD4"), Color.parseColor("#2A2230"), Color.parseColor("#E58BC1"), Color.parseColor("#7B3FD0")
    )

    private fun texShader(name: String, tile: Float): BitmapShader? {
        val bm = ArtPack.get(ctx, name) ?: return null
        val sh = BitmapShader(bm, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val mx = Matrix()
        val k = tile / bm.width
        mx.setScale(k, k)
        sh.setLocalMatrix(mx)
        return sh
    }

    /** Terreno e strada con le texture illustrate, una fascia per ogni ambiente, con sfumatura tra una e l'altra. */
    private fun buildBands(W: Float, H: Float) {
        tbands.clear()
        val fade = 120f * d
        var s0 = 0
        for (i in 1..m) {
            if (i == m || biome(i) != biome(s0)) {
                val b = biome(s0)
                val bottom = if (s0 == 0) H else py[s0] + stepPx / 2f
                val top = if (i == m) 0f else py[i - 1] - stepPx / 2f
                val gs = texShader(gTex[b], 190f * d)
                val ps = texShader(pTex[b], 120f * d)
                if (gs != null && ps != null) {
                    val gp = Paint(Paint.ANTI_ALIAS_FLAG)
                    gp.isFilterBitmap = true
                    if (i == m) {
                        gp.shader = gs
                    } else {
                        gp.shader = ComposeShader(gs, LinearGradient(0f, top + fade, 0f, top, Color.argb(255, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP), PorterDuff.Mode.DST_IN)
                    }
                    val rp = Paint(Paint.ANTI_ALIAS_FLAG)
                    rp.isFilterBitmap = true
                    rp.shader = ps
                    rp.style = Paint.Style.STROKE
                    rp.strokeCap = Paint.Cap.ROUND
                    rp.strokeJoin = Paint.Join.ROUND
                    rp.strokeWidth = 33f * d
                    val ep = Paint(Paint.ANTI_ALIAS_FLAG)
                    ep.style = Paint.Style.STROKE
                    ep.strokeCap = Paint.Cap.ROUND
                    ep.strokeJoin = Paint.Join.ROUND
                    ep.strokeWidth = 39f * d
                    ep.color = eCol[b]
                    tbands.add(Band(top, bottom, gp, rp, ep))
                }
                s0 = i
            }
        }
    }

    private fun makeExtras(W: Float, H: Float) {
        val r = java.util.Random(99)
        patches.clear()
        pebbles.clear()
        // macchie di terreno: piu' chiare e piu' scure, forme irregolari
        val cnt = (H / (90f * d)).toInt()
        for (i in 0 until cnt) {
            val y = r.nextFloat() * H
            // il colore e' quello del terreno a quell'altezza, schiarito o scurito
            var k = 0
            for (j in 0 until m) if (y < py[j] + stepPx / 2f) k = j
            val base = ground[biome(k)]
            val light = r.nextBoolean()
            val f = if (light) 1.10f else 0.88f
            val c = Color.argb(70, Math.min(255, (Color.red(base) * f).toInt()), Math.min(255, (Color.green(base) * f).toInt()), Math.min(255, (Color.blue(base) * f).toInt()))
            patches.add(Patch(r.nextFloat() * W, y, (50f + r.nextFloat() * 90f) * d, c, r.nextInt(1000)))
        }
        // sassolini lungo il sentiero
        var len = 0f
        while (len < pathLen) {
            pm.getPosTan(len, pos, tan)
            val side = if (r.nextBoolean()) 1f else -1f
            val off = (15f + r.nextFloat() * 6f) * d * side
            pebbles.add(floatArrayOf(pos[0] - tan[1] * off, pos[1] + tan[0] * off, (1.5f + r.nextFloat() * 2.2f) * d, r.nextFloat()))
            len += (14f + r.nextFloat() * 22f) * d
        }
        // ruscello nella prima zona: scorre sul bordo, lontano dal sentiero
        riverA.reset()
        val yTop = py[3] - stepPx * 0.2f
        val yBot = H
        val side = 0.07f
        riverA.moveTo(W * side, yBot)
        var yy = yBot
        var k = 0
        while (yy > yTop) {
            yy -= 60f * d
            val xx = W * (side + 0.035f * Math.sin(k * 0.9 + 0.5).toFloat())
            riverA.lineTo(xx, yy)
            k++
        }
        val vg = Paint()
        vg.shader = LinearGradient(0f, 0f, W, 0f, intArrayOf(Color.argb(60, 0, 15, 30), Color.argb(0, 0, 15, 30), Color.argb(0, 0, 15, 30), Color.argb(60, 0, 15, 30)), floatArrayOf(0f, 0.16f, 0.84f, 1f), Shader.TileMode.CLAMP)
        vig = vg
    }

    // ---- decorazioni ----

    private fun sampleXs(): FloatArray {
        val cnt = (pathLen / (10f * d)).toInt() + 1
        val out = FloatArray(cnt * 2)
        for (i in 0 until cnt) {
            pm.getPosTan(Math.min(pathLen, i * 10f * d), pos, tan)
            out[i * 2] = pos[0]
            out[i * 2 + 1] = pos[1]
        }
        return out
    }

    private fun makeDecos(W: Float, H: Float) {
        decos.clear()
        val r = java.util.Random(4242)
        val sm = sampleXs()
        fun nearPath(x: Float, y: Float, clear: Float): Boolean {
            var i = 0
            while (i < sm.size) {
                val dy = sm[i + 1] - y
                if (dy < clear && dy > -clear) {
                    val dx = sm[i] - x
                    if (dx * dx + dy * dy < clear * clear) return true
                }
                i += 2
            }
            return false
        }
        // fasce di ogni zona
        val bands = ArrayList<FloatArray>()
        var start = 0
        for (i in 1..m) {
            if (i == m || biome(i) != biome(start)) {
                val yb = if (start == 0) H else py[start] + stepPx / 2f
                val yt = if (i == m) 0f else py[i - 1] - stepPx / 2f
                bands.add(floatArrayOf(biome(start).toFloat(), yt, yb))
                start = i
            }
        }
        for (bd in bands) {
            val b = bd[0].toInt()
            val yt = bd[1]
            val yb = bd[2]
            val area = (yb - yt) * W / (d * d)
            val count = (area / when (b) {
                1 -> 3200f
                6 -> 4200f
                7 -> 1500f
                else -> 4600f
            }).toInt()
            var made = 0
            var tries = 0
            while (made < count && tries < count * 6) {
                tries++
                val x = r.nextFloat() * W
                val y = yt + r.nextFloat() * (yb - yt)
                val clear = (when (b) { 2 -> 70f; 1 -> 62f; else -> 52f }) * d
                if (b != 7 && b != 6 && nearPath(x, y, clear)) continue
                if (b == 6 && nearPath(x, y, 36f * d)) continue
                if (b == 7 && nearPath(x, y, 18f * d)) continue
                val roll = r.nextFloat()
                val t: Int
                val s: Float
                when (b) {
                    0 -> { t = if (roll < 0.40f) 0 else if (roll < 0.85f) 1 else if (roll < 0.93f) 2 else 3; s = (12f + r.nextFloat() * 14f) * d }
                    1 -> { t = if (roll < 0.9f) 4 else 5; s = (22f + r.nextFloat() * 22f) * d }
                    2 -> { t = if (roll < 0.5f) 6 else if (roll < 0.8f) 7 else 4; s = (22f + r.nextFloat() * 36f) * d }
                    3 -> { t = if (roll < 0.55f) 8 else if (roll < 0.85f) 9 else 7; s = (22f + r.nextFloat() * 40f) * d }
                    4 -> { t = if (roll < 0.6f) 10 else if (roll < 0.85f) 11 else 12; s = (18f + r.nextFloat() * 28f) * d }
                    5 -> { t = if (roll < 0.35f) 13 else if (roll < 0.6f) 14 else if (roll < 0.85f) 7 else 15; s = (16f + r.nextFloat() * 28f) * d }
                    6 -> { t = 16; s = (26f + r.nextFloat() * 40f) * d }
                    else -> { t = if (roll < 0.80f) 17 else if (roll < 0.93f) 18 else 19; s = (6f + r.nextFloat() * 30f) * d }
                }
                decos.add(Deco(t, x, y, s, r.nextInt(1000)))
                made++
            }
        }
        decos.sortBy { it.y }
    }

    // ---- disegno ----

    private fun shadow(cv: Canvas, x: Float, y: Float, rx: Float, ry: Float, a: Int) {
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = Color.argb(a, 10, 25, 40)
        rf.set(x - rx, y - ry, x + rx, y + ry)
        cv.drawOval(rf, p)
    }

    private fun blob(cv: Canvas, x: Float, y: Float, r: Float, c: Int, v: Int) {
        val rnd = java.util.Random(v.toLong())
        tmp.reset()
        val k = 9
        for (i in 0 until k) {
            val a = i * 2.0 * Math.PI / k
            val rr = r * (0.65f + rnd.nextFloat() * 0.5f)
            val px2 = x + Math.cos(a).toFloat() * rr
            val py2 = y + Math.sin(a).toFloat() * rr * 0.7f
            if (i == 0) tmp.moveTo(px2, py2) else tmp.lineTo(px2, py2)
        }
        tmp.close()
        p.style = Paint.Style.FILL
        p.color = c
        cv.drawPath(tmp, p)
    }

    private fun disc(cv: Canvas, x: Float, y: Float, r: Float, c: Int) {
        p.style = Paint.Style.FILL
        p.color = c
        cv.drawCircle(x, y, r, p)
    }

    private fun poly(cv: Canvas, c: Int, vararg v: Float) {
        tmp.reset()
        tmp.moveTo(v[0], v[1])
        var i = 2
        while (i < v.size) {
            tmp.lineTo(v[i], v[i + 1])
            i += 2
        }
        tmp.close()
        p.style = Paint.Style.FILL
        p.color = c
        cv.drawPath(tmp, p)
    }

    private fun tree(cv: Canvas, x: Float, y: Float, r: Float, v: Int, snow: Boolean) {
        shadow(cv, x + r * 0.34f, y + r * 0.55f, r * 1.05f, r * 0.55f, 60)
        val rnd = java.util.Random(v.toLong() * 31L + 5L)
        val lobes = 6
        val dark: Int
        val mid: Int
        val lite: Int
        if (snow) {
            dark = Color.parseColor("#A9C6BB"); mid = Color.parseColor("#D2E3DC"); lite = Color.parseColor("#F6FBF9")
        } else {
            val g = v % 3
            dark = intArrayOf(Color.parseColor("#1E6334"), Color.parseColor("#26703A"), Color.parseColor("#1C6044"))[g]
            mid = intArrayOf(Color.parseColor("#2F8A48"), Color.parseColor("#379650"), Color.parseColor("#2A8558"))[g]
            lite = intArrayOf(Color.parseColor("#56B365"), Color.parseColor("#5FBF6A"), Color.parseColor("#4FB07A"))[g]
        }
        val ox = FloatArray(lobes)
        val oy = FloatArray(lobes)
        val rr = FloatArray(lobes)
        for (i in 0 until lobes) {
            val a = i * 2.0 * Math.PI / lobes + rnd.nextFloat()
            ox[i] = Math.cos(a).toFloat() * r * 0.52f
            oy[i] = Math.sin(a).toFloat() * r * 0.46f
            rr[i] = r * (0.46f + rnd.nextFloat() * 0.18f)
        }
        for (i in 0 until lobes) disc(cv, x + ox[i], y + oy[i], rr[i], dark)
        disc(cv, x, y, r * 0.62f, dark)
        for (i in 0 until lobes) disc(cv, x + ox[i] - r * 0.05f, y + oy[i] - r * 0.07f, rr[i] * 0.78f, mid)
        for (i in 0 until lobes) disc(cv, x + ox[i] - r * 0.10f, y + oy[i] - r * 0.14f, rr[i] * 0.42f, lite)
        disc(cv, x - r * 0.18f, y - r * 0.26f, r * 0.16f, Color.argb(120, 255, 255, 230))
    }

    private val spr = HashMap<Int, Bitmap?>()
    private val sp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Illustrazione realistica per la decorazione (se presente nel pacchetto), con scala relativa. */
    private fun spriteFor(o: Deco): Bitmap? {
        val key = o.t * 100000 + o.v
        if (spr.containsKey(key)) return spr[key]
        val b = biomeAt(o.y)
        val cat = when (o.t) {
            0, 1, 5 -> "cespugli_"
            2 -> "acqua_"
            3, 4 -> if (b == 1 || b == 0) "alberi_" else "pini_"
            6, 7 -> "rocce_"
            8, 9 -> "deserto_"
            10, 11, 12 -> "neve_"
            13, 14 -> "vulcano_"
            16 -> "cielo_"
            else -> null
        }
        val bm = if (cat == null) null else ArtPack.pick(ctx, cat, o.v)
        spr[key] = bm
        return bm
    }

    private fun drawDeco(cv: Canvas, o: Deco, now: Long) {
        val x = o.x
        val y = o.y
        val s = o.s
        val sb = spriteFor(o)
        if (sb != null) {
            val k = when (o.t) { 2 -> 3.6f; 16 -> 3.4f; 6, 7 -> 2.2f; 8, 9 -> 2.6f; 13, 14 -> 2.6f; 0, 1, 5 -> 2.0f; else -> 2.5f }
            val wd = s * k
            val ht = wd * sb.height / sb.width
            rf.set(x - wd / 2f, y - ht / 2f, x + wd / 2f, y + ht / 2f)
            cv.drawBitmap(sb, null, rf, sp)
            return
        }
        when (o.t) {
            0 -> { // cespuglio
                shadow(cv, x + s * 0.25f, y + s * 0.4f, s, s * 0.5f, 50)
                disc(cv, x, y, s * 0.9f, Color.parseColor("#4FA64A"))
                disc(cv, x - s * 0.15f, y - s * 0.18f, s * 0.62f, Color.parseColor("#6CC25D"))
                disc(cv, x - s * 0.25f, y - s * 0.3f, s * 0.24f, Color.parseColor("#9BE084"))
            }
            1 -> { // fiori
                val cols = intArrayOf(Color.parseColor("#FF6B8A"), Color.parseColor("#FFD84A"), Color.WHITE, Color.parseColor("#B58CFF"))
                for (k in 0 until 4) {
                    val ox = ((o.v shr (k * 2)) % 7 - 3) * s * 0.22f
                    val oy = ((o.v shr (k * 2 + 1)) % 7 - 3) * s * 0.18f
                    disc(cv, x + ox, y + oy, s * 0.17f, cols[(o.v + k) % 4])
                    disc(cv, x + ox, y + oy, s * 0.07f, Color.parseColor("#FFF3B0"))
                }
            }
            2 -> { // laghetto
                shadow(cv, x, y + s * 0.1f, s * 1.9f, s * 1.1f, 40)
                rf.set(x - s * 1.8f, y - s, x + s * 1.8f, y + s)
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#E8F6FF")
                cv.drawOval(rf, p)
                rf.set(x - s * 1.6f, y - s * 0.84f, x + s * 1.6f, y + s * 0.84f)
                p.color = Color.parseColor("#5EC2F0")
                cv.drawOval(rf, p)
                rf.set(x - s * 1.2f, y - s * 0.6f, x + s * 0.9f, y + s * 0.1f)
                p.color = Color.argb(110, 255, 255, 255)
                cv.drawOval(rf, p)
            }
            3, 7 -> { // sasso
                shadow(cv, x + s * 0.2f, y + s * 0.45f, s * 0.95f, s * 0.45f, 55)
                poly(cv, Color.parseColor("#7F7D78"), x - s * 0.9f, y + s * 0.1f, x - s * 0.5f, y - s * 0.6f, x + s * 0.4f, y - s * 0.55f, x + s * 0.95f, y + s * 0.05f, x + s * 0.5f, y + s * 0.55f, x - s * 0.5f, y + s * 0.5f)
                poly(cv, Color.parseColor("#A9A7A0"), x - s * 0.85f, y + s * 0.05f, x - s * 0.5f, y - s * 0.55f, x + s * 0.3f, y - s * 0.5f, x, y)
            }
            4 -> tree(cv, x, y, s, o.v, false)
            5 -> { // fungo
                shadow(cv, x + s * 0.2f, y + s * 0.3f, s * 0.6f, s * 0.3f, 50)
                disc(cv, x, y, s * 0.45f, Color.parseColor("#D9483B"))
                disc(cv, x - s * 0.15f, y - s * 0.12f, s * 0.12f, Color.WHITE)
                disc(cv, x + s * 0.14f, y + s * 0.08f, s * 0.09f, Color.WHITE)
            }
            6 -> { // picco
                shadow(cv, x + s * 0.3f, y + s * 0.62f, s * 1.1f, s * 0.35f, 60)
                poly(cv, Color.parseColor("#C9C6BE"), x, y - s, x - s * 0.95f, y + s * 0.6f, x + s * 0.05f, y + s * 0.6f)
                poly(cv, Color.parseColor("#8E8B85"), x, y - s, x + s * 0.05f, y + s * 0.6f, x + s * 0.95f, y + s * 0.6f)
                poly(cv, Color.WHITE, x, y - s, x - s * 0.38f, y - s * 0.38f, x - s * 0.1f, y - s * 0.3f, x + s * 0.1f, y - s * 0.42f, x + s * 0.34f, y - s * 0.34f)
            }
            8 -> { // duna
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#F5DC9E")
                tmp.reset()
                tmp.moveTo(x - s * 1.4f, y)
                tmp.quadTo(x, y - s * 0.9f, x + s * 1.4f, y)
                tmp.quadTo(x, y - s * 0.3f, x - s * 1.4f, y)
                cv.drawPath(tmp, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f * d
                p.color = Color.parseColor("#D9B460")
                tmp.reset()
                tmp.moveTo(x - s * 1.4f, y)
                tmp.quadTo(x, y - s * 0.3f, x + s * 1.4f, y)
                cv.drawPath(tmp, p)
                p.style = Paint.Style.FILL
            }
            9 -> { // cactus visto dall'alto
                shadow(cv, x + s * 0.2f, y + s * 0.3f, s * 0.5f, s * 0.25f, 50)
                p.style = Paint.Style.FILL
                p.color = Color.parseColor("#3E8F4B")
                rf.set(x - s * 0.16f, y - s * 0.5f, x + s * 0.16f, y + s * 0.3f)
                cv.drawRoundRect(rf, s * 0.16f, s * 0.16f, p)
                rf.set(x - s * 0.5f, y - s * 0.22f, x - s * 0.1f, y - s * 0.04f)
                cv.drawRoundRect(rf, s * 0.09f, s * 0.09f, p)
                rf.set(x + s * 0.1f, y - s * 0.4f, x + s * 0.5f, y - s * 0.22f)
                cv.drawRoundRect(rf, s * 0.09f, s * 0.09f, p)
                disc(cv, x - s * 0.05f, y - s * 0.3f, s * 0.06f, Color.parseColor("#FF8FB1"))
            }
            10 -> tree(cv, x, y, s, o.v, true)
            11 -> { // ghiaccio
                poly(cv, Color.parseColor("#A8DAF2"), x - s * 0.9f, y, x - s * 0.3f, y - s * 0.6f, x + s * 0.6f, y - s * 0.4f, x + s * 0.9f, y + s * 0.2f, x + s * 0.1f, y + s * 0.6f)
                poly(cv, Color.parseColor("#DDF3FD"), x - s * 0.8f, y - s * 0.02f, x - s * 0.3f, y - s * 0.52f, x + s * 0.2f, y - s * 0.4f, x - s * 0.1f, y + s * 0.02f)
            }
            12 -> { // cumulo di neve
                shadow(cv, x + s * 0.25f, y + s * 0.3f, s * 0.9f, s * 0.4f, 35)
                disc(cv, x, y, s * 0.75f, Color.parseColor("#D4E6F2"))
                disc(cv, x - s * 0.15f, y - s * 0.15f, s * 0.55f, Color.WHITE)
            }
            13 -> { // pozza di lava
                disc(cv, x, y, s * 1.35f, Color.argb(70, 255, 90, 0))
                disc(cv, x, y, s * 1.1f, Color.parseColor("#2A1818"))
                disc(cv, x, y, s * 0.95f, Color.parseColor("#FF5A00"))
                disc(cv, x - s * 0.1f, y - s * 0.1f, s * 0.7f, Color.parseColor("#FF8A1F"))
                disc(cv, x - s * 0.2f, y - s * 0.2f, s * 0.38f, Color.parseColor("#FFD25A"))
            }
            14 -> { // crepa
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                tmp.reset()
                tmp.moveTo(x - s * 1.2f, y)
                tmp.lineTo(x - s * 0.4f, y - s * 0.3f)
                tmp.lineTo(x + s * 0.1f, y + s * 0.15f)
                tmp.lineTo(x + s * 1.0f, y - s * 0.25f)
                p.strokeWidth = 8f * d
                p.color = Color.argb(70, 255, 90, 0)
                cv.drawPath(tmp, p)
                p.strokeWidth = 3f * d
                p.color = Color.parseColor("#FF8A1F")
                cv.drawPath(tmp, p)
                p.style = Paint.Style.FILL
            }
            15 -> { // brace che sale
                val t = ((now / 40 + o.v * 7) % 100) / 100f
                disc(cv, x + Math.sin((t * 6.28f).toDouble()).toFloat() * s * 0.3f, y - t * s * 2f, s * 0.12f * (1f - t), Color.argb((255 * (1f - t)).toInt(), 255, 170, 60))
            }
            16 -> { // nuvola
                shadow(cv, x + s * 0.25f, y + s * 0.85f, s * 1.1f, s * 0.35f, 28)
                val c = Color.argb(240, 255, 255, 255)
                disc(cv, x - s * 0.6f, y + s * 0.1f, s * 0.5f, c)
                disc(cv, x, y - s * 0.1f, s * 0.7f, c)
                disc(cv, x + s * 0.65f, y + s * 0.12f, s * 0.5f, c)
                disc(cv, x + s * 0.1f, y + s * 0.25f, s * 0.55f, c)
                disc(cv, x - s * 0.15f, y - s * 0.25f, s * 0.35f, Color.WHITE)
            }
            17 -> { // stella
                val tw = 120 + (100 * (0.5 + 0.5 * Math.sin(now / 600.0 + o.v))).toInt()
                disc(cv, x, y, Math.max(1.2f * d, s * 0.16f), Color.argb(tw, 255, 255, 255))
            }
            18 -> { // pianeta
                disc(cv, x, y, s * 0.9f, Color.parseColor("#7C5CFF"))
                disc(cv, x - s * 0.2f, y - s * 0.2f, s * 0.6f, Color.parseColor("#9D84FF"))
                disc(cv, x - s * 0.3f, y - s * 0.3f, s * 0.22f, Color.parseColor("#CDBFFF"))
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2.5f * d
                p.color = Color.argb(200, 255, 214, 120)
                rf.set(x - s * 1.4f, y - s * 0.3f, x + s * 1.4f, y + s * 0.3f)
                cv.drawOval(rf, p)
                p.style = Paint.Style.FILL
            }
            else -> { // nebulosa
                disc(cv, x, y, s * 3f, Color.argb(14, 255, 90, 200))
                disc(cv, x, y, s * 2.2f, Color.argb(16, 160, 90, 255))
                disc(cv, x, y, s * 1.3f, Color.argb(18, 90, 160, 255))
            }
        }
    }

    private fun roundText(cv: Canvas, t: String, cx: Float, cy: Float, size: Float, col: Int, bold: Boolean) {
        tp.textSize = size
        tp.color = col
        tp.typeface = if (bold) Kit.bold(ctx) else Kit.medium(ctx)
        tp.textAlign = Paint.Align.CENTER
        cv.drawText(t, cx, cy, tp)
    }

    private fun pill(cv: Canvas, t1: String, t2: String, cx: Float, top: Float, ca: Int) {
        tp.textSize = 12.5f * d
        tp.typeface = Kit.bold(ctx)
        val w1 = tp.measureText(t1)
        tp.textSize = 11.5f * d
        val w2 = if (t2.isEmpty()) 0f else tp.measureText(t2)
        val w = Math.max(w1, w2) + 22f * d
        val h = if (t2.isEmpty()) 28f * d else 46f * d
        rf.set(cx - w / 2f, top, cx + w / 2f, top + h)
        p.style = Paint.Style.FILL
        p.color = Color.argb(40, 0, 0, 0)
        cv.drawRoundRect(RectF(rf.left, rf.top + 2f * d, rf.right, rf.bottom + 2f * d), 14f * d, 14f * d, p)
        p.color = Color.argb(245, 255, 255, 255)
        cv.drawRoundRect(rf, 14f * d, 14f * d, p)
        roundText(cv, t1, cx, top + 19f * d, 12.5f * d, ink, true)
        if (t2.isNotEmpty()) roundText(cv, t2, cx, top + 37f * d, 11.5f * d, ca, true)
    }

    private fun biomeAt(y: Float): Int {
        var k = 0
        var best = Float.MAX_VALUE
        for (i in 0 until m) {
            val dd = Math.abs(py[i] - y)
            if (dd < best) {
                best = dd
                k = i
            }
        }
        return biome(k)
    }

    /** Foglie, petali, neve, faville... dipende dalla zona: partono dove tocchi o dove scorri. */
    private fun spawn(x: Float, y: Float, vx: Float, vy: Float, cnt: Int) {
        if (leaves.size > 240) return
        val b = biomeAt(y)
        for (i in 0 until cnt) {
            val kind: Int
            val col: Int
            val sz: Float
            when (b) {
                0 -> { kind = 1; col = intArrayOf(Color.parseColor("#FF8FB1"), Color.WHITE, Color.parseColor("#FFD84A"))[rnd.nextInt(3)]; sz = 4f }
                1 -> { kind = 0; col = intArrayOf(Color.parseColor("#6CC25D"), Color.parseColor("#9BCB4A"), Color.parseColor("#E39A2D"), Color.parseColor("#C8612B"))[rnd.nextInt(4)]; sz = 6f }
                2 -> { kind = 2; col = Color.parseColor("#B9B5AC"); sz = 2.6f }
                3 -> { kind = 2; col = Color.parseColor("#E6C27A"); sz = 2f }
                4 -> { kind = 3; col = Color.WHITE; sz = 3.2f }
                5 -> { kind = 4; col = Color.parseColor("#FF9A3C"); sz = 2.8f }
                6 -> { kind = 3; col = Color.argb(230, 255, 255, 255); sz = 5f }
                else -> { kind = 5; col = Color.parseColor("#FFE9A0"); sz = 4f }
            }
            val lf = Leaf(x + (rnd.nextFloat() - 0.5f) * 40f * d, y + (rnd.nextFloat() - 0.5f) * 40f * d,
                vx + (rnd.nextFloat() - 0.5f) * 140f * d, vy + (rnd.nextFloat() - 0.5f) * 120f * d,
                rnd.nextFloat() * 360f, (rnd.nextFloat() - 0.5f) * 420f, 2.2f + rnd.nextFloat() * 1.8f, kind, sz * d * (0.8f + rnd.nextFloat() * 0.8f), col)
            val pre = when (b) { 0 -> "petal_"; 1 -> "leaf_"; 4, 6 -> "snow_"; 5 -> "ember_"; 7 -> "seed_"; else -> null }
            if (pre != null) lf.spr = ArtPack.pick(ctx, pre, rnd.nextInt(1000))
            leaves.add(lf)
        }
    }

    private fun drawLeaves(cv: Canvas, dt: Float, vt: Float, vb: Float) {
        // dal movimento dello scorrimento
        getLocalVisibleRect(vis)
        if (lastTop != Int.MIN_VALUE) {
            val dy = vis.top - lastTop
            if (Math.abs(dy) > 2 * d) {
                val n = Math.min(3, 1 + (Math.abs(dy) / (14f * d)).toInt())
                val x = width * (0.1f + rnd.nextFloat() * 0.8f)
                val y = vis.top + (vis.bottom - vis.top) * (0.25f + rnd.nextFloat() * 0.5f)
                spawn(x, y, (rnd.nextFloat() - 0.5f) * 260f * d, -Math.signum(dy.toFloat()) * 160f * d, n)
            }
        }
        lastTop = vis.top
        // ambiente: qualcosa cade sempre piano
        ambient += dt
        if (ambient > 2.4f) {
            ambient = 0f
            val y = vis.top + (vis.bottom - vis.top) * rnd.nextFloat()
            val b = biomeAt(y)
            if (b == 1 || b == 4 || b == 5 || b == 7 || (b == 0 && rnd.nextInt(3) == 0)) spawn(width * rnd.nextFloat(), vis.top.toFloat(), 0f, 60f * d, 1)
        }
        val it = leaves.iterator()
        while (it.hasNext()) {
            val o = it.next()
            o.life -= dt
            if (o.life <= 0f) {
                it.remove()
                continue
            }
            val wobble = Math.sin((o.life * 5f + o.rot).toDouble()).toFloat() * 70f * d
            o.x += (o.vx + wobble) * dt
            o.y += o.vy * dt
            o.vy += (if (o.kind == 4 || o.kind == 5) -40f else 150f) * d * dt
            o.vx *= (1f - 0.9f * dt)
            o.rot += o.vr * dt
            if (o.y < vt - 60f * d || o.y > vb + 60f * d) continue
            val a = Math.min(1f, o.life * 1.2f)
            val ls = o.spr
            if (ls != null) {
                sp.alpha = (255 * a).toInt()
                val lw = o.sz * 3.6f
                val lh = lw * ls.height / ls.width
                cv.save()
                cv.rotate(o.rot, o.x, o.y)
                rf.set(o.x - lw / 2f, o.y - lh / 2f, o.x + lw / 2f, o.y + lh / 2f)
                cv.drawBitmap(ls, null, rf, sp)
                cv.restore()
                sp.alpha = 255
                continue
            }
            p.style = Paint.Style.FILL
            p.color = Color.argb((255 * a).toInt(), Color.red(o.col), Color.green(o.col), Color.blue(o.col))
            when (o.kind) {
                0 -> { // foglia
                    cv.save()
                    cv.rotate(o.rot, o.x, o.y)
                    rf.set(o.x - o.sz, o.y - o.sz * 0.5f, o.x + o.sz, o.y + o.sz * 0.5f)
                    cv.drawOval(rf, p)
                    p.color = Color.argb((120 * a).toInt(), 40, 60, 20)
                    cv.drawRect(o.x - o.sz, o.y - 0.5f * d, o.x + o.sz * 0.9f, o.y + 0.5f * d, p)
                    cv.restore()
                }
                1 -> { // petalo
                    cv.save()
                    cv.rotate(o.rot, o.x, o.y)
                    rf.set(o.x - o.sz * 0.6f, o.y - o.sz, o.x + o.sz * 0.6f, o.y + o.sz)
                    cv.drawOval(rf, p)
                    cv.restore()
                }
                4 -> { // brace
                    cv.drawCircle(o.x, o.y, o.sz * 2.2f, Paint(Paint.ANTI_ALIAS_FLAG).also { it2 -> it2.color = Color.argb((60 * a).toInt(), 255, 120, 20) })
                    cv.drawCircle(o.x, o.y, o.sz, p)
                }
                5 -> { // scintilla
                    cv.drawRect(o.x - o.sz, o.y - 0.7f * d, o.x + o.sz, o.y + 0.7f * d, p)
                    cv.drawRect(o.x - 0.7f * d, o.y - o.sz, o.x + 0.7f * d, o.y + o.sz, p)
                }
                else -> cv.drawCircle(o.x, o.y, o.sz, p)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        introT0 = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(cv: Canvas) {
        val W = width.toFloat()
        val H = height.toFloat()
        val gp = bg ?: return
        val now = SystemClock.uptimeMillis()
        cv.getClipBounds(clipR)
        val vt = clipR.top - 140f * d
        val vb = clipR.bottom + 140f * d
        // ingresso nel prato: la mappa arriva da un po' piu' vicino, da una nebbiolina chiara, e Argi entra camminando
        val intro = ((now - introT0) / 2400f).coerceIn(0f, 1f)
        val ie = intro * intro * (3f - 2f * intro)
        val zoom = 1.22f - 0.22f * ie
        cv.save()
        cv.scale(zoom, zoom, W / 2f, markerY)
        cv.drawRect(0f, 0f, W, H, gp)
        val tex = tbands.isNotEmpty()
        if (tex) {
            // dall'alto verso il basso: ogni fascia sfuma in alto sopra quella che sta sopra di lei
            for (k in tbands.indices.reversed()) {
                val bd = tbands[k]
                val bot = bd.bottom + 120f * d
                if (bot < vt || bd.top > vb) continue
                cv.drawRect(0f, Math.max(bd.top, vt), W, Math.min(bot, vb), bd.ground)
            }
        } else {
            // macchie di terreno
            for (q in patches) {
                if (q.y < vt - q.r || q.y > vb + q.r) continue
                blob(cv, q.x, q.y, q.r, q.c, q.v)
            }
        }
        // ruscello
        if (riverA.isEmpty.not() && vb > py[3] - stepPx && clipR.bottom > 0) {
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = 34f * d
            p.color = Color.parseColor("#E5D9AE")
            cv.drawPath(riverA, p)
            p.strokeWidth = 25f * d
            p.color = Color.parseColor("#4FB4E8")
            cv.drawPath(riverA, p)
            p.strokeWidth = 9f * d
            p.color = Color.argb(150, 190, 235, 255)
            cv.save()
            cv.translate(-4f * d, 0f)
            cv.drawPath(riverA, p)
            cv.restore()
            p.style = Paint.Style.FILL
        }

        // decorazioni dietro al sentiero
        for (o in decos) {
            if (o.y < vt) continue
            if (o.y > vb) break
            drawDeco(cv, o, now)
        }

        // sentiero
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = 36f * d
        p.color = Color.argb(60, 10, 25, 40)
        cv.save()
        cv.translate(0f, 5f * d)
        cv.drawPath(path, p)
        cv.restore()
        if (tbands.isNotEmpty()) {
            for (bd in tbands) {
                if (bd.bottom < vt || bd.top > vb) continue
                cv.save()
                cv.clipRect(0f, bd.top, W, bd.bottom)
                cv.drawPath(path, bd.edge)
                cv.drawPath(path, bd.road)
                cv.restore()
            }
        } else {
            p.strokeWidth = 34f * d
            p.color = Color.parseColor("#B08A52")
            cv.drawPath(path, p)
            p.strokeWidth = 27f * d
            p.color = Color.parseColor("#EAD7A8")
            cv.drawPath(path, p)
        }
        p.style = Paint.Style.STROKE
        // tratto gia' percorso: oro
        p.strokeWidth = 34f * d
        p.color = Color.argb(70, 255, 200, 61)
        cv.drawPath(done, p)
        p.strokeWidth = 20f * d
        p.color = Color.argb(205, 255, 200, 61)
        cv.drawPath(done, p)
        p.strokeWidth = 8f * d
        p.color = Color.argb(160, 255, 255, 255)
        cv.drawPath(done, p)
        p.style = Paint.Style.FILL

        // tappe
        var nextI = -1
        for (i in 0 until m) if (n < nodes[i]) { nextI = i; break }
        for (i in 0 until m) {
            val y = py[i]
            if (y < vt || y > vb) continue
            val x = px[i]
            val last = i == m - 1
            val reached = n >= nodes[i]
            val isNext = i == nextI
            val sz = (if (last) 150f else 92f) * d
            if (last) {
                // raggi dorati che ruotano piano
                val a0 = (now % 24000L) / 24000f * 360f
                cv.save()
                cv.rotate(a0, x, y)
                p.color = Color.argb(if (reached) 90 else 46, 255, 214, 90)
                for (k in 0 until 14) {
                    val ang = Math.toRadians((k * 360.0 / 14.0))
                    val ang2 = Math.toRadians((k * 360.0 / 14.0) + 9.0)
                    tmp.reset()
                    tmp.moveTo(x, y)
                    tmp.lineTo(x + Math.cos(ang).toFloat() * sz * 1.9f, y + Math.sin(ang).toFloat() * sz * 1.9f)
                    tmp.lineTo(x + Math.cos(ang2).toFloat() * sz * 1.9f, y + Math.sin(ang2).toFloat() * sz * 1.9f)
                    tmp.close()
                    cv.drawPath(tmp, p)
                }
                cv.restore()
            }
            shadow(cv, x, y + sz * 0.46f, sz * 0.5f, sz * 0.12f, 70)
            // lastra di pietra con bordo
            val half = sz * 0.56f
            rf.set(x - half, y - half * 0.92f, x + half, y + half * 0.92f)
            p.style = Paint.Style.FILL
            p.color = Color.parseColor("#6E675C")
            cv.drawRoundRect(RectF(rf.left, rf.top + 6f * d, rf.right, rf.bottom + 6f * d), 20f * d, 20f * d, p)
            p.color = Color.parseColor("#B7B0A3")
            cv.drawRoundRect(rf, 20f * d, 20f * d, p)
            p.color = Color.parseColor("#D4CEC2")
            cv.drawRoundRect(RectF(rf.left + 4f * d, rf.top + 4f * d, rf.right - 4f * d, rf.centerY()), 16f * d, 16f * d, p)
            p.color = Color.parseColor("#A39C90")
            cv.drawRoundRect(RectF(rf.left + 6f * d, rf.centerY(), rf.right - 6f * d, rf.bottom - 5f * d), 14f * d, 14f * d, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f * d
            p.color = if (reached) gold else if (isNext) Color.parseColor("#3FA9F5") else Color.argb(0, 0, 0, 0)
            cv.drawRoundRect(rf, 20f * d, 20f * d, p)
            p.style = Paint.Style.FILL
            if (isNext) {
                val t = ((now % 1600L) / 1600f)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 4f * d
                p.color = Color.argb((160 * (1f - t)).toInt(), 63, 169, 245)
                rf.set(x - sz * (0.58f + t * 0.4f), y - sz * (0.53f + t * 0.37f), x + sz * (0.58f + t * 0.4f), y + sz * (0.53f + t * 0.37f))
                cv.drawRoundRect(rf, 24f * d, 24f * d, p)
                p.style = Paint.Style.FILL
            }
            val res = if (i == 0) R.drawable.ai_wall else msBitmapRes(nodes[i])
            val bmp: Bitmap? = ArtCache.get(ctx, res)
            if (bmp != null) {
                val ip = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (!reached) {
                    ip.colorFilter = gray
                    ip.alpha = 150
                }
                val isz = sz * 0.92f
                rf.set(x - isz / 2f, y - isz / 2f, x + isz / 2f, y + isz / 2f)
                cv.drawBitmap(bmp, null, rf, ip)
            }
            val t1 = if (i == 0) L.t("Partenza") else Streak.label(nodes[i])
            val t2 = if (i == 0) "" else L.f("+%d punti", Game.bonusFor(nodes[i]))
            pill(cv, t1, t2, x, y + sz * 0.66f, if (reached) goldLip else soft)
        }

        // Argi sul sentiero
        val st = Argi.still(ctx, Argi.exprNow(ctx))
        if (st != null) {
            val a = 104f * d
            val ax = markerX - 62f * d
            val walk = (intro / 0.85f).coerceIn(0f, 1f)
            val we = walk * walk * (3f - 2f * walk)
            val ay = markerY + (1f - we) * 190f * d
            if (ay > vt && ay < vb) {
                shadow(cv, ax, ay + 2f * d, a * 0.32f, a * 0.07f, 80)
                val ip = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                rf.set(ax - a / 2f, ay - a * 0.92f, ax + a / 2f, ay + a * 0.08f)
                ip.alpha = (255 * Math.min(1f, walk * 2f)).toInt()
                val hop = Math.abs(Math.sin(walk * 22.0)).toFloat() * 9f * d * (1f - we)
                rf.offset(0f, -hop)
                cv.drawBitmap(st, null, rf, ip)
                if (walk >= 1f) pill(cv, L.t("Sei qui"), "", ax, ay - a * 1.18f, goldLip)
            }
        }
        val dtL = if (lastDraw == 0L) 0.016f else Math.min(0.05f, (now - lastDraw) / 1000f)
        lastDraw = now
        drawLeaves(cv, dtL, vt, vb)
        cv.restore()
        val vg = vig
        if (vg != null) cv.drawRect(0f, vt, W, vb, vg)
        if (intro < 1f) {
            p.style = Paint.Style.FILL
            p.shader = null
            p.color = Color.argb((235 * (1f - Math.min(1f, intro * 1.6f))).toInt().coerceIn(0, 255), 232, 247, 214)
            cv.drawRect(0f, vt, W, vb, p)
        }
        if (running) postInvalidateOnAnimation()
    }

    private fun msBitmapRes(s: Int): Int = when (s) {
        3 -> R.drawable.ms_003
        7 -> R.drawable.ms_007
        14 -> R.drawable.ms_014
        30 -> R.drawable.ms_030
        60 -> R.drawable.ms_060
        21 -> R.drawable.ms_014
        45 -> R.drawable.ms_030
        80 -> R.drawable.ms_060
        100, 125, 150, 180, 210, 250, 300 -> R.drawable.ms_100
        else -> R.drawable.ms_365
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_MOVE) {
            spawn(ev.x, ev.y, (ev.x - tx) * 8f, (ev.y - ty) * 6f, 2)
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            tx = ev.x
            ty = ev.y
            spawn(ev.x, ev.y, 0f, 0f, 3)
            return true
        }
        tx = ev.x
        ty = ev.y
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            for (i in 1 until m) {
                val r = (if (i == m - 1) 80f else 52f) * d
                val dx = ev.x - px[i]
                val dy = ev.y - py[i]
                if (dx * dx + dy * dy < r * r) {
                    onNode(i)
                    return true
                }
            }
        }
        return true
    }
}
