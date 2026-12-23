package com.konradmalinowski.gymtracker.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.konradmalinowski.gymtracker.data.settings.Settings
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.ui.components.Hint
import com.konradmalinowski.gymtracker.ui.components.Page
import com.konradmalinowski.gymtracker.ui.theme.GymTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier

/** Health Connect opens this from its permission screen when someone asks what the data is used for. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GymTheme(Settings()) {
                Page(tr("Health data", "Dane zdrowotne"), ::finish) { padding ->
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(padding)) {
                        Hint(tr("GymTracker writes the start, end and name of each finished workout, and reads your body weight for the weight chart. Each of the two can be switched off on its own.", "GymTracker zapisuje początek, koniec i nazwę każdego ukończonego treningu oraz odczytuje masę ciała do wykresu. Każdą z tych rzeczy można wyłączyć osobno."))
                        Hint(tr("The data stays on this phone. The app goes online only to look for its own updates and sends this data nowhere. It is part of a backup only when you save one yourself.", "Dane zostają na tym telefonie. Aplikacja łączy się z internetem tylko po własne aktualizacje i nigdzie tych danych nie wysyła. Trafiają do kopii zapasowej tylko wtedy, gdy ją zapisujesz lub włączysz automatyczną."))
                    }
                }
            }
        }
    }
}
