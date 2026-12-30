package com.fongmi.android.tv.account;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.ui.activity.HomeActivity;

/**
 * 拟诚影视 会员登录页（纯代码构建 UI，避免新增布局资源）
 * 启动闸门：未登录 / 会员到期 / 被停用 时由 HomeActivity 跳到本页
 */
public class LoginActivity extends Activity {

    private static final String EXTRA_MSG = "msg";
    private static final int BG = Color.parseColor("#0B1220");
    private static final int GOLD = Color.parseColor("#F5C56B");
    private static final int TEXT = Color.parseColor("#E8ECF4");
    private static final int MUTED = Color.parseColor("#8A94A6");
    private static final int ERR = Color.parseColor("#FF7A7A");

    private EditText account;
    private EditText password;
    private TextView status;
    private Button submit;
    private boolean busy;

    public static void start(Activity activity) {
        start(activity, "");
    }

    public static void start(Activity activity, String msg) {
        Intent i = new Intent(activity, LoginActivity.class);
        if (!TextUtils.isEmpty(msg)) i.putExtra(EXTRA_MSG, msg);
        activity.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        super.onCreate(savedInstanceState);
        setContentView(build());
        String msg = getIntent().getStringExtra(EXTRA_MSG);
        if (!TextUtils.isEmpty(msg)) status.setText(msg);
        String last = NcAuth.lastAccount(this);
        if (!last.isEmpty()) account.setText(last);
        submit.requestFocus();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(BG);
        root.setPadding(dp(120), dp(20), dp(120), dp(20));
        root.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText("拟诚影视");
        title.setTextColor(GOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("会员登录后观看");
        sub.setTextColor(MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(16);
        root.addView(sub, subLp);

        account = makeInput("账号", InputType.TYPE_CLASS_TEXT);
        root.addView(account, inputLp());

        password = makeInput("密码", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);
        password.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                doLogin();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams plp = inputLp();
        plp.topMargin = dp(10);
        root.addView(password, plp);

        submit = new Button(this);
        submit.setText("登 录");
        submit.setTextColor(Color.parseColor("#16110A"));
        submit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(GOLD);
        bg.setCornerRadius(dp(8));
        submit.setBackground(bg);
        submit.setOnClickListener(v -> doLogin());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(360), dp(48));
        blp.topMargin = dp(18);
        root.addView(submit, blp);

        status = new TextView(this);
        status.setTextColor(ERR);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(12);
        root.addView(status, slp);

        TextView tip = new TextView(this);
        tip.setText("账号由管理员在后台开通；登录后自动加载线路。");
        tip.setTextColor(MUTED);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(10);
        root.addView(tip, tlp);

        return root;
    }

    private EditText makeInput(String hint, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(TEXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#16203A"));
        bg.setCornerRadius(dp(8));
        bg.setStroke(dp(1), Color.parseColor("#2A3A5C"));
        e.setBackground(bg);
        return e;
    }

    private LinearLayout.LayoutParams inputLp() {
        return new LinearLayout.LayoutParams(dp(360), LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void doLogin() {
        if (busy) return;
        final String a = account.getText().toString().trim();
        final String p = password.getText().toString();
        if (a.isEmpty() || p.isEmpty()) {
            status.setText("请输入账号和密码");
            return;
        }
        busy = true;
        submit.setEnabled(false);
        submit.setAlpha(0.6f);
        status.setText("正在登录…");
        new Thread(() -> {
            final NcAuth.Result r = NcAuth.login(this, a, p);
            runOnUiThread(() -> onLogin(r, a));
        }, "nc-login").start();
    }

    private void onLogin(NcAuth.Result r, String acc) {
        busy = false;
        submit.setEnabled(true);
        submit.setAlpha(1f);
        if (!r.reachable) {
            status.setText(r.message);
            return;
        }
        if (!r.ok) {
            if ("disabled".equals(r.status)) {
                status.setText("账号已停用，请联系管理员");
            } else if ("device_limit".equals(r.status)) {
                status.setText("登录设备数已达上限，请先在其他设备退出");
            } else {
                status.setText(r.message.isEmpty() ? "账号或密码不正确" : r.message);
            }
            return;
        }
        if (!r.vip) {
            String exp = r.expireText.isEmpty() ? "" : ("（到期：" + r.expireText + "）");
            status.setText("该账号会员未开通或已到期" + exp + "，请联系管理员");
            return;
        }
        NcAuth.saveAccount(this, acc);
        NcAuth.applyConfig(this);
        Intent i = new Intent(this, HomeActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
