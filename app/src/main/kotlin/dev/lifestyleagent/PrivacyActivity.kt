package dev.lifestyleagent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Screen {
                Title("למה צריך את הנתונים")
                Body("האפליקציה קוראת צעדים, אימונים וקלוריות של אימונים כדי להעריך כמה שרפת היום.")
                Body("נתוני השינה הם רשות, ומוצגים לצד היום.")
                Body("אם תחבר את openScale, המשקל והרכב הגוף ייקראו ממנה. האפליקציה לא משנה בה דבר.")
                Body("היקפים נקראים רק מקובץ שתבחר או תשתף.")
                Body("הנתונים נשארים בטלפון. לגרסה הזו אין גישה לאינטרנט, והיא לא כותבת ל-Health Connect.")
            }
        }
    }
}
