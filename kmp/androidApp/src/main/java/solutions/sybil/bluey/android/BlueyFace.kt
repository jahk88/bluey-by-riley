package solutions.sybil.bluey.android

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import solutions.sybil.bluey.shared.FaceState
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Compose adaptation of the 844 × 390 iOS FaceView design and its main moods. */
@Composable
internal fun BlueyFace(face: FaceState, modifier: Modifier = Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    var touch by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(Unit) {
        var start = 0L
        while (true) {
            withFrameNanos { frame ->
                if (start == 0L) start = frame
                time = (frame - start) / 1_000_000_000f
            }
        }
    }
    val gazeX by animateFloatAsState(face.gazeX.toFloat().coerceIn(-1f, 1f), tween(180), label = "gaze x")
    val gazeY by animateFloatAsState(face.gazeY.toFloat().coerceIn(-1f, 1f), tween(180), label = "gaze y")
    val talk by animateFloatAsState(face.talk.toFloat().coerceIn(0f, 1f), tween(100), label = "talk")
    Canvas(modifier.clipToBounds().pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            touch = down.position
            do {
                val event = awaitPointerEvent()
                touch = event.changes.firstOrNull()?.position
            } while (event.changes.any { it.pressed })
            touch = null
        }
    }) {
        // Match iOS FaceView.draw: cover the display and anchor the face to the bottom.
        val scale = max(size.width / 844f, size.height / 390f)
        val x = touch?.let { ((it.x / size.width - .5f) * 2f).coerceIn(-1f, 1f) } ?: gazeX
        val y = touch?.let { ((it.y / size.height - .5f) * 2f).coerceIn(-1f, 1f) } ?: gazeY
        drawContext.canvas.save()
        drawContext.canvas.translate((size.width - 844f * scale) / 2f, size.height - 390f * scale)
        drawContext.canvas.scale(scale, scale)
        drawExpression(face.mood, x, y, talk, time)
        drawContext.canvas.restore()
    }
}

private val ink = Color(0xFF17151F)
private val navy = Color(0xFF1C1F66)
private val berry = Color(0xFF6C86F5)

private fun DrawScope.drawExpression(mood: String, gazeX: Float, gazeY: Float, talk: Float, time: Float) {
    val top = 44f + sin(time * 1.8f) * 3f - talk * 16f
    val body = Rect(12f, top, 832f, top + 700f)
    val blob = blobPath(body)
    drawPath(blob, Color(0xFF4254D6))
    drawPath(
        blob,
        Brush.linearGradient(
            listOf(Color(0xFFA9BCFF), berry, Color(0xFF4254D6), Color(0xFF2B2F8F)),
            start = Offset(217f, top + 47f), end = Offset(627f, top + 653f)
        )
    )
    drawPath(
        blob,
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = .38f), Color.Transparent),
            center = Offset(258f, top + 126f), radius = 245f
        )
    )
    val crown = Path().apply {
        val points = listOf(30f to 4f, 36f to 16f, 52f to 12f, 40f to 24f, 46f to 36f,
            30f to 28f, 14f to 36f, 20f to 24f, 8f to 12f, 24f to 16f)
        points.forEachIndexed { index, (px, py) ->
            val x = 380f + px / 60f * 84f
            val y = top - 20f + py / 40f * 56f
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(crown, navy)

    val phase = time % 3.4f
    val blink = if (phase < .17f) sin((phase / .17f * PI).toFloat()).coerceIn(0f, 1f) else 0f
    val open = max(.05f, 1f - blink) * (1f - talk * .12f)
    val happy = mood == "happy"
    val resting = mood == "resting"
    val sleepy = mood == "sleepy"
    val browLift = when (mood) {
        "happy" -> 16f
        "listening" -> 10f
        "talking" -> 6f + talk * 18f
        "thinking" -> 4f
        "pointing" -> -4f
        else -> -9f
    }
    for (i in 0..1) {
        val cx = if (i == 0) 292f else 552f
        val cy = top + 157f
        val side = if (i == 0) -1f else 1f
        drawOval(
            Color(0xFFF3A6D8).copy(alpha = if (happy) .35f else .16f),
            topLeft = Offset(cx - 45f + side * 62f, cy + 96f), size = Size(90f, 42f)
        )
        val brow = Path().apply {
            moveTo(cx - 38f, cy - 106f - browLift)
            quadraticTo(cx, cy - 124f - browLift, cx + 38f, cy - 106f - browLift)
        }
        drawPath(brow, navy, style = Stroke(width = 14f, cap = StrokeCap.Round))

        if (resting || (happy && talk < .1f)) {
            val closed = Path().apply {
                moveTo(cx - 62f, cy + if (happy) 34f else 6f)
                quadraticTo(cx, cy + if (happy) -54f else 52f, cx + 62f, cy + if (happy) 34f else 6f)
            }
            drawPath(closed, ink, style = Stroke(width = if (happy) 24f else 18f, cap = StrokeCap.Round))
            continue
        }
        val eye = Path().apply {
            addOval(Rect(cx - 95f, cy - 95f * open, cx + 95f, cy + 95f * open))
        }
        drawPath(eye, Color.White)
        if (open > .2f) {
            val pupil = when (mood) {
                "happy" -> 1.2f
                "listening" -> 1.12f
                "sleepy" -> .88f
                else -> 1f
            }
            val px = cx + gazeX * 50f - side * 3f
            val py = cy + gazeY * 50f * open + if (sleepy) 22f else 0f
            val r = 46f * pupil
            clipPath(eye) {
                drawCircle(ink, r, Offset(px, py))
                drawCircle(Color.White, r * .28f, Offset(px - r * .3f, py - r * .44f))
                drawCircle(Color.White.copy(alpha = .85f), r * .12f, Offset(px + r * .4f, py + r * .34f))
                if (sleepy) {
                    drawRect(berry, topLeft = Offset(cx - 100f, cy - 100f), size = Size(200f, 98f))
                }
                if (mood == "pointing") {
                    drawRect(berry, topLeft = Offset(cx - 100f, cy - 110f), size = Size(200f, 40f))
                }
            }
        }
    }
    if (mood == "thinking") {
        for (i in 0..2) {
            drawCircle(Color.White.copy(alpha = 1f - i * .3f), 8f,
                Offset(710f + i * 26f, top + 48f - i * 12f + sin(time * 3f + i) * 4f))
        }
    }
    val mouthY = top + 272f
    if (happy && talk < .1f) {
        val smile = Path().apply {
            moveTo(384f, mouthY + 8f)
            quadraticTo(422f, mouthY + 58f, 460f, mouthY + 8f)
            close()
        }
        drawPath(smile, navy)
    } else {
        val mouthW = 60f - talk * 8f
        val mouthH = 38f + talk * 34f
        drawOval(navy, Offset(422f - mouthW / 2f, mouthY - talk * 6f), Size(mouthW, mouthH))
        if (talk > .25f) drawOval(Color(0xFFE58BC4), Offset(405f, mouthY + mouthH * .62f), Size(34f, 12f))
    }
}

/** Four elliptical corners matching iOS BlobShape.path. */
private fun blobPath(r: Rect): Path {
    val w = r.width
    val h = r.height
    val k = .5523f
    val tlx = .52f * w; val tly = .58f * h
    val trx = .48f * w; val try_ = .56f * h
    val brx = .46f * w; val bry = .44f * h
    val blx = .54f * w; val bly = .42f * h
    return Path().apply {
        moveTo(r.left + tlx, r.top)
        lineTo(r.right - trx, r.top)
        cubicTo(r.right - trx * (1f - k), r.top, r.right, r.top + try_ * (1f - k), r.right, r.top + try_)
        lineTo(r.right, r.bottom - bry)
        cubicTo(r.right, r.bottom - bry * (1f - k), r.right - brx * (1f - k), r.bottom, r.right - brx, r.bottom)
        lineTo(r.left + blx, r.bottom)
        cubicTo(r.left + blx * (1f - k), r.bottom, r.left, r.bottom - bly * (1f - k), r.left, r.bottom - bly)
        lineTo(r.left, r.top + tly)
        cubicTo(r.left, r.top + tly * (1f - k), r.left + tlx * (1f - k), r.top, r.left + tlx, r.top)
        close()
    }
}
