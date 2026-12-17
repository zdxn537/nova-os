package app.nova.os

import java.io.File

/** Ablage für Zustand, der einen Neustart der App überlebt. Klein und textbasiert. */
interface NovaStore {
    fun read(name: String): String?
    fun write(name: String, text: String)

    /** Für Tests und als Rückfall: hält alles nur im Speicher. */
    class Memory : NovaStore {
        val files = HashMap<String, String>()
        override fun read(name: String): String? = files[name]
        override fun write(name: String, text: String) {
            files[name] = text
        }
    }

    /**
     * Dateien in einem Ordner. Schreibt erst in eine temporäre Datei und benennt sie dann um,
     * damit ein Stromausfall beim Abstellen keine halbe Datei hinterlässt.
     */
    class Files(private val dir: File) : NovaStore {
        override fun read(name: String): String? =
            runCatching { File(dir, name).takeIf { it.isFile }?.readText() }.getOrNull()

        override fun write(name: String, text: String) {
            runCatching {
                dir.mkdirs()
                val target = File(dir, name)
                val temp = File(dir, "$name.tmp")
                temp.writeText(text)
                if (!temp.renameTo(target)) {
                    target.delete()
                    temp.renameTo(target)
                }
            }
        }
    }
}
