package com.safekid

import android.content.Context
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

object NetworkUtils {
    private const val TAG = "SafeKidNetwork"
    private val client = OkHttpClient()
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    var serverUrl: String = ""
        private set
    var childId: String = ""
        private set

    fun init(context: Context) {
        try {
            val inputStream = context.resources.openRawResource(R.raw.config)
            val jsonString = inputStream.bufferedReader().use { it.readText() }
            val jsonObject = JSONObject(jsonString)
            serverUrl = jsonObject.optString("serverUrl", "http://10.0.2.2:3000")
            childId = jsonObject.optString("childId", "ChildDevice")
            Log.d(TAG, "Config loaded: serverUrl=$serverUrl, childId=$childId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load config", e)
            serverUrl = "http://10.0.2.2:3000"
            childId = "ChildDevice"
        }
    }

    fun postData(payload: JSONObject, callback: ((Boolean) -> Unit)? = null) {
        if (serverUrl.isEmpty()) {
            callback?.invoke(false)
            return
        }

        val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("$serverUrl/data")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                Log.e(TAG, "Failed to send data to $serverUrl/data", e)
                callback?.invoke(false)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (response.isSuccessful) {
                        Log.d(TAG, "Successfully sent data: ${payload.optString("event")}")
                        callback?.invoke(true)
                    } else {
                        Log.e(TAG, "Error response sending data: ${response.code}")
                        callback?.invoke(false)
                    }
                }
            }
        })
    }

    fun pollCommands(callback: (String?) -> Unit) {
        if (serverUrl.isEmpty()) {
            callback(null)
            return
        }

        val request = Request.Builder()
            .url("$serverUrl/commands?childId=$childId")
            .get()
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                Log.e(TAG, "Failed to poll commands", e)
                callback(null)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (response.isSuccessful) {
                        val body = response.body?.string()
                        callback(body)
                    } else {
                        Log.e(TAG, "Error response polling commands: ${response.code}")
                        callback(null)
                    }
                }
            }
        })
    }

    fun ackCommand(commandId: String, callback: ((Boolean) -> Unit)? = null) {
        if (serverUrl.isEmpty()) {
            callback?.invoke(false)
            return
        }

        val payload = JSONObject().apply {
            put("childId", childId)
            put("commandId", commandId)
        }

        val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("$serverUrl/commands/ack")
            .post(requestBody)
            .build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                Log.e(TAG, "Failed to ack command $commandId", e)
                callback?.invoke(false)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.use {
                    if (response.isSuccessful) {
                        Log.d(TAG, "Successfully acked command $commandId")
                        callback?.invoke(true)
                    } else {
                        Log.e(TAG, "Error response acking command: ${response.code}")
                        callback?.invoke(false)
                    }
                }
            }
        })
    }
}
