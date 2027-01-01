package dev.lifestyleagent

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        setContent {
            Screen {
                Title("למה צריך את הנתונים")
                Body("האפליקציה קוראת צעדים, אימונים וקלוריות של אימונים כדי להעריך כמה שרפת היום.")
                Body("נתוני השינה הם רשות, ומוצגים לצד היום.")
                Body("אם תחבר את openScale, המשקל והרכב הגוף ייקראו ממנה. האפליקציה לא משנה בה דבר.")
                Body("היקפים נקראים רק מקובץ שתבחר או תשתף.")
                Body("נתוני הבריאות, המשקל והארוחות נשמרים בטלפון, והאפליקציה לא כותבת ל-Health Connect.")
                Body("אם הזנת מפתח של Groq, משפט על ארוחה או צילום תווית נשלחים ל-Groq רק כשתלחץ, יחד עם שמות המוצרים ששמרת.")
                Body("ערכי מזון כלליים: מאגר התזונה הלאומי, משרד הבריאות.")
            }
        }
    }
}
