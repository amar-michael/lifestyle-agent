package dev.lifestyleagent

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation

@Composable
internal fun ModelSettings(key: ModelKey, connected: Boolean, onChanged: () -> Unit) {
    var text by remember { mutableStateOf("") } // not saveable, so the key is never written to saved screen state
    Text("הגדרות המודל", style = MaterialTheme.typography.titleLarge)
    if (connected) {
        Body("מפתח של Groq שמור בטלפון, מוצפן.")
        TextButton(onClick = { key.delete(); onChanged() }) { Text("מחיקת המפתח") }
    } else {
        Body("כדי לכתוב חופשי ולצלם תוויות, צריך מפתח חינמי של Groq. המשפט או התמונה נשלחים אליהם רק כשלוחצים, עם שמות המוצרים השמורים. נתוני הבריאות לא נשלחים.")
        OutlinedTextField(
            text, { text = it }, Modifier.fillMaxWidth(), label = { Text("מפתח Groq") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        val clean = text.trim()
        val valid = clean.length in 20..200 && clean.all { it in '!'..'~' }
        Button(enabled = valid, onClick = { key.save(clean); text = ""; onChanged() }) { Text("שמירת המפתח") }
    }
}
