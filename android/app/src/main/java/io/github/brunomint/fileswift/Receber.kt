package io.github.brunomint.fileswift

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * O que chega pelo menu Compartilhar do Android (gerenciador de arquivos, galeria, WhatsApp…):
 * arquivos vão para a pasta do FileSwift; texto ou link vira um Texto Rápido.
 */
object Receber {
    /**
     * Copia cada arquivo para a pasta do FileSwift, sem sobrescrever (repete o nome com
     * " (2)", " (3)"…). Chama [progresso] a cada arquivo. Devolve os arquivos salvos.
     */
    fun salvarArquivos(ctx: Context, uris: List<Uri>, progresso: (Int) -> Unit): List<File> {
        val pasta = Pastas.arquivosAgora(ctx)
        val salvos = mutableListOf<File>()
        uris.forEachIndexed { i, uri ->
            try {
                val destino = livre(pasta, nomeDe(ctx, uri))
                ctx.contentResolver.openInputStream(uri)?.use { entrada ->
                    destino.outputStream().use { entrada.copyTo(it, 256 * 1024) }
                }
                if (destino.exists()) salvos += destino
            } catch (e: Exception) {
                // sem permissão de leitura ou arquivo sumiu: pula este e segue com os outros
            }
            progresso(i + 1)
        }
        if (salvos.isNotEmpty() && Pastas.ehPublica(pasta)) {
            MediaScannerConnection.scanFile(ctx, salvos.map { it.absolutePath }.toTypedArray(), null, null)
        }
        return salvos
    }

    /** nome original do arquivo (o app de origem informa), limpo de barras e afins */
    private fun nomeDe(ctx: Context, uri: Uri): String {
        var nome: String? = null
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) nome = c.getString(0)
            }
        } catch (e: Exception) {
        }
        if (nome.isNullOrBlank()) nome = uri.lastPathSegment
        val limpo = nome.orEmpty().substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|\\u0000-\\u001f]"), "_").trim().trimStart('.')
        if (limpo.isNotEmpty()) return limpo.take(200)
        val agora = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val ext = ctx.contentResolver.getType(uri)?.let { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        return "arquivo_$agora" + (ext?.let { ".$it" } ?: "")
    }

    private fun livre(pasta: File, nome: String): File {
        var f = File(pasta, nome)
        if (!f.exists()) return f
        val base = nome.substringBeforeLast('.', nome)
        val ext = if (nome.contains('.')) "." + nome.substringAfterLast('.') else ""
        var n = 2
        while (f.exists()) f = File(pasta, "$base ($n)$ext").also { n++ }
        return f
    }

    /**
     * Grava o texto como Texto Rápido, do mesmo jeito que a página /textos/novo do main.py
     * (título = primeira linha, até 80 letras). Devolve o id do texto novo.
     */
    fun salvarTexto(ctx: Context, texto: String): Long {
        val conteudo = texto.trim()
        val titulo = conteudo.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(80) ?: "Texto sem título"
        val banco = File(Pastas.dados(ctx), "fileswift.db")
        SQLiteDatabase.openOrCreateDatabase(banco, null).use { db ->
            // mesma tabela do init_db() do main.py, para o caso de o servidor nunca ter ligado
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS textos_rapidos (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    titulo TEXT NOT NULL,
                    conteudo TEXT NOT NULL,
                    criado_em TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    atualizado_em TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )"""
            )
            val v = ContentValues().apply {
                put("titulo", titulo)
                put("conteudo", conteudo)
            }
            return db.insertOrThrow("textos_rapidos", null, v)
        }
    }
}
