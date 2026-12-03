package tv.amiro.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import tv.amiro.app.ui.theme.AmiroColors

@Composable
fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = AmiroColors.TextSecondary, modifier = Modifier.padding(top = 16.dp))
}

@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(Modifier.width(640.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            textStyle = TextStyle(color = AmiroColors.TextPrimary, fontSize = 22.sp),
            cursorBrush = SolidColor(AmiroColors.Accent),
            modifier = modifier
                .fillMaxWidth()
                .testTag(tag)
                .background(AmiroColors.SurfaceHigh, RoundedCornerShape(8.dp))
                .border(
                    BorderStroke(if (focused) 3.dp else 1.dp, if (error != null) AmiroColors.Danger else if (focused) AmiroColors.Accent else AmiroColors.TextSecondary),
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, color = AmiroColors.TextSecondary, fontSize = 22.sp)
                inner()
            },
        )
        if (error != null) Text(error, color = AmiroColors.Danger, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A row of buttons where exactly one is selected (shown filled). */
@Composable
fun <T> ChoiceRow(tagPrefix: String, options: List<Pair<T, String>>, selected: T, tagOf: (T) -> String = { it.toString() }, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            Button(
                onClick = { onSelect(value) },
                modifier = Modifier.testTag("choice:$tagPrefix:${tagOf(value)}"),
                colors = if (isSel) ButtonDefaults.colors(containerColor = AmiroColors.Accent, contentColor = androidx.compose.ui.graphics.Color.Black)
                else ButtonDefaults.colors(containerColor = AmiroColors.SurfaceHigh, contentColor = AmiroColors.TextPrimary),
            ) { Text(if (isSel) "✓ $label" else label) }
        }
    }
}
