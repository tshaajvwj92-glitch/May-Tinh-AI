package com.maytinhai.app

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.DecimalFormat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { CalculatorScreen() } }
    }
}

@Composable
fun CalculatorScreen() {
    val context = LocalContext.current
    var numbersText by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("0") }
    var message by remember { mutableStateOf("Chọn ảnh hoặc chụp trang giấy để nhận diện số.") }
    var busy by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf("") }

    fun processBitmap(bitmap: Bitmap) {
        busy = true
        message = "Đang nhận diện văn bản..."
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                val found = Regex("(?<![A-Za-z0-9])[-+]?\\d+(?:[.,]\\d+)?")
                    .findAll(result.text)
                    .map { it.value.replace(',', '.') }
                    .toList()
                numbersText = found.joinToString("\n")
                message = if (found.isEmpty()) "Chưa tìm thấy số. Bạn có thể nhập hoặc sửa danh sách."
                    else "Đã tìm thấy ${found.size} mục. Hãy kiểm tra trước khi tính tổng."
                busy = false
                recognizer.close()
            }
            .addOnFailureListener { e ->
                message = "Lỗi nhận diện: ${e.localizedMessage ?: "không xác định"}"
                busy = false
                recognizer.close()
            }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                processBitmap(bitmap)
            } catch (e: Exception) {
                message = "Không mở được ảnh: ${e.localizedMessage}"
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) processBitmap(bitmap)
    }

    val values = remember(numbersText) {
        numbersText.lines().mapNotNull { it.trim().replace(',', '.').toDoubleOrNull() }
    }
    val total = values.sum()
    val totalText = DecimalFormat("#,##0.########").format(total)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("MÁY TÍNH AI", style = MaterialTheme.typography.headlineMedium)
        Text("Quét số trên giấy • Tính tổng • Máy tính thủ công")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { camera.launch(null) }, modifier = Modifier.weight(1f)) { Text("Chụp ảnh") }
            OutlinedButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("Chọn ảnh") }
        }
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(message, style = MaterialTheme.typography.bodySmall)
        Text("Danh sách số (mỗi dòng một số)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = numbersText,
            onValueChange = { numbersText = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp),
            placeholder = { Text("Ví dụ:\n120\n350\n45.5") },
            minLines = 5
        )
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("TỔNG CÁC SỐ", style = MaterialTheme.typography.titleMedium)
                Text(totalText, style = MaterialTheme.typography.headlineLarge)
                Text("Đọc được ${values.size} dòng số")
            }
        }
        OutlinedButton(onClick = { numbersText = "" }, modifier = Modifier.fillMaxWidth()) {
            Text("Xóa danh sách")
        }
        HorizontalDivider()
        Text("MÁY TÍNH THỦ CÔNG", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = manual,
            onValueChange = { manual = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Nhập phép tính") },
            placeholder = { Text("Ví dụ: 125+350*2") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                try {
                    manual = DecimalFormat("0.########").format(MathParser(manual).parse())
                    resultMessage = "Đã tính xong"
                } catch (_: Exception) {
                    resultMessage = "Phép tính chưa hợp lệ. Dùng +, -, *, / và dấu ngoặc."
                }
            }) { Text("Tính") }
            OutlinedButton(onClick = { manual = "0"; resultMessage = "" }) { Text("Xóa") }
        }
        if (resultMessage.isNotBlank()) Text(resultMessage, color = MaterialTheme.colorScheme.primary)
        Text(
            "Lưu ý: Bản này nhận diện chữ in bằng OCR. Số viết tay có thể không được đọc chính xác; hãy kiểm tra và sửa danh sách trước khi cộng.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private class MathParser(input: String) {
    private val s = input.replace(",", "").replace("×", "*").replace("÷", "/").replace(" ", "")
    private var p = 0
    fun parse(): Double {
        require(s.isNotBlank() && s.matches(Regex("[0-9.+*/()\\-]+")))
        val value = expression()
        require(p == s.length)
        return value
    }
    private fun expression(): Double {
        var v = term()
        while (p < s.length && (s[p] == '+' || s[p] == '-')) {
            val op = s[p++]; val r = term()
            v = if (op == '+') v + r else v - r
        }
        return v
    }
    private fun term(): Double {
        var v = factor()
        while (p < s.length && (s[p] == '*' || s[p] == '/')) {
            val op = s[p++]; val r = factor()
            if (op == '/') require(r != 0.0)
            v = if (op == '*') v * r else v / r
        }
        return v
    }
    private fun factor(): Double {
        if (p < s.length && (s[p] == '+' || s[p] == '-')) {
            val sign = s[p++]; val v = factor()
            return if (sign == '-') -v else v
        }
        if (p < s.length && s[p] == '(') {
            p++
            val v = expression()
            require(p < s.length && s[p] == ')')
            p++
            return v
        }
        val start = p
        while (p < s.length && (s[p].isDigit() || s[p] == '.')) p++
        require(p > start)
        return s.substring(start, p).toDouble()
    }
}
