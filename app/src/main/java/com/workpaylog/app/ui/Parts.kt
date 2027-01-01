package com.workpaylog.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.workpaylog.app.R
import com.workpaylog.app.domain.Hours
import com.workpaylog.app.domain.HoursBar
import com.workpaylog.app.domain.WorkStatus
import kotlin.math.cos
import kotlin.math.sin

private val PanelShape = RoundedCornerShape(18.dp)
private val ButtonShape = RoundedCornerShape(14.dp)

/** A scrolling screen with the app's usual margins. */
@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** The glassy green card. [glow] marks the most important one on a screen. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    glow: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth()
            .then(if (glow) Modifier.shadow(14.dp, PanelShape, ambientColor = Seva.green, spotColor = Seva.green) else Modifier)
            .clip(PanelShape)
            .background(Seva.panel)
            .border(if (glow) 2.dp else 1.dp, if (glow) Seva.green else Seva.line, PanelShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fill: Brush = Seva.greenFill,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent, contentColor = Seva.onGreen,
            disabledContainerColor = Color.Transparent, disabledContentColor = Seva.onGreen,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        modifier = modifier.defaultMinSize(minHeight = 50.dp).alpha(if (enabled) 1f else 0.45f).background(fill, ButtonShape),
    ) { Text(text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
fun SideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick, modifier.defaultMinSize(minHeight = 48.dp), shape = ButtonShape,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF0E3323), contentColor = Seva.ink),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) { Text(text) }
}

/** Hindi first, English small underneath. */
@Composable
fun Heading(hindi: String, english: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(hindi, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Small(english)
    }
}

@Composable
fun Small(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Seva.muted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Mascot(drawable: Int, width: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(drawable), contentDescription = null, modifier.size(width, width * 170 / 120))
}

@Composable
fun Avatar(name: String, colorKey: Long, size: Dp = 42.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Seva.avatars[(colorKey % Seva.avatars.size).toInt()])
            .border(2.dp, Color(0xFFE9FFF2), CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase().ifEmpty { "स" },
            color = Color(0xFF08251A),
            style = if (size > 60.dp) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
fun Tag(text: String, color: Color = Seva.green) {
    Text(
        text,
        Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .border(1.dp, color, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 3.dp),
        color = color, maxLines = 1, style = MaterialTheme.typography.labelLarge,
    )
}

/** Fills a calendar circle the way the day was worked: full, half, gold for overtime, or only a ring. */
@Composable
fun DayCircle(day: Int, status: WorkStatus?, isToday: Boolean, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(
        modifier.size(size)
            .then(if (isToday) Modifier.border(2.dp, Color.White, CircleShape).padding(3.dp) else Modifier)
            .clip(CircleShape)
            .then(
                when (status) {
                    WorkStatus.FULL_DAY -> Modifier.background(Seva.green)
                    WorkStatus.OVERTIME -> Modifier.background(Seva.gold)
                    WorkStatus.HALF_DAY -> Modifier
                        .background(Brush.verticalGradient(0.5f to Color.Transparent, 0.5f to Color(0xFF23935A)))
                        .border(1.dp, Seva.green, CircleShape)
                    WorkStatus.OFF -> Modifier.border(1.dp, Color(0xFF7FA892), CircleShape)
                    null -> Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$day",
            color = if (status == WorkStatus.FULL_DAY || status == WorkStatus.OVERTIME) Seva.onGreen else LocalContentColor.current,
            fontWeight = if (isToday || status != null) FontWeight.SemiBold else null,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Half-circle dial; turns gold once the standard day is done. */
@Composable
fun Gauge(minutes: Int, standard: Int, modifier: Modifier = Modifier) {
    val part = (minutes / (standard.coerceAtLeast(1) * 1.25f)).coerceIn(0f, 1f)
    Canvas(modifier.size(104.dp, 60.dp).clearAndSetSemantics {}) {
        val line = 11.dp.toPx()
        val radius = size.width / 2 - line / 2
        val center = Offset(size.width / 2, size.height - 6.dp.toPx())
        val corner = Offset(center.x - radius, center.y - radius)
        val box = Size(radius * 2, radius * 2)
        val stroke = Stroke(line, cap = StrokeCap.Round)
        drawArc(Seva.field, 180f, 180f, false, corner, box, style = stroke)
        if (part > 0f) drawArc(if (part >= 0.8f) Seva.gold else Seva.green, 180f, 180f * part, false, corner, box, style = stroke)
        val angle = Math.PI * (1 + part)
        val tip = Offset(center.x + (radius * 0.68f * cos(angle)).toFloat(), center.y + (radius * 0.68f * sin(angle)).toFloat())
        drawLine(Color.White, center, tip, 3.dp.toPx(), StrokeCap.Round)
        drawCircle(Color.White, 5.dp.toPx(), center)
    }
}

/**
 * A QR code on white with the quiet border that scanners need. [content] must be plain ASCII: naming a
 * character set would add a marker to the code that some UPI apps cannot read.
 */
@Composable
fun QrCode(content: String, color: Color, modifier: Modifier = Modifier) {
    // One pixel per square, enlarged by a whole number without smoothing. Drawing the squares one by one
    // leaves hairlines between them on some screens, and strict scanners then give up.
    val image = remember(content, color) {
        val matrix = QRCodeWriter().encode(
            content, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4),
        )
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            (if (matrix[i % matrix.width, i / matrix.width]) color else Color.White).toArgb()
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
        val side = (size.width.toInt() / image.width).coerceAtLeast(1) * image.width
        val edge = (size.width.toInt() - side) / 2
        drawImage(image, dstOffset = IntOffset(edge, edge), dstSize = IntSize(side, side), filterQuality = FilterQuality.None)
    }
}

/** The green camera corners around the QR code. */
@Composable
fun ScanFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val line = 4.dp.toPx()
            val arm = 40.dp.toPx()
            val inset = line / 2
            listOf(
                Triple(Offset(inset, inset), 1f, 1f), Triple(Offset(size.width - inset, inset), -1f, 1f),
                Triple(Offset(inset, size.height - inset), 1f, -1f),
                Triple(Offset(size.width - inset, size.height - inset), -1f, -1f),
            ).forEach { (corner, dx, dy) ->
                drawLine(Seva.green, corner, corner + Offset(arm * dx, 0f), line, StrokeCap.Round)
                drawLine(Seva.green, corner, corner + Offset(0f, arm * dy), line, StrokeCap.Round)
            }
        }
        Box(Modifier.padding(14.dp)) { content() }
    }
}

@Composable
fun HoursChart(bars: List<HoursBar>, modifier: Modifier = Modifier) {
    val highest = bars.maxOfOrNull { it.minutes }?.coerceAtLeast(60) ?: 60
    Row(modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEach { bar ->
            val value = if (bar.minutes == 0) "" else Hours.toInput(bar.minutes)
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${bar.label}: ${Hours.format(bar.minutes)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(value, color = Seva.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Box(
                    Modifier.fillMaxWidth().height((100f * bar.minutes / highest).coerceAtLeast(3f).dp)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(if (bar.minutes == highest) Seva.goldFill else Seva.greenFill),
                )
                Text(bar.label, color = Seva.muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

/** Asks for one line of text. [check] returns what is wrong, or null. */
@Composable
fun TextDialog(
    title: String,
    label: String,
    initial: String,
    help: String? = null,
    check: (String) -> String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val problem = check(text.trim())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                text, { text = it.take(70) },
                Modifier.testTag("dialog-field"),
                label = { Text(label) }, singleLine = true,
                isError = text.isNotEmpty() && problem != null,
                supportingText = { (if (text.isEmpty()) help else problem ?: help)?.let { Text(it) } },
            )
        },
        confirmButton = {
            TextButton(
                enabled = problem == null, modifier = Modifier.testTag("dialog-save"),
                onClick = { onDismiss(); onSave(text.trim()) },
            ) { Text("सेव करें / Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("रद्द करें") } },
    )
}

/** The mascot greeting, shared by first setup and the lock screen. */
@Composable
fun Greeting(subtitle: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(R.drawable.mascot_namaste, 120.dp)
        Text("नमस्ते", style = MaterialTheme.typography.headlineMedium)
        Small(subtitle)
    }
}
