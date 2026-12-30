package com.stepwise.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W600
import com.stepwise.app.design.choice
import com.stepwise.app.design.colors
import com.stepwise.app.ui.scene

/** "Как это работает" at the end of a setting: the rule and an example, opened in place. */
@Composable
fun How(topic: Int) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = 12.dp)) {
        Row(
            Modifier.heightIn(min = 44.dp).choice(isOpen, Role.DropdownList) { isOpen = !isOpen },
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Icon(Icon.Info, size = 20.dp, color = colors.accent)
            Txt(scene.text(R.string.how), size = 15, weight = W600, color = colors.accent)
        }
        Fold(isOpen) { Explained(topic) }
    }
}

/** Each entry is a sentence, or an example written as "what you do>what happens". */
@Composable
fun Explained(topic: Int) =
    Column(Modifier.fillMaxWidth()) {
        scene.words.array(topic).forEach { entry ->
            val left = entry.substringBefore('>')
            val right = entry.substringAfter('>', "")
            if (right.isEmpty()) {
                Txt(left, Modifier.padding(top = 12.dp), line = 1.45f)
            } else {
                Row(
                    Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.back)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    Txt(left, Modifier.weight(1f), 15, line = 1.45f)
                    Icon(Icon.Next, size = 15.dp, color = colors.second)
                    Txt(right, Modifier.weight(1f), 15, W600, colors.accent, line = 1.45f)
                }
            }
        }
    }
