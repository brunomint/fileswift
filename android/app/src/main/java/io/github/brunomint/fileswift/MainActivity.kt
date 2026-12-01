package io.github.brunomint.fileswift

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.concurrent.thread

/**
 * Tela do app: Ligar/Desligar, o endereço para os outros aparelhos (com QR code), os números
 * do servidor e a pasta dos arquivos. O estado vem de perguntar ao servidor (/api/stats, a
 * cada 2 s), então a tela fica certa mesmo se ele for desligado pela notificação.
 */
class MainActivity : Activity() {
    private val loop = Handler(Looper.getMainLooper())
    private var stats: Rede.Estatisticas? = null
    private var esperando = false
    private var ultimoEndereco: String? = null
    private var qrDoEndereco: String? = null
    private var pediuPasta = false
    private var pastaQuandoLigou: Boolean? = null

    private lateinit var status: TextView
    private lateinit var botao: Button
    private lateinit var blocoLigado: View
    private lateinit var endereco: TextView
    private lateinit var dica: TextView
    private lateinit var qr: ImageView
    private lateinit var avisoSenha: View
    private lateinit var conectados: TextView
    private lateinit var acessos: TextView
    private lateinit var tempo: TextView
    private lateinit var pastaInfo: TextView
    private lateinit var pastaBotao: Button

    private val noAr get() = stats != null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)
        botao = findViewById(R.id.botao)
        blocoLigado = findViewById(R.id.bloco_ligado)
        endereco = findViewById(R.id.endereco)
        dica = findViewById(R.id.dica)
        qr = findViewById(R.id.qr)
        avisoSenha = findViewById(R.id.aviso_senha)
        conectados = findViewById(R.id.conectados)
        acessos = findViewById(R.id.acessos)
        tempo = findViewById(R.id.tempo)
        pastaInfo = findViewById(R.id.pasta_info)
        pastaBotao = findViewById(R.id.pasta_botao)

        botao.setOnClickListener { if (noAr) desligar() else ligar() }
        findViewById<Button>(R.id.abrir_aqui).setOnClickListener { abrirAqui() }
        findViewById<Button>(R.id.criar_senha).setOnClickListener { abrirAqui() }
        findViewById<Button>(R.id.compartilhar).setOnClickListener { compartilhar() }
        pastaBotao.setOnClickListener { pedirPasta() }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        mostrar()
    }

    override fun onResume() {
        super.onResume()
        verificar()
    }

    override fun onPause() {
        super.onPause()
        loop.removeCallbacksAndMessages(null)
    }

    private fun verificar() {
        loop.removeCallbacksAndMessages(null)
        thread {
            val s = Rede.estatisticas()
            val end = Rede.endereco()
            runOnUiThread {
                if (s != null) esperando = false
                if (s != null && stats == null && pastaQuandoLigou == null) pastaQuandoLigou = Pastas.temAcesso(this)
                if (s == null && !esperando) pastaQuandoLigou = null
                stats = s
                ultimoEndereco = end
                mostrar()
                loop.postDelayed({ verificar() }, 2000)
            }
        }
    }

    private fun ligar() {
        esperando = true
        pastaQuandoLigou = Pastas.temAcesso(this)
        mostrar()
        ContextCompat.startForegroundService(this, Intent(this, ServidorService::class.java))
    }

    private fun desligar() {
        startService(Intent(this, ServidorService::class.java).setAction(ServidorService.ACAO_PARAR))
        stats = null
        pastaQuandoLigou = null
        mostrar()
    }

    /** abre o FileSwift no navegador deste celular (é por ele que se cria a senha) */
    private fun abrirAqui() {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Rede.LOCAL)))
    }

    private fun compartilhar() {
        val end = ultimoEndereco ?: return
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, end)
        startActivity(Intent.createChooser(i, getString(R.string.compartilhar)))
    }

    /** "Acesso a todos os arquivos": para usar a pasta FileSwift do celular */
    private fun pedirPasta() {
        pediuPasta = true
        if (Build.VERSION.SDK_INT >= 30) {
            val porApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            try {
                startActivity(porApp)
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 2)
        }
    }

    private fun mostrar() {
        val s = stats
        if (s != null) {
            status.setText(R.string.ligado)
            status.setTextColor(getColor(R.color.verde))
            botao.setText(R.string.desligar)
            botao.isEnabled = true
            blocoLigado.visibility = View.VISIBLE
            val end = ultimoEndereco
            if (end != null) {
                endereco.text = end
                dica.setText(R.string.dica_endereco)
                if (qrDoEndereco != end) {
                    qr.setImageBitmap(gerarQr(end))
                    qrDoEndereco = end
                }
                qr.visibility = View.VISIBLE
            } else {
                endereco.setText(R.string.sem_wifi)
                dica.setText(R.string.dica_sem_wifi)
                qr.visibility = View.GONE
            }
            avisoSenha.visibility = if (Pastas.temSenha(this)) View.GONE else View.VISIBLE
            conectados.text = s.conectados.toString()
            acessos.text = s.acessosHoje.toString()
            tempo.text = s.tempoAtivo
        } else {
            status.setText(if (esperando) R.string.ligando else R.string.desligado)
            status.setTextColor(getColor(if (esperando) R.color.amarelo else R.color.texto2))
            botao.setText(R.string.ligar)
            botao.isEnabled = !esperando
            blocoLigado.visibility = View.GONE
        }
        mostrarPasta()
    }

    private fun mostrarPasta() {
        if (Pastas.temAcesso(this)) {
            var texto = getString(R.string.pasta_ok, Pastas.NOME)
            // a permissão chegou com o servidor já ligado: ele continua usando a pasta de antes
            if (noAr && pastaQuandoLigou == false) texto += getString(R.string.pasta_reiniciar)
            pastaInfo.text = texto
            pastaBotao.visibility = View.GONE
        } else {
            pastaInfo.setText(R.string.pasta_sem)
            pastaBotao.visibility = View.VISIBLE
        }
    }

    private fun gerarQr(texto: String): Bitmap {
        val lado = 600
        val m = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, lado, lado, mapOf(EncodeHintType.MARGIN to 1))
        val px = IntArray(lado * lado) { i -> if (m[i % lado, i / lado]) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888)
    }
}
