package com.ivangames.frontline

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Порт LAN-игры. Хост открывает его, клиенты подключаются по IP. */
const val NET_PORT = 7777

// биты кнопок (отправляются клиентом только в момент нажатия)
const val F_JUMP = 1
const val F_RELOAD = 2
const val F_ADS = 4
const val F_CROUCH = 8
const val F_SWAP = 16
const val F_GREN = 32
const val F_HEAL = 64
const val F_SCOUT = 128
const val F_KAMI = 256

/** Управление удалённого игрока: хост получает его от клиента. */
class RemoteCtl {
    @Volatile var mx = 0f
    @Volatile var my = 0f
    @Volatile var yaw = 0f
    @Volatile var pitch = 0f
    @Volatile var fire = false
    private var flags = 0
    @Synchronized fun addFlags(f: Int) { flags = flags or f }
    @Synchronized fun takeFlags(): Int { val f = flags; flags = 0; return f }
}

/** Хост: принимает до трёх клиентов и каждые 33 мс рассылает последний снимок мира. */
class NetHost(port: Int) {
    class Conn(val slot: Int, val sock: Socket, val ctl: RemoteCtl) {
        lateinit var out: BufferedWriter
    }

    val clients = CopyOnWriteArrayList<Conn>()
    @Volatile var snap = ""
    @Volatile var running = true
    private val server = ServerSocket(port)

    fun start() {
        thread(isDaemon = true) { acceptLoop() }
        thread(isDaemon = true) { sendLoop() }
    }

    private fun acceptLoop() {
        while (running) {
            val s = try { server.accept() } catch (e: Exception) { return }
            val slot = (1..3).firstOrNull { sl -> clients.none { it.slot == sl } }
            if (slot == null) { try { s.close() } catch (e: Exception) { }; continue }
            try {
                s.tcpNoDelay = true
                val conn = Conn(slot, s, RemoteCtl())
                conn.out = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                conn.out.write("ID $slot\n")
                conn.out.flush()
                clients.add(conn)
                thread(isDaemon = true) { readLoop(conn) }
            } catch (e: Exception) {
                try { s.close() } catch (x: Exception) { }
            }
        }
    }

    private fun readLoop(c: Conn) {
        try {
            val r = BufferedReader(InputStreamReader(c.sock.getInputStream(), Charsets.UTF_8))
            while (true) {
                val line = r.readLine() ?: break
                if (line.startsWith("IN ")) {
                    val t = line.split(' ')
                    if (t.size >= 7) {
                        c.ctl.mx = t[1].toFloat()
                        c.ctl.my = t[2].toFloat()
                        c.ctl.yaw = t[3].toFloat()
                        c.ctl.pitch = t[4].toFloat()
                        c.ctl.fire = t[5] == "1"
                        c.ctl.addFlags(t[6].toInt())
                    }
                }
            }
        } catch (e: Exception) { }
        clients.remove(c)
        try { c.sock.close() } catch (e: Exception) { }
    }

    private fun sendLoop() {
        while (running) {
            try { Thread.sleep(33) } catch (e: InterruptedException) { return }
            val line = snap
            if (line.isEmpty()) continue
            for (c in clients) {
                try {
                    synchronized(c) { c.out.write(line); c.out.write("\n"); c.out.flush() }
                } catch (e: Exception) {
                    clients.remove(c)
                    try { c.sock.close() } catch (x: Exception) { }
                }
            }
        }
    }

    fun close() {
        running = false
        try { server.close() } catch (e: Exception) { }
        for (c in clients) try { c.sock.close() } catch (e: Exception) { }
        clients.clear()
    }
}

/** Клиент: получает ID и снимки от хоста, отправляет своё управление. */
class NetClient(host: String, port: Int) {
    val sock = Socket()
    private val out: BufferedWriter
    @Volatile var myId = -1
    @Volatile var lastSnap = ""
    @Volatile var lost = false
    @Volatile var aimYaw = 0f
    @Volatile var aimPitch = 0f

    init {
        sock.connect(InetSocketAddress(host, port), 4000)
        sock.tcpNoDelay = true
        out = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
    }

    fun start() {
        thread(isDaemon = true) { readLoop() }
        thread(isDaemon = true) { sendLoop() }
    }

    private fun readLoop() {
        try {
            val r = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            while (true) {
                val line = r.readLine() ?: break
                if (line.startsWith("ID ")) myId = line.substring(3).trim().toInt()
                else if (line.startsWith("SNAP")) lastSnap = line
            }
        } catch (e: Exception) { }
        lost = true
    }

    private fun sendLoop() {
        while (!lost) {
            try { Thread.sleep(33) } catch (e: InterruptedException) { return }
            val flags = takeEdges()
            val line = "IN " + Input.moveX + " " + Input.moveY + " " + aimYaw + " " + aimPitch + " " +
                (if (Input.fire) 1 else 0) + " " + flags + "\n"
            try {
                synchronized(out) { out.write(line); out.flush() }
            } catch (e: Exception) {
                lost = true
                return
            }
        }
    }

    /** Нажатия кнопок уходят один раз, в пакете, где они случились. */
    private fun takeEdges(): Int {
        var f = 0
        if (Input.evJump) { f = f or F_JUMP; Input.evJump = false }
        if (Input.evReload) { f = f or F_RELOAD; Input.evReload = false }
        if (Input.evAds) { f = f or F_ADS; Input.evAds = false }
        if (Input.evCrouch) { f = f or F_CROUCH; Input.evCrouch = false }
        if (Input.evSwap) { f = f or F_SWAP; Input.evSwap = false }
        if (Input.evGrenade) { f = f or F_GREN; Input.evGrenade = false }
        if (Input.evHeal) { f = f or F_HEAL; Input.evHeal = false }
        if (Input.evScout) { f = f or F_SCOUT; Input.evScout = false }
        if (Input.evKami) { f = f or F_KAMI; Input.evKami = false }
        return f
    }

    fun close() {
        lost = true
        try { sock.close() } catch (e: Exception) { }
    }
}

/** IPv4 адрес этого устройства в Wi-Fi сети (для показа хосту и в меню). */
fun localIp(): String {
    try {
        for (ni in NetworkInterface.getNetworkInterfaces()) {
            if (!ni.isUp || ni.isLoopback) continue
            for (a in ni.inetAddresses) {
                if (a is Inet4Address && !a.isLoopbackAddress) {
                    val h = a.hostAddress
                    if (h != null) return h
                }
            }
        }
    } catch (e: Exception) { }
    return "?"
}
