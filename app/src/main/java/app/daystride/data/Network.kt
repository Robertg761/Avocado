package app.daystride.data

import app.daystride.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

const val REPO = "Robertg761/Daystride"
const val REPOSITORY = "https://github.com/$REPO"

fun connection(url: String) = (URL(url).openConnection() as HttpsURLConnection).apply {
    connectTimeout = 12_000
    readTimeout = 20_000
    setRequestProperty("User-Agent", "Daystride/${BuildConfig.VERSION_NAME} (Android; $REPOSITORY)")
}

class HttpFailure(val status: Int) : IOException("HTTP $status")

fun getJson(url: String, limit: Int = 2_000_000): String {
    val request = connection(url)
    try {
        request.setRequestProperty("Accept", "application/json")
        if (request.responseCode != 200) throw HttpFailure(request.responseCode)
        return request.inputStream.use { stream ->
            val data = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val length = stream.read(buffer)
                if (length == -1) break
                if (data.size() + length > limit) throw IOException("Response too large")
                data.write(buffer, 0, length)
            }
            data.toString("UTF-8")
        }
    } finally {
        request.disconnect()
    }
}
