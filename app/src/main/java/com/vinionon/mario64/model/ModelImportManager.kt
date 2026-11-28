package com.vinionon.mario64.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

/**
 * Importação de modelos 100% local (armazenamento privado do app).
 * Suporta: .glb, .gltf (+ texturas/.bin externos) e ZIP com modelo + texturas.
 * .fbx é detectado e explicado como não suportado (Filament só renderiza glTF 2.0).
 *
 * Segurança da extração de ZIP:
 * - bloqueia caminhos que escapam da pasta de destino (../, caminhos absolutos);
 * - limita quantidade de arquivos e tamanho total/por arquivo;
 * - ignora __MACOSX e arquivos ocultos.
 */

private const val MAX_ENTRIES = 500
private const val MAX_TOTAL_BYTES = 150_000_000L
private const val MAX_SINGLE_FILE_BYTES = 100_000_000L
const val IMPORTED_ROOT = "imported"

// ---------------- Informações do glTF (parse do JSON, sem engine 3D) ----------------

data class GlbInfo(
    val fileSizeBytes: Long,
    val format: String, // "GLB" ou "glTF"
    val animationNames: List<String>,
    val meshCount: Int,
    val materialCount: Int,
    val textureCount: Int,
    val skinCount: Int,
    /** URIs externos (texturas/.bin) referenciados que não estão embutidos. */
    val externalUris: List<String>
) {
    val hasAnimations: Boolean get() = animationNames.isNotEmpty()
}

data class Candidate(val file: File, val displayName: String, val info: GlbInfo?)

data class SelectedModel(
    val dir: File?,
    val file: File?,
    val displayName: String,
    val info: GlbInfo?,
    val missingExternals: List<String>,
    val isImported: Boolean
) {
    companion object {
        val DEFAULT = SelectedModel(null, null, "Robô padrão (CC0)", null, emptyList(), false)
    }
}

sealed interface ImportResult {
    /** Um único modelo importado (glb/gltf) e selecionado. */
    data class Single(val candidate: Candidate) : ImportResult
    /** ZIP com vários modelos: o primeiro (preferindo .glb) foi selecionado; permite trocar. */
    data class ZipMultiple(val candidates: List<Candidate>, val fbxFiles: List<String>) : ImportResult
    /** Arquivo FBX: não suportado pelo renderizador (glTF 2.0 apenas). */
    data class FbxUnsupported(val fileName: String) : ImportResult
    data class Unsupported(val detected: String) : ImportResult
    data class Failure(val reason: String) : ImportResult
}

// ---------------- Detecção de formato ----------------

enum class FileKind { GLB, GLTF, ZIP, FBX, UNKNOWN }

fun detectFileKind(bytes: ByteArray, fileName: String?): FileKind {
    val hasMagic = bytes.size >= 4 &&
        bytes[0] == 'g'.code.toByte() && bytes[1] == 'l'.code.toByte() &&
        bytes[2] == 'T'.code.toByte() && bytes[3] == 'F'.code.toByte()
    if (hasMagic) return FileKind.GLB
    if (bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
        return FileKind.ZIP
    }
    val head = String(bytes, 0, minOf(bytes.size, 64), Charsets.UTF_8)
    if (head.contains("Kaydara", ignoreCase = true)) return FileKind.FBX
    if (head.trimStart().startsWith("{")) return FileKind.GLTF
    if (fileName != null) {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".zip") -> FileKind.ZIP
            lower.endsWith(".glb") -> FileKind.GLB
            lower.endsWith(".gltf") -> FileKind.GLTF
            lower.endsWith(".fbx") -> FileKind.FBX
            else -> FileKind.UNKNOWN
        }
    }
    return FileKind.UNKNOWN
}

fun parseModelInfo(file: File): GlbInfo? {
    return try {
        val bytes = file.readBytes()
        val json: String
        val format: String
        val isBinary = bytes.size >= 12 &&
            bytes[0] == 'g'.code.toByte() && bytes[1] == 'l'.code.toByte() &&
            bytes[2] == 'T'.code.toByte() && bytes[3] == 'F'.code.toByte()
        if (isBinary) {
            format = "GLB"
            val jsonLen =
                (bytes[12].toInt() and 0xFF) or
                ((bytes[13].toInt() and 0xFF) shl 8) or
                ((bytes[14].toInt() and 0xFF) shl 16) or
                ((bytes[15].toInt() and 0xFF) shl 24)
            if (20 + jsonLen > bytes.size) return null
            json = String(bytes, 20, jsonLen, Charsets.UTF_8)
        } else {
            format = "glTF"
            json = String(bytes, Charsets.UTF_8)
        }
        val obj = JSONObject(json)
        fun names(key: String): List<String> =
            obj.optJSONArray(key)?.let { arr ->
                (0 until arr.length()).mapNotNull {
                    arr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() }
                }
            } ?: emptyList()
        val externals = mutableListOf<String>()
        obj.optJSONArray("images")?.let { arr ->
            for (i in 0 until arr.length()) {
                val uri = arr.optJSONObject(i)?.optString("uri")
                if (!uri.isNullOrBlank() && !uri.startsWith("data:")) externals.add(uri)
            }
        }
        obj.optJSONArray("buffers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val uri = arr.optJSONObject(i)?.optString("uri")
                if (!uri.isNullOrBlank() && !uri.startsWith("data:")) externals.add(uri)
            }
        }
        GlbInfo(
            fileSizeBytes = bytes.size.toLong(),
            format = format,
            animationNames = names("animations"),
            meshCount = obj.optJSONArray("meshes")?.length() ?: 0,
            materialCount = obj.optJSONArray("materials")?.length() ?: 0,
            textureCount = maxOf(
                obj.optJSONArray("images")?.length() ?: 0,
                obj.optJSONArray("textures")?.length() ?: 0
            ),
            skinCount = obj.optJSONArray("skins")?.length() ?: 0,
            externalUris = externals.distinct()
        )
    } catch (e: Exception) {
        null
    }
}

fun missingExternalUris(dir: File, info: GlbInfo?): List<String> =
    info?.externalUris?.filter { uri -> resolveResourceFile(dir, uri) == null } ?: emptyList()

// ---------------- Resolução de recursos externos (texturas / .bin) ----------------

/** Converte o nome de recurso (pode vir com %20, query, caminho) em arquivo seguro. */
fun resolveResourceFile(dir: File, resourceFileName: String): File? {
    if (resourceFileName.startsWith("data:")) return null
    return try {
        var name = resourceFileName.substringBefore('?').substringBefore('#')
        name = URLDecoder.decode(name, "UTF-8").replace('\\', '/')
        if (name.startsWith("/")) name = name.substring(1)
        if (name.contains("..")) return null
        val f = File(dir, name)
        if (f.exists() && f.isFile) f else null
    } catch (e: Exception) {
        null
    }
}

// ---------------- Persistência da seleção ----------------

private fun importedRoot(context: Context): File = File(context.filesDir, IMPORTED_ROOT)

private fun selectionFile(context: Context): File =
    File(importedRoot(context), "selection.json")

private fun saveSelection(context: Context, modelFile: File) {
    val root = importedRoot(context)
    root.mkdirs()
    selectionFile(context).writeText(
        JSONObject().put("modelPath", modelFile.absolutePath).toString()
    )
}

private fun loadSelection(context: Context): SelectedModel {
    val root = importedRoot(context)
    val sf = selectionFile(context)
    if (!sf.exists() || !root.exists()) return SelectedModel.DEFAULT
    return try {
        val obj = JSONObject(sf.readText())
        val modelFile = File(obj.getString("modelPath"))
        if (!modelFile.exists() || !modelFile.canonicalPath.startsWith(root.canonicalPath)) {
            return SelectedModel.DEFAULT
        }
        val dir = modelFile.parentFile ?: return SelectedModel.DEFAULT
        val info = parseModelInfo(modelFile)
        val missing = missingExternalUris(dir, info)
        SelectedModel(
            dir = dir,
            file = modelFile,
            displayName = modelFile.name,
            info = info,
            missingExternals = missing,
            isImported = true
        )
    } catch (e: Exception) {
        SelectedModel.DEFAULT
    }
}

/** Todos os modelos disponíveis na pasta do ZIP/modelo importado (para o seletor). */
fun listModelCandidates(context: Context): List<Candidate> {
    val current = loadSelection(context)
    if (!current.isImported) return emptyList()
    val dir = current.dir ?: return emptyList()
    return dir.walkTopDown()
        .filter { it.isFile && (it.extension.lowercase() == "glb" || it.extension.lowercase() == "gltf") }
        .map { Candidate(it, it.name, parseModelInfo(it)) }
        .sortedWith(compareByDescending<Candidate> { it.file.extension.lowercase() == "glb" }
            .thenBy { it.displayName.lowercase() })
        .toList()
}

fun chooseModel(context: Context, candidate: Candidate): Boolean {
    return try {
        saveSelection(context, candidate.file)
        true
    } catch (e: Exception) {
        false
    }
}

fun removeImported(context: Context) {
    importedRoot(context).deleteRecursively()
}

/** Modelo selecionado no momento (robô padrão ou importado), reavaliado a cada refresh. */
@Composable
fun rememberSelectedModel(refreshKey: Int): SelectedModel {
    val context = LocalContext.current
    return remember(refreshKey) { loadSelection(context) }
}

// ---------------- Importação ----------------

/** Copia o Uri para arquivo temporário para cheirar o formato (sem depender da extensão). */
private fun copyToTemp(context: Context, uri: Uri): Pair<File, String?>? {
    return try {
        val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
        val tmp = File(context.cacheDir, "import_probe.bin")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        tmp to displayName
    } catch (e: Exception) {
        null
    }
}

fun importFromUri(context: Context, uri: Uri): ImportResult {
    val probe = copyToTemp(context, uri) ?: return ImportResult.Failure("Não foi possível ler o arquivo selecionado.")
    val (tmp, displayName) = probe
    val bytes = try { tmp.readBytes() } catch (e: Exception) { ByteArray(0) }
    if (bytes.isEmpty()) return ImportResult.Failure("Arquivo vazio ou ilegível.")
    if (bytes.size > MAX_TOTAL_BYTES) return ImportResult.Failure("Arquivo maior que o limite de 150 MB.")
    return when (detectFileKind(bytes, displayName)) {
        FileKind.GLB, FileKind.GLTF -> importSingleModel(context, tmp, displayName ?: "modelo.glb")
        FileKind.ZIP -> extractZip(context, tmp)
        FileKind.FBX -> ImportResult.FbxUnsupported(displayName ?: "arquivo.fbx")
        FileKind.UNKNOWN ->
            ImportResult.Unsupported(
                displayName?.substringAfterLast('.') ?: "desconhecido"
            )
    }
}

private fun importSingleModel(context: Context, src: File, displayName: String): ImportResult {
    return try {
        val dir = File(importedRoot(context), "direct_${System.currentTimeMillis()}")
        dir.mkdirs()
        val dst = File(dir, displayName)
        src.copyTo(dst, overwrite = true)
        val info = parseModelInfo(dst)
        saveSelection(context, dst)
        ImportResult.Single(Candidate(dst, displayName, info))
    } catch (e: Exception) {
        ImportResult.Failure("Falha ao copiar o modelo: ${e.message}")
    }
}

/** Conta os bytes copiados (ZipEntry.size pode ser -1 em streams). */
private fun InputStream.copyCountingTo(out: FileOutputStream): Long {
    var count = 0L
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
        count += n
    }
    return count
}

private fun extractZip(context: Context, zipFile: File): ImportResult {
    val destRoot = File(importedRoot(context), "zip_${System.currentTimeMillis()}")
    destRoot.mkdirs()
    val errors = mutableListOf<String>()
    val models = mutableListOf<File>()
    val fbxFiles = mutableListOf<String>()
    val otherNames = mutableListOf<String>()
    var entries = 0
    var total = 0L
    try {
        zipFile.inputStream().use { fis ->
            ZipInputStream(fis).use { zin ->
                while (true) {
                    val entry = try {
                        zin.nextEntry
                    } catch (e: Exception) {
                        errors.add("ZIP inválido ou método de compressão não suportado: ${e.message}")
                        break
                    } ?: break
                    if (entries >= MAX_ENTRIES) {
                        errors.add("ZIP com mais de $MAX_ENTRIES arquivos — extração interrompida.")
                        break
                    }
                    if (total >= MAX_TOTAL_BYTES) {
                        errors.add("ZIP maior que o limite de 150 MB — extração interrompida.")
                        break
                    }
                    var name = entry.name.replace('\\', '/')
                    if (name.startsWith("/")) name = name.substring(1)
                    val base = name.substringAfterLast('/')
                    if (name.contains("__MACOSX") || base.startsWith(".")) {
                        zin.closeEntry(); continue
                    }
                    if (base.isEmpty()) { // diretório
                        File(destRoot, name).mkdirs(); continue
                    }
                    val out = File(destRoot, name)
                    if (!out.canonicalPath.startsWith(destRoot.canonicalPath + File.separator)) {
                        errors.add("Caminho suspeito bloqueado: $name")
                        zin.closeEntry(); continue
                    }
                    if (entry.isDirectory) { out.mkdirs(); continue }
                    out.parentFile?.mkdirs()
                    val copied = out.outputStream().use { fos -> zin.copyCountingTo(fos) }
                    total += copied
                    entries++
                    if (copied > MAX_SINGLE_FILE_BYTES) {
                        errors.add("Arquivo maior que 100 MB ignorado: $name")
                        out.delete()
                        zin.closeEntry(); continue
                    }
                    when (out.extension.lowercase()) {
                        "glb", "gltf" -> models.add(out)
                        "fbx" -> fbxFiles.add(name)
                        else -> otherNames.add(name)
                    }
                }
            }
        }
    } catch (e: Exception) {
        errors.add("Falha ao extrair ZIP: ${e.message}")
    }
    if (models.isEmpty()) {
        val found = if (otherNames.isEmpty()) "nenhum arquivo reconhecido"
        else otherNames.take(10).joinToString(", ")
        val fbxNote = if (fbxFiles.isNotEmpty()) " (encontrados ${fbxFiles.size} .fbx — formato não suportado, veja abaixo)" else ""
        return ImportResult.Failure(
            "Nenhum .glb/.gltf encontrado no ZIP$fbxNote. Conteúdo: $found" +
                (if (errors.isNotEmpty()) " | ${errors.joinToString(" | ")}" else "")
        )
    }
    val first = models.sortedWith(
        compareByDescending<File> { it.extension.lowercase() == "glb" }.thenBy { it.name.lowercase() }
    ).first()
    saveSelection(context, first)
    val candidates = models.map { Candidate(it, it.name, parseModelInfo(it)) }
    return ImportResult.ZipMultiple(candidates, fbxFiles)
}
