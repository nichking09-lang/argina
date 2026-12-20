package it.muro.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator

enum class Mood { HAPPY, PROUD, SLEEPY, WORRIED, FIRE }

/** "Argi", la mascotte di Argina: un mattoncino azzurro (di fuoco dopo 5 giorni di serie). */
object Mascot {
    private val cache = HashMap<String, Bitmap>()

    fun moodNow(c: Context): Mood {
        if (!Gates.armed(c)) return Mood.HAPPY
        val n = Streak.current(c)
        val hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when {
            n == 0 -> Mood.WORRIED
            n >= 5 -> Mood.FIRE
            hr < 6 || hr >= 23 -> Mood.SLEEPY
            n >= 3 -> Mood.PROUD
            else -> Mood.HAPPY
        }
    }

    private fun res(m: Mood): Int = when (m) {
        Mood.FIRE -> R.drawable.mascot_fire
        Mood.PROUD -> R.drawable.mascot_proud
        Mood.SLEEPY -> R.drawable.mascot_sleepy
        Mood.WORRIED -> R.drawable.mascot_worried
        else -> R.drawable.mascot_happy
    }

    /** sample = 1 grande (768 px), 2 medio (384 px), 4 piccolo. */
    @Synchronized
    fun bitmap(c: Context, m: Mood, sample: Int = 1): Bitmap {
        val key = m.name + sample
        cache[key]?.let { return it }
        val o = BitmapFactory.Options()
        o.inSampleSize = sample
        val b = BitmapFactory.decodeResource(c.applicationContext.resources, res(m), o)
        cache[key] = b
        return b
    }
}

/**
 * Mascotte viva: respira sempre e, ogni pochi secondi, fa qualcosa da sola (salta, doppio salto,
 * dondola, si allunga). Si inclina in prospettiva col telefono e salta alto quando la tocchi.
 */
/** Animazioni vere di Argi, ricavate dai video: assets/argi/<nome>.bin a 15 fotogrammi al secondo. */
object Clips {
    const val FPS = 15
    val counts = mapOf(
        // blu
        "in" to 38, "idle" to 44, "jump" to 35, "wave" to 42, "party" to 36, "force" to 35,
        "worry" to 38, "sleep" to 33, "sleepL" to 19, "worryL" to 13,
        // momenti dell'app (blu): nuovo livello, serie persa, buongiorno, scudo, pollice in su
        "lvl" to 31, "lost" to 42, "morn" to 40, "shield" to 42, "thumb" to 38,
        // fuoco
        "f_in" to 42, "f_idle" to 45, "f_jump" to 46, "f_wave" to 40, "f_party" to 38
    )
    // fotogrammi gia' decodificati, e le clip intere (un solo file per clip: assets/argi/<nome>.bin)
    private val cache = object : android.util.LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val packs = object : android.util.LruCache<String, ByteArray>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    private fun pack(c: Context, name: String): ByteArray? {
        packs.get(name)?.let { return it }
        return try {
            c.applicationContext.assets.open("argi/$name.bin").use { it.readBytes() }.also { packs.put(name, it) }
        } catch (e: Exception) {
            null
        }
    }

    fun rest(c: Context, fire: Boolean): Bitmap? {
        val f = if (fire) "f_rest" else "rest"
        cache.get(f)?.let { return it }
        return try {
            c.applicationContext.assets.open("argi/$f.webp").use { BitmapFactory.decodeStream(it) }?.also { cache.put(f, it) }
        } catch (e: Exception) {
            null
        }
    }

    /** Formato del .bin: n, poi n+1 posizioni, poi le immagini una dopo l'altra (tutti interi a 32 bit). */
    fun frame(c: Context, name: String, i: Int): Bitmap? {
        val key = "$name#$i"
        cache.get(key)?.let { return it }
        val d = pack(c, name) ?: return null
        return try {
            val bb = java.nio.ByteBuffer.wrap(d)
            val n = bb.getInt(0)
            if (i < 0 || i >= n) return null
            val base = 4 + (n + 1) * 4
            val from = bb.getInt(4 + i * 4)
            val to = bb.getInt(4 + (i + 1) * 4)
            BitmapFactory.decodeByteArray(d, base + from, to - from)?.also { cache.put(key, it) }
        } catch (e: Exception) {
            null
        }
    }
}

class MascotView(c: Context) : View(c), android.hardware.SensorEventListener {
    var mood: Mood = Mood.HAPPY
        set(v) {
            if (field != v) {
                field = v
                clip = null
                invalidate()
            }
        }

    /** Prima apertura del mattino: Argi entra stiracchiandosi invece di saltare. */
    var morning = false

    private var anim: ValueAnimator? = null
    private var tx = 0f
    private var ty = 0f
    private var gx = 0f
    private var gy = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cam = android.graphics.Camera()
    private val mat = android.graphics.Matrix()
    private val rnd = java.util.Random()

    private var clip: String? = null
    private var clipT0 = 0L
    private var cur: Bitmap? = null
    private var curKey = ""
    private var intro = true
    private var nextAt = 0L
    private var br = 0f

    init {
        isClickable = true
        setOnClickListener { tap() }
    }

    private fun fire() = mood == Mood.FIRE

    /** Le cinque azioni base hanno la versione di fuoco (prefisso f_). */
    private fun nm(base: String) = if (fire()) "f_$base" else base

    private fun play(name: String) {
        clip = name
        clipT0 = android.os.SystemClock.uptimeMillis()
    }

    /** Momenti dell'app: lvl (nuovo livello), lost (serie persa), shield (scudo), thumb. Col fuoco: coriandoli. */
    fun event(e: String) = play(if (fire()) "f_party" else e)

    /** Tocco: ogni umore risponde a modo suo. */
    private fun tap() = play(
        when (mood) {
            Mood.SLEEPY -> "sleep"
            Mood.WORRIED -> "worry"
            else -> nm("party")
        }
    )

    fun celebrate() = tap()

    /** Fotogramma da mostrare ora; null se mancano i file (si usa lo sprite fermo). */
    private fun clipFrame(now: Long): Bitmap? {
        val name: String
        val i: Int
        val cl = clip
        if (cl != null) {
            val n = Clips.counts[cl] ?: 1
            val k = ((now - clipT0) * Clips.FPS / 1000L).toInt()
            if (k >= n) {
                clip = null
                nextAt = now + 3500L + rnd.nextInt(3500)
                return clipFrame(now)
            }
            name = cl
            i = k
        } else if (mood == Mood.SLEEPY || mood == Mood.WORRIED) {
            // loop avanti e indietro del respiro / dell'ansia
            name = if (mood == Mood.SLEEPY) "sleepL" else "worryL"
            val n = Clips.counts[name] ?: 2
            val p = ((now * Clips.FPS / 1000L) % (2 * (n - 1))).toInt()
            i = if (p < n) p else 2 * (n - 1) - p
        } else {
            // fermo con un respiro; ogni tanto fa qualcosa da solo
            if (nextAt == 0L) nextAt = now + 2500L
            if (now >= nextAt && width > 0) {
                val pool = if (fire()) arrayOf("f_idle", "f_jump", "f_wave", "f_idle", "f_jump")
                else arrayOf("idle", "jump", "wave", "force", "thumb", "idle", "wave", "jump")
                play(pool[rnd.nextInt(pool.size)])
                return clipFrame(now)
            }
            val b = Math.sin(now / 420.0).toFloat()
            br = b
            return Clips.rest(context, fire())
        }
        val key = "$name$i"
        if (key != curKey) {
            curKey = key
            cur = Clips.frame(context, name, i) ?: cur
        }
        return cur
    }

    private fun step(now: Long) {
        br = 0f
        if (intro && width > 0) {
            intro = false
            if (mood != Mood.SLEEPY && mood != Mood.WORRIED) {
                if (morning && !fire()) {
                    Store.setL(context, "g_morn", java.time.LocalDate.now().toEpochDay())
                    play("morn")
                } else {
                    play(nm("in"))
                }
            }
        }
        cur = clipFrame(now)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        intro = true
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = 1000L
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener {
            tx += (gx - tx) * 0.12f
            ty += (gy - ty) * 0.12f
            step(android.os.SystemClock.uptimeMillis())
            invalidate()
        }
        a.start()
        anim = a
        try {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager
            val s = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
            if (s != null) sm.registerListener(this, s, android.hardware.SensorManager.SENSOR_DELAY_UI)
        } catch (e: Exception) {
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        anim = null
        try {
            (context.getSystemService(Context.SENSOR_SERVICE) as android.hardware.SensorManager).unregisterListener(this)
        } catch (e: Exception) {
        }
        super.onDetachedFromWindow()
    }

    override fun onSensorChanged(e: android.hardware.SensorEvent) {
        gx = Math.max(-1f, Math.min(1f, e.values[0] / 5f)) * -16f
        gy = Math.max(-1f, Math.min(1f, (e.values[1] - 5f) / 5f)) * 12f
    }

    override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}

    override fun onDraw(canvas: Canvas) {
        val s = Math.min(width, height).toFloat()
        if (s <= 0f) return
        val bmp = cur ?: Mascot.bitmap(context, mood)
        val cx = width / 2f
        val ground = height.toFloat()

        shadow.color = android.graphics.Color.argb(70, 11, 37, 69)
        val sw = s * 0.34f
        canvas.drawOval(RectF(cx - sw, ground - s * 0.03f, cx + sw, ground + s * 0.015f), shadow)

        canvas.save()
        cam.save()
        cam.rotateY(tx)
        cam.rotateX(ty)
        cam.getMatrix(mat)
        cam.restore()
        mat.preTranslate(-cx, -(ground - s / 2f))
        mat.postTranslate(cx, ground - s / 2f)
        canvas.concat(mat)
        canvas.translate(cx, ground)
        canvas.scale(1f + br * 0.008f, 1f - br * 0.010f)
        val left = -s / 2f
        canvas.drawBitmap(bmp, null, RectF(left, -s, left + s, 0f), paint)
        canvas.restore()
    }
}
