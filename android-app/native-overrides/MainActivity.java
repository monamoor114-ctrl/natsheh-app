package com.natsheh.shop;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebChromeClient;

public class MainActivity extends BridgeActivity {
  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    WebView webView = getBridge().getWebView();
    // لون كريمي بدل الأبيض لحد ما تفتح الصفحة
    webView.setBackgroundColor(Color.parseColor("#FFF3DA"));

    // طباعة سند الإخراج (أو حفظه PDF) من داخل التطبيق
    webView.addJavascriptInterface(new PrintBridge(), "AndroidPrint");

    // رسائل التأكيد بأزرار عربية بدل OK / Cancel
    webView.setWebChromeClient(new BridgeWebChromeClient(getBridge()) {
      @Override
      public boolean onJsAlert(WebView view, String url, String message, final JsResult result) {
        if (isFinishing()) return true;
        new AlertDialog.Builder(view.getContext())
          .setMessage(message)
          .setPositiveButton("تمام", (d, i) -> result.confirm())
          .setOnCancelListener(d -> result.cancel())
          .show();
        return true;
      }

      @Override
      public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
        if (isFinishing()) return true;
        new AlertDialog.Builder(view.getContext())
          .setMessage(message)
          .setPositiveButton("موافق", (d, i) -> result.confirm())
          .setNegativeButton("إلغاء", (d, i) -> result.cancel())
          .setOnCancelListener(d -> result.cancel())
          .show();
        return true;
      }
    });

    // زر الرجوع تبع الجوال: بيرجع خطوة داخل التطبيق، وبيطلع بس من الرئيسية
    getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
      @Override
      public void handleOnBackPressed() {
        getBridge().getWebView().evaluateJavascript(
          "(window.natshehBack && window.natshehBack()) ? 'yes' : 'no'",
          value -> { if (!"\"yes\"".equals(value)) finish(); });
      }
    });
  }

  public class PrintBridge {
    @JavascriptInterface
    public void print(String title) {
      runOnUiThread(() -> {
        WebView webView = getBridge().getWebView();
        PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
        String job = (title == null || title.isEmpty()) ? "سند إخراج" : title;
        PrintDocumentAdapter adapter = webView.createPrintDocumentAdapter(job);
        pm.print(job, adapter, new PrintAttributes.Builder().build());
      });
    }
  }
}
