package com.warden.launcher

import android.content.Context
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oracle.dalvik.VMLauncher
import net.kdt.pojavlaunch.utils.JREUtils
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream

object JavaTest {
    var log by mutableStateOf("")
    var running by mutableStateOf(false)

    private var progressFile: File? = null

    private fun p(s: String) {
        log += s + "\n"
        try { progressFile?.appendText(s + "\n") } catch (_: Exception) {}
    }

    private fun dumpThreads() {
        try {
            val dirs = File("/proc/self/task").listFiles() ?: return
            p("--- hilos del proceso (${dirs.size}) ---")
            for (d in dirs.sortedBy { it.name }.take(40)) {
                val comm = try { File(d, "comm").readText().trim() } catch (e: Exception) { "?" }
                val wch = try { File(d, "wchan").readText().trim() } catch (e: Exception) { "" }
                p("${d.name} $comm $wch")
            }
        } catch (e: Throwable) {
            p("no pude listar hilos: $e")
        }
    }

    fun loadPrevious(ctx: Context) {
        if (running || log.isNotEmpty()) return
        val f = File(ctx.applicationContext.filesDir, "java_progress.log")
        if (f.exists() && f.length() > 0) log = "Registro de la última vez:\n" + f.readText() + exitInfo(ctx)
    }

    /** Pregunta a Android por qué se cerró el proceso la última vez (Android 11 o más). */
    private fun exitInfo(ctx: Context): String {
        if (android.os.Build.VERSION.SDK_INT < 30) return ""
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val i = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 1).firstOrNull() ?: return ""
            val sb = StringBuilder("\n--- Último cierre ---\nrazón=${i.reason} estado=${i.status} ${i.description}\n")
            if (i.reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE) {
                val bytes = i.traceInputStream?.use { it.readBytes() }
                if (bytes != null) {
                    val strs = ArrayList<String>()
                    val cur = StringBuilder()
                    for (b in bytes) {
                        val c = b.toInt() and 0xFF
                        if (c in 32..126) cur.append(c.toChar()) else {
                            if (cur.length >= 6) strs.add(cur.toString())
                            cur.setLength(0)
                        }
                    }
                    if (cur.length >= 6) strs.add(cur.toString())
                    val keys = listOf("pojav", "Java_", ".so", "abort", "signal", "JNI", "FATAL", "dlopen", "libjli", "libjvm")
                    val picked = strs.filter { s -> keys.any { s.contains(it) } }.distinct().take(25)
                    sb.append((if (picked.isNotEmpty()) picked else strs.take(20)).joinToString("\n"))
                }
            }
            sb.toString()
        } catch (e: Throwable) {
            "\n(no pude leer el último cierre: $e)"
        }
    }

    private fun extract(ctx: Context, asset: String, dest: File) {
        val base = dest.canonicalPath
        ctx.assets.open(asset).use { raw ->
            TarArchiveInputStream(XZCompressorInputStream(BufferedInputStream(raw))).use { tar ->
                var e = tar.nextTarEntry
                while (e != null) {
                    val out = File(dest, e.name)
                    if (out.canonicalPath.startsWith(base)) {
                        if (e.isDirectory) {
                            out.mkdirs()
                        } else if (e.isSymbolicLink) {
                            out.parentFile?.mkdirs()
                            out.delete()
                            Os.symlink(e.linkName, out.path)
                        } else {
                            out.parentFile?.mkdirs()
                            out.outputStream().use { tar.copyTo(it) }
                            if ((e.mode and 0x49) != 0) out.setExecutable(true)
                        }
                    }
                    e = tar.nextTarEntry
                }
            }
        }
    }

    fun run(ctx: Context) {
        if (running) return
        running = true
        log = ""
        val app = ctx.applicationContext
        progressFile = File(app.filesDir, "java_progress.log").also { it.writeText("") }
        Thread {
            try {
                // El Java debe vivir en almacenamiento interno (el externo no permite ejecutar)
                val jre = File(app.filesDir, "runtimes/jre8")
                if (!File(jre, ".ok").exists()) {
                    p("Extrayendo Java 8 (puede tardar un minuto)...")
                    jre.mkdirs()
                    extract(app, "components/jre/universal.tar.xz", jre)
                    extract(app, "components/jre/bin-arm64.tar.xz", jre)
                    File(jre, ".ok").writeText("ok")
                }
                p("Java en: ${jre.path}")
                val arch = listOf("aarch64", "arm64").firstOrNull { File(jre, "lib/$it").isDirectory }
                    ?: throw Exception("No se encontró la carpeta lib/aarch64 dentro del Java")
                val libDir = File(jre, "lib/$arch").path
                val native = app.applicationInfo.nativeLibraryDir
                val server = if (File(libDir, "server/libjvm.so").exists()) "$libDir/server" else "$libDir/client"
                val ld = "$libDir/jli:$libDir:/system/lib64:/vendor/lib64:/vendor/lib64/hw:$native"

                Os.setenv("JAVA_HOME", jre.path, true)
                Os.setenv("HOME", app.filesDir.path, true)
                Os.setenv("TMPDIR", app.cacheDir.path, true)
                Os.setenv("POJAV_NATIVEDIR", native, true)
                Os.setenv("LD_LIBRARY_PATH", ld, true)
                Os.setenv("PATH", jre.path + "/bin:" + (Os.getenv("PATH") ?: ""), true)

                p("Cargando libpojavexec...")
                Class.forName("org.lwjgl.glfw.CallbackBridge")
                p("libpojavexec cargada correctamente")
                p("Preparando JREUtils...")
                Class.forName("net.kdt.pojavlaunch.utils.JREUtils")
                p("JREUtils listo; ajustando rutas...")
                JREUtils.setLdLibraryPath("$server:$ld")
                p("rutas ajustadas")
                for (n in listOf(
                    "$libDir/jli/libjli.so", "$server/libjvm.so", "$libDir/libverify.so",
                    "$libDir/libjava.so", "$libDir/libnet.so", "$libDir/libnio.so"
                )) {
                    p("dlopen ${File(n).name} ...")
                    p("  -> " + JREUtils.dlopen(n))
                }
                JREUtils.chdir(app.filesDir.path)

                p("Lanzando java -version ...")
                val logFile = File(app.cacheDir, "java_test.log")
                logFile.delete()
                val saveOut = Os.dup(FileDescriptor.out)
                val saveErr = Os.dup(FileDescriptor.err)
                val done = java.util.concurrent.atomic.AtomicBoolean(false)
                Thread {
                    var seen = 0
                    var t = 0
                    while (!done.get() && t < 120) {
                        Thread.sleep(1000)
                        t++
                        try {
                            if (logFile.exists()) {
                                val s = logFile.readText()
                                if (s.length > seen) { p("[java] " + s.substring(seen)); seen = s.length }
                            }
                        } catch (_: Exception) {}
                        if (t == 8 || t == 30) dumpThreads()
                    }
                }.start()
                var code: Int
                FileOutputStream(logFile).use { f ->
                    Os.dup2(f.fd, 1)
                    Os.dup2(f.fd, 2)
                    code = VMLauncher.launchJVM(arrayOf(
                        "java", "-Xms64M", "-Xmx256M",
                        "-Djava.home=${jre.path}",
                        "-Djava.io.tmpdir=${app.cacheDir.path}",
                        "-Duser.home=${app.filesDir.path}",
                        "-Dos.name=Linux",
                        "-Dos.version=Android-${android.os.Build.VERSION.RELEASE}",
                        "-Djdk.lang.Process.launchMechanism=FORK",
                        "-XX:ActiveProcessorCount=${java.lang.Runtime.getRuntime().availableProcessors()}",
                        "-version"
                    ))
                }
                Os.dup2(saveOut, 1)
                Os.dup2(saveErr, 2)
                done.set(true)
                p("Código de salida: $code")
                p("--- salida de Java ---")
                p(if (logFile.exists()) logFile.readText() else "(sin salida)")
            } catch (t: Throwable) {
                p("ERROR: ${t.javaClass.simpleName}: ${t.message}")
            }
            running = false
        }.start()
    }
}
