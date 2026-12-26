package com.natsheh.shop;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import java.security.MessageDigest;
import android.graphics.Color;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import org.json.JSONObject;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.BridgeWebChromeClient;

public class MainActivity extends BridgeActivity {
  private ActivityResultLauncher<Intent> googleLauncher;
  private GoogleSignInClient googleClient;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    // دخول جوجل بالطريقة القديمة، احتياط إذا Credential Manager ما زبط
    googleLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
      JSONObject out = new JSONObject();
      try {
        GoogleSignInAccount acc = GoogleSignIn.getSignedInAccountFromIntent(r.getData()).getResult(ApiException.class);
        out.put("idToken", acc != null ? acc.getIdToken() : null);
      } catch (ApiException e) {
        try { out.put("code", e.getStatusCode()); out.put("message", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
      } catch (Exception e) {
        try { out.put("code", -1); out.put("message", String.valueOf(e.getMessage())); } catch (Exception ignored) {}
      }
      final String js = "window.__natshehGoogleDone && window.__natshehGoogleDone(" + out.toString() + ")";
      runOnUiThread(() -> getBridge().getWebView().evaluateJavascript(js, null));
    });
    WebView webView = getBridge().getWebView();
    // لون كريمي بدل الأبيض لحد ما تفتح الصفحة
    webView.setBackgroundColor(Color.parseColor("#FFF3DA"));

    // طباعة سند الإخراج (أو حفظه PDF) من داخل التطبيق
    webView.addJavascriptInterface(new PrintBridge(), "AndroidPrint");
    webView.addJavascriptInterface(new GoogleBridge(), "AndroidGoogle");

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

  private GoogleSignInClient client() {
    if (googleClient == null) {
      int id = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
      GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(getString(id)).requestEmail().build();
      googleClient = GoogleSignIn.getClient(this, gso);
    }
    return googleClient;
  }

  public class GoogleBridge {
    @JavascriptInterface
    public void signIn() {
      runOnUiThread(() -> client().signOut().addOnCompleteListener(t -> googleLauncher.launch(client().getSignInIntent())));
    }

    @JavascriptInterface
    public void signOut() {
      runOnUiThread(() -> client().signOut());
    }

    // بصمة SHA-1 للتوقيع اللي التطبيق منصّب فيه (للتشخيص)
    @JavascriptInterface
    public String signerSha1() {
      try {
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28) {
          PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
          sigs = pi.signingInfo.hasMultipleSigners() ? pi.signingInfo.getApkContentsSigners() : pi.signingInfo.getSigningCertificateHistory();
        } else {
          sigs = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES).signatures;
        }
        StringBuilder all = new StringBuilder();
        for (Signature sg : sigs) {
          byte[] d = MessageDigest.getInstance("SHA-1").digest(sg.toByteArray());
          StringBuilder h = new StringBuilder();
          for (int i = 0; i < d.length; i++) { if (i > 0) h.append(':'); h.append(String.format("%02X", d[i])); }
          if (all.length() > 0) all.append(" / ");
          all.append(h);
        }
        return all.toString();
      } catch (Exception e) {
        return "?";
      }
    }
  }
}
