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
import kotlin.math.roundToInt

class WeatherManager(
    private val tvWeather: TextView
) {
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    fun start() {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                fetchWeather()
                delay(30 * 60 * 1000L) // update every 30 minutes
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    private suspend fun fetchWeather() {
        withContext(Dispatchers.IO) {
            try {
                // Open-Meteo Prague coordinates: lat 50.08, lon 14.44
                val url = URL("https://api.open-meteo.com/v1/forecast?latitude=50.08&longitude=14.44&current_weather=true")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                conn.requestMethod = "GET"

                if (conn.responseCode == 200) {
                    val reader = BufferedReader(InputStreamReader(conn.inputStream))
                    val response = reader.readText()
                    reader.close()

                    val json = JSONObject(response)
                    val currentWeather = json.getJSONObject("current_weather")
                    val temp = currentWeather.getDouble("temperature").roundToInt()
                    val code = currentWeather.getInt("weathercode")

                    val icon = getWeatherIcon(code)
                    val tempSign = if (temp > 0) "+$temp" else "$temp"
                    val weatherText = "$icon  Prague  $tempSign°C"

                    withContext(Dispatchers.Main) {
                        tvWeather.text = weatherText
                    }
                }
            } catch (_: Exception) {
                // Fallback default on network error
                withContext(Dispatchers.Main) {
                    if (tvWeather.text.isNullOrEmpty()) {
                        tvWeather.text = "⛅  Prague  +12°C"
                    }
                }
            }
        }
    }

    private fun getWeatherIcon(code: Int): String {
        return when (code) {
            0 -> "☀️"
            1, 2 -> "🌤️"
            3 -> "☁️"
            45, 48 -> "🌫️"
            51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧️"
            71, 73, 75, 85, 86 -> "❄️"
            95, 96, 99 -> "🌩️"
            else -> "⛅"
        }
    }
}
