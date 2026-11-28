package com.vinionon.mario64.model

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import java.io.File

/**
 * Informações extraídas do JSON interno do glTF/GLB, sem precisar de engine 3D.
 * Serve para o app mostrar ao usuário o que o modelo realmente contém
 * (animações, texturas, malhas) antes de prometer qualquer movimento.
 */
data class GlbInfo(
    val fileSizeBytes: Long,
    val format: String, // "GLB" (binário) ou "glTF" (JSON)
    val animationNames: List<String>,
    val meshCount: Int,
    val materialCount: Int,
    val textureCount: Int,
    val skinCount: Int
) {
    val hasAnimations: Boolean get() = animationNames.isNotEmpty()
}

data class SelectedModel(
    val file: File?,
    val info: GlbInfo?,
    val isImported: Boolean
) {
    companion object {
        val DEFAULT = SelectedModel(null, null, false)
    }
}

private const val IMPORTED_MODEL_NAME = "imported_model.glb"

fun importedModelFile(context: Context): File = File(context.filesDir, IMPORTED_MODEL_NAME)

/** Lê o JSON do chunk do GLB (ou o próprio texto do .gltf) e extrai o resumo. */
fun parseModelInfo(file: File): GlbInfo? {
    return try {
        val bytes = file.readBytes()
        val json: String
        val format: String
        val isBinary = bytes.size >= 12 && bytes[0] == 'g'.code.toByte() &&
            bytes[1] == 'l'.code.toByte() && bytes[2] == 'T'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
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
            skinCount = obj.optJSONArray("skins")?.length() ?: 0
        )
    } catch (e: Exception) {
        null
    }
}

/** Copia o modelo escolhido para o armazenamento privado do app (nunca sai do celular). */
fun importModel(context: Context, uri: Uri): GlbInfo? {
    return try {
        val dst = importedModelFile(context)
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            dst.outputStream().use { output -> stream.copyTo(output) }
        }
        parseModelInfo(dst)
    } catch (e: Exception) {
        null
    }
}

fun removeImportedModel(context: Context) {
    importedModelFile(context).delete()
}

@Composable
fun rememberSelectedModel(refreshKey: Int): SelectedModel {
    val context = LocalContext.current
    val file = remember(refreshKey) {
        importedModelFile(context).takeIf { it.exists() && it.length() > 0 }
    }
    val info = remember(refreshKey, file) { file?.let { parseModelInfo(it) } }
    return SelectedModel(file, info, file != null)
}
