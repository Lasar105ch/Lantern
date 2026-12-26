package dev.lantern.apk

import android.content.Context
import com.flyfishxu.kadb.cert.KadbCert
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Keeps the same ADB host certificate across pairing, app process death, and installs. */
internal object KadbIdentity {
    private const val IDENTITY_FILE = "lantern-adb-identity.bin"
    private const val MAX_PART_BYTES = 128 * 1024
    private val lock = Any()

    fun ensure(context: Context) = synchronized(lock) {
        val file = File(context.applicationContext.filesDir, IDENTITY_FILE)
        if (file.isFile) {
            DataInputStream(FileInputStream(file)).use { input ->
                val certLength = input.readInt()
                require(certLength in 1..MAX_PART_BYTES) { "Invalid saved ADB certificate." }
                val cert = ByteArray(certLength).also(input::readFully)
                val keyLength = input.readInt()
                require(keyLength in 1..MAX_PART_BYTES) { "Invalid saved ADB key." }
                val key = ByteArray(keyLength).also(input::readFully)
                require(input.read() == -1) { "Invalid saved ADB identity data." }
                KadbCert.set(cert, key)
            }
        } else {
            val identity = KadbCert.get()
            val temp = File(file.parentFile, "$IDENTITY_FILE.tmp")
            val fileOutput = FileOutputStream(temp)
            DataOutputStream(fileOutput).use { output ->
                output.writeInt(identity.first.size)
                output.write(identity.first)
                output.writeInt(identity.second.size)
                output.write(identity.second)
                fileOutput.fd.sync()
            }
            check(temp.renameTo(file)) { "Could not save Lantern’s ADB identity." }
            KadbCert.set(identity.first, identity.second)
        }
    }
}

