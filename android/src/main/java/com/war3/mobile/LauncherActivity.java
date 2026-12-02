package com.war3.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Polished Warcraft III dark-gold entry launcher: Home, Map Center, ZIP Import/Export, Storage Settings. */
public class LauncherActivity extends Activity {
    public static final String EXTRA_STAY_IN_LAUNCHER = "stay_in_launcher";
    public static final String EXTRA_INITIAL_TAB = "initial_tab";

    private static final int TAB_HOME = 0;
    private static final int TAB_MAPS = 1;
    private static final int TAB_TRANSFER = 2;
    private static final int TAB_STORAGE = 3;

    private static final int REQ_IMPORT_FULL_ZIP = 1001;
    private static final int REQ_IMPORT_MAP_ZIP = 1002;
    private static final int REQ_IMPORT_SINGLE_FILES = 1003;
    private static final int REQ_IMPORT_MAP_FILES = 1004;
    private static final int REQ_EXPORT_BACKUP_ZIP = 1005;
    private static final int REQ_EXPORT_SINGLE_MAP = 1006;

    // Dark epic Warcraft palette
    private static final int COL_BG_TOP = 0xFF090D14;
    private static final int COL_BG_BOTTOM = 0xFF131B29;
    private static final int COL_RAIL = 0xFF0C111C;
    private static final int COL_CARD = 0xFF151D2B;
    private static final int COL_CARD_ALT = 0xFF1B2436;
    private static final int COL_GOLD = 0xFFD6A84A;
    private static final int COL_GOLD_LIGHT = 0xFFF2D488;
    private static final int COL_GOLD_BORDER = 0xFF6B5326;
    private static final int COL_BORDER_SUBTLE = 0xFF28344B;
    private static final int COL_TEXT_PRIMARY = 0xFFF2F5FA;
    private static final int COL_TEXT_SECONDARY = 0xFFA4B1C6;
    private static final int COL_TEXT_MUTED = 0xFF6F7E99;
    private static final int COL_GREEN = 0xFF39C577;
    private static final int COL_AMBER = 0xFFF0A538;
    private static final int COL_BLUE = 0xFF4FA8FF;
    private static final int COL_RED = 0xFFE05A5A;

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private int activeTab = TAB_HOME;
    private GameStorage.StorageReport report;
    private List<MapCatalog.MapEntry> allMaps = new ArrayList<>();
    private MapCatalog.MapEntry selectedMap;
    private String mapFilter = "ALL";
    private String mapSearchQuery = "";

    private ResourcePackageExporter.ExportOptions pendingExportOptions;
    private MapCatalog.MapEntry pendingExportSingleMap;

    // Persistent chrome views
    private TextView topSpaceText;
    private TextView railStatusText;
    private Button railLaunchButton;
    private final Button[] navButtons = new Button[4];
    private FrameLayout contentHost;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        if (shouldBypassToGame(getIntent())) {
            forwardToGame(getIntent(), null);
            return;
        }

        this.activeTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_HOME);
        buildShell();
        reloadDataAndRender();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (contentHost != null) {
            reloadDataAndRender();
        }
    }

    @Override
    protected void onDestroy() {
        ioExecutor.shutdownNow();
        super.onDestroy();
    }

    private boolean shouldBypassToGame(final Intent intent) {
        if (!GameStorage.ready(GameStorage.preferredGameDir(this))) {
            return false;
        }
        if (intent != null && intent.getBooleanExtra(EXTRA_STAY_IN_LAUNCHER, false)) {
            return false;
        }
        if (intent != null && (intent.hasExtra("map") || intent.getBooleanExtra("glProfile", false)
                || intent.getBooleanExtra("dumpShaders", false) || intent.getBooleanExtra("stormProbe", false)
                || intent.getBooleanExtra("heapDump", false) || intent.getIntExtra("lifecycleCycles", 0) > 0)) {
            return true;
        }
        return GameStorage.isAutoLaunchEnabled(this);
    }

    private void forwardToGame(final Intent source, final String mapRelativePath) {
        if (!GameStorage.ready(GameStorage.preferredGameDir(this))) {
            Toast.makeText(this, "请先导入 4 个核心 MPQ 资源包后再进入游戏", Toast.LENGTH_LONG).show();
            switchTab(TAB_TRANSFER);
            return;
        }
        final Intent intent = new Intent(this, AndroidLauncher.class);
        if (source != null && source.getExtras() != null) {
            intent.putExtras(source.getExtras());
            intent.removeExtra(EXTRA_STAY_IN_LAUNCHER);
            intent.removeExtra(EXTRA_INITIAL_TAB);
        }
        if (mapRelativePath != null && !mapRelativePath.isEmpty()) {
            GameStorage.recordRecentMap(this, mapRelativePath);
            intent.putExtra("map", mapRelativePath);
        }
        startActivity(intent);
        finish();
    }

    private void buildShell() {
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{COL_BG_TOP, COL_BG_BOTTOM}));

        // Top Bar
        final LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(18), dp(8), dp(18), dp(8));
        topBar.setBackgroundColor(0xFF0A0F19);

        final TextView title = new TextView(this);
        title.setText("⚔ 魔兽争霸 III · 移动启动器");
        title.setTextColor(COL_GOLD_LIGHT);
        title.setTextSize(17f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        topBar.addView(title);

        final TextView verBadge = badge("v" + BuildConfig.VERSION_NAME, 0xFF1F2A3E, COL_GOLD);
        final LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(10);
        topBar.addView(verBadge, badgeLp);

        final View spacer = new View(this);
        topBar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        topSpaceText = new TextView(this);
        topSpaceText.setTextColor(COL_TEXT_SECONDARY);
        topSpaceText.setTextSize(12f);
        topBar.addView(topSpaceText);

        final Button refreshBtn = subtleButton("↻ 刷新", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                reloadDataAndRender();
                Toast.makeText(LauncherActivity.this, "已刷新资源与地图列表", Toast.LENGTH_SHORT).show();
            }
        });
        final LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        refreshLp.leftMargin = dp(12);
        topBar.addView(refreshBtn, refreshLp);

        root.addView(topBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        root.addView(divider(COL_GOLD_BORDER, 1));

        // Body: Left Rail + Right Content Host
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);

        final LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackgroundColor(COL_RAIL);
        rail.setPadding(dp(12), dp(14), dp(12), dp(14));

        final String[] navTitles = {"🏠  启动首页", "🗺  地图中心", "📦  导入导出", "⚙  存储设置"};
        for (int i = 0; i < navTitles.length; i++) {
            final int tabIdx = i;
            final Button btn = new Button(this);
            btn.setText(navTitles[i]);
            btn.setAllCaps(false);
            btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            btn.setPadding(dp(14), 0, dp(12), 0);
            btn.setTextSize(14f);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    switchTab(tabIdx);
                }
            });
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
            lp.bottomMargin = dp(8);
            rail.addView(btn, lp);
            navButtons[i] = btn;
        }

        rail.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        railStatusText = new TextView(this);
        railStatusText.setTextSize(12f);
        railStatusText.setGravity(Gravity.CENTER);
        final LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.bottomMargin = dp(8);
        rail.addView(railStatusText, stLp);

        railLaunchButton = primaryGoldButton("▶  进入游戏", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                forwardToGame(null, null);
            }
        });
        rail.addView(railLaunchButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));

        body.addView(rail, new LinearLayout.LayoutParams(dp(186), ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(verticalDivider(COL_BORDER_SUBTLE, 1));

        contentHost = new FrameLayout(this);
        contentHost.setPadding(dp(18), dp(14), dp(18), dp(14));
        body.addView(contentHost, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private void switchTab(final int tab) {
        this.activeTab = tab;
        updateNavStyles();
        renderActiveTab();
    }

    private void reloadDataAndRender() {
        this.report = GameStorage.inspect(this);
        this.allMaps = MapCatalog.scan(this, report.gameDir);
        if (selectedMap != null) {
            MapCatalog.MapEntry refreshed = null;
            for (final MapCatalog.MapEntry entry : allMaps) {
                if (entry.relativePath.equals(selectedMap.relativePath)) {
                    refreshed = entry;
                    break;
                }
            }
            selectedMap = refreshed;
        }
        if (selectedMap == null && !allMaps.isEmpty()) {
            selectedMap = allMaps.get(0);
        }

        topSpaceText.setText("可用空间: " + GameStorage.formatBytes(report.availableBytes));
        if (report.ready) {
            railStatusText.setText("● 核心资源已就绪 (4/4)");
            railStatusText.setTextColor(COL_GREEN);
            railLaunchButton.setText("▶  进入游戏");
            railLaunchButton.setAlpha(1.0f);
        } else {
            railStatusText.setText("● 缺少核心包 (" + report.presentCoreCount + "/4)");
            railStatusText.setTextColor(COL_AMBER);
            railLaunchButton.setText("📥  先导入资源");
            railLaunchButton.setAlpha(0.92f);
        }
        updateNavStyles();
        renderActiveTab();
    }

    private void updateNavStyles() {
        for (int i = 0; i < navButtons.length; i++) {
            final boolean active = i == activeTab;
            final GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(10));
            if (active) {
                bg.setColor(0xFF1F2A3E);
                bg.setStroke(dp(1), COL_GOLD);
                navButtons[i].setTextColor(COL_GOLD_LIGHT);
            } else {
                bg.setColor(0x00000000);
                navButtons[i].setTextColor(COL_TEXT_SECONDARY);
            }
            navButtons[i].setBackground(bg);
        }
    }

    private void renderActiveTab() {
        contentHost.removeAllViews();
        final View view;
        switch (activeTab) {
            case TAB_MAPS:
                view = buildMapsTab();
                break;
            case TAB_TRANSFER:
                view = buildTransferTab();
                break;
            case TAB_STORAGE:
                view = buildStorageTab();
                break;
            case TAB_HOME:
            default:
                view = buildHomeTab();
                break;
        }
        contentHost.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ==================== TAB 0: 启动首页 ====================

    private View buildHomeTab() {
        final ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Hero Status Card
        final LinearLayout hero = card(report.ready ? 0xFF11261E : 0xFF281D10,
                report.ready ? COL_GREEN : COL_AMBER);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);

        final LinearLayout heroText = new LinearLayout(this);
        heroText.setOrientation(LinearLayout.VERTICAL);
        final TextView heroTitle = new TextView(this);
        heroTitle.setText(report.ready ? "游戏核心已就绪，随时启程" : "未检测到完整游戏资源包");
        heroTitle.setTextColor(report.ready ? COL_GREEN : COL_AMBER);
        heroTitle.setTextSize(17f);
        heroTitle.setTypeface(Typeface.DEFAULT_BOLD);
        heroText.addView(heroTitle);

        final TextView heroSub = new TextView(this);
        heroSub.setText(report.ready
                ? "4 个官方核心 MPQ 校验通过。引擎与 OpenGL ES 驱动已内置，可直接开玩或前往地图中心选图。"
                : "本 APK 已内置引擎与驱动，只需导入包含 4 个原版 MPQ 的 ZIP 资源包即可自动解压开玩。");
        heroSub.setTextColor(COL_TEXT_SECONDARY);
        heroSub.setTextSize(12.5f);
        heroSub.setPadding(0, dp(4), 0, 0);
        heroText.addView(heroSub);
        hero.addView(heroText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Button heroAction = primaryGoldButton(report.ready ? "▶ 立即进入" : "📥 导入 ZIP",
                new View.OnClickListener() {
                    @Override
                    public void onClick(final View v) {
                        if (report.ready) {
                            forwardToGame(null, null);
                        } else {
                            pickZipForImport(false);
                        }
                    }
                });
        final LinearLayout.LayoutParams heroBtnLp = new LinearLayout.LayoutParams(dp(132), dp(42));
        heroBtnLp.leftMargin = dp(12);
        hero.addView(heroAction, heroBtnLp);
        col.addView(hero, marginBottom(dp(12)));

        // Quick Stats Row (4 clickable tiles)
        final LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.addView(statTile("官方内置地图", String.valueOf(report.builtinMapCount), COL_GOLD, new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                mapFilter = "MELEE";
                switchTab(TAB_MAPS);
            }
        }), weightedLp(dp(8)));
        statsRow.addView(statTile("外部导入地图", String.valueOf(report.externalMapCount), COL_BLUE, new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                mapFilter = "EXTERNAL";
                switchTab(TAB_MAPS);
            }
        }), weightedLp(dp(8)));
        statsRow.addView(statTile("本地存档", String.valueOf(report.saveCount), COL_GREEN, new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                switchTab(TAB_TRANSFER);
            }
        }), weightedLp(dp(8)));
        statsRow.addView(statTile("自定义资源", String.valueOf(report.customAssetCount), COL_AMBER, new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                switchTab(TAB_STORAGE);
            }
        }), weightedLp(0));
        col.addView(statsRow, marginBottom(dp(12)));

        // Two-column bottom: Left Core MPQ Checklist, Right Recent Maps & Quick Actions
        final LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        final LinearLayout mpqCard = card(COL_CARD, COL_BORDER_SUBTLE);
        mpqCard.setOrientation(LinearLayout.VERTICAL);
        mpqCard.addView(sectionHeader("核心数据包校验 (4 个必需 MPQ)"));
        for (final GameStorage.CoreItem item : report.coreItems) {
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(5), 0, dp(5));

            final TextView icon = new TextView(this);
            icon.setText(item.readable ? "✅" : "❌");
            icon.setTextSize(13f);
            row.addView(icon);

            final LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(dp(8), 0, dp(8), 0);
            final TextView nameTv = new TextView(this);
            nameTv.setText(item.name);
            nameTv.setTextColor(item.readable ? COL_TEXT_PRIMARY : COL_AMBER);
            nameTv.setTextSize(13f);
            nameTv.setTypeface(Typeface.DEFAULT_BOLD);
            info.addView(nameTv);

            final TextView descTv = new TextView(this);
            descTv.setText(item.label);
            descTv.setTextColor(COL_TEXT_MUTED);
            descTv.setTextSize(11f);
            info.addView(descTv);
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView sizeTv = new TextView(this);
            sizeTv.setText(item.readable ? GameStorage.formatBytes(item.sizeBytes) : "缺失");
            sizeTv.setTextColor(item.readable ? COL_GREEN : COL_RED);
            sizeTv.setTextSize(12f);
            row.addView(sizeTv);

            mpqCard.addView(row);
        }
        split.addView(mpqCard, weightedLp(dp(10)));

        final LinearLayout rightCard = card(COL_CARD, COL_BORDER_SUBTLE);
        rightCard.setOrientation(LinearLayout.VERTICAL);
        rightCard.addView(sectionHeader("最近游玩与快捷入口"));

        final List<MapCatalog.MapEntry> recents = collectRecentMapEntries();
        if (recents.isEmpty()) {
            final TextView empty = new TextView(this);
            empty.setText("暂无最近游玩记录。\n可前往「地图中心」浏览内置地图或导入外部 .w3x/.w3m 地图直接开玩。");
            empty.setTextColor(COL_TEXT_MUTED);
            empty.setTextSize(12f);
            empty.setPadding(0, dp(6), 0, dp(10));
            rightCard.addView(empty);
        } else {
            for (int i = 0; i < Math.min(3, recents.size()); i++) {
                final MapCatalog.MapEntry entry = recents.get(i);
                final LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(8), dp(6), dp(8), dp(6));
                row.setBackground(roundedBg(COL_CARD_ALT, COL_BORDER_SUBTLE, 8));

                final TextView nameTv = new TextView(this);
                nameTv.setText(entry.title);
                nameTv.setTextColor(COL_TEXT_PRIMARY);
                nameTv.setTextSize(12.5f);
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final Button playBtn = subtleGoldButton("▶ 开玩", new View.OnClickListener() {
                    @Override
                    public void onClick(final View v) {
                        forwardToGame(null, entry.relativePath);
                    }
                });
                row.addView(playBtn, new LinearLayout.LayoutParams(dp(64), dp(28)));
                rightCard.addView(row, marginBottom(dp(6)));
            }
        }

        final LinearLayout quickBtns = new LinearLayout(this);
        quickBtns.setOrientation(LinearLayout.HORIZONTAL);
        quickBtns.setPadding(0, dp(6), 0, 0);
        quickBtns.addView(subtleButton("🗺 打开地图中心", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                switchTab(TAB_MAPS);
            }
        }), weightedLp(dp(8)));
        quickBtns.addView(subtleButton("📖 导入说明", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                showImportGuideDialog();
            }
        }), weightedLp(0));
        rightCard.addView(quickBtns);

        split.addView(rightCard, weightedLp(0));
        col.addView(split);

        scroll.addView(col);
        return scroll;
    }

    // ==================== TAB 1: 地图中心 ====================

    private View buildMapsTab() {
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Filter Chips Row
        final LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        final int totalCount = allMaps.size();
        int meleeCount = 0, scenarioCount = 0, externalCount = 0, recentCount = 0;
        for (final MapCatalog.MapEntry entry : allMaps) {
            if (entry.category == MapCatalog.Category.OFFICIAL_MELEE) meleeCount++;
            else if (entry.category == MapCatalog.Category.OFFICIAL_SCENARIO) scenarioCount++;
            else if (entry.category == MapCatalog.Category.EXTERNAL) externalCount++;
            if (entry.recent) recentCount++;
        }
        chips.addView(filterChip("全部 (" + totalCount + ")", "ALL"));
        chips.addView(filterChip("官方对战 (" + meleeCount + ")", "MELEE"));
        chips.addView(filterChip("场景/战役 (" + scenarioCount + ")", "SCENARIO"));
        chips.addView(filterChip("外部导入 (" + externalCount + ")", "EXTERNAL"));
        chips.addView(filterChip("★ 最近 (" + recentCount + ")", "RECENT"));
        root.addView(chips, marginBottom(dp(10)));

        // Search + Import Bar
        final LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);

        final EditText search = new EditText(this);
        search.setHint("搜索地图标题或文件名...");
        search.setHintTextColor(COL_TEXT_MUTED);
        search.setTextColor(COL_TEXT_PRIMARY);
        search.setTextSize(13f);
        search.setSingleLine(true);
        search.setText(mapSearchQuery);
        search.setSelection(mapSearchQuery.length());
        search.setPadding(dp(12), dp(6), dp(12), dp(6));
        search.setBackground(roundedBg(COL_CARD, COL_BORDER_SUBTLE, 8));
        toolbar.addView(search, new LinearLayout.LayoutParams(0, dp(38), 1f));

        final Button importMapBtn = subtleGoldButton("➕ 导入地图 (.w3x/.w3m)", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                pickFilesForImport(REQ_IMPORT_MAP_FILES);
            }
        });
        final LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
        b1Lp.leftMargin = dp(8);
        toolbar.addView(importMapBtn, b1Lp);

        final Button importMapZipBtn = subtleButton("📦 导入地图ZIP", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                pickZipForImport(true);
            }
        });
        final LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
        b2Lp.leftMargin = dp(8);
        toolbar.addView(importMapZipBtn, b2Lp);

        root.addView(toolbar, marginBottom(dp(10)));

        // Split: Left Scrollable Map List (58%), Right Detail Card (42%)
        final LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        final ScrollView listScroll = new ScrollView(this);
        listScroll.setBackground(roundedBg(COL_CARD, COL_BORDER_SUBTLE, 10));
        listScroll.setPadding(dp(8), dp(8), dp(8), dp(8));
        final LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listScroll.addView(listContainer);

        final FrameLayout detailHost = new FrameLayout(this);

        final Runnable refreshListAndDetail = new Runnable() {
            @Override
            public void run() {
                populateMapList(listContainer, detailHost, this);
                renderMapDetail(detailHost, this);
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(final CharSequence s, final int start, final int count, final int after) {}
            @Override public void onTextChanged(final CharSequence s, final int start, final int before, final int count) {
                mapSearchQuery = s == null ? "" : s.toString().trim();
                refreshListAndDetail.run();
            }
            @Override public void afterTextChanged(final Editable s) {}
        });

        refreshListAndDetail.run();

        final LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 58f);
        leftLp.rightMargin = dp(10);
        split.addView(listScroll, leftLp);
        split.addView(detailHost, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 42f));

        root.addView(split, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void populateMapList(final LinearLayout listContainer, final FrameLayout detailHost, final Runnable refresh) {
        listContainer.removeAllViews();
        final List<MapCatalog.MapEntry> filtered = filterMaps();
        if (filtered.isEmpty()) {
            final TextView empty = new TextView(this);
            empty.setText(allMaps.isEmpty()
                    ? "当前目录暂无地图。\n点击上方「导入地图」添加 .w3x/.w3m，或在「导入导出」中导入含 Maps 目录的完整资源包。"
                    : "没有匹配当前筛选条件的地图。");
            empty.setTextColor(COL_TEXT_MUTED);
            empty.setTextSize(13f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(32), dp(16), dp(32));
            listContainer.addView(empty);
            return;
        }
        if (selectedMap == null || !filtered.contains(selectedMap)) {
            selectedMap = filtered.get(0);
        }
        for (final MapCatalog.MapEntry entry : filtered) {
            final boolean isSelected = selectedMap != null && selectedMap.relativePath.equals(entry.relativePath);
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackground(roundedBg(isSelected ? 0xFF212D44 : COL_CARD_ALT,
                    isSelected ? COL_GOLD : COL_BORDER_SUBTLE, 8));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    selectedMap = entry;
                    refresh.run();
                }
            });

            final LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);

            final TextView titleTv = new TextView(this);
            titleTv.setText((entry.recent ? "★ " : "") + entry.title);
            titleTv.setTextColor(isSelected ? COL_GOLD_LIGHT : COL_TEXT_PRIMARY);
            titleTv.setTextSize(13.5f);
            titleTv.setTypeface(Typeface.DEFAULT_BOLD);
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(titleTv);

            final String meta = entry.category.label
                    + (entry.maxPlayers > 0 ? " · " + entry.maxPlayers + "人" : "")
                    + " · " + GameStorage.formatBytes(entry.sizeBytes);
            final TextView subTv = new TextView(this);
            subTv.setText(meta);
            subTv.setTextColor(COL_TEXT_MUTED);
            subTv.setTextSize(11f);
            textCol.addView(subTv);
            row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView srcBadge = badge(entry.external ? "外部" : entry.versionBadge(),
                    entry.external ? 0xFF16324F : 0xFF2B2415,
                    entry.external ? COL_BLUE : COL_GOLD);
            row.addView(srcBadge);

            listContainer.addView(row, marginBottom(dp(6)));
        }
    }

    private void renderMapDetail(final FrameLayout detailHost, final Runnable refresh) {
        detailHost.removeAllViews();
        final LinearLayout box = card(COL_CARD, COL_GOLD_BORDER);
        box.setOrientation(LinearLayout.VERTICAL);

        if (selectedMap == null) {
            final TextView tv = new TextView(this);
            tv.setText("选择左侧地图查看详情并直接启动");
            tv.setTextColor(COL_TEXT_MUTED);
            tv.setGravity(Gravity.CENTER);
            box.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            detailHost.addView(box);
            return;
        }

        final MapCatalog.MapEntry map = selectedMap;
        final TextView titleTv = new TextView(this);
        titleTv.setText(map.title);
        titleTv.setTextColor(COL_GOLD_LIGHT);
        titleTv.setTextSize(16f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(titleTv);

        final LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setPadding(0, dp(6), 0, dp(10));
        badgeRow.addView(badge(map.external ? "外部导入地图" : "魔兽官方内置",
                map.external ? 0xFF16324F : 0xFF2B2415,
                map.external ? COL_BLUE : COL_GOLD));
        final TextView verBadge = badge(map.expansion ? "冰封王座 (.w3x)" : "混乱之治 (.w3m)", 0xFF1F2A3E, COL_TEXT_SECONDARY);
        final LinearLayout.LayoutParams vbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vbLp.leftMargin = dp(6);
        badgeRow.addView(verBadge, vbLp);
        box.addView(badgeRow);

        box.addView(infoLine("文件名", map.fileName));
        box.addView(infoLine("支持人数", map.maxPlayers > 0 ? ("最多 " + map.maxPlayers + " 人") : "未知 / 自定义"));
        box.addView(infoLine("文件大小", GameStorage.formatBytes(map.sizeBytes)));
        box.addView(infoLine("相对路径", map.relativePath));

        box.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        final Button launchMapBtn = primaryGoldButton("▶  直接启动此地图", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                forwardToGame(null, map.relativePath);
            }
        });
        box.addView(launchMapBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        if (map.external) {
            final LinearLayout manageRow = new LinearLayout(this);
            manageRow.setOrientation(LinearLayout.HORIZONTAL);
            manageRow.setPadding(0, dp(8), 0, 0);
            manageRow.addView(subtleButton("📤 导出地图", new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    pendingExportSingleMap = map;
                    final Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/octet-stream");
                    intent.putExtra(Intent.EXTRA_TITLE, map.fileName);
                    startActivityForResult(intent, REQ_EXPORT_SINGLE_MAP);
                }
            }), weightedLp(dp(8)));
            manageRow.addView(dangerButton("🗑 删除地图", new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    confirmDeleteExternalMap(map);
                }
            }), weightedLp(0));
            box.addView(manageRow);
        } else {
            final TextView hint = new TextView(this);
            hint.setText("官方内置地图受保护，防止误删");
            hint.setTextColor(COL_TEXT_MUTED);
            hint.setTextSize(11f);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, dp(8), 0, 0);
            box.addView(hint);
        }

        detailHost.addView(box, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private List<MapCatalog.MapEntry> filterMaps() {
        final List<MapCatalog.MapEntry> out = new ArrayList<>();
        final String q = mapSearchQuery.toLowerCase(Locale.ROOT);
        for (final MapCatalog.MapEntry entry : allMaps) {
            if ("MELEE".equals(mapFilter) && entry.category != MapCatalog.Category.OFFICIAL_MELEE) continue;
            if ("SCENARIO".equals(mapFilter) && entry.category != MapCatalog.Category.OFFICIAL_SCENARIO) continue;
            if ("EXTERNAL".equals(mapFilter) && entry.category != MapCatalog.Category.EXTERNAL) continue;
            if ("RECENT".equals(mapFilter) && !entry.recent) continue;
            if (!q.isEmpty()
                    && !entry.title.toLowerCase(Locale.ROOT).contains(q)
                    && !entry.fileName.toLowerCase(Locale.ROOT).contains(q)
                    && !entry.relativePath.toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            out.add(entry);
        }
        return out;
    }

    // ==================== TAB 2: 资源导入导出 ====================

    private View buildTransferTab() {
        final ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Primary Import ZIP Card
        final LinearLayout zipCard = card(0xFF172236, COL_GOLD);
        zipCard.setOrientation(LinearLayout.HORIZONTAL);
        zipCard.setGravity(Gravity.CENTER_VERTICAL);

        final LinearLayout zipText = new LinearLayout(this);
        zipText.setOrientation(LinearLayout.VERTICAL);
        final TextView zt = new TextView(this);
        zt.setText("📥  一键导入 ZIP 资源包（推荐）");
        zt.setTextColor(COL_GOLD_LIGHT);
        zt.setTextSize(16f);
        zt.setTypeface(Typeface.DEFAULT_BOLD);
        zipText.addView(zt);

        final TextView zs = new TextView(this);
        zs.setText("选择完整魔兽资源包 / 地图包 / 自定义模型材质包 / 存档备份 ZIP。\n自动剥离外层目录、自动规范 MPQ 大小写、自动过滤无用 .exe/.dll，解压完成直接开玩。");
        zs.setTextColor(COL_TEXT_SECONDARY);
        zs.setTextSize(12f);
        zs.setPadding(0, dp(4), 0, 0);
        zipText.addView(zs);
        zipCard.addView(zipText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Button importZipBtn = primaryGoldButton("选择 ZIP 导入", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                pickZipForImport(false);
            }
        });
        final LinearLayout.LayoutParams zbLp = new LinearLayout.LayoutParams(dp(136), dp(42));
        zbLp.leftMargin = dp(12);
        zipCard.addView(importZipBtn, zbLp);
        col.addView(zipCard, marginBottom(dp(12)));

        // Action Row: Export Backup + Import Individual Files
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        final LinearLayout exportCard = card(COL_CARD, COL_BORDER_SUBTLE);
        exportCard.setOrientation(LinearLayout.VERTICAL);
        exportCard.addView(sectionHeader("📤 导出备份为 ZIP"));
        final TextView expDesc = new TextView(this);
        expDesc.setText("自由勾选导出：存档、触控键位、外部导入地图、自定义模型材质或完整核心 MPQ，方便换机与分享。");
        expDesc.setTextColor(COL_TEXT_SECONDARY);
        expDesc.setTextSize(12f);
        expDesc.setPadding(0, 0, 0, dp(10));
        exportCard.addView(expDesc);
        exportCard.addView(subtleGoldButton("配置并导出 ZIP", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                showExportOptionsDialog();
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
        row.addView(exportCard, weightedLp(dp(10)));

        final LinearLayout singleCard = card(COL_CARD, COL_BORDER_SUBTLE);
        singleCard.setOrientation(LinearLayout.VERTICAL);
        singleCard.addView(sectionHeader("📄 单独补导文件"));
        final TextView singleDesc = new TextView(this);
        singleDesc.setText("支持单选或多选导入单个 .mpq 核心包、.w3x/.w3m 地图、.w3n 自定义战役或 .wsm 存档文件。");
        singleDesc.setTextColor(COL_TEXT_SECONDARY);
        singleDesc.setTextSize(12f);
        singleDesc.setPadding(0, 0, 0, dp(10));
        singleCard.addView(singleDesc);
        singleCard.addView(subtleButton("选择单个/多个文件", new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                pickFilesForImport(REQ_IMPORT_SINGLE_FILES);
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));
        row.addView(singleCard, weightedLp(0));
        col.addView(row, marginBottom(dp(12)));

        // Built-in Guide Card
        final LinearLayout guideCard = card(COL_CARD, COL_BORDER_SUBTLE);
        guideCard.setOrientation(LinearLayout.VERTICAL);
        guideCard.addView(sectionHeader("📖 导入包内容说明（不需要导入驱动！）"));
        final TextView guideText = new TextView(this);
        guideText.setText(
                "• 【已内置，无需导入】游戏引擎、OpenGL ES 3.0 渲染器、StormLib/FreeType 驱动均已内置在 APK 中。\n"
                + "• 【必需放入 ZIP】电脑版魔兽 III 的 4 个核心文件：war3.mpq、War3x.mpq、War3xLocal.mpq、war3patch.mpq。\n"
                + "• 【可选一并打包】Maps/（对战与 RPG 地图）、Campaigns/（战役）、Models/Textures/UI/Fonts/Sound/（高清模型材质与字体）、Save/（存档）、controls/（触控键位）。\n"
                + "• 【自动过滤】电脑版的 War3.exe、Game.dll、Storm.dll 等无用程序文件会自动跳过，不占手机空间。");
        guideText.setTextColor(COL_TEXT_SECONDARY);
        guideText.setTextSize(12f);
        guideText.setLineSpacing(dp(3), 1f);
        guideCard.addView(guideText);
        col.addView(guideCard);

        scroll.addView(col);
        return scroll;
    }

    // ==================== TAB 3: 存储与启动设置 ====================

    private View buildStorageTab() {
        final ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Storage Summary Card
        final LinearLayout storageCard = card(COL_CARD, COL_BORDER_SUBTLE);
        storageCard.setOrientation(LinearLayout.VERTICAL);
        storageCard.addView(sectionHeader("存储目录与空间占用"));

        final TextView pathTv = new TextView(this);
        pathTv.setText("当前游戏数据目录：" + report.gameDir.getAbsolutePath());
        pathTv.setTextColor(COL_TEXT_MUTED);
        pathTv.setTextSize(11.5f);
        pathTv.setPadding(0, 0, 0, dp(10));
        storageCard.addView(pathTv);

        final long totalUsed = Math.max(1L, report.coreBytes + report.builtinMapBytes
                + report.externalMapBytes + report.customAssetBytes + report.saveBytes + report.controlBytes);
        storageCard.addView(storageBarRow("核心 MPQ (" + report.presentCoreCount + "/4)", report.coreBytes, totalUsed, COL_GOLD));
        storageCard.addView(storageBarRow("官方内置地图 (" + report.builtinMapCount + " 张)", report.builtinMapBytes, totalUsed, COL_GREEN));
        storageCard.addView(storageBarRow("外部导入地图 (" + report.externalMapCount + " 张)", report.externalMapBytes, totalUsed, COL_BLUE));
        storageCard.addView(storageBarRow("自定义模型/材质/字体 (" + report.customAssetCount + " 项)", report.customAssetBytes, totalUsed, COL_AMBER));
        storageCard.addView(storageBarRow("游戏存档与按键配置 (" + (report.saveCount + report.controlCount) + " 项)",
                report.saveBytes + report.controlBytes, totalUsed, 0xFFB084F7));
        col.addView(storageCard, marginBottom(dp(12)));

        // Startup Preference Card
        final LinearLayout prefCard = card(COL_CARD, COL_BORDER_SUBTLE);
        prefCard.setOrientation(LinearLayout.HORIZONTAL);
        prefCard.setGravity(Gravity.CENTER_VERTICAL);

        final LinearLayout prefText = new LinearLayout(this);
        prefText.setOrientation(LinearLayout.VERTICAL);
        final TextView pt = new TextView(this);
        pt.setText("资源就绪时下次自动直接进入游戏");
        pt.setTextColor(COL_TEXT_PRIMARY);
        pt.setTextSize(14f);
        pt.setTypeface(Typeface.DEFAULT_BOLD);
        prefText.addView(pt);

        final TextView ps = new TextView(this);
        ps.setText("开启后下次打开应用将跳过启动器直接进入游戏；仍可在游戏内悬浮抽屉点「返回启动器」随时回来管理。");
        ps.setTextColor(COL_TEXT_MUTED);
        ps.setTextSize(11.5f);
        prefText.addView(ps);
        prefCard.addView(prefText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch autoSwitch = new Switch(this);
        autoSwitch.setChecked(GameStorage.isAutoLaunchEnabled(this));
        autoSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            GameStorage.setAutoLaunchEnabled(LauncherActivity.this, isChecked);
            Toast.makeText(LauncherActivity.this, isChecked ? "已开启自动直进游戏" : "已恢复显示启动器主菜单", Toast.LENGTH_SHORT).show();
        });
        prefCard.addView(autoSwitch);
        col.addView(prefCard, marginBottom(dp(12)));

        // Maintenance Actions
        final LinearLayout cleanCard = card(COL_CARD, COL_BORDER_SUBTLE);
        cleanCard.setOrientation(LinearLayout.VERTICAL);
        cleanCard.addView(sectionHeader("维护与安全清理（均不删除玩家存档）"));

        final LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.addView(subtleButton("清理临时文件", v -> {
            final int n = GameStorage.clearTempFiles(LauncherActivity.this);
            Toast.makeText(LauncherActivity.this, "已清理 " + n + " 个临时文件", Toast.LENGTH_SHORT).show();
            reloadDataAndRender();
        }), weightedLp(dp(8)));
        btnRow.addView(subtleButton("清空外部地图", v -> confirmAction("清空外部导入地图",
                "确定删除 Maps/Download 下的全部外部导入地图吗？官方内置地图与存档不受影响。", () -> {
                    final int n = GameStorage.clearExternalMaps(LauncherActivity.this);
                    Toast.makeText(LauncherActivity.this, "已删除 " + n + " 张外部地图", Toast.LENGTH_SHORT).show();
                    reloadDataAndRender();
                })), weightedLp(dp(8)));
        btnRow.addView(subtleButton("清理自定义资源", v -> confirmAction("清理自定义模型/材质",
                "确定清理 Models/Textures/UI/Fonts 等自定义覆盖资源吗？", () -> {
                    final int n = GameStorage.clearCustomAssets(LauncherActivity.this);
                    Toast.makeText(LauncherActivity.this, "已清理 " + n + " 个自定义文件", Toast.LENGTH_SHORT).show();
                    reloadDataAndRender();
                })), weightedLp(dp(8)));
        btnRow.addView(dangerButton("重置游戏数据", v -> confirmAction("重置全部游戏数据",
                "将清空 War3 目录下的 MPQ 与地图（保留 Save 存档与触控键位），需要重新导入资源包。确定继续？", () -> {
                    GameStorage.resetGameData(LauncherActivity.this);
                    Toast.makeText(LauncherActivity.this, "游戏数据已重置（存档已保留）", Toast.LENGTH_LONG).show();
                    reloadDataAndRender();
                })), weightedLp(0));
        cleanCard.addView(btnRow);
        col.addView(cleanCard);

        scroll.addView(col);
        return scroll;
    }

    // ==================== SAF Pickers & Async Workers ====================

    private void pickZipForImport(final boolean mapsOnly) {
        final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        startActivityForResult(intent, mapsOnly ? REQ_IMPORT_MAP_ZIP : REQ_IMPORT_FULL_ZIP);
    }

    private void pickFilesForImport(final int requestCode) {
        final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.setType("*/*");
        startActivityForResult(intent, requestCode);
    }

    private void showExportOptionsDialog() {
        final ResourcePackageExporter.ExportOptions opts = new ResourcePackageExporter.ExportOptions();
        final LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(12), dp(20), dp(6));

        final CheckBox cbSaves = new CheckBox(this);
        cbSaves.setText("游戏存档 (" + report.saveCount + " 个，约 " + GameStorage.formatBytes(report.saveBytes) + ")");
        cbSaves.setChecked(true);
        panel.addView(cbSaves);

        final CheckBox cbControls = new CheckBox(this);
        cbControls.setText("触控按键方案 (" + report.controlCount + " 个，约 " + GameStorage.formatBytes(report.controlBytes) + ")");
        cbControls.setChecked(true);
        panel.addView(cbControls);

        final CheckBox cbMaps = new CheckBox(this);
        cbMaps.setText("外部导入地图 (" + report.externalMapCount + " 张，约 " + GameStorage.formatBytes(report.externalMapBytes) + ")");
        cbMaps.setChecked(report.externalMapCount > 0);
        panel.addView(cbMaps);

        final CheckBox cbAssets = new CheckBox(this);
        cbAssets.setText("自定义模型/材质/字体 (" + report.customAssetCount + " 项，约 " + GameStorage.formatBytes(report.customAssetBytes) + ")");
        cbAssets.setChecked(false);
        panel.addView(cbAssets);

        final CheckBox cbCore = new CheckBox(this);
        cbCore.setText("完整核心 MPQ (" + report.presentCoreCount + "/4，约 " + GameStorage.formatBytes(report.coreBytes) + "，体积较大)");
        cbCore.setChecked(false);
        panel.addView(cbCore);

        new AlertDialog.Builder(this)
                .setTitle("选择导出备份内容")
                .setView(panel)
                .setPositiveButton("下一步：选择保存位置", (dialog, which) -> {
                    opts.includeSaves = cbSaves.isChecked();
                    opts.includeControls = cbControls.isChecked();
                    opts.includeExternalMaps = cbMaps.isChecked();
                    opts.includeCustomAssets = cbAssets.isChecked();
                    opts.includeCoreMpqs = cbCore.isChecked();
                    if (!opts.hasAny()) {
                        Toast.makeText(LauncherActivity.this, "请至少勾选一项导出内容", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    pendingExportOptions = opts;
                    final Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/zip");
                    intent.putExtra(Intent.EXTRA_TITLE, ResourcePackageExporter.defaultBackupFileName());
                    startActivityForResult(intent, REQ_EXPORT_BACKUP_ZIP);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override
    protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        if (requestCode == REQ_IMPORT_FULL_ZIP || requestCode == REQ_IMPORT_MAP_ZIP) {
            final Uri uri = data.getData();
            if (uri != null) {
                runZipImport(uri, requestCode == REQ_IMPORT_MAP_ZIP);
            }
        } else if (requestCode == REQ_IMPORT_SINGLE_FILES || requestCode == REQ_IMPORT_MAP_FILES) {
            final List<Uri> uris = extractUris(data);
            if (!uris.isEmpty()) {
                runSingleFilesImport(uris);
            }
        } else if (requestCode == REQ_EXPORT_BACKUP_ZIP) {
            final Uri uri = data.getData();
            if (uri != null && pendingExportOptions != null) {
                runZipExport(uri, pendingExportOptions);
            }
        } else if (requestCode == REQ_EXPORT_SINGLE_MAP) {
            final Uri uri = data.getData();
            if (uri != null && pendingExportSingleMap != null) {
                runSingleMapExport(pendingExportSingleMap, uri);
            }
        }
    }

    private List<Uri> extractUris(final Intent data) {
        final List<Uri> uris = new ArrayList<>();
        final ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                final Uri u = clip.getItemAt(i).getUri();
                if (u != null) uris.add(u);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        return uris;
    }

    private void runZipImport(final Uri uri, final boolean mapsOnly) {
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        final ProgressUI ui = showProgressDialog(mapsOnly ? "正在导入地图 ZIP..." : "正在解压资源包 ZIP...", cancelFlag);
        final long startMs = System.currentTimeMillis();

        ioExecutor.execute(() -> {
            try {
                final ResourcePackageImporter.ImportSummary summary = ResourcePackageImporter.importZip(
                        LauncherActivity.this, uri, mapsOnly, cancelFlag,
                        (file, done, total, files) -> runOnUiThread(() -> ui.update(file, done, total, files, startMs)));
                runOnUiThread(() -> {
                    ui.dismiss();
                    reloadDataAndRender();
                    showImportSummaryDialog(summary);
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    ui.dismiss();
                    reloadDataAndRender();
                    new AlertDialog.Builder(LauncherActivity.this)
                            .setTitle("导入失败")
                            .setMessage(e.getMessage() == null ? e.toString() : e.getMessage())
                            .setPositiveButton("确定", null)
                            .show();
                });
            }
        });
    }

    private void runSingleFilesImport(final List<Uri> uris) {
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        final ProgressUI ui = showProgressDialog("正在导入文件 (" + uris.size() + " 个)...", cancelFlag);
        final long startMs = System.currentTimeMillis();

        ioExecutor.execute(() -> {
            try {
                final ResourcePackageImporter.ImportSummary summary = ResourcePackageImporter.importSingleFiles(
                        LauncherActivity.this, uris, cancelFlag,
                        (file, done, total, files) -> runOnUiThread(() -> ui.update(file, done, total, files, startMs)));
                runOnUiThread(() -> {
                    ui.dismiss();
                    reloadDataAndRender();
                    showImportSummaryDialog(summary);
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    ui.dismiss();
                    reloadDataAndRender();
                    new AlertDialog.Builder(LauncherActivity.this)
                            .setTitle("导入失败")
                            .setMessage(e.getMessage() == null ? e.toString() : e.getMessage())
                            .setPositiveButton("确定", null)
                            .show();
                });
            }
        });
    }

    private void runZipExport(final Uri destUri, final ResourcePackageExporter.ExportOptions opts) {
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        final ProgressUI ui = showProgressDialog("正在打包导出 ZIP...", cancelFlag);
        final long startMs = System.currentTimeMillis();

        ioExecutor.execute(() -> {
            try {
                final ResourcePackageExporter.ExportSummary summary = ResourcePackageExporter.exportZip(
                        LauncherActivity.this, destUri, opts, cancelFlag,
                        (file, done, total, files) -> runOnUiThread(() -> ui.update(file, done, total, files, startMs)));
                runOnUiThread(() -> {
                    ui.dismiss();
                    new AlertDialog.Builder(LauncherActivity.this)
                            .setTitle(summary.cancelled ? "已取消导出" : "导出完成")
                            .setMessage("已打包文件数：" + summary.fileCount + "\n数据大小：" + GameStorage.formatBytes(summary.bytesWritten))
                            .setPositiveButton("确定", null)
                            .show();
                });
            } catch (final Exception e) {
                runOnUiThread(() -> {
                    ui.dismiss();
                    new AlertDialog.Builder(LauncherActivity.this)
                            .setTitle("导出失败")
                            .setMessage(e.getMessage() == null ? e.toString() : e.getMessage())
                            .setPositiveButton("确定", null)
                            .show();
                });
            }
        });
    }

    private void runSingleMapExport(final MapCatalog.MapEntry map, final Uri destUri) {
        ioExecutor.execute(() -> {
            try {
                ResourcePackageExporter.exportSingleFile(LauncherActivity.this, map.file, destUri);
                runOnUiThread(() -> Toast.makeText(LauncherActivity.this, "已导出地图: " + map.fileName, Toast.LENGTH_LONG).show());
            } catch (final Exception e) {
                runOnUiThread(() -> Toast.makeText(LauncherActivity.this, "导出失败: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showImportSummaryDialog(final ResourcePackageImporter.ImportSummary s) {
        final StringBuilder msg = new StringBuilder();
        if (s.cancelled) {
            msg.append("导入已中途取消（已写入的完整文件已保留，临时文件已清理）。\n\n");
        }
        msg.append("核心 MPQ：").append(s.coreMpqs).append(" 个\n");
        msg.append("地图 (.w3x/.w3m)：").append(s.maps).append(" 张\n");
        if (s.campaigns > 0) msg.append("自定义战役 (.w3n)：").append(s.campaigns).append(" 个\n");
        if (s.customAssets > 0) msg.append("自定义模型/材质/字体：").append(s.customAssets).append(" 个\n");
        if (s.saves > 0) msg.append("游戏存档：").append(s.saves).append(" 个\n");
        if (s.controls > 0) msg.append("触控按键配置：").append(s.controls).append(" 个\n");
        if (s.skippedPcFiles > 0) msg.append("已自动跳过 PC 无用文件：").append(s.skippedPcFiles).append(" 个\n");
        msg.append("累计写入：").append(GameStorage.formatBytes(s.bytesWritten));

        final AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(s.cancelled ? "导入已取消" : (s.totalImported() > 0 ? "导入完成" : "未找到可导入内容"))
                .setMessage(msg.toString())
                .setPositiveButton("确定", null);
        if (!s.cancelled && report.ready && s.importedMapRelPaths.size() == 1) {
            final String rel = s.importedMapRelPaths.get(0);
            builder.setNeutralButton("立即启动该地图", (d, w) -> forwardToGame(null, rel));
        }
        builder.show();
    }

    private void showImportGuideDialog() {
        new AlertDialog.Builder(this)
                .setTitle("资源包导入说明")
                .setMessage(
                        "1. 不需要导入任何驱动或电脑 EXE/DLL\n"
                        + "本应用已内置 OpenGL ES 3.0 引擎与 StormLib 原生库。\n\n"
                        + "2. 必须导入的 4 个核心文件\n"
                        + "请从电脑版《魔兽争霸 III》(1.24e/1.26/1.27) 目录打包以下 4 个 MPQ 为 .zip：\n"
                        + "  • war3.mpq（混乱之治本体）\n"
                        + "  • War3x.mpq（冰封王座资料片）\n"
                        + "  • War3xLocal.mpq（中文语言包）\n"
                        + "  • war3patch.mpq（官方补丁）\n\n"
                        + "3. 可选一并打包的内容\n"
                        + "  • Maps/（内置对战图或第三方 RPG 地图）\n"
                        + "  • Campaigns/（自定义战役 .w3n）\n"
                        + "  • Models/、Textures/、UI/、Fonts/、Sound/（自定义高清模型与材质）\n"
                        + "  • Save/（游戏存档）与 controls/（触控键位）\n\n"
                        + "即使直接把整个魔兽文件夹压缩成 ZIP，导入时也会自动剥离外层文件夹并跳过 .exe/.dll。")
                .setPositiveButton("我知道了", null)
                .show();
    }

    private void confirmDeleteExternalMap(final MapCatalog.MapEntry map) {
        confirmAction("删除外部地图", "确定删除外部地图「" + map.title + "」(" + map.fileName + ") 吗？", () -> {
            if (map.file.delete()) {
                selectedMap = null;
                Toast.makeText(LauncherActivity.this, "已删除: " + map.fileName, Toast.LENGTH_SHORT).show();
                reloadDataAndRender();
            } else {
                Toast.makeText(LauncherActivity.this, "删除失败", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void confirmAction(final String title, final String message, final Runnable onConfirm) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("确定", (d, w) -> onConfirm.run())
                .setNegativeButton("取消", null)
                .show();
    }

    private static final class ProgressUI {
        final AlertDialog dialog;
        final TextView fileTv;
        final TextView statsTv;
        final ProgressBar bar;

        ProgressUI(final AlertDialog dialog, final TextView fileTv, final TextView statsTv, final ProgressBar bar) {
            this.dialog = dialog;
            this.fileTv = fileTv;
            this.statsTv = statsTv;
            this.bar = bar;
        }

        void update(final String currentFile, final long done, final long total, final int files, final long startMs) {
            fileTv.setText("当前文件：" + currentFile);
            final long elapsedMs = Math.max(1L, System.currentTimeMillis() - startMs);
            final double mbPerSec = (done / (1024.0 * 1024.0)) / (elapsedMs / 1000.0);
            if (total > 0) {
                bar.setIndeterminate(false);
                final int pct = (int) Math.min(100L, (done * 100L) / total);
                bar.setProgress(pct);
                statsTv.setText(String.format(Locale.ROOT, "%d%%  ·  %s / %s  ·  %.1f MB/s  ·  已处理 %d 个",
                        pct, GameStorage.formatBytes(done), GameStorage.formatBytes(total), mbPerSec, files));
            } else {
                bar.setIndeterminate(true);
                statsTv.setText(String.format(Locale.ROOT, "%s  ·  %.1f MB/s  ·  已处理 %d 个",
                        GameStorage.formatBytes(done), mbPerSec, files));
            }
        }

        void dismiss() {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
        }
    }

    private ProgressUI showProgressDialog(final String title, final AtomicBoolean cancelFlag) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(10));

        final TextView fileTv = new TextView(this);
        fileTv.setText("正在扫描并准备文件...");
        fileTv.setSingleLine(true);
        fileTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        box.addView(fileTv);

        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        final LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(10);
        barLp.bottomMargin = dp(8);
        box.addView(bar, barLp);

        final TextView statsTv = new TextView(this);
        statsTv.setText("请勿退出应用...");
        statsTv.setTextSize(12f);
        box.addView(statsTv);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("取消", (d, w) -> cancelFlag.set(true))
                .create();
        dialog.show();
        return new ProgressUI(dialog, fileTv, statsTv, bar);
    }

    // ==================== UI Helpers ====================

    private List<MapCatalog.MapEntry> collectRecentMapEntries() {
        final List<String> recentPaths = GameStorage.getRecentMaps(this);
        final List<MapCatalog.MapEntry> result = new ArrayList<>();
        for (final String rel : recentPaths) {
            for (final MapCatalog.MapEntry entry : allMaps) {
                if (entry.relativePath.equals(rel)) {
                    result.add(entry);
                    break;
                }
            }
        }
        return result;
    }

    private View filterChip(final String label, final String key) {
        final boolean active = key.equals(mapFilter);
        final TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(active ? COL_GOLD_LIGHT : COL_TEXT_SECONDARY);
        tv.setPadding(dp(12), dp(6), dp(12), dp(6));
        tv.setBackground(roundedBg(active ? 0xFF23304A : COL_CARD, active ? COL_GOLD : COL_BORDER_SUBTLE, 16));
        tv.setOnClickListener(v -> {
            mapFilter = key;
            renderActiveTab();
        });
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View statTile(final String label, final String value, final int accent, final View.OnClickListener onClick) {
        final LinearLayout tile = card(COL_CARD, COL_BORDER_SUBTLE);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(10), dp(10), dp(10), dp(10));
        tile.setOnClickListener(onClick);

        final TextView valTv = new TextView(this);
        valTv.setText(value);
        valTv.setTextColor(accent);
        valTv.setTextSize(20f);
        valTv.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(valTv);

        final TextView lblTv = new TextView(this);
        lblTv.setText(label);
        lblTv.setTextColor(COL_TEXT_SECONDARY);
        lblTv.setTextSize(11.5f);
        tile.addView(lblTv);
        return tile;
    }

    private View storageBarRow(final String label, final long bytes, final long total, final int color) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(4), 0, dp(6));

        final LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        final TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(COL_TEXT_PRIMARY);
        l.setTextSize(12.5f);
        top.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView r = new TextView(this);
        r.setText(GameStorage.formatBytes(bytes));
        r.setTextColor(COL_TEXT_SECONDARY);
        r.setTextSize(12f);
        top.addView(r);
        row.addView(top);

        final FrameLayout track = new FrameLayout(this);
        track.setBackground(roundedBg(0xFF0E1420, COL_BORDER_SUBTLE, 4));
        final View fill = new View(this);
        fill.setBackground(roundedBg(color, color, 4));
        final float ratio = bytes <= 0 ? 0f : Math.max(0.02f, Math.min(1f, (float) bytes / (float) total));
        final LinearLayout barHolder = new LinearLayout(this);
        barHolder.setOrientation(LinearLayout.HORIZONTAL);
        barHolder.addView(fill, new LinearLayout.LayoutParams(0, dp(6), ratio));
        barHolder.addView(new View(this), new LinearLayout.LayoutParams(0, dp(6), Math.max(0.001f, 1f - ratio)));
        track.addView(barHolder);

        final LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        trackLp.topMargin = dp(4);
        row.addView(track, trackLp);
        return row;
    }

    private View infoLine(final String key, final String value) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        final TextView k = new TextView(this);
        k.setText(key + "：");
        k.setTextColor(COL_TEXT_MUTED);
        k.setTextSize(12f);
        row.addView(k);
        final TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(COL_TEXT_PRIMARY);
        v.setTextSize(12f);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private TextView sectionHeader(final String text) {
        final TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COL_GOLD_LIGHT);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private LinearLayout card(final int fillColor, final int strokeColor) {
        final LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.setBackground(roundedBg(fillColor, strokeColor, 12));
        return box;
    }

    private TextView badge(final String text, final int bgColor, final int textColor) {
        final TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(8), dp(2), dp(8), dp(2));
        tv.setBackground(roundedBg(bgColor, textColor, 10));
        return tv;
    }

    private Button primaryGoldButton(final String text, final View.OnClickListener onClick) {
        final Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextColor(0xFF141008);
        btn.setTextSize(14f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        final GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFE6BE62, 0xFFB8862D});
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), COL_GOLD_LIGHT);
        btn.setBackground(bg);
        btn.setOnClickListener(onClick);
        return btn;
    }

    private Button subtleGoldButton(final String text, final View.OnClickListener onClick) {
        final Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextColor(COL_GOLD_LIGHT);
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(12), 0, dp(12), 0);
        btn.setBackground(roundedBg(0xFF232C3F, COL_GOLD, 8));
        btn.setOnClickListener(onClick);
        return btn;
    }

    private Button subtleButton(final String text, final View.OnClickListener onClick) {
        final Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextColor(COL_TEXT_PRIMARY);
        btn.setTextSize(12.5f);
        btn.setPadding(dp(12), 0, dp(12), 0);
        btn.setBackground(roundedBg(COL_CARD_ALT, COL_BORDER_SUBTLE, 8));
        btn.setOnClickListener(onClick);
        return btn;
    }

    private Button dangerButton(final String text, final View.OnClickListener onClick) {
        final Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextColor(COL_RED);
        btn.setTextSize(12.5f);
        btn.setPadding(dp(12), 0, dp(12), 0);
        btn.setBackground(roundedBg(0xFF2A161A, COL_RED, 8));
        btn.setOnClickListener(onClick);
        return btn;
    }

    private GradientDrawable roundedBg(final int fill, final int stroke, final int radiusDp) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private View divider(final int color, final int heightPx) {
        final View v = new View(this);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx));
        return v;
    }

    private View verticalDivider(final int color, final int widthPx) {
        final View v = new View(this);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    private LinearLayout.LayoutParams marginBottom(final int px) {
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px;
        return lp;
    }

    private LinearLayout.LayoutParams weightedLp(final int rightMarginPx) {
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = rightMarginPx;
        return lp;
    }

    private int dp(final int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
