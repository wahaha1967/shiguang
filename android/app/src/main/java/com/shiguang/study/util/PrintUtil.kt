package com.shiguang.study.util

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintJob
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.shiguang.study.data.Question

/**
 * Prints or saves HTML as PDF through the system print dialog. The WebView is
 * used only as the print renderer and is discarded once its job settles.
 */
object PrintUtil {

    private val pending = mutableMapOf<String, WebView>()
    private var listening = false

    private val listener = object : PrintManager.PrintJobStateChangeListener {
        override fun onPrintJobStateChanged(job: PrintJob) {
            val settled = job.state == PrintJob.STATE_COMPLETED ||
                job.state == PrintJob.STATE_CANCELLED ||
                job.state == PrintJob.STATE_FAILED
            if (settled) pending.remove(job.id)?.destroy()
        }
    }

    fun printHtml(activity: Context, jobName: String, html: String) {
        val webView = WebView(activity)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val manager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                if (!listening) {
                    manager.registerPrintJobStateChangeListener(listener)
                    listening = true
                }
                val job = manager.print(
                    jobName,
                    view.createPrintDocumentAdapter(jobName),
                    PrintAttributes.Builder().build(),
                )
                pending[job.id] = view
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    /** Same sheet as the desktop print window: one article per question. */
    fun questionsHtml(questions: List<Question>, today: String, withAnswers: Boolean): String {
        val articles = questions.mapIndexed { index, q ->
            val image = if (q.image.isEmpty()) "" else """<img src="${esc(q.image)}" alt="题目附图">"""
            val solution = if (withAnswers) {
                "<p>参考答案：${esc(q.answer)}</p><p>错因：${esc(q.reason)}</p>"
            } else {
                """<p style="height:110px">解答：</p>"""
            }
            "<article><small>${esc("${index + 1}. ${q.subject} · ${q.tag} · ${q.difficulty}")}</small>" +
                "<p><strong>${esc(q.title)}</strong></p>$image$solution</article>"
        }.joinToString("")
        return """<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">""" +
            "<title>拾光自习室 · 错题整理</title><style>$CSS</style></head><body>" +
            "<h1>拾光自习室 · 错题整理</h1>" +
            "<small>${esc(today)} · 共 ${questions.size} 道</small>$articles</body></html>"
    }

    private const val CSS =
        "body{font:14px/1.9 sans-serif;color:#22382e;max-width:850px;margin:30px auto;padding:0 20px}" +
            "h1{font-size:25px}article{border-top:1px solid #ccc;padding:20px 0;break-inside:avoid}" +
            "p{white-space:pre-wrap;overflow-wrap:anywhere}img{max-width:100%;max-height:280px}small{color:#777}" +
            "@media print{body{margin:0;max-width:none}article{break-inside:avoid}}"

    private fun esc(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
