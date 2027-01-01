package dev.lifestyleagent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.lifestyleagent.core.TimeRange
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FullDate = DateTimeFormatter.ofPattern("EEEE, d בMMMM", Locale.forLanguageTag("he"))

/** Arrows to the day before and after; a tap on the date returns to today. */
@Composable
internal fun DaySwitcher(day: LocalDate, isToday: Boolean, onDay: (LocalDate) -> Unit, onToday: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onDay(day.minusDays(1)) }) { Icon(painterResource(R.drawable.ic_back), "יום קודם") }
            Text(
                day.format(FullDate) + if (isToday) "" else " · חזרה להיום",
                Modifier.weight(1f).clickable(enabled = !isToday, onClick = onToday).padding(vertical = 10.dp),
                style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
            )
            IconButton({ onDay(day.plusDays(1)) }, enabled = !isToday) { Icon(painterResource(R.drawable.ic_forward), "יום הבא") }
        }
    }

/** One line: how long, and from when to when if the watch reported the night. */
@Composable
internal fun SleepLine(minutes: Int, night: TimeRange?) =
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_moon), null, Modifier.size(16.dp), MaterialTheme.colorScheme.primary)
            val style = MaterialTheme.typography.bodyMedium
            Text("שינה בפועל", Modifier.weight(1f), style = style)
            if (night != null) Text("${clock(night.start)} עד ${clock(night.end)}", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("%d:%02d שעות".format(Locale.US, minutes / 60, minutes % 60), style = style, fontWeight = FontWeight.Bold)
        }
    }
