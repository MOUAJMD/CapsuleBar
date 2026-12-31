package com.circular.evox;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;

/**
 * 赞赏支持二级页面（纯自愿，不解锁任何功能）。
 */
public class DonateActivity extends Activity {

    private static final String AFDIAN_URL = "https://afdian.com/a/MOUAJMD";

    private int colorBg;
    private int colorCard;
    private int colorTextPrimary;
    private int colorTextSecondary;
    private int colorAccent;
    private int colorAccentContainer;
    private int colorDivider;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        initThemeColors();
        setContentView(buildUi());
    }

    private void initThemeColors() {
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            colorBg = lookupColor("system_neutral1_900", Color.parseColor("#121316"));
            colorCard = lookupColor("system_neutral1_800", Color.parseColor("#1E2025"));
            colorTextPrimary = Color.parseColor("#F1F3F4");
            colorTextSecondary = Color.parseColor("#9AA0A6");
            colorAccent = lookupColor("system_accent1_200", Color.parseColor("#8AB4F8"));
            colorAccentContainer = lookupColor("system_accent1_700", Color.parseColor("#2A3B54"));
            colorDivider = Color.parseColor("#262930");
        } else {
            colorBg = lookupColor("system_neutral1_50", Color.parseColor("#F2F1F7"));
            colorCard = Color.WHITE;
            colorTextPrimary = Color.parseColor("#1A1C1E");
            colorTextSecondary = Color.parseColor("#5F6368");
            colorAccent = lookupColor("system_accent1_600", Color.parseColor("#4C568C"));
            colorAccentContainer = lookupColor("system_accent1_100", Color.parseColor("#DFE2F7"));
            colorDivider = Color.parseColor("#E8E7F0");
        }

        try {
            Window w = getWindow();
            w.setStatusBarColor(colorBg);
            w.setNavigationBarColor(colorBg);
            if (!dark && Build.VERSION.SDK_INT >= 23) {
                View decor = w.getDecorView();
                decor.setSystemUiVisibility(decor.getSystemUiVisibility()
                        | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        } catch (Throwable ignored) {}
    }

    private int lookupColor(String name, int fallback) {
        try {
            Resources res = getResources();
            int id = res.getIdentifier(name, "color", "android");
            if (id != 0) return res.getColor(id, getTheme());
        } catch (Throwable ignored) {}
        return fallback;
    }

    private int getStatusBarHeightPx() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(28);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        final int statusBarH = getStatusBarHeightPx();
        scroll.setPadding(0, statusBarH, 0, 0);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(36));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 顶部返回栏
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, dp(4), 0, dp(16));

        TextView backBtn = new TextView(this);
        backBtn.setText("←");
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        backBtn.setTextColor(colorTextPrimary);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setPadding(dp(8), dp(6), dp(12), dp(6));
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("请作者喝杯冰美式");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(colorTextPrimary);
        topBar.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 赞赏码卡片
        LinearLayout qrCard = createCard();
        qrCard.setGravity(Gravity.CENTER_HORIZONTAL);
        qrCard.setPadding(dp(20), dp(24), dp(20), dp(22));

        ImageView qrImg = new ImageView(this);
        qrImg.setImageResource(R.drawable.donate_qr);
        qrImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrImg.setAdjustViewBounds(true);
        qrImg.setClipToOutline(true);
        qrImg.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(16));
            }
        });
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.WRAP_CONTENT);
        qrLp.gravity = Gravity.CENTER_HORIZONTAL;
        qrCard.addView(qrImg, qrLp);

        TextView qrHint = new TextView(this);
        qrHint.setText("扫码或点击下方前往爱发电主页支持");
        qrHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        qrHint.setTextColor(colorTextSecondary);
        qrHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(14);
        qrCard.addView(qrHint, hintLp);

        TextView urlText = new TextView(this);
        urlText.setText(AFDIAN_URL);
        urlText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        urlText.setTextColor(colorAccent);
        urlText.setGravity(Gravity.CENTER);
        urlText.setPadding(dp(8), dp(6), dp(8), dp(2));
        urlText.setOnClickListener(v -> openAfdian());
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        urlLp.topMargin = dp(2);
        qrCard.addView(urlText, urlLp);

        Button afdianBtn = createPillButton("前往爱发电主页");
        LinearLayout.LayoutParams afdianLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        afdianLp.topMargin = dp(14);
        afdianBtn.setOnClickListener(v -> openAfdian());
        qrCard.addView(afdianBtn, afdianLp);

        Button saveBtn = createPillButton("将卡片保存至本地");
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = dp(10);
        saveBtn.setOnClickListener(v -> saveQrToGallery());
        qrCard.addView(saveBtn, btnLp);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(14);
        root.addView(qrCard, cardLp);

        // 透明说明卡片
        LinearLayout noteCard = createCard();
        noteCard.setPadding(dp(18), dp(16), dp(18), dp(16));

        TextView noteTitle = new TextView(this);
        noteTitle.setText("赞赏说明");
        noteTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        noteTitle.setTypeface(Typeface.DEFAULT_BOLD);
        noteTitle.setTextColor(colorTextPrimary);
        noteCard.addView(noteTitle);

        View div = new View(this);
        div.setBackgroundColor(colorDivider);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
        divLp.topMargin = dp(10);
        divLp.bottomMargin = dp(10);
        noteCard.addView(div, divLp);

        TextView noteBody = new TextView(this);
        noteBody.setText(
                "• CapsuleBar 完全免费开源，所有功能均无任何限制。\n"
                + "• 赞赏纯属自愿，不会解锁任何额外功能或特权。\n"
                + "• 无论是否赞赏，模块体验都完全一致，衷心感谢大家一直以来对开发、适配与测试的支持！");
        noteBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        noteBody.setLineSpacing(dp(4), 1.0f);
        noteBody.setTextColor(colorTextSecondary);
        noteCard.addView(noteBody);

        root.addView(noteCard, cardLp);

        // 特别鸣谢卡片
        LinearLayout thanksCard = createCard();
        thanksCard.setPadding(dp(18), dp(16), dp(18), dp(16));

        TextView thanksTitle = new TextView(this);
        thanksTitle.setText("特别鸣谢");
        thanksTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        thanksTitle.setTypeface(Typeface.DEFAULT_BOLD);
        thanksTitle.setTextColor(colorTextPrimary);
        thanksCard.addView(thanksTitle);

        View thanksDiv = new View(this);
        thanksDiv.setBackgroundColor(colorDivider);
        LinearLayout.LayoutParams tDivLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
        tDivLp.topMargin = dp(10);
        tDivLp.bottomMargin = dp(10);
        thanksCard.addView(thanksDiv, tDivLp);

        TextView thanksBody = new TextView(this);
        thanksBody.setText(
                "感谢以下机油的冰美式支持（排名不分先后）：\n"
                + "• 爱闹爱睡觉（酷安，ed3af）\n"
                + "• 欲玄心（酷安，9f048）\n"
                + "• ikumamon（酷安，79d54）\n"
                + "• 陌子涵（酷安，2f2da）\n"
                + "• 骑着猴看驴（B站）/ 骑猴看驴（酷安）（933df）\n"
                + "• 怀抱（酷安，27c83）");
        thanksBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        thanksBody.setLineSpacing(dp(4), 1.0f);
        thanksBody.setTextColor(colorTextSecondary);
        thanksCard.addView(thanksBody);

        root.addView(thanksCard, cardLp);

        FrameLayout container = new FrameLayout(this);
        container.setBackgroundColor(colorBg);
        container.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TopBarBlurView topBarBlur = new TopBarBlurView(this, scroll, statusBarH, colorBg);
        container.addView(topBarBlur, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, statusBarH + dp(14), Gravity.TOP));
        return container;
    }

    private void openAfdian() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(AFDIAN_URL)));
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开浏览器，请手动访问 " + AFDIAN_URL, Toast.LENGTH_LONG).show();
        }
    }

    private void saveQrToGallery() {
        try {
            Bitmap bmp = BitmapFactory.decodeResource(getResources(), R.drawable.donate_qr);
            if (bmp == null) {
                Toast.makeText(this, "读取卡片失败", Toast.LENGTH_SHORT).show();
                return;
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "CapsuleBar_Donate_" + System.currentTimeMillis() + ".jpg");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CapsuleBar");
                cv.put(MediaStore.Images.Media.IS_PENDING, 1);
            }
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) {
                Toast.makeText(this, "保存失败，请截图后扫码识别", Toast.LENGTH_SHORT).show();
                return;
            }
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IllegalStateException("openOutputStream null");
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues done = new ContentValues();
                done.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
            }
            Toast.makeText(this, "已将卡片保存至本地（Pictures/CapsuleBar），扫码即可识别", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "保存失败，可直接截图扫码识别", Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(colorCard);
        bg.setCornerRadius(dp(22));
        card.setBackground(bg);
        return card;
    }

    private Button createPillButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        M3EViews.styleTonalPillButton(b, colorAccentContainer, colorAccent, dp(999));
        b.setPadding(dp(18), dp(11), dp(18), dp(11));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
