package io.github.mustafashahriar.pomodorofocus

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun FocusScreen(model: FocusModel) {
    if (model.fullscreenMode) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            TimerPanel(model, fullscreen = true)
            model.tasks.firstOrNull { it.id == model.activeTaskId }?.let { task ->
                Text(
                    text = task.title,
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    val today = model.stats.today
    PageColumn(
        eyebrow = "A little more present",
        title = "One thing at a time.",
        subtitle = "Make room for focused work, then take a real break.",
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricPill("✦  ${model.stats.currentStreak} day streak")
            MetricPill("${today.sessions} focused today")
        }

        TimerPanel(model, fullscreen = false)
        CurrentTaskCard(model)
        DailyProgressCard(
            sessions = today.sessions,
            minutes = today.minutes,
            goal = model.settings.sessionsUntilLongBreak
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun MetricPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun TimerPanel(model: FocusModel, fullscreen: Boolean) {
    val accent by animateColorAsState(
        targetValue = if (model.phase == TimerPhase.FOCUS || model.phase == TimerPhase.IDLE) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondary
        },
        animationSpec = tween(500),
        label = "timer accent"
    )
    val seconds = model.remainingSeconds
    val timeLabel = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
    val status = when {
        model.running -> "Stay with it. You’re doing great."
        model.phase == TimerPhase.IDLE -> "Your next focused block starts here."
        else -> "Paused — take your time."
    }

    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = if (MaterialTheme.colorScheme.background.luminance() < 0.3f) 0.16f else 0.075f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.12f),
                    contentColor = accent
                ) {
                    Text(
                        text = model.phase.label.uppercase(),
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                }
                TextButton(onClick = { model.setFullscreen(!fullscreen) }) {
                    Text(if (fullscreen) "×  Exit" else "⛶  Fullscreen")
                }
            }

            TimerDisplay(
                style = model.settings.countdownStyle,
                progress = model.progress,
                time = timeLabel,
                status = status,
                accent = accent,
                diameter = if (fullscreen) 300.dp else 252.dp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = model::reset,
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(17.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text("↻", style = MaterialTheme.typography.titleLarge)
                }

                Button(
                    onClick = { if (model.running) model.pause() else model.start() },
                    modifier = Modifier.defaultMinSize(minHeight = 54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 26.dp, vertical = 13.dp)
                ) {
                    Text(
                        text = when {
                            model.running -> "Ⅱ   Pause"
                            model.phase == TimerPhase.IDLE -> "▶   Start focus"
                            else -> "▶   Resume"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = model::skip,
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(17.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text("›", style = MaterialTheme.typography.headlineSmall)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(model.settings.sessionsUntilLongBreak) { index ->
                    val filled = index < model.cycleCompleted
                    val current = !filled && index == model.cycleCompleted && model.phase != TimerPhase.IDLE
                    Box(
                        Modifier
                            .size(if (filled || current) 9.dp else 7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    filled -> accent
                                    current -> accent.copy(alpha = 0.5f)
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                }
                            )
                    )
                }
                Text(
                    "${model.cycleCompleted}/${model.settings.sessionsUntilLongBreak} sessions",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TimerDisplay(
    style: String,
    progress: Float,
    time: String,
    status: String,
    accent: Color,
    diameter: androidx.compose.ui.unit.Dp
) {
    when (style) {
        "bar" -> TimerBar(progress, time, status, accent, diameter)
        "digital" -> TimerDigital(time, status, accent, diameter)
        "minimal" -> TimerMinimal(progress, time, status, accent, diameter)
        else -> TimerRing(progress, time, status, accent, diameter)
    }
}

@Composable
private fun TimerRing(
    progress: Float,
    time: String,
    status: String,
    accent: Color,
    diameter: androidx.compose.ui.unit.Dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 700),
        label = "timer progress"
    )
    Box(
        modifier = Modifier.size(diameter),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize().padding(7.dp)) {
            val strokeWidth = 9.dp.toPx()
            val radius = size.minDimension / 2f - strokeWidth / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            drawCircle(
                color = accent.copy(alpha = 0.12f),
                radius = radius,
                center = center,
                style = Stroke(width = strokeWidth)
            )
            if (animatedProgress > 0.001f) {
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                val angle = Math.toRadians((-90.0 + animatedProgress * 360.0))
                drawCircle(
                    color = accent.copy(alpha = 0.18f),
                    radius = strokeWidth * 0.88f,
                    center = Offset(
                        center.x + radius * cos(angle).toFloat(),
                        center.y + radius * sin(angle).toFloat()
                    )
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = time,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(5.dp))
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TimerBar(
    progress: Float,
    time: String,
    status: String,
    accent: Color,
    diameter: androidx.compose.ui.unit.Dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 700),
        label = "bar timer progress"
    )
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                time,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth(0.82f).height(8.dp).clip(CircleShape),
                color = accent,
                trackColor = accent.copy(alpha = 0.12f)
            )
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TimerDigital(
    time: String,
    status: String,
    accent: Color,
    diameter: androidx.compose.ui.unit.Dp
) {
    val units = time.split(":")
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimerDigit(units.getOrElse(0) { "00" }, "MIN", accent)
                Text(":", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                TimerDigit(units.getOrElse(1) { "00" }, "SEC", accent)
            }
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TimerDigit(value: String, label: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = accent.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.width(88.dp).padding(vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(value, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TimerMinimal(
    progress: Float,
    time: String,
    status: String,
    accent: Color,
    diameter: androidx.compose.ui.unit.Dp
) {
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                time,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp
            )
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Text(
                "${(progress * 100).toInt()}% remaining",
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CurrentTaskCard(model: FocusModel) {
    var menuOpen by remember { mutableStateOf(false) }
    val selected = model.tasks.firstOrNull { it.id == model.activeTaskId }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(
                "CURRENT TASK",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        selected?.title ?: "Choose what to focus on",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        selected?.let { "${it.sessions} of ${it.estimate} sessions logged" }
                            ?: "A small intention makes it easier to begin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    OutlinedButton(onClick = { menuOpen = true }, shape = RoundedCornerShape(14.dp)) {
                        Text(if (selected == null) "Choose" else "Change")
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        model.tasks.filter { !it.completed }.forEach { task ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(task.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    model.setActiveTask(task.id)
                                    menuOpen = false
                                }
                            )
                        }
                        if (selected != null) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Unlink task") },
                                onClick = {
                                    model.setActiveTask(null)
                                    menuOpen = false
                                }
                            )
                        }
                        if (model.activeTasks == 0) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Add a task first") },
                                enabled = false,
                                onClick = {}
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyProgressCard(sessions: Int, minutes: Int, goal: Int) {
    val fraction = (sessions.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your rhythm today", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("$minutes minutes of focused work", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("$sessions / $goal", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                if (sessions >= goal) "Daily goal reached — lovely work."
                else "${goal - sessions} more ${if (goal - sessions == 1) "session" else "sessions"} to your daily rhythm.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TasksScreen(model: FocusModel) {
    var input by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val filtered = model.tasks.filter {
        when (model.filter) {
            TaskFilter.ALL -> true
            TaskFilter.ACTIVE -> !it.completed
            TaskFilter.COMPLETED -> it.completed
        }
    }

    PageColumn(
        eyebrow = "${model.activeTasks} active  ·  ${model.completedTasks} done",
        title = "Your tasks",
        subtitle = "Turn a to-do list into one clear next step.",
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(256) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("What will you focus on?") },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (model.addTask(input)) input = ""
                    focusManager.clearFocus()
                })
            )
            Button(
                onClick = {
                    if (model.addTask(input)) {
                        input = ""
                        focusManager.clearFocus()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(15.dp)
            ) {
                Text("+   Add task", fontWeight = FontWeight.SemiBold)
            }
        }

        val total = model.tasks.size
        val done = model.completedTasks
        val completion = if (total == 0) 0f else done.toFloat() / total
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Progress", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${(completion * 100).toInt()}%", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                        progress = { completion },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text("$done of $total tasks complete", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TaskFilter.entries.forEach { filter ->
                FilterChip(
                    selected = model.filter == filter,
                    onClick = { model.changeFilter(filter) },
                    label = {
                        Text(
                            when (filter) {
                                TaskFilter.ALL -> "All"
                                TaskFilter.ACTIVE -> "Active"
                                TaskFilter.COMPLETED -> "Done"
                            }
                        )
                    }
                )
            }
        }

        if (filtered.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(if (model.tasks.isEmpty()) "A fresh page." else "Nothing in this filter.",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (model.tasks.isEmpty()) "Add a task above and give it a focused session."
                        else "Choose another filter to see your tasks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            filtered.forEach { task -> TaskCard(task, model) }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun TaskCard(task: FocusTask, model: FocusModel) {
    val priorityColor = when (task.priority) {
        0 -> MaterialTheme.colorScheme.secondary
        1 -> MaterialTheme.colorScheme.tertiary
        2 -> MaterialTheme.colorScheme.primary
        else -> Color(0xFFB94747)
    }
    val priorityLabel = when (task.priority) {
        0 -> "Low"
        1 -> "Normal"
        2 -> "High"
        else -> "Urgent"
    }
    val linked = model.activeTaskId == task.id
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (linked) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = task.completed, onCheckedChange = { model.toggleTask(task.id) })
            Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${task.sessions} focus ${if (task.sessions == 1) "session" else "sessions"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                priorityLabel,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { model.cyclePriority(task.id) }
                    .background(priorityColor.copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                color = priorityColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = {
                    if (linked) {
                        model.setActiveTask(null)
                    } else {
                        model.setActiveTask(task.id)
                        model.selectedTab = FocusTab.FOCUS
                    }
                },
                enabled = !task.completed
            ) {
                Text(if (linked) "✓" else "▶", color = if (linked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { model.deleteTask(task.id) }) {
                Text("×", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
fun InsightsScreen(model: FocusModel) {
    val today = model.stats.today
    val week = (6 downTo 0).map { offset ->
        val date = LocalDate.now().minusDays(offset.toLong())
        model.stats.daily.firstOrNull { it.date == date.toString() } ?: DailyFocus(date.toString(), 0, 0)
    }
    val weekSessions = week.sumOf { it.sessions }
    val weekMinutes = week.sumOf { it.minutes }

    PageColumn(
        eyebrow = "Small sessions add up",
        title = "Your focus, at a glance.",
        subtitle = "A little progress, repeated, becomes a lot.",
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Sessions", model.stats.totalSessions.toString(), "all time", Modifier.weight(1f))
            StatCard("Focus time", formatMinutes(model.stats.totalMinutes), "all time", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Streak", "${model.stats.currentStreak} days", "in a row", Modifier.weight(1f))
            StatCard("Best streak", "${model.stats.bestStreak} days", "personal best", Modifier.weight(1f))
        }
        WeekChart(week, weekSessions)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Today", "${today.sessions} sessions", "${today.minutes} min focused", Modifier.weight(1f))
            StatCard("This week", "$weekSessions sessions", "${formatMinutes(weekMinutes)} focused", Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun StatCard(title: String, value: String, caption: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeekChart(days: List<DailyFocus>, total: Int) {
    val maxSessions = max(1, days.maxOfOrNull { it.sessions } ?: 0)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(23.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Last 7 days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("A steady rhythm beats a perfect day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("$total total", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(148.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                days.forEach { day ->
                    val fraction by animateFloatAsState(
                        targetValue = if (day.sessions == 0) 0.035f else day.sessions.toFloat() / maxSessions,
                        animationSpec = tween(600),
                        label = "weekly bar"
                    )
                    val date = LocalDate.parse(day.date)
                    val isToday = date == LocalDate.now()
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            if (day.sessions == 0) "·" else day.sessions.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .width(22.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(fraction)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        if (isToday) Brush.verticalGradient(
                                            listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.primary)
                                        ) else Brush.verticalGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                            )
                                        )
                                    )
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(
                            date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(1),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(model: FocusModel) {
    val settings = model.settings
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf<ReleaseUpdateStatus>(ReleaseUpdateStatus.Idle) }
    PageColumn(
        eyebrow = "Make it yours",
        title = "A rhythm that fits.",
        subtitle = "Fine-tune your sessions and the way the app feels.",
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        SettingsCard(title = "SESSION LENGTHS", subtitle = "Choose a pace that feels sustainable.") {
            DurationSetting(
                "Focus session", "A block for uninterrupted work.",
                settings.workMinutes, 1..90, "min",
                onChange = { value -> model.updateSettings { it.copy(workMinutes = value) } }
            )
            SettingDivider()
            DurationSetting(
                "Short break", "A quick reset between sessions.",
                settings.shortBreakMinutes, 1..30, "min",
                onChange = { value -> model.updateSettings { it.copy(shortBreakMinutes = value) } }
            )
            SettingDivider()
            DurationSetting(
                "Long break", "A longer pause after a full cycle.",
                settings.longBreakMinutes, 1..60, "min",
                onChange = { value -> model.updateSettings { it.copy(longBreakMinutes = value) } }
            )
            SettingDivider()
            DurationSetting(
                "Long break after", "Focus sessions in one cycle.",
                settings.sessionsUntilLongBreak, 1..10, "sessions",
                onChange = { value -> model.updateSettings { it.copy(sessionsUntilLongBreak = value) } }
            )
        }

        SettingsCard(title = "COUNTDOWN DISPLAY", subtitle = "Choose how the timer is drawn.") {
            listOf(
                "ring" to "Ring",
                "bar" to "Bar",
                "digital" to "Digital",
                "minimal" to "Minimal"
            ).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (style, label) ->
                        FilterChip(
                            selected = settings.countdownStyle == style,
                            onClick = {
                                model.updateSettings { it.copy(countdownStyle = style) }
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        SettingsCard(title = "AUTOMATION", subtitle = "Choose when the next phase begins.") {
            SwitchSetting(
                title = "Auto-start breaks",
                subtitle = "Start a break when a focus session ends.",
                checked = settings.autoStartBreaks,
                onCheckedChange = { enabled -> model.updateSettings { it.copy(autoStartBreaks = enabled) } }
            )
            SettingDivider()
            SwitchSetting(
                title = "Auto-start focus",
                subtitle = "Begin a focus session when a break ends.",
                checked = settings.autoStartFocus,
                onCheckedChange = { enabled -> model.updateSettings { it.copy(autoStartFocus = enabled) } }
            )
            SettingDivider()
        }

        SettingsCard(title = "COMPLETION SOUNDS", subtitle = "Choose which moments make a sound and how it sounds.") {
            SwitchSetting(
                title = "Sound effects",
                subtitle = "Master switch for all completion sounds.",
                checked = settings.soundEnabled,
                onCheckedChange = { enabled -> model.updateSettings { it.copy(soundEnabled = enabled) } }
            )
            if (settings.soundEnabled) {
                SettingDivider()
                SwitchSetting(
                    title = "Focus session sound",
                    subtitle = "Play when a focus countdown ends.",
                    checked = settings.focusSoundEnabled,
                    onCheckedChange = { enabled -> model.updateSettings { it.copy(focusSoundEnabled = enabled) } }
                )
                SwitchSetting(
                    title = "Break sound",
                    subtitle = "Play when a break countdown ends.",
                    checked = settings.breakSoundEnabled,
                    onCheckedChange = { enabled -> model.updateSettings { it.copy(breakSoundEnabled = enabled) } }
                )
                SwitchSetting(
                    title = "Task sound",
                    subtitle = "Play when you mark a task complete.",
                    checked = settings.taskSoundEnabled,
                    onCheckedChange = { enabled -> model.updateSettings { it.copy(taskSoundEnabled = enabled) } }
                )
                Text("Sound style", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gentle" to "Gentle", "bright" to "Bright", "double" to "Double").forEach { (style, label) ->
                        FilterChip(
                            selected = settings.soundStyle == style,
                            onClick = {
                                model.updateSettings { it.copy(soundStyle = style) }
                                model.onSoundPreview?.invoke(style, model.settings.soundVolume)
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Volume", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("${settings.soundVolume}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = settings.soundVolume.toFloat(),
                    onValueChange = { volume -> model.updateSettings { it.copy(soundVolume = volume.toInt()) } },
                    valueRange = 0f..100f
                )
            }
        }

        SettingsCard(title = "NOTIFICATIONS", subtitle = "Get a system alert when you finish a timer or task.") {
            SwitchSetting(
                title = "Completion notifications",
                subtitle = "Allow Focus to show completion alerts.",
                checked = settings.notificationsEnabled,
                onCheckedChange = { enabled ->
                    model.updateSettings { it.copy(notificationsEnabled = enabled) }
                    if (enabled) model.onNotificationPermissionRequested?.invoke()
                }
            )
            if (settings.notificationsEnabled) {
                SettingDivider()
                SwitchSetting(
                    title = "Focus sessions",
                    subtitle = "Notify when the focus timer finishes.",
                    checked = settings.focusNotificationsEnabled,
                    onCheckedChange = { enabled -> model.updateSettings { it.copy(focusNotificationsEnabled = enabled) } }
                )
                SwitchSetting(
                    title = "Breaks",
                    subtitle = "Notify when a break timer finishes.",
                    checked = settings.breakNotificationsEnabled,
                    onCheckedChange = { enabled -> model.updateSettings { it.copy(breakNotificationsEnabled = enabled) } }
                )
                SwitchSetting(
                    title = "Completed tasks",
                    subtitle = "Notify when you check off a task.",
                    checked = settings.taskNotificationsEnabled,
                    onCheckedChange = { enabled -> model.updateSettings { it.copy(taskNotificationsEnabled = enabled) } }
                )
            }
        }

        SettingsCard(title = "UPDATES", subtitle = "Check GitHub for the latest Focus Native release.") {
            Button(
                onClick = {
                    coroutineScope.launch {
                        updateStatus = ReleaseUpdateStatus.Checking
                        updateStatus = withContext(Dispatchers.IO) {
                            ReleaseUpdateChecker.check(BuildConfig.VERSION_NAME)
                        }
                    }
                },
                enabled = updateStatus !is ReleaseUpdateStatus.Checking,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (updateStatus is ReleaseUpdateStatus.Checking) "Checking..." else "Check for updates")
            }
            when (val status = updateStatus) {
                ReleaseUpdateStatus.Idle, ReleaseUpdateStatus.Checking -> Unit
                is ReleaseUpdateStatus.Available -> {
                    Text(
                        "Version ${status.version} is available.",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = {
                            try {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/mustafa-shahriar/focus-native/releases/latest")
                                    )
                                )
                            } catch (_: ActivityNotFoundException) {
                                updateStatus = ReleaseUpdateStatus.Failed("No browser is available to open the release page.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open GitHub release")
                    }
                }
                is ReleaseUpdateStatus.Current -> Text(
                    "You're up to date (${status.version}).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
                is ReleaseUpdateStatus.Failed -> Text(
                    status.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        SettingsCard(title = "APPEARANCE", subtitle = "Follow your device or choose a theme.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { model.updateSettings { it.copy(themeMode = mode) } },
                        label = { Text(label) }
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Focus Native", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "A calm Pomodoro timer and task list, made for Android.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(17.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun DurationSetting(
    title: String,
    subtitle: String,
    value: Int,
    range: IntRange,
    unit: String,
    onChange: (Int) -> Unit
) {
    var input by rememberSaveable(title) { mutableStateOf(value.toString()) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(value, focused) {
        if (!focused) input = value.toString()
    }

    fun commitInput() {
        val parsed = input.toIntOrNull()
        if (parsed == null) {
            input = value.toString()
        } else {
            val committed = parsed.coerceIn(range)
            input = committed.toString()
            onChange(committed)
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onChange((value - 1).coerceAtLeast(range.first)) }, enabled = value > range.first) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OutlinedTextField(
                value = input,
                onValueChange = { candidate ->
                    if (candidate.length <= 3 && candidate.all(Char::isDigit)) {
                        input = candidate
                        candidate.toIntOrNull()?.let { onChange(it.coerceIn(range)) }
                    }
                },
                modifier = Modifier
                    .width(78.dp)
                    .onFocusChanged { focusState ->
                        val wasFocused = focused
                        focused = focusState.isFocused
                        if (wasFocused && !focused) commitInput()
                    },
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    commitInput()
                    focusManager.clearFocus()
                })
            )
            Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onChange((value + 1).coerceAtMost(range.last)) }, enabled = value < range.last) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
}

private fun formatMinutes(minutes: Int): String {
    val hours = minutes / 60
    val remaining = minutes % 60
    return if (hours == 0) "${remaining}m" else "${hours}h ${remaining}m"
}

private fun Color.luminance(): Float {
    val r = red
    val g = green
    val b = blue
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

