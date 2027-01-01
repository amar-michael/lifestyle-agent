package dev.lifestyleagent

import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat

private const val MAX_FILES = 10

/** Target of "share" in the measuring app. */
class ImportActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        val files = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }.take(MAX_FILES)
        val db = MealDb(applicationContext)
        setContent {
            var message by rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                if (message == null) {
                    message = files.map { importGirths(this@ImportActivity, it, db) }.joinToString("\n").ifEmpty { "לא התקבל קובץ." }
                }
            }
            Screen {
                Title("ייבוא היקפים")
                Body(message ?: "קורא את הקובץ...")
                if (message != null) {
                    Button(onClick = {
                        startActivity(Intent(this@ImportActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    }) { Text("למסך היום שלי") }
                }
            }
        }
    }
}
