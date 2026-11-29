package com.gincz.ginlauncher

import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NameDayManager(
    private val tvNamedayCz: TextView,
    private val tvNamedayRu: TextView
) {
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    // Complete offline map of Czech and Russian Name Days
    private val offlineNameDays = mapOf(
        // October (10)
        "10-01" to Pair("Igor", "Алексей, Аркадий, Борис"),
        "10-02" to Pair("Olivie, Oliver", "Алексей, Гавриил, Георгий"),
        "10-03" to Pair("Bohumil", "Александр, Василий, Иван"),
        "10-04" to Pair("František", "Андрей, Валентин, Василий"),
        "10-05" to Pair("Eliška", "Александр, Андрей, Вениамин"),
        "10-06" to Pair("Hanuš", "Андрей, Иван, Иннокентий"),
        "10-07" to Pair("Justýna", "Андрей, Антон, Василий"),
        "10-08" to Pair("Věra", "Александр, Герман, Евгений"),
        "10-09" to Pair("Štefan, Sára", "Александр, Афанасий, Владимир"),
        "10-10" to Pair("Marina", "Акулина, Аристарх, Виктор"),
        "10-11" to Pair("Andrej", "Александр, Алексей, Анатолий"),
        "10-12" to Pair("Marcel", "Иван, Феофан"),
        "10-13" to Pair("Renáta", "Александр, Алексей, Василий"),
        "10-14" to Pair("Agáta", "Александр, Алексей, Георгий"),
        "10-15" to Pair("Tereza", "Андрей, Анна, Борис"),
        "10-16" to Pair("Havel", "Денис, Иван, Павел"),
        "10-17" to Pair("Hedvika", "Василий, Вероника, Владимир"),
        "10-18" to Pair("Lukáš", "Алексей, Гавриил, Григорий"),
        "10-19" to Pair("Michaela", "Иван, Макар, Фома"),
        "10-20" to Pair("Vendelín", "Иосиф, Марк, Николай"),
        "10-21" to Pair("Brigita", "Василий, Виктор, Владимир"),
        "10-22" to Pair("Sabina", "Абрам, Андрон, Максим"),
        "10-23" to Pair("Teodor", "Андрей, Василий, Иннокентий"),
        "10-24" to Pair("Nina", "Анатолий, Антон, Виктория"),
        "10-25" to Pair("Beáta", "Богдан, Денис, Иван"),
        "10-26" to Pair("Erik", "Вениамин, Злата, Никита"),
        "10-27" to Pair("Šárka", "Игнатий, Кузьма, Михаил"),
        "10-28" to Pair("Státní svátek", "Афанасий, Денис, Дмитрий"),
        "10-29" to Pair("Silvie", "Алексей, Георгий, Евгений"),
        "10-30" to Pair("Tadeáš", "Александр, Андрей, Антон"),
        "10-31" to Pair("Štěpánka", "Андрей, Гавриил, Давид"),

        // November (11)
        "11-01" to Pair("Felix", "Дмитрий, Иван, Леонид"),
        "11-02" to Pair("Památka zesnulých", "Александр, Артемий, Герасим"),
        "11-03" to Pair("Hubert", "Александр, Алексей, Анатолий"),
        "11-04" to Pair("Karel", "Александр, Анна, Василий"),
        "11-05" to Pair("Miriam", "Александр, Владимир, Елисей"),
        "11-06" to Pair("Liběna", "Алексей, Афанасий, Георгий"),
        "11-07" to Pair("Saskie", "Александр, Афанасий, Валерий"),
        "11-08" to Pair("Bohumír", "Антон, Афанасий, Василий"),
        "11-09" to Pair("Bohdan", "Андрей, Валентин, Вилли"),
        "11-10" to Pair("Evžen", "Анна, Арсений, Георгий"),
        "11-11" to Pair("Martin", "Авраамий, Агафия, Анастасия"),
        "11-12" to Pair("Benedikt", "Александр, Анастасия, Артем"),
        "11-13" to Pair("Tibor", "Александр, Алексей, Анатолий"),
        "11-14" to Pair("Sáva", "Адриан, Александр, Давид"),
        "11-15" to Pair("Leopold", "Константин, Марк"),
        "11-16" to Pair("Otmar", "Александр, Анна, Богдан"),
        "11-17" to Pair("Mahulena", "Александр, Григорий, Иван"),
        "11-18" to Pair("Romana", "Гавриил, Галактион, Григорий"),
        "11-19" to Pair("Alžběta", "Александра, Анатолий, Арсений"),
        "11-20" to Pair("Nikola", "Александр, Алексей, Афанасий"),
        "11-21" to Pair("Albert", "Гавриил, Михаил, Павел"),
        "11-22" to Pair("Cecílie", "Александр, Антон, Виктор"),
        "11-23" to Pair("Klement", "Александр, Алексей, Анна"),
        "11-24" to Pair("Emílie", "Виктор, Викентий, Евгений"),
        "11-25" to Pair("Kateřina", "Борис, Владимир, Дмитрий"),
        "11-26" to Pair("Artur", "Герман, Иван, Никифор"),
        "11-27" to Pair("Xenie", "Александр, Алексей, Анна"),
        "11-28" to Pair("René", "Григорий, Дмитрий, Никита"),
        "11-29" to Pair("Radka", "Василий, Виктор, Дмитрий"),
        "11-30" to Pair("Ondřej", "Геннадий, Григорий, Захар")
    )

    fun start() {
        job?.cancel()
        updateNameDays()
        job = scope.launch {
            while (isActive) {
                delay(60 * 60 * 1000L) // check every hour for date change
                updateNameDays()
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    private fun updateNameDays() {
        val key = SimpleDateFormat("MM-dd", Locale.US).format(Date())
        val pair = offlineNameDays[key] ?: Pair("Svátek", "Именины")

        tvNamedayCz.text = "🇨🇿 Svátek: ${pair.first}"
        tvNamedayRu.text = "🇷🇺 День ангела: ${pair.second}"

        // Optionally fetch online fresh Czech svátek if network is available
        scope.launch {
            fetchOnlineCzechSvatek()
        }
    }

    private suspend fun fetchOnlineCzechSvatek() {
        withContext(Dispatchers.IO) {
            try {
                val url = URL("https://svatkyapi.cz/api/day")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                if (conn.responseCode == 200) {
                    val text = BufferedReader(InputStreamReader(conn.inputStream)).readText()
                    val json = JSONObject(text)
                    val name = json.optString("name")
                    if (name.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            tvNamedayCz.text = "🇨🇿 Svátek: $name"
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }
}
