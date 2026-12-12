package com.shiguang.study.util

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Prints or saves HTML as PDF through the system print dialog. The WebView is
 * used only as the print renderer and is discarded afterwards.
 */
object PrintUtil {

    fun printHtml(activity: Context, jobName: String, html: String) {
        val webView = WebView(activity)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val manager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                manager.print(
                    jobName,
                    view.createPrintDocumentAdapter(jobName),
                    PrintAttributes.Builder().build(),
                )
                view.destroy()
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
