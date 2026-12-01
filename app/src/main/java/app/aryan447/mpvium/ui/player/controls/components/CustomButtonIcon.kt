package app.aryan447.mpvium.ui.player.controls.components

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aryan447.mpvium.preferences.CustomScriptButton
import java.io.File
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class BuiltinCustomIcon(
  val key: String,
  val label: String,
  val icon: ImageVector,
)

object CustomButtonIconRegistry {
  val BUILTIN_ICONS: List<BuiltinCustomIcon> = listOf(
    BuiltinCustomIcon("delete", "Delete", Icons.Outlined.Delete),
    BuiltinCustomIcon("crop", "Crop", Icons.Outlined.Crop),
    BuiltinCustomIcon("scissors", "Cut", Icons.Outlined.ContentCut),
    BuiltinCustomIcon("camera", "Snapshot", Icons.Outlined.PhotoCamera),
    BuiltinCustomIcon("bookmark", "Bookmark", Icons.Outlined.Bookmark),
    BuiltinCustomIcon("download", "Download", Icons.Outlined.Download),
    BuiltinCustomIcon("fullscreen", "Fullscreen", Icons.Outlined.Fullscreen),
    BuiltinCustomIcon("aspect_ratio", "Aspect", Icons.Outlined.AspectRatio),
    BuiltinCustomIcon("speed", "Speed", Icons.Outlined.Speed),
    BuiltinCustomIcon("subtitles", "Subtitles", Icons.Outlined.Subtitles),
    BuiltinCustomIcon("timer", "Timer", Icons.Outlined.Timer),
    BuiltinCustomIcon("bolt", "Action", Icons.Outlined.Bolt),
    BuiltinCustomIcon("settings", "Settings", Icons.Outlined.Settings),
    BuiltinCustomIcon("play", "Play", Icons.Outlined.PlayArrow),
    BuiltinCustomIcon("pause", "Pause", Icons.Outlined.Pause),
    BuiltinCustomIcon("skip_next", "Next", Icons.Outlined.SkipNext),
    BuiltinCustomIcon("skip_previous", "Previous", Icons.Outlined.SkipPrevious),
    BuiltinCustomIcon("volume", "Volume", Icons.Outlined.VolumeUp),
    BuiltinCustomIcon("brightness", "Brightness", Icons.Outlined.Brightness6),
    BuiltinCustomIcon("refresh", "Refresh", Icons.Outlined.Refresh),
    BuiltinCustomIcon("code", "Script", Icons.Outlined.Code),
    BuiltinCustomIcon("terminal", "Console", Icons.Outlined.Terminal),
    BuiltinCustomIcon("sparkles", "Magic", Icons.Outlined.AutoAwesome),
    BuiltinCustomIcon("info", "Info", Icons.Outlined.Info),
    BuiltinCustomIcon("star", "Star", Icons.Outlined.StarOutline),
    BuiltinCustomIcon("favorite", "Favorite", Icons.Outlined.FavoriteBorder),
    BuiltinCustomIcon("share", "Share", Icons.Outlined.Share),
    BuiltinCustomIcon("visibility", "Toggle", Icons.Outlined.Visibility),
    BuiltinCustomIcon("lock", "Lock", Icons.Outlined.Lock),
    BuiltinCustomIcon("playlist", "Playlist", Icons.Outlined.PlaylistPlay),
  )

  private val builtinMap = BUILTIN_ICONS.associateBy { it.key }

  fun findBuiltin(key: String): ImageVector? = builtinMap[key]?.icon

  fun hasIcon(button: CustomScriptButton): Boolean =
    when (button.iconType) {
      CustomScriptButton.ICON_TYPE_BUILTIN -> findBuiltin(button.iconValue) != null
      CustomScriptButton.ICON_TYPE_CUSTOM -> button.iconValue.isNotBlank() && File(button.iconValue).exists()
      else -> false
    }

  fun saveCustomIconFromUri(context: Context, uri: Uri): String? =
    runCatching {
      val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
      val ext = when {
        mime.contains("svg") || uri.toString().lowercase().endsWith(".svg") -> "svg"
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "png"
      }
      val iconsDir = File(context.filesDir, "custom_button_icons").apply { mkdirs() }
      val target = File(iconsDir, "${UUID.randomUUID()}.$ext")
      context.contentResolver.openInputStream(uri)?.use { input ->
        target.outputStream().use { output -> input.copyTo(output) }
      } ?: return null
      target.absolutePath
    }.getOrNull()
}

private data class ParsedSvg(
  val viewportWidth: Float,
  val viewportHeight: Float,
  val paths: List<Path>,
)

private fun loadSvg(filePath: String): ParsedSvg? =
  runCatching {
    val file = File(filePath)
    if (!file.exists()) return null
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
    val svgElem = doc.documentElement
    val viewBoxParts = svgElem.getAttribute("viewBox")
      .trim()
      .split(Regex("""[\s,]+"""))
      .mapNotNull { it.toFloatOrNull() }
    val width = if (viewBoxParts.size == 4 && viewBoxParts[2] > 0f) {
      viewBoxParts[2]
    } else {
      svgElem.getAttribute("width").replace(Regex("[^0-9.]"), "").toFloatOrNull() ?: 24f
    }
    val height = if (viewBoxParts.size == 4 && viewBoxParts[3] > 0f) {
      viewBoxParts[3]
    } else {
      svgElem.getAttribute("height").replace(Regex("[^0-9.]"), "").toFloatOrNull() ?: 24f
    }
    val pathNodes = doc.getElementsByTagName("path")
    val parsedPaths = mutableListOf<Path>()
    for (i in 0 until pathNodes.length) {
      val elem = pathNodes.item(i) as? Element ?: continue
      val d = elem.getAttribute("d")
      if (d.isNotBlank()) {
        runCatching { PathParser().parsePathString(d).toPath() }
          .getOrNull()
          ?.let { parsedPaths.add(it) }
      }
    }
    if (parsedPaths.isEmpty()) null else ParsedSvg(width, height, parsedPaths)
  }.getOrNull()

private fun loadBitmap(filePath: String): ImageBitmap? =
  runCatching {
    val file = File(filePath)
    if (!file.exists()) return null
    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
  }.getOrNull()

/**
 * Renders a [CustomScriptButton]'s configured icon (built-in Material icon, custom PNG/bitmap,
 * or custom SVG path). Returns silently if no valid icon is configured.
 */
@Composable
fun CustomButtonIcon(
  iconType: String,
  iconValue: String,
  contentDescription: String,
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
  tint: Color = Color.White,
) {
  when (iconType) {
    CustomScriptButton.ICON_TYPE_BUILTIN -> {
      val vector = CustomButtonIconRegistry.findBuiltin(iconValue) ?: return
      Icon(
        imageVector = vector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
      )
    }

    CustomScriptButton.ICON_TYPE_CUSTOM -> {
      if (iconValue.isBlank()) return
      val isSvg = iconValue.endsWith(".svg", ignoreCase = true)
      if (isSvg) {
        val svg = remember(iconValue) { loadSvg(iconValue) } ?: return
        Canvas(modifier = modifier.size(size)) {
          val scaleX = this.size.width / svg.viewportWidth
          val scaleY = this.size.height / svg.viewportHeight
          val scale = minOf(scaleX, scaleY)
          val dx = (this.size.width - svg.viewportWidth * scale) / 2f
          val dy = (this.size.height - svg.viewportHeight * scale) / 2f
          withTransform({
            translate(left = dx, top = dy)
            scale(scaleX = scale, scaleY = scale, pivot = androidx.compose.ui.geometry.Offset.Zero)
          }) {
            svg.paths.forEach { path ->
              drawPath(path = path, color = tint)
            }
          }
        }
      } else {
        val bitmap = remember(iconValue) { loadBitmap(iconValue) } ?: return
        Image(
          bitmap = bitmap,
          contentDescription = contentDescription,
          contentScale = ContentScale.Fit,
          modifier = modifier.size(size),
        )
      }
    }
  }
}
