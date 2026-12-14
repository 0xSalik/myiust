package com.salikkhan.portico.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.ui.theme.Stage

/**
 * The parts every screen is made of.
 *
 * Lists are made of [StageRow]; a card pads its contents evenly; one number a
 * screen gets to be big; status colour only where status is the subject.
 */

/** A surface a group of rows sits on. No border unless separation needs it. */
@Composable
fun StageCard(
    modifier: Modifier = Modifier,
    raised: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(Stage.space.cardInner),
    content: @Composable () -> Unit,
) {
    val colors = Stage.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(Stage.shape.lg)
            .background(if (raised) colors.raised else colors.surface),
    ) {
        Box(Modifier.padding(contentPadding)) { content() }
    }
}

/** A section: a quiet label, then its card. Whitespace does the grouping. */
@Composable
fun StageSection(
    title: String? = null,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                style = Stage.type.label,
                color = Stage.colors.textFaint,
                modifier = Modifier.padding(start = Stage.space.md, bottom = Stage.space.xs),
            )
        }
        StageCard { content() }
        if (footer != null) {
            Text(
                text = footer,
                style = Stage.type.caption,
                color = Stage.colors.textFaint,
                modifier = Modifier.padding(start = Stage.space.md, end = Stage.space.md, top = Stage.space.sm),
            )
        }
    }
}

/**
 * The list primitive: an optional leading mark, a title with its own subtitle,
 * and a trailing value. A one-line row stays one line tall.
 */
@Composable
fun StageRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = Stage.colors
    val base = modifier
        .fillMaxWidth()
        .clip(Stage.shape.md)
        .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
    Row(
        modifier = base.padding(Stage.space.row),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(Stage.space.md))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = Stage.type.bodyStrong,
                color = if (enabled) colors.textStrong else colors.textFaint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(Stage.space.xxs))
                Text(
                    text = subtitle,
                    style = Stage.type.caption,
                    color = colors.text,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(Stage.space.md))
            trailing()
        }
    }
}

/** A label and its value on one reading line. */
@Composable
fun StageValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasise: Boolean = false,
    valueColor: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Stage.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Stage.shape.md)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = Stage.space.row, vertical = Stage.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = Stage.type.body,
            color = colors.text,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(Stage.space.md))
        Text(
            text = value,
            style = if (emphasise) Stage.type.bodyStrong else Stage.type.body,
            color = valueColor ?: colors.textStrong,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Spacer(Modifier.width(Stage.space.sm))
            trailing()
        }
    }
}

/** The one number a screen lets be big, with its unit and a quiet caption. */
@Composable
fun StageFigure(
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    caption: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Stage.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(Stage.space.row),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = Stage.type.display, color = colors.textStrong)
                if (unit != null) {
                    Spacer(Modifier.width(Stage.space.xxs))
                    Text(
                        text = unit,
                        style = Stage.type.title,
                        color = colors.text,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
            }
            if (caption != null) {
                Spacer(Modifier.height(Stage.space.xxs))
                Text(caption, style = Stage.type.caption, color = colors.text)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(Stage.space.md))
            trailing()
        }
    }
}

/** One track and one fill, round caps. Never chopped into segments. */
@Composable
fun StageMeter(
    fraction: Double,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val colors = Stage.colors
    val clamped = fraction.coerceIn(0.0, 1.0).toFloat()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(Stage.shape.pill)
            .background(colors.well),
    ) {
        Box(
            Modifier
                .fillMaxWidth(clamped)
                .height(6.dp)
                .clip(Stage.shape.pill)
                .background(tint ?: colors.accent),
        )
    }
}

enum class StageTone { Neutral, Good, Bad, Warn, Accent }

@Composable
private fun toneColors(tone: StageTone): Pair<Color, Color> {
    val c = Stage.colors
    return when (tone) {
        StageTone.Neutral -> c.well to c.text
        StageTone.Good -> c.successSoft to c.successText
        StageTone.Bad -> c.dangerSoft to c.dangerText
        StageTone.Warn -> c.warningSoft to c.warningText
        StageTone.Accent -> c.accentSoft to c.accentText
    }
}

/** A status pill: soft fill, strong text, centred on its letters. */
@Composable
fun StagePill(
    text: String,
    tone: StageTone = StageTone.Neutral,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val (fill, ink) = toneColors(tone)
    Row(
        modifier = modifier
            .clip(Stage.shape.pill)
            .background(fill)
            .padding(horizontal = Stage.space.md, vertical = Stage.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(Stage.space.xs))
        }
        Text(text, style = Stage.type.label, color = ink, maxLines = 1)
    }
}

/** A tinted icon tile. Small icons are filled and one opaque colour. */
@Composable
fun StageIconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tone: StageTone = StageTone.Neutral,
    size: Int = 28,
) {
    val (fill, ink) = toneColors(tone)
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(Stage.shape.sm)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size((size * 0.57).dp))
    }
}

/** A filled action keeps its colour; a destructive one says so. */
@Composable
fun StageButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    busy: Boolean = false,
    icon: ImageVector? = null,
) {
    val colors = Stage.colors
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = Stage.shape.md,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = Stage.space.lg, vertical = Stage.space.md),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (destructive) colors.danger else colors.accent,
            contentColor = colors.onAccent,
            disabledContainerColor = colors.well,
            disabledContentColor = colors.textFaint,
        ),
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.onAccent,
            )
            Spacer(Modifier.width(Stage.space.sm))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Stage.space.sm))
        }
        Text(text, style = Stage.type.bodyStrong)
    }
}

/** A quiet action: a surface visible at rest, no border. */
@Composable
fun StageQuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = Stage.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Stage.shape.md)
            .background(colors.well)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = Stage.space.lg, vertical = Stage.space.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.icon, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Stage.space.sm))
        }
        Text(text, style = Stage.type.bodyStrong, color = if (enabled) colors.textStrong else colors.textFaint)
    }
}

/** A hairline between rows, inset to the reading edge. */
@Composable
fun StageDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Stage.space.row)
            .height(Stage.space.hair)
            .background(Stage.colors.lineFaint),
    )
}

@Composable
fun StageLoading(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Stage.space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.dp,
            color = Stage.colors.accent,
        )
        Spacer(Modifier.height(Stage.space.md))
        Text(message, style = Stage.type.caption, color = Stage.colors.text, textAlign = TextAlign.Center)
    }
}

/** A calm failure with one way forward. */
@Composable
fun StageMessage(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    tone: StageTone = StageTone.Bad,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val (_, ink) = toneColors(tone)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Stage.space.row),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Stage.space.sm))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Stage.type.bodyStrong, color = Stage.colors.textStrong)
                Spacer(Modifier.height(Stage.space.xxs))
                Text(body, style = Stage.type.caption, color = Stage.colors.text)
            }
        }
        if (action != null) {
            Spacer(Modifier.height(Stage.space.md))
            action()
        }
    }
}

/** A circular mark for a person or a course, in its own colour. */
@Composable
fun StageInitials(
    text: String,
    modifier: Modifier = Modifier,
    tone: StageTone = StageTone.Accent,
) {
    val (fill, ink) = toneColors(tone)
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.take(2).uppercase(),
            style = Stage.type.label,
            color = ink,
        )
    }
}

/** A bordered outline is only used where a real edge is needed. */
@Composable
fun StageOutline(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(Stage.shape.lg)
            .border(Stage.space.hair, Stage.colors.line, Stage.shape.lg),
    )
}
