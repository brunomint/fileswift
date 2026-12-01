package io.github.brunomint.fileswift

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

/**
 * A janelinha que aparece ao escolher "FileSwift" no menu Compartilhar. Salva o que chegou
 * e mostra onde ficou; se o servidor estiver desligado, oferece ligar.
 */
class ReceberActivity : Activity() {
    private lateinit var titulo: TextView
    private lateinit var info: TextView
    private lateinit var barra: ProgressBar
    private lateinit var abrir: Button
    private lateinit var ligar: Button
    private lateinit var fechar: Button
    private var caminhoNaPagina = "/"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_receber)
        titulo = findViewById(R.id.receber_titulo)
        info = findViewById(R.id.receber_info)
        barra = findViewById(R.id.receber_barra)
        abrir = findViewById(R.id.receber_abrir)
        ligar = findViewById(R.id.receber_ligar)
        fechar = findViewById(R.id.receber_fechar)
        fechar.setOnClickListener { finish() }
        abrir.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Rede.LOCAL + caminhoNaPagina)))
            finish()
        }
        ligar.setOnClickListener {
            ContextCompat.startForegroundService(this, Intent(this, ServidorService::class.java))
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        val uris = arquivosDoIntent(intent)
        val texto = intent.getStringExtra(Intent.EXTRA_TEXT)
        when {
            uris.isNotEmpty() -> receberArquivos(uris)
            !texto.isNullOrBlank() -> receberTexto(texto)
            else -> {
                titulo.setText(R.string.receber_nada)
                barra.visibility = View.GONE
            }
        }
    }

    private fun receberArquivos(uris: List<Uri>) {
        titulo.text = resources.getQuantityString(R.plurals.receber_salvando, uris.size, uris.size)
        barra.max = uris.size
        barra.isIndeterminate = uris.size == 1
        thread {
            val salvos = Receber.salvarArquivos(this, uris) { feitos -> runOnUiThread { barra.progress = feitos } }
            val noAr = Rede.estatisticas() != null
            val publica = salvos.firstOrNull()?.let { Pastas.ehPublica(it.parentFile!!) } ?: false
            runOnUiThread {
                barra.visibility = View.GONE
                if (salvos.isEmpty()) {
                    titulo.setText(R.string.receber_falhou)
                    return@runOnUiThread
                }
                titulo.text = resources.getQuantityString(R.plurals.receber_pronto, salvos.size, salvos.size)
                val onde = getString(if (publica) R.string.receber_na_pasta else R.string.receber_no_app)
                val falhas = uris.size - salvos.size
                val avisoFalhas = if (falhas > 0) "\n" + resources.getQuantityString(R.plurals.receber_falhas, falhas, falhas) else ""
                caminhoNaPagina = "/"
                terminar(noAr, onde + avisoFalhas)
            }
        }
    }

    private fun receberTexto(texto: String) {
        titulo.setText(R.string.receber_texto_salvando)
        thread {
            val id = try {
                Receber.salvarTexto(this, texto)
            } catch (e: Exception) {
                null
            }
            val noAr = Rede.estatisticas() != null
            runOnUiThread {
                barra.visibility = View.GONE
                if (id == null) {
                    titulo.setText(R.string.receber_falhou)
                    return@runOnUiThread
                }
                titulo.setText(R.string.receber_texto_pronto)
                caminhoNaPagina = "/textos/$id"
                terminar(noAr, getString(R.string.receber_texto_info))
            }
        }
    }

    private fun terminar(noAr: Boolean, texto: String) {
        info.text = if (noAr) {
            if (caminhoNaPagina == "/") texto + "\n" + getString(R.string.receber_ja_aparece) else texto
        } else {
            texto + "\n\n" + getString(R.string.receber_desligado)
        }
        info.visibility = View.VISIBLE
        abrir.visibility = if (noAr) View.VISIBLE else View.GONE
        ligar.visibility = if (noAr) View.GONE else View.VISIBLE
    }

    @Suppress("DEPRECATION")
    private fun arquivosDoIntent(i: Intent): List<Uri> = when (i.action) {
        Intent.ACTION_SEND -> listOfNotNull(
            if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else i.getParcelableExtra<Parcelable>(Intent.EXTRA_STREAM) as? Uri
        )
        Intent.ACTION_SEND_MULTIPLE ->
            (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)).orEmpty()
        else -> emptyList()
    }
}
