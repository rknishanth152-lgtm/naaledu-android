package com.naaledu.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.naaledu.app.core.designsystem.NaaleduColors
import com.naaledu.app.core.designsystem.NaaleduShape
import com.naaledu.app.core.designsystem.NaaleduTheme

/**
 * Daily-wage entry on the phone's own number keyboard: "₹" + Indian grouping (₹1,200) while
 * typing, plain rupee digits underneath. Keyboard ✓ closes the keyboard.
 */
@Composable
fun RupeeWageField(
    digits: String,
    onDigitsChange: (String) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val ink = NaaleduColors.InkPrimary
    val style = NaaleduTheme.type.amount.copy(color = ink, textAlign = TextAlign.Start)
    // Caret stays at the end: amounts are typed and deleted from the right.
    val fieldValue = TextFieldValue(text = digits, selection = TextRange(digits.length))
    Surface(
        color = NaaleduColors.CardSurface,
        shape = NaaleduShape.Key,
        border = BorderStroke(1.5.dp, NaaleduColors.BorderStrong),
        modifier = modifier.fillMaxWidth(),
    ) {
        BasicTextField(
            value = fieldValue,
            onValueChange = { onDigitsChange(it.text) },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            visualTransformation = IndianGroupingTransformation,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .focusRequester(focusRequester)
                .semantics { this.contentDescription = contentDescription },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.fillMaxWidth()) {
                    if (digits.isEmpty()) {
                        Text(text = "₹0", style = style.copy(color = ink.copy(alpha = 0.35f)))
                    }
                    inner()
                }
            },
        )
    }
    if (autoFocus) {
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
    }
}

/** Displays plain digits as "₹" + Indian grouping (₹1,20,000) and maps the caret correctly. */
object IndianGroupingTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val out = StringBuilder("₹")
        val origToOut = IntArray(raw.length + 1)
        raw.forEachIndexed { i, c ->
            val fromEnd = raw.length - i
            if (i > 0 && (fromEnd == 3 || (fromEnd > 3 && (fromEnd - 3) % 2 == 0))) out.append(',')
            origToOut[i] = out.length
            out.append(c)
        }
        origToOut[raw.length] = out.length
        val outToOrig = IntArray(out.length + 1)
        var o = 0
        for (j in 0..out.length) {
            while (o < raw.length && origToOut[o] < j) o++
            outToOrig[j] = o
        }
        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = origToOut[offset.coerceIn(0, raw.length)]
                override fun transformedToOriginal(offset: Int): Int = outToOrig[offset.coerceIn(0, out.length)]
            },
        )
    }
}
