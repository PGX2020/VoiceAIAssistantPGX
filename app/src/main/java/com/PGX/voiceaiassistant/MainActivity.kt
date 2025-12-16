package com.PGX.voiceaiassistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.*
import java.util.concurrent.TimeUnit


// 消息数据类
data class Message(val sender: String, val content: String, val time: Long)

// 主Activity（核心逻辑）
class MainActivity : AppCompatActivity() {
    // ************************** 必改项 **************************
    // 替换成你的智谱AI API Key（从https://open.bigmodel.cn/获取）
    private val API_KEY = "36ef04d9ae9e4e95b33686297aff6c71.zgu2hLksdP0Bdxdq"
    // ***********************************************************

    // 权限请求码
    private val REQUEST_RECORD_AUDIO_PERMISSION = 100
    private val REQUEST_SPEECH_RECOGNITION = 101
    // 新增：定位权限请求码
    private val REQUEST_LOCATION_PERMISSION = 102

    // 控件声明
    private lateinit var rvMessage: RecyclerView
    private lateinit var messageAdapter: MessageAdapter
    private val messageList = mutableListOf<Message>()
    private lateinit var etInput: EditText

    // 网络请求/UI处理
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 初始化控件
        initView()

        // 申请麦克风权限
        requestRecordAudioPermission()
        // 新增：申请定位权限
        requestLocationPermission()

        // 设置点击事件
        setClickListener()
    }

    // 初始化控件
    private fun initView() {
        rvMessage = findViewById(R.id.rv_message)
        etInput = findViewById(R.id.et_input)

        // 初始化RecyclerView
        messageAdapter = MessageAdapter(messageList)
        rvMessage.layoutManager = LinearLayoutManager(this)
        rvMessage.adapter = messageAdapter
    }

    // 设置点击事件
    private fun setClickListener() {
        val btnSend: Button = findViewById(R.id.btn_send)
        val btnVoice: ImageButton = findViewById(R.id.btn_voice)

        // 发送按钮
        btnSend.setOnClickListener {
            val content = etInput.text.toString().trim()
            if (content.isNotEmpty()) {
                sendUserMessage(content)
                etInput.setText("")
                sendMessageToAI(content)
            } else {
                Toast.makeText(this, "请输入内容", Toast.LENGTH_SHORT).show()
            }
        }

        // 语音按钮
        btnVoice.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
            ) {
                startSpeechRecognition()
            } else {
                requestRecordAudioPermission()
            }
        }
    }

    // 申请麦克风权限
    private fun requestRecordAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_RECORD_AUDIO_PERMISSION
            )
        }
    }

    // 新增：申请定位权限
    private fun requestLocationPermission() {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
            && ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                REQUEST_LOCATION_PERMISSION
            )
            return
        }
    }

    // 处理权限申请结果
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_RECORD_AUDIO_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "需要麦克风权限才能使用语音功能", Toast.LENGTH_SHORT).show()
            }
        }
        // 新增：处理定位权限申请结果
        else if (requestCode == REQUEST_LOCATION_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "需要定位权限才能获取位置信息", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 启动语音识别
    private fun startSpeechRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.CHINESE)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话...")
        }
        try {
            startActivityForResult(intent, REQUEST_SPEECH_RECOGNITION)
        } catch (e: Exception) {
            Toast.makeText(this, "你的设备不支持语音识别", Toast.LENGTH_SHORT).show()
        }
    }

    // 处理语音识别结果
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SPEECH_RECOGNITION && resultCode == RESULT_OK) {
            val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val content = results?.get(0) ?: ""
            if (content.isNotEmpty()) {
                etInput.setText(content)
                sendUserMessage(content)
                sendMessageToAI(content)
            }
        }
    }

    // 新增：获取当前位置（经纬度）
    private fun getCurrentLocation(): String {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var location: Location? = null

        // 检查定位权限
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            // 优先GPS定位，无则网络定位
            location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }

        // 返回位置信息
        return if (location != null) {
            "纬度：${String.format("%.6f", location.latitude)}，经度：${String.format("%.6f", location.longitude)}"
        } else {
            "未获取到位置（请开启GPS/位置服务并授予定位权限）"
        }
    }

    // 添加用户消息到列表
    private fun sendUserMessage(content: String) {
        val message = Message("我", content, System.currentTimeMillis())
        messageList.add(message)
        messageAdapter.notifyItemInserted(messageList.size - 1)
        rvMessage.scrollToPosition(messageList.size - 1)
    }

    // 调用智谱AI接口获取回复（新增位置传参）
    private fun sendMessageToAI(content: String) {
        // 新增：获取位置并拼接到消息中
        val locationInfo = getCurrentLocation()
        val contentWithLocation = """
            $content
            
            【我的位置】：$locationInfo
        """.trimIndent()

        // 显示加载提示
        mainHandler.post {
            val loadingMsg = Message("AI", "正在思考中...", System.currentTimeMillis())
            messageList.add(loadingMsg)
            messageAdapter.notifyItemInserted(messageList.size - 1)
            rvMessage.scrollToPosition(messageList.size - 1)
        }

        // 子线程执行网络请求
        Thread {
            try {
                // 构建智谱AI API请求参数（使用带位置的消息）
                val requestData = mapOf(
                    "model" to "chatglm_lite",
                    "messages" to listOf(mapOf("role" to "user", "content" to contentWithLocation)),
                    "temperature" to 0.7,
                    "max_tokens" to 1000
                )

                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = gson.toJson(requestData).toRequestBody(mediaType)

                val request = Request.Builder()
                    .url("https://open.bigmodel.cn/api/paas/v4/chat/completions")
                    .addHeader("Authorization", "Bearer $API_KEY")
                    .post(requestBody)
                    .build()

                // 执行请求
                val response = okHttpClient.newCall(request).execute()
                val responseBody = response.body?.string()

                // 回到主线程更新UI
                mainHandler.post {
                    // 移除加载提示
                    if (messageList.isNotEmpty() && messageList.last().content == "正在思考中...") {
                        val lastIndex = messageList.size - 1
                        messageList.removeAt(lastIndex)
                        messageAdapter.notifyItemRemoved(lastIndex)
                    }

                    // 处理响应结果
                    if (response.isSuccessful && responseBody != null) {
                        // 解析AI回复（兼容JSON解析）
                        try {
                            val jsonObject = JSONObject(responseBody)
                            val choices = jsonObject.getJSONArray("choices")
                            if (choices.length() > 0) {
                                val aiContent = choices.getJSONObject(0).getJSONObject("message").getString("content")
                                val aiMessage = Message("AI", aiContent, System.currentTimeMillis())
                                messageList.add(aiMessage)
                                messageAdapter.notifyItemInserted(messageList.size - 1)
                                rvMessage.scrollToPosition(messageList.size - 1)
                            }
                        } catch (e: Exception) {
                            // 备用解析方式（兼容原有Gson解析）
                            val responseJson = gson.fromJson(responseBody, Map::class.java)
                            val choices = responseJson["choices"] as List<Map<String, Any>>
                            val aiContent = choices[0]["message"] as Map<String, String>
                            val aiReply = aiContent["content"] ?: "未获取到回复"

                            val aiMessage = Message("AI", aiReply, System.currentTimeMillis())
                            messageList.add(aiMessage)
                            messageAdapter.notifyItemInserted(messageList.size - 1)
                            rvMessage.scrollToPosition(messageList.size - 1)
                        }
                    } else {
                        Toast.makeText(
                            this,
                            "AI回复失败: ${response.message ?: "未知错误"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                // 异常处理
                mainHandler.post {
                    if (messageList.isNotEmpty() && messageList.last().content == "正在思考中...") {
                        val lastIndex = messageList.size - 1
                        messageList.removeAt(lastIndex)
                        messageAdapter.notifyItemRemoved(lastIndex)
                    }
                    Toast.makeText(this, "请求失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    // 防止内存泄漏
    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
    }

    // ************************** 内部类：MessageAdapter **************************
    inner class MessageAdapter(private val messageList: List<Message>) :
        RecyclerView.Adapter<MessageAdapter.MessageViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
            val view = View.inflate(parent.context, R.layout.item_message, null)
            return MessageViewHolder(view)
        }

        override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
            val message = messageList[position]
            if (message.sender == "我") {
                holder.tvSenderUser.text = message.sender
                holder.tvContentUser.text = message.content
                holder.tvTimeUser.text = android.text.format.DateFormat.format("HH:mm", message.time)
                holder.layoutUser.visibility = View.VISIBLE
                holder.layoutAi.visibility = View.GONE
            } else {
                holder.tvSenderAi.text = message.sender
                holder.tvContentAi.text = message.content
                holder.tvTimeAi.text = android.text.format.DateFormat.format("HH:mm", message.time)
                holder.layoutUser.visibility = View.GONE
                holder.layoutAi.visibility = View.VISIBLE
            }
        }

        override fun getItemCount(): Int = messageList.size

        inner class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            // 用户消息控件
            val layoutUser: View = itemView.findViewById(R.id.layout_user_message)
            val tvSenderUser: TextView = itemView.findViewById(R.id.tv_sender_user)
            val tvContentUser: TextView = itemView.findViewById(R.id.tv_content_user)
            val tvTimeUser: TextView = itemView.findViewById(R.id.tv_time_user)

            // AI消息控件
            val layoutAi: View = itemView.findViewById(R.id.layout_ai_message)
            val tvSenderAi: TextView = itemView.findViewById(R.id.tv_sender_ai)
            val tvContentAi: TextView = itemView.findViewById(R.id.tv_content_ai)
            val tvTimeAi: TextView = itemView.findViewById(R.id.tv_time_ai)
        }
    }
}