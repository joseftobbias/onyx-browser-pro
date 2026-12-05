package com.onyx.browser.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.caverock.androidsvg.SVG
import com.onyx.browser.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ImageViewerActivity : AppCompatActivity() {

    companion object {
        private const val EXTRA_FILE_PATH = "extra_file_path"
        private const val EXTRA_TITLE = "extra_title"

        fun start(context: Context, filePath: String, title: String) {
            context.startActivity(
                Intent(context, ImageViewerActivity::class.java).apply {
                    putExtra(EXTRA_FILE_PATH, filePath)
                    putExtra(EXTRA_TITLE, title)
                }
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val filePath = intent.getStringExtra(EXTRA_FILE_PATH).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()

        if (filePath.isBlank()) {
            finish()
            return
        }

        setContent {
            ImageViewerScreen(
                filePath = filePath,
                title = title,
                onBack = { finish() },
                onShare = { shareImage(filePath, title) },
                onOpenExternal = { openExternal(filePath) }
            )
        }
    }

    private fun resolveUri(filePath: String): Uri? {
        return when {
            filePath.startsWith("content://", ignoreCase = true) -> Uri.parse(filePath)
            filePath.startsWith("file://", ignoreCase = true) -> Uri.parse(filePath)
            else -> {
                val file = File(filePath)
                if (!file.exists()) return null
                runCatching {
                    FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                }.getOrElse { Uri.fromFile(file) }
            }
        }
    }

    private fun shareImage(filePath: String, title: String) {
        val uri = resolveUri(filePath) ?: return
        val ext = title.substringAfterLast('.', "jpg").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "image/*"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.share)))
    }

    private fun openExternal(filePath: String) {
        val uri = resolveUri(filePath) ?: return
        val ext = filePath.substringAfterLast('.', "jpg").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "image/*"
        try {
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {}
    }
}

@Composable
private fun ImageViewerScreen(
    filePath: String,
    title: String,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    var bitmapState by remember { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(filePath) {
        isLoading = true
        isError = false
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val isSvg = filePath.lowercase().endsWith(".svg")
                val stream = when {
                    filePath.startsWith("content://", ignoreCase = true) ->
                        context.contentResolver.openInputStream(Uri.parse(filePath))
                    filePath.startsWith("file://", ignoreCase = true) ->
                        File(Uri.parse(filePath).path ?: "").inputStream()
                    else -> File(filePath).inputStream()
                }
                stream?.use { input ->
                    if (isSvg) {
                        val svg = SVG.getFromInputStream(input)
                        val w = (svg.documentWidth.takeIf { it > 0 } ?: 1024f).toInt()
                        val h = (svg.documentHeight.takeIf { it > 0 } ?: 1024f).toInt()
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        svg.renderToCanvas(Canvas(bmp))
                        bmp.asImageBitmap()
                    } else {
                        BitmapFactory.decodeStream(input)?.asImageBitmap()
                    }
                }
            }.getOrNull()
        }
        if (loaded != null) {
            bitmapState = loaded
        } else {
            isError = true
        }
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val currentBitmap = bitmapState
        if (currentBitmap != null) {
            ZoomableImage(bitmap = currentBitmap, title = title)
        } else if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )
        } else if (isError) {
            Text(
                text = stringResource(R.string.image_viewer_load_failed),
                color = Color.White,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(Color.Black.copy(alpha = 0.6f))
                .align(Alignment.TopStart)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = Color.White
                )
            }
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onShare) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.share),
                    tint = Color.White
                )
            }
            IconButton(onClick = onOpenExternal) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.image_viewer_open_with),
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun ZoomableImage(bitmap: ImageBitmap, title: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(o: Offset, s: Float): Offset {
        if (containerSize == IntSize.Zero) return o
        val containerW = containerSize.width.toFloat()
        val containerH = containerSize.height.toFloat()
        val fit = minOf(containerW / bitmap.width, containerH / bitmap.height)
        val displayedW = bitmap.width * fit * s
        val displayedH = bitmap.height * fit * s
        val maxX = ((displayedW - containerW) / 2f).coerceAtLeast(0f)
        val maxY = ((displayedH - containerH) / 2f).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = clampOffset(offset, scale)
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    val newOffset = if (newScale > 1f) offset + pan else Offset.Zero
                    scale = newScale
                    offset = clampOffset(newOffset, newScale)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = title,
            modifier = Modifier
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
                .fillMaxSize(),
            contentScale = ContentScale.Fit
        )
    }
}
