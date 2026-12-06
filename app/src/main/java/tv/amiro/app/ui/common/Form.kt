package tv.amiro.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import tv.amiro.app.ui.theme.Surface
import tv.amiro.app.ui.theme.Teal

/** A labelled single-line text field for the TV on-screen keyboard. */
@Composable
fun TvTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    var focused by remember { mutableStateOf(false) }
    Column {
        Text(label, color = Color(0xFFB8C2CC), fontSize = 16.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
            cursorBrush = SolidColor(Teal),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            modifier = Modifier
                .width(640.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .background(Surface, RoundedCornerShape(8.dp))
                .border(
                    BorderStroke(if (focused) 3.dp else 1.dp, if (error != null) Color(0xFFFF6B6B) else if (focused) Teal else Color(0xFF3A4652)),
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag(tag),
        )
        if (error != null) {
            Text(error, color = Color(0xFFFF6B6B), fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp).fillMaxWidth())
        }
    }
}
