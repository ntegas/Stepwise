package com.stepwise.app.ui.goals

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.lists.TabHead
import com.stepwise.app.ui.scene

/** Holds the place of the goals until stage 5 of ROADMAP.md. */
@Composable
fun GoalsPage() =
    Page {
        TabHead(scene.text(R.string.tab_goals))
        GoalsLater()
    }

@Composable
fun GoalsLater() =
    Txt(scene.text(R.string.goals_later), Modifier.padding(horizontal = 4.dp, vertical = 14.dp), color = colors.second)
