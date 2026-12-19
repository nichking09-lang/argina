package it.muro.app

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

/**
 * VPN locale che instrada SOLO il traffico DNS (un finto server 10.77.0.1).
 * Ogni richiesta DNS passa da qui: se il dominio e' bloccato risponde NXDOMAIN,
 * altrimenti la inoltra a un resolver con filtro adulti (Cloudflare 1.1.1.3).
 */
class DnsVpnService : VpnService() {

    companion object {
        @Volatile
        var up = false

        const val FAKE_DNS = "10.77.0.1"
        val UPSTREAM = arrayOf("1.1.1.3", "1.0.0.3", "185.228.168.10")

        fun start(c: Context) {
            try {
                c.startService(Intent(c, DnsVpnService::class.java))
            } catch (e: Exception) {
            }
        }

        fun stop(c: Context) {
            try {
                c.stopService(Intent(c, DnsVpnService::class.java))
            } catch (e: Exception) {
            }
        }
    }

    private var tun: ParcelFileDescriptor? = null

    @Volatile
    private var running = false
    private val pool = Executors.newFixedThreadPool(6)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running) startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        try {
            val b = Builder()
                .setSession("Argina")
                .addAddress("10.77.0.2", 32)
                .addDnsServer(FAKE_DNS)
                .addRoute(FAKE_DNS, 32)
                .setBlocking(true)
            tun = b.establish()
        } catch (e: Exception) {
            tun = null
        }
        if (tun == null) {
            up = false
            return
        }
        running = true
        up = true
        val t = Thread { loop() }
        t.isDaemon = true
        t.start()
    }

    private fun loop() {
        val fd = tun ?: return
        val inp = FileInputStream(fd.fileDescriptor)
        val out = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        try {
            while (running) {
                val n = inp.read(buf)
                if (n < 0) break
                if (n < 28) continue
                val ver = (buf[0].toInt() shr 4) and 0xF
                if (ver != 4) continue
                val ihl = (buf[0].toInt() and 0xF) * 4
                if (buf[9].toInt() != 17) continue
                if (n < ihl + 8) continue
                val dport = u16(buf, ihl + 2)
                if (dport != 53) continue
                val total = Math.min(u16(buf, 2), n)
                val dnsLen = total - ihl - 8
                if (dnsLen < 12) continue
                val dns = buf.copyOfRange(ihl + 8, ihl + 8 + dnsLen)
                val srcIp = buf.copyOfRange(12, 16)
                val dstIp = buf.copyOfRange(16, 20)
                val sport = u16(buf, ihl)
                pool.execute { answer(dns, srcIp, dstIp, sport, out) }
            }
        } catch (e: Exception) {
        } finally {
            running = false
            up = false
        }
    }

    private fun answer(q: ByteArray, srcIp: ByteArray, dstIp: ByteArray, sport: Int, out: FileOutputStream) {
        try {
            val parsed = parseQuestion(q)
            val resp: ByteArray? =
                if (parsed != null && Blocklist.blocked(this, parsed.first)) nxdomain(q, parsed.second)
                else forward(q)
            if (resp != null) writeUdp(out, srcIp, dstIp, sport, resp)
        } catch (e: Exception) {
        }
    }

    private fun parseQuestion(q: ByteArray): Pair<String, Int>? {
        var i = 12
        val sb = StringBuilder()
        while (i < q.size) {
            val l = q[i].toInt() and 0xFF
            if (l == 0) {
                i++
                break
            }
            if ((l and 0xC0) != 0) return null
            if (i + 1 + l > q.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(q, i + 1, l, Charsets.US_ASCII))
            i += 1 + l
        }
        if (i + 4 > q.size) return null
        return Pair(sb.toString(), i + 4)
    }

    private fun nxdomain(q: ByteArray, end: Int): ByteArray {
        val r = q.copyOfRange(0, end)
        r[2] = (0x80 or (q[2].toInt() and 0x01)).toByte()
        r[3] = 0x83.toByte()
        for (k in 6..11) r[k] = 0.toByte()
        return r
    }

    private fun forward(q: ByteArray): ByteArray? {
        for (ip in UPSTREAM) {
            try {
                val s = DatagramSocket()
                try {
                    protect(s)
                    s.soTimeout = 3500
                    s.send(DatagramPacket(q, q.size, InetAddress.getByName(ip), 53))
                    val rb = ByteArray(4096)
                    val rp = DatagramPacket(rb, rb.size)
                    s.receive(rp)
                    return rb.copyOfRange(0, rp.length)
                } finally {
                    s.close()
                }
            } catch (e: Exception) {
            }
        }
        return null
    }

    private fun writeUdp(out: FileOutputStream, srcIp: ByteArray, dstIp: ByteArray, sport: Int, dns: ByteArray) {
        val total = 20 + 8 + dns.size
        val p = ByteArray(total)
        p[0] = 0x45.toByte()
        p[2] = (total shr 8).toByte()
        p[3] = total.toByte()
        p[6] = 0x40.toByte()
        p[8] = 64.toByte()
        p[9] = 17.toByte()
        System.arraycopy(dstIp, 0, p, 12, 4)
        System.arraycopy(srcIp, 0, p, 16, 4)
        val ck = checksum(p, 0, 20)
        p[10] = (ck shr 8).toByte()
        p[11] = ck.toByte()
        p[21] = 53.toByte()
        p[22] = (sport shr 8).toByte()
        p[23] = sport.toByte()
        val ul = 8 + dns.size
        p[24] = (ul shr 8).toByte()
        p[25] = ul.toByte()
        System.arraycopy(dns, 0, p, 28, dns.size)
        synchronized(out) { out.write(p) }
    }

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var s = 0L
        var i = off
        while (i < off + len) {
            s += (((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)).toLong()
            i += 2
        }
        while ((s shr 16) != 0L) s = (s and 0xFFFFL) + (s shr 16)
        return (s.inv() and 0xFFFFL).toInt()
    }

    private fun u16(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    override fun onRevoke() {
        shutdown()
        if (Gates.armed(this)) start(this)
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        running = false
        up = false
        try {
            tun?.close()
        } catch (e: Exception) {
        }
        tun = null
    }
}
