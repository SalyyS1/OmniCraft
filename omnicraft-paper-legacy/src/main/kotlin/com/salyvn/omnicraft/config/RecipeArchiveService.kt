package com.salyvn.omnicraft.config

import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class RecipeArchiveService(private val plugin: JavaPlugin) {
    fun exportCategory(categoryId: String): File {
        val categoryRoot = File(plugin.dataFolder, "category").canonicalFile
        val source = safeChild(categoryRoot, categoryId)
            ?: throw IllegalArgumentException("Invalid category path")
        val exportsRoot = File(plugin.dataFolder, "exports").canonicalFile
        val output = safeChild(exportsRoot, "$categoryId.zip")
            ?: throw IllegalArgumentException("Invalid export path")
        output.parentFile.mkdirs()
        ZipOutputStream(FileOutputStream(output)).use { zip ->
            source.walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = source.toPath().relativize(file.toPath()).toString().replace('\\', '/')
                zip.putNextEntry(ZipEntry(relative))
                FileInputStream(file).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return output
    }

    fun importCategory(categoryId: String, archive: File) {
        val categoryRoot = File(plugin.dataFolder, "category").canonicalFile
        val target = safeChild(categoryRoot, categoryId)
            ?: throw IllegalArgumentException("Invalid category path")
        val exportsRoot = File(plugin.dataFolder, "exports").canonicalFile
        val archivePath = archive.canonicalFile
        if (!archivePath.toPath().startsWith(exportsRoot.toPath()) || !archivePath.isFile || !archivePath.name.endsWith(".zip", true)) {
            throw IllegalArgumentException("Archive must be a zip file inside the exports directory")
        }
        target.mkdirs()
        val targetPath = target.canonicalFile.toPath()
        ZipInputStream(FileInputStream(archivePath)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/')
                if (!entry.isDirectory && entryName.endsWith(".yml", true)) {
                    val output = safeChild(target, entryName)
                        ?: throw IllegalArgumentException("Unsafe zip entry: ${entry.name}")
                    if (!output.toPath().startsWith(targetPath)) throw IllegalArgumentException("Unsafe zip entry: ${entry.name}")
                    output.parentFile.mkdirs()
                    FileOutputStream(output).use { zip.copyTo(it) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    /** Resolve a user-supplied archive name only within the plugin exports directory. */
    fun resolveExport(fileName: String): File? {
        val root = File(plugin.dataFolder, "exports").canonicalFile
        val file = safeChild(root, fileName) ?: return null
        return file.takeIf { it.isFile && it.name.endsWith(".zip", true) }
    }

    private fun safeChild(parent: File, child: String): File? {
        if (child.isBlank()) return null
        val candidate = File(parent, child).canonicalFile
        if (candidate == parent || !candidate.toPath().startsWith(parent.toPath())) return null
        return candidate
    }
}
