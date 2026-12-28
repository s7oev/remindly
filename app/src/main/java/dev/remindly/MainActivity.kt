package dev.remindly

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    private val model by lazy { ViewModelProvider(this)[ReminderViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppTheme { Home(model) } }
    }

    override fun onResume() {
        super.onResume()
        model.restore()
    }
}
