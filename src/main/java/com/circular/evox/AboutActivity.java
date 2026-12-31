package com.circular.evox;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * CapsuleBar 独立二级关于页（纯原生 Framework View，遵循 M3 Expressive 无描边设计规范）。
 */
public class AboutActivity extends Activity {

    private static final String REPO_URL = "https://github.com/MOUAJMD/CapsuleBar";
    private static final String COOLAPK_HANDLE = "@C_AJMD_W";
    private static final String FEEDBACK_URL = "https://tally.so/r/9N1BlK";

    private static final String[] CONTRIBUTOR_NAMES = new String[]{
            "MOUAJMD",
            "uuuddddl",
            "LntanoMinecraft",
            "xbebhxx3"
    };

    private static final String[] CONTRIBUTOR_ROLES = new String[]{
            "原作者与维护者",
            "代码贡献者",
            "Android 17 适配与优化",
            "HyperOS 适配与构建优化"
    };

    private static final String[] CONTRIBUTOR_URLS = new String[]{
            "https://github.com/MOUAJMD",
            "https://github.com/uuuddddl",
            "https://github.com/LntanoMinecraft",
            "https://github.com/xbebhxx3"
    };

    private M3EViews.M3ETheme theme;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        theme = M3EViews.M3ETheme.resolve(this);
        setContentView(buildUi());
        M3EViews.M3ETheme.applyEdgeToEdge(this, theme.isDark);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && theme != null) {
            M3EViews.M3ETheme.applyEdgeToEdge(this, theme.isDark);
        }
    }

    private View buildUi() {
        final float density = getResources().getDisplayMetrics().density;

        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(theme.surface);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(theme.surface);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        outer.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(8), dp(20), dp(20));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 顶部简洁透明返回栏
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(0, dp(4), 0, dp(8));

        FrameLayout backBtn = new FrameLayout(this);
        backBtn.setClickable(true);
        backBtn.setFocusable(true);
        backBtn.setContentDescription("返回");
        backBtn.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainerHigh, dp(999)));
        M3EViews.VectorIconView backIcon = new M3EViews.VectorIconView(
                this, M3EViews.VectorIconView.ICON_BACK, theme.onSurface);
        FrameLayout.LayoutParams biLp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER);
        backBtn.addView(backIcon, biLp);
        backBtn.setOnClickListener(v -> finish());
        M3EViews.attachSpringPress(backBtn, 0.92f);
        topBar.addView(backBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView pageTitle = new TextView(this);
        pageTitle.setText("关于 CapsuleBar");
        pageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        pageTitle.setTextColor(theme.onSurface);
        M3EViews.M3ETheme.applyExpressiveTypeface(pageTitle, 600, true, false);
        LinearLayout.LayoutParams ptLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ptLp.leftMargin = dp(14);
        topBar.addView(pageTitle, ptLp);
        root.addView(topBar, matchWrap());

        // 中部垂直居中主视觉区
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(12), dp(24), dp(12), dp(28));

        ImageView iconView = new ImageView(this);
        Drawable appIcon = loadAppIconSafely();
        if (appIcon != null) {
            iconView.setImageDrawable(appIcon);
        }
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconView.setClipToOutline(true);
        iconView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(24));
            }
        });
        int iconSz = dp(92);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSz, iconSz);
        iconLp.bottomMargin = dp(18);
        hero.addView(iconView, iconLp);

        TextView nameTv = new TextView(this);
        nameTv.setText("CapsuleBar");
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        nameTv.setTextColor(theme.onSurface);
        nameTv.setGravity(Gravity.CENTER);
        nameTv.setLetterSpacing(-0.02f);
        M3EViews.M3ETheme.applyExpressiveTypeface(nameTv, 600, true, false);
        hero.addView(nameTv, wrapCenter());

        TextView versionPill = new TextView(this);
        versionPill.setText(formatVersionBadge());
        versionPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        versionPill.setTextColor(theme.onSecondaryContainer);
        versionPill.setPadding(dp(12), dp(4), dp(12), dp(4));
        versionPill.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.secondaryContainer, dp(999)));
        M3EViews.M3ETheme.applyExpressiveTypeface(versionPill, 500, true, true);
        LinearLayout.LayoutParams vpLp = wrapCenter();
        vpLp.topMargin = dp(10);
        hero.addView(versionPill, vpLp);

        TextView tagline = new TextView(this);
        tagline.setText("状态栏聚合胶囊与手势增强");
        tagline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tagline.setTextColor(theme.onSurfaceVariant);
        tagline.setGravity(Gravity.CENTER);
        M3EViews.M3ETheme.applyExpressiveTypeface(tagline, 400, false, false);
        LinearLayout.LayoutParams tlLp = wrapCenter();
        tlLp.topMargin = dp(12);
        hero.addView(tagline, tlLp);

        root.addView(hero, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 底部 24dp 无描边分组链接卡片（禁止裸露原始 URL）
        LinearLayout linkCard = new LinearLayout(this);
        linkCard.setOrientation(LinearLayout.VERTICAL);
        linkCard.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainerLow, dp(24)));
        int cp = dp(16);
        linkCard.setPadding(cp, dp(8), cp, dp(8));

        addLinkRow(linkCard, "开源仓库", "MOUAJMD/CapsuleBar", () -> openUrl(REPO_URL));
        linkCard.addView(createDivider());
        addLinkRow(linkCard, "贡献者", "MOUAJMD 等 4 位开发者", () -> showContributorsDialog(density));
        linkCard.addView(createDivider());
        addLinkRow(linkCard, "酷安", COOLAPK_HANDLE, this::copyCoolapkHandle);
        linkCard.addView(createDivider());
        addLinkRow(linkCard, "反馈 Bug", "提交问题与建议", () -> openUrl(FEEDBACK_URL));
        linkCard.addView(createDivider());
        addLinkRow(linkCard, "请作者喝杯冰美式", "纯自愿赞赏支持",
                () -> startActivity(new Intent(this, DonateActivity.class)));

        root.addView(linkCard, matchWrap());

        // 处理系统状态栏与手势条安全区 Insets
        outer.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int bottomInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            root.setPadding(dp(20), topInset + dp(8), dp(20), bottomInset + dp(20));
            return insets;
        });

        // 轻量进入动画
        hero.setAlpha(0f);
        hero.setTranslationY(dp(12));
        hero.animate().alpha(1f).translationY(0f).setDuration(300L)
                .setInterpolator(M3EViews.springGentle()).start();
        linkCard.setAlpha(0f);
        linkCard.setTranslationY(dp(18));
        linkCard.animate().alpha(1f).translationY(0f).setStartDelay(45L).setDuration(340L)
                .setInterpolator(M3EViews.springGentle()).start();

        return outer;
    }

    private Drawable loadAppIconSafely() {
        try {
            return getPackageManager().getApplicationIcon(getApplicationInfo());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String formatVersionBadge() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            String vName = (pi.versionName != null && !pi.versionName.isEmpty()) ? pi.versionName : "dev";
            long vCode = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            return "v" + vName + " (" + vCode + ")";
        } catch (Throwable ignored) {
            return "v9.0";
        }
    }

    private void addLinkRow(LinearLayout parent, String title, String subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(12), dp(2), dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> onClick.run());
        M3EViews.attachSpringPress(row, 0.985f);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tvTitle.setTextColor(theme.onSurface);
        M3EViews.M3ETheme.applyExpressiveTypeface(tvTitle, 500, false, false);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvSub.setTextColor(theme.onSurfaceVariant);
        M3EViews.M3ETheme.applyExpressiveTypeface(tvSub, 400, false, false);
        LinearLayout.LayoutParams subLp = matchWrap();
        subLp.topMargin = dp(2);
        textCol.addView(tvSub, subLp);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.rightMargin = dp(10);
        row.addView(textCol, tcLp);

        M3EViews.VectorIconView chevron = new M3EViews.VectorIconView(
                this, M3EViews.VectorIconView.ICON_CHEVRON, theme.onSurfaceVariant);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(16), dp(16)));

        parent.addView(row, matchWrap());
    }

    private void showContributorsDialog(float density) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < CONTRIBUTOR_NAMES.length; i++) {
            final int idx = i;
            LinearLayout cardRow = new LinearLayout(this);
            cardRow.setOrientation(LinearLayout.HORIZONTAL);
            cardRow.setGravity(Gravity.CENTER_VERTICAL);
            cardRow.setPadding(dp(16), dp(13), dp(14), dp(13));
            cardRow.setClickable(true);
            cardRow.setFocusable(true);
            cardRow.setBackground(M3EViews.M3ETheme.createNoStrokeCardBg(theme.surfaceContainer, 16f * density));
            cardRow.setOnClickListener(v -> openUrl(CONTRIBUTOR_URLS[idx]));
            M3EViews.attachSpringPress(cardRow, 0.975f);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(CONTRIBUTOR_NAMES[idx]);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            tvTitle.setTextColor(theme.onSurface);
            M3EViews.M3ETheme.applyExpressiveTypeface(tvTitle, 500, false, false);
            textCol.addView(tvTitle);

            TextView tvRole = new TextView(this);
            tvRole.setText(CONTRIBUTOR_ROLES[idx]);
            tvRole.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvRole.setTextColor(theme.onSurfaceVariant);
            M3EViews.M3ETheme.applyExpressiveTypeface(tvRole, 400, false, false);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.topMargin = dp(2);
            textCol.addView(tvRole, rLp);

            LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tcLp.rightMargin = dp(10);
            cardRow.addView(textCol, tcLp);

            M3EViews.VectorIconView chevron = new M3EViews.VectorIconView(
                    this, M3EViews.VectorIconView.ICON_CHEVRON, theme.onSurfaceVariant);
            cardRow.addView(chevron, new LinearLayout.LayoutParams(dp(16), dp(16)));

            LinearLayout.LayoutParams lp = matchWrap();
            if (i > 0) lp.topMargin = dp(8);
            container.addView(cardRow, lp);
        }

        M3EViews.M3EBottomSheet.showCustom(
                this,
                theme,
                "贡献者",
                "点击跳转对应 GitHub 主页",
                container,
                true,
                M3EViews.M3EBottomSheet.Action.text("关闭", true, null)
        );
    }

    private void copyCoolapkHandle() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("CoolApk", COOLAPK_HANDLE));
                Toast.makeText(this, "已复制酷安账号：" + COOLAPK_HANDLE, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {}
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开链接", Toast.LENGTH_SHORT).show();
        }
    }

    private View createDivider() {
        View v = new View(this);
        v.setBackgroundColor(theme.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapCenter() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        return lp;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
