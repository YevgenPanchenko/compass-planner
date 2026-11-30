@file:OptIn(ExperimentalMaterial3Api::class)

package ua.compass.planner.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.compass.planner.R
import ua.compass.planner.data.Task
import ua.compass.planner.ui.AppViewModel
import ua.compass.planner.ui.components.DrawerButton
import ua.compass.planner.ui.components.EmptyState
import ua.compass.planner.ui.components.TaskCard
import ua.compass.planner.ui.components.rememberSubtaskActions
import ua.compass.planner.ui.components.taskColor
import ua.compass.planner.ui.components.taskMeta
import ua.compass.planner.util.Dates
import ua.compass.planner.util.currentLocale
import java.time.LocalDate

private enum class TaskFilter(val label: Int) {
    ACTIVE(R.string.tasks_active), DONE(R.string.tasks_done), ALL(R.string.tasks_all)
}

private enum class TaskGroup(val label: Int) {
    OVERDUE(R.string.tasks_overdue),
    TODAY(R.string.today),
    TOMORROW(R.string.tomorrow),
    LATER(R.string.tasks_later),
    EARLIER(R.string.tasks_earlier),
    NO_DATE(R.string.inbox),
}

private fun groupOf(task: Task, today: Long): TaskGroup {
    val date = task.date ?: return TaskGroup.NO_DATE
    return when {
        date == today -> TaskGroup.TODAY
        date == today + 1 -> TaskGroup.TOMORROW
        date > today -> TaskGroup.LATER
        task.done -> TaskGroup.EARLIER
        else -> TaskGroup.OVERDUE
    }
}

/** Every task in one place, grouped by when it is due. */
@Composable
fun TasksScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val locale = currentLocale()
    var filter by rememberSaveable { mutableStateOf(TaskFilter.ACTIVE) }
    val today = Dates.todayEpoch()
    val roles = remember(data.roles) { data.roles.associateBy { it.id } }
    val goals = remember(data.goals) { data.goals.associateBy { it.id } }
    val groups = remember(data.tasks, filter, today) {
        data.tasks
            .filter {
                when (filter) {
                    TaskFilter.ACTIVE -> !it.done
                    TaskFilter.DONE -> it.done
                    TaskFilter.ALL -> true
                }
            }
            .groupBy { groupOf(it, today) }
            .mapValues { (group, tasks) ->
                when (group) {
                    // Recent first for days that have passed.
                    TaskGroup.EARLIER -> tasks.sortedWith(compareByDescending<Task> { it.date }.thenBy { it.order })
                    else -> tasks.sortedWith(compareBy({ it.done }, { it.date }, { it.order }, { it.id }))
                }
            }
            .toSortedMap()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tasks_title)) },
                navigationIcon = { DrawerButton() },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { vm.newTask(null) }) {
                Icon(Icons.Rounded.Add, stringResource(R.string.add_task))
            }
        },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
        ) {
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                TaskFilter.entries.forEachIndexed { i, f ->
                    SegmentedButton(
                        selected = filter == f,
                        onClick = { filter = f },
                        shape = SegmentedButtonDefaults.itemShape(i, TaskFilter.entries.size),
                    ) { Text(stringResource(f.label), maxLines = 1) }
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (groups.isEmpty()) {
                    item { EmptyState(Icons.Rounded.Checklist, stringResource(R.string.tasks_empty)) }
                }
                groups.forEach { (group, tasks) ->
                    item(key = "h_${group.name}") {
                        Text(
                            "${stringResource(group.label)} · ${tasks.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (group == TaskGroup.OVERDUE) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                        )
                    }
                    items(tasks, key = { it.id }) { task ->
                        val date = task.date
                        val meta = listOfNotNull(
                            date?.takeIf { group == TaskGroup.LATER || group == TaskGroup.OVERDUE || group == TaskGroup.EARLIER }
                                ?.let { Dates.format(LocalDate.ofEpochDay(it), "EE, d MMM", locale) },
                            taskMeta(task, roles, goals).ifEmpty { null },
                        ).joinToString(" • ")
                        TaskCard(
                            task = task,
                            color = taskColor(task, roles, goals),
                            meta = meta,
                            onToggle = { vm.toggleTask(task.id) },
                            onClick = { vm.editTask(task) },
                            showHandle = false,
                            subtaskActions = rememberSubtaskActions(task, vm),
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}
