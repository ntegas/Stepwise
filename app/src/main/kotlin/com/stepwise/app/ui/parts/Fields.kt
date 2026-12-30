package com.stepwise.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W400
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.textStyle
import com.stepwise.app.ui.scene
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalTime
import kotlin.math.floor

private const val MAX_NAME = 300
private const val MAX_NOTE = 10_000

@Composable
fun NameField(
    value: String,
    modifier: Modifier = Modifier,
    label: String = scene.text(R.string.name),
    hint: String = "",
    onChange: (String) -> Unit,
) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val focus = LocalFocusManager.current
    Txt(label, size = 14, color = colors.second)
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.replace('\n', ' ').take(MAX_NAME)) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = textStyle(17, W500),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        maxLines = 4,
        decorationBox = { field ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.card)
                    .border(1.5.dp, if (value.isEmpty()) colors.outline else colors.accent, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Txt(hint, size = 17, weight = W500, color = colors.second)
                field()
            }
        },
    )
}

@Composable
fun NoteField(
    value: String,
    onChange: (String) -> Unit,
) {
    val label = scene.text(R.string.row_note)
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(MAX_NOTE)) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = textStyle(16, W400, line = 1.45f),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
        decorationBox = { field ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.card)
                    .border(1.5.dp, colors.outline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 13.dp, vertical = 11.dp),
            ) {
                if (value.isEmpty()) Txt(scene.text(R.string.note_hint), color = colors.second)
                field()
            }
        },
    )
}

/** A large field with its name above the value. */
@Composable
private fun BigField(
    label: String,
    value: TextFieldValue,
    hint: String,
    modifier: Modifier,
    keyboard: KeyboardType,
    onFocus: (Boolean) -> Unit,
    onCard: Boolean = true,
    onChange: (TextFieldValue) -> Unit,
) {
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) }.semantics { contentDescription = label },
        textStyle = textStyle(26, W600, align = TextAlign.Center),
        cursorBrush = SolidColor(colors.accent),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        decorationBox = { field ->
            Column(
                Modifier
                    .clip(
                        RoundedCornerShape(16.dp),
                    ).background(if (onCard) colors.back else colors.card)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Txt(label, size = 14, color = colors.second, align = TextAlign.Center)
                Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), Alignment.Center) {
                    if (value.text.isEmpty()) Txt(hint, size = 26, weight = W600, color = colors.second)
                    field()
                }
            }
        },
    )
}

/** A typed number as it is stored; accepts both a comma and a point, spaces are ignored. */
fun parseNumber(text: String): Double? =
    text
        .filterNot { it.isWhitespace() }
        .replace(',', '.')
        .replace('−', '-')
        .toDoubleOrNull()
        ?.takeIf { it.isFinite() }

/** Longer numbers do not fit into a whole number exactly. */
private const val LONGEST = 1e15

fun plainNumber(value: Double?): String =
    when {
        value == null -> ""
        value == floor(value) && kotlin.math.abs(value) < LONGEST -> value.toLong().toString()
        else -> value.toString()
    }

private const val MAX_DIGITS = 12

private fun cleanNumber(
    text: String,
    isWhole: Boolean,
    isSigned: Boolean,
): String =
    text
        .filter { it.isDigit() || (!isWhole && it in ",.") || (isSigned && it in "-−") }
        .take(MAX_DIGITS)

private const val PAUSE_MS = 500L

/**
 * A text that is saved without a button. The letters stay here while they are typed; they are saved when the
 * typing pauses and when the field is left.
 */
@Composable
fun Typed(
    value: String,
    onSave: (String) -> Unit,
    field: @Composable (text: String, onType: (String) -> Unit) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(value) }
    var saved by rememberSaveable { mutableStateOf(value) }
    val save by rememberUpdatedState(onSave)
    val flush = {
        if (text != saved) {
            saved = text
            save(text)
        }
    }
    LaunchedEffect(text) {
        delay(PAUSE_MS)
        flush()
    }
    DisposableEffect(Unit) { onDispose { flush() } }
    field(text) { text = it }
}

/** Keeps what the person types and follows the value when it changes elsewhere. */
@Composable
fun NumberBox(
    label: String,
    value: Double?,
    modifier: Modifier = Modifier,
    isWhole: Boolean = false,
    isSigned: Boolean = false,
    hint: String = "0",
    onCard: Boolean = true,
    onChange: (Double?) -> Unit,
) {
    var text by remember { mutableStateOf(selected(plainNumber(value))) }
    var isFocused by remember { mutableStateOf(false) }
    // While the person types, a value that comes back later than the next digit must not replace it.
    val isOther = parseNumber(text.text) != value && !(text.text.isEmpty() && value == 0.0)
    LaunchedEffect(value, isFocused) { if (isOther && !isFocused) text = selected(plainNumber(value)) }
    val keyboard =
        when {
            isSigned -> KeyboardType.Text
            isWhole -> KeyboardType.Number
            else -> KeyboardType.Decimal
        }
    BigField(label, text, hint, modifier, keyboard, { on ->
        if (on && !isFocused) text = text.copy(selection = TextRange(0, text.text.length))
        isFocused = on
    }, onCard) { next ->
        val clean = cleanNumber(next.text, isWhole, isSigned)
        text = if (clean == next.text) next else selected(clean)
        val number = parseNumber(clean)
        if (number != value && (number != null || clean.isEmpty())) onChange(number)
    }
}

/** A short word in the same large field: the person's own unit. */
@Composable
fun WordBox(
    label: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    var text by remember { mutableStateOf(selected(value)) }
    BigField(label, text, hint, modifier, KeyboardType.Text, {}, onCard = false) { next ->
        text = next.copy(text = next.text.take(MAX_UNIT))
        onChange(text.text)
    }
}

private const val MAX_UNIT = 16

private fun selected(text: String) = TextFieldValue(text, TextRange(text.length))

/** Time as four digits: "1930" becomes 19:30 by itself. */
@Composable
fun TimeBox(
    label: String,
    value: LocalTime,
    modifier: Modifier = Modifier,
    onChange: (LocalTime) -> Unit,
) {
    var text by remember(value) { mutableStateOf(selected(shownTime(value))) }
    var isFocused by remember { mutableStateOf(false) }
    BigField(label, text, "00:00", modifier, KeyboardType.Number, { on ->
        if (on && !isFocused) text = text.copy(selection = TextRange(0, text.text.length))
        if (!on && isFocused) text = selected(shownTime(value))
        isFocused = on
    }) { next ->
        val digits = next.text.filter { it.isDigit() }.take(TIME_DIGITS)
        val isErasing = next.text.length < text.text.length
        text = if (isErasing) next else selected(withColon(digits))
        parseTime(digits)?.takeIf { it != value }?.let(onChange)
    }
}

private const val TIME_DIGITS = 4

private fun shownTime(time: LocalTime) = "%02d:%02d".format(time.hour, time.minute)

private fun withColon(digits: String): String =
    if (digits.length <=
        2
    ) {
        digits
    } else {
        digits.take(2) + ":" + digits.drop(2)
    }

private const val HOURS = 24
private const val MINUTES = 60

fun parseTime(digits: String): LocalTime? {
    if (digits.length != TIME_DIGITS) return null
    val hour = digits.take(2).toInt()
    val minute = digits.drop(2).toInt()
    return if (hour < HOURS && minute < MINUTES) LocalTime(hour, minute) else null
}

/** The number of a done deed, corrected right in its row. */
@Composable
fun PillField(
    name: String,
    value: Double?,
    unit: String,
    isWhole: Boolean = false,
    isUnitFirst: Boolean = false,
    onChange: (Double?) -> Unit,
) {
    var text by remember { mutableStateOf(selected(plainNumber(value))) }
    var isFocused by remember { mutableStateOf(false) }
    LaunchedEffect(value, isFocused) {
        if (parseNumber(text.text) != value && !isFocused) text = selected(plainNumber(value))
    }
    val focus = LocalFocusManager.current
    val label = scene.text(R.string.amount_of, name, unit.ifEmpty { scene.text(R.string.how_much) })
    val style: TextStyle = textStyle(15, W600, colors.accent, TextAlign.End)
    BasicTextField(
        value = text,
        onValueChange = { next ->
            val clean = cleanNumber(next.text, isWhole, !isWhole)
            text = if (clean == next.text) next else selected(clean)
            val number = parseNumber(clean)
            if (number != value && (number != null || clean.isEmpty())) onChange(number)
        },
        modifier =
            Modifier
                .onFocusChanged {
                    if (it.isFocused && !isFocused) text = text.copy(selection = TextRange(0, text.text.length))
                    isFocused = it.isFocused
                }.semantics { contentDescription = label },
        textStyle = style,
        cursorBrush = SolidColor(colors.accent),
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (isWhole) KeyboardType.Number else KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        decorationBox = { field ->
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(colors.soft)
                    .padding(horizontal = 12.dp),
                Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                if (isUnitFirst) Txt(unit, size = 15, weight = W600, color = colors.accent)
                Box(Modifier.widthIn(min = 24.dp, max = 72.dp), Alignment.CenterEnd) {
                    if (text.text.isEmpty()) Txt("＋", size = 15, weight = W600, color = colors.accent)
                    Box(Modifier.width(IntrinsicSize.Min)) { field() }
                }
                if (unit.isNotEmpty() &&
                    !isUnitFirst
                ) {
                    Txt(unit, size = 15, weight = W600, color = colors.accent, maxLines = 1)
                }
            }
        },
    )
}
