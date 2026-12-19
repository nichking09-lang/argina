package it.muro.app

import android.content.Context

object Store {
    private fun p(c: Context) =
        c.applicationContext.getSharedPreferences("muro", Context.MODE_PRIVATE)

    fun l(c: Context, k: String, d: Long = 0L): Long = p(c).getLong(k, d)
    fun setL(c: Context, k: String, v: Long) {
        p(c).edit().putLong(k, v).apply()
    }

    fun i(c: Context, k: String, d: Int = 0): Int = p(c).getInt(k, d)
    fun setI(c: Context, k: String, v: Int) {
        p(c).edit().putInt(k, v).apply()
    }

    fun s(c: Context, k: String, d: String = ""): String = p(c).getString(k, d) ?: d
    fun setS(c: Context, k: String, v: String) {
        p(c).edit().putString(k, v).apply()
    }

    fun b(c: Context, k: String): Boolean = p(c).getBoolean(k, false)
    fun setB(c: Context, k: String, v: Boolean) {
        p(c).edit().putBoolean(k, v).apply()
    }
}
