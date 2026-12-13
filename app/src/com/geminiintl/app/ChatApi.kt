package com.geminiintl.app

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

object ChatApi {

    class Result(val ok: Boolean, val text: String, val model: String, val error: String)

    /** 只向用户选中的那一个 Gemini 模型发请求，失败不偷换成别的厂商 */
    fun chat(model: String, history: List<Msg>): Result = post(model, history)

    private fun post(model: String, history: List<Msg>): Result {
        var conn: HttpURLConnection? = null
        try {
            val msgs = JSONArray()
            val sys = JSONObject()
            sys.put("role", "system")
            sys.put("content", Config.SYSTEM_PROMPT)
            msgs.put(sys)
            for (h in history) {
                val o = JSONObject()
                o.put("role", h.role)
                o.put("content", h.text)
                msgs.put(o)
            }
            val body = JSONObject()
            body.put("model", model)
            body.put("stream", false)
            body.put("messages", msgs)

            conn = URL(Config.CHAT_ENDPOINT).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 20000
            conn.readTimeout = 150000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "GeminiIntl-Android/1.0")
            conn.setRequestProperty("Authorization", "Bearer " + Config.TOKEN)

            val w = OutputStreamWriter(conn.outputStream, "UTF-8")
            w.write(body.toString())
            w.flush()
            w.close()

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val sb = StringBuilder()
            if (stream != null) {
                val br = BufferedReader(InputStreamReader(stream, "UTF-8"))
                var line = br.readLine()
                while (line != null) {
                    sb.append(line).append('\n')
                    line = br.readLine()
                }
                br.close()
            }
            val raw = sb.toString()

            if (code in 200..299) {
                val obj = JSONObject(raw)
                val choices = obj.optJSONArray("choices")
                if (choices != null && choices.length() > 0) {
                    val message = choices.getJSONObject(0).optJSONObject("message")
                    if (message != null) {
                        val content = message.optString("content", "")
                        if (content.trim().isNotEmpty()) {
                            return Result(true, content.trim(), model, "")
                        }
                    }
                }
                return Result(false, "", model, "EMPTY")
            }
            if (code == 404) return Result(false, "", model, "MODEL_NOT_FOUND")
            if (code == 401 || code == 403) return Result(false, "", model, "KEY_INVALID")
            if (code == 402 || code == 429) return Result(false, "", model, "QUOTA")
            return Result(false, "", model, "HTTP" + code)
        } catch (e: SocketTimeoutException) {
            return Result(false, "", model, "TIMEOUT")
        } catch (e: Exception) {
            return Result(false, "", model, "NETWORK")
        } finally {
            if (conn != null) conn.disconnect()
        }
    }

    /** 拉取该 Key 实际可用的 Gemini 模型列表 */
    fun listModels(): List<String> {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(Config.MODELS_ENDPOINT).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Authorization", "Bearer " + Config.TOKEN)
            val code = conn.responseCode
            if (code !in 200..299) return emptyList()
            val br = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val sb = StringBuilder()
            var line = br.readLine()
            while (line != null) {
                sb.append(line)
                line = br.readLine()
            }
            br.close()
            val arr = JSONObject(sb.toString()).optJSONArray("data") ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val id = arr.getJSONObject(i).optString("id", "")
                if (id.isNotEmpty() && id.lowercase().contains("gemini") && !out.contains(id)) {
                    out.add(id)
                }
            }
            return out
        } catch (e: Exception) {
            return emptyList()
        } finally {
            if (conn != null) conn.disconnect()
        }
    }
}
