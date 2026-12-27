package com.inkos.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int SCREEN_HOME = 0;
    private static final int SCREEN_APPS = 1;
    private static final int SCREEN_CFG = 2;
    private static final int SCREEN_NOTIFS = 3;
    private static final int SCREEN_RECENT = 4;
    private static final int APPS_PER_PAGE = 8;

    private InkPrefs prefs;
    private List<AppRepository.AppItem> allApps = new ArrayList<>();
    private final Map<String, AppRepository.AppItem> appMap = new HashMap<>();

    private int currentScreen = SCREEN_HOME;
    private int currentPage = 0;
    private String drawerQuery = "";
    private int batteryPct = -1;
    private boolean torchOn = false;

    // Theme colors
    private int colBg = Color.WHITE;
    private int colFg = Color.BLACK;
    private int colMuted = 0xFF555555;
    private int colDim = 0xFFCCCCCC;

    // Root & screen containers
    private FrameLayout rootFrame;
    private LinearLayout scrHome, scrApps, scrCfg, scrNotifs, scrRecent, scrPause;

    // Home views
    private LinearLayout homeStatusBar, clockBlock, homeList, homeNav;
    private TextView tvHomeNet, tvHomeNotifPill, tvHomeInvPill, tvHomeBat, tvClockTime, tvClockDate, tvPinnedTitle, tvPinnedHint;
    private View homeDiv1, homeDiv2;
    private TextView[] homeNavBtns = new TextView[5];

    // Apps views
    private LinearLayout appsTopBar, searchBox, drawerList, azRail, appsPager;
    private TextView tvAppsTitle, btnAppsClose, tvSearchPrompt, tvPageLabel, btnPrevPage, btnNextPage;
    private EditText etFilter;
    private View appsDiv1, appsDiv2;

    // Notifs views
    private LinearLayout notifsTopBar, notifsList, notifsNav;
    private TextView tvNotifsTitle, btnNotifsClear, btnNotifsClose;
    private View notifsDiv1, notifsDiv2;
    private TextView[] notifsNavBtns = new TextView[5];

    // Recent views
    private LinearLayout recentTopBar, recentList, recentNav;
    private TextView tvRecentTitle, btnRecentClose, tvRecentSubL, tvRecentSubR;
    private View recentDiv1, recentDiv2;
    private TextView[] recentNavBtns = new TextView[5];

    // Settings views
    private LinearLayout cfgTopBar, cfgList, cfgNav, toolsRow;
    private TextView tvCfgTitle, btnCfgDone, btnSetDefault, tvToolsLabel;
    private TextView btnToolLock, btnToolTorch, btnToolWifi, btnToolBt, btnToolRing;
    private TextView tvCfgThemeVal, tvCfgStatusVal, tvCfgNavVal, tvCfgIconsVal, tvCfgClockVal, tvCfgSlotsVal, tvCfgHiddenVal, tvCfgLockVal;
    private LinearLayout rowCfgTheme, rowCfgStatus, rowCfgNav, rowCfgIcons, rowCfgClock, rowCfgSlots, rowCfgHidden, rowCfgLock;
    private View cfgDiv1, cfgDiv2;
    private TextView[] cfgNavBtns = new TextView[5];

    // Mindful pause views
    private LinearLayout pauseTopBar, pauseBox;
    private TextView tvPauseTitle, tvPauseSec, tvPauseAppTitle, tvPauseBody, btnPauseHome, btnPauseContinue;
    private String pendingPausePkg = null;
    private int pauseCountdown = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable pauseTick = new Runnable() {
        @Override
        public void run() {
            if (scrPause.getVisibility() != View.VISIBLE) return;
            if (pauseCountdown > 0) {
                tvPauseSec.setText(pauseCountdown + "s");
                btnPauseContinue.setText("[ WAIT " + pauseCountdown + "s ]");
                btnPauseContinue.setEnabled(false);
                btnPauseContinue.setAlpha(0.5f);
                pauseCountdown--;
                handler.postDelayed(this, 1000);
            } else {
                tvPauseSec.setText("READY");
                btnPauseContinue.setText("[ CONTINUE ANYWAY ]");
                btnPauseContinue.setEnabled(true);
                btnPauseContinue.setAlpha(1.0f);
            }
        }
    };

    private final BroadcastReceiver sysReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String act = intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(act)) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) {
                    batteryPct = (level * 100) / scale;
                }
                updateStatusAndClock();
            } else if (Intent.ACTION_TIME_TICK.equals(act) || Intent.ACTION_TIME_CHANGED.equals(act)) {
                updateStatusAndClock();
            } else if (InkNotificationListener.ACTION_NOTIFS_UPDATED.equals(act)) {
                updateNotifIndicators();
                if (currentScreen == SCREEN_NOTIFS) {
                    renderNotifs();
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new InkPrefs(this);
        buildUi();
        setContentView(rootFrame);
        reloadApps();
        applyThemeAndRender();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        closePause();
        switchScreen(SCREEN_HOME);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(InkNotificationListener.ACTION_NOTIFS_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(sysReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(sysReceiver, filter);
        }

        reloadApps();
        updateStatusAndClock();
        applyThemeAndRender();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(sysReceiver);
        } catch (Throwable ignored) {
        }
        handler.removeCallbacks(pauseTick);
    }

    @Override
    public void onBackPressed() {
        if (scrPause.getVisibility() == View.VISIBLE) {
            closePause();
            return;
        }
        if (currentScreen != SCREEN_HOME) {
            switchScreen(SCREEN_HOME);
        }
    }

    private void reloadApps() {
        allApps = AppRepository.loadInstalledApps(this);
        appMap.clear();
        for (AppRepository.AppItem item : allApps) {
            appMap.put(item.packageName, item);
        }
        AppRepository.seedPinnedIfNeeded(prefs, allApps);
    }

    // =========================================================================
    // UI CONSTRUCTION
    // =========================================================================
    private void buildUi() {
        rootFrame = new FrameLayout(this);
        rootFrame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int topPad = dp(14);
                int bottomPad = dp(14);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Insets sysBars = insets.getInsets(WindowInsets.Type.systemBars());
                    android.graphics.Insets cutout = insets.getInsets(WindowInsets.Type.displayCutout());
                    bottomPad = prefs.isHideNavBar()
                            ? dp(14)
                            : Math.max(dp(14), sysBars.bottom + dp(8));
                    if (prefs.isHideStatusBar()) {
                        topPad = Math.max(dp(14), cutout.top + dp(6));
                    } else {
                        topPad = Math.max(dp(14), Math.max(sysBars.top, cutout.top) + dp(8));
                    }
                } else {
                    bottomPad = prefs.isHideNavBar()
                            ? dp(14)
                            : Math.max(dp(14), insets.getSystemWindowInsetBottom() + dp(8));
                    if (!prefs.isHideStatusBar()) {
                        topPad = Math.max(dp(14), insets.getSystemWindowInsetTop() + dp(8));
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && insets.getDisplayCutout() != null) {
                        topPad = Math.max(dp(14), insets.getDisplayCutout().getSafeInsetTop() + dp(6));
                    }
                }
                int side = dp(18);
                scrHome.setPadding(side, topPad, side, bottomPad);
                scrApps.setPadding(side, topPad, side, bottomPad);
                scrNotifs.setPadding(side, topPad, side, bottomPad);
                scrRecent.setPadding(side, topPad, side, bottomPad);
                scrCfg.setPadding(side, topPad, side, bottomPad);
                scrPause.setPadding(side, topPad, side, bottomPad);
                return insets;
            }
        });

        scrHome = createScreenContainer();
        scrApps = createScreenContainer();
        scrNotifs = createScreenContainer();
        scrRecent = createScreenContainer();
        scrCfg = createScreenContainer();
        scrPause = createScreenContainer();

        buildHomeScreen();
        buildAppsScreen();
        buildNotifsScreen();
        buildRecentScreen();
        buildCfgScreen();
        buildPauseScreen();

        rootFrame.addView(scrHome);
        rootFrame.addView(scrApps);
        rootFrame.addView(scrNotifs);
        rootFrame.addView(scrRecent);
        rootFrame.addView(scrCfg);
        rootFrame.addView(scrPause);

        scrApps.setVisibility(View.GONE);
        scrNotifs.setVisibility(View.GONE);
        scrRecent.setVisibility(View.GONE);
        scrCfg.setVisibility(View.GONE);
        scrPause.setVisibility(View.GONE);
    }

    private LinearLayout createScreenContainer() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        ll.setPadding(dp(18), dp(14), dp(18), dp(14));
        return ll;
    }

    private void buildHomeScreen() {
        homeStatusBar = new LinearLayout(this);
        homeStatusBar.setOrientation(LinearLayout.HORIZONTAL);
        homeStatusBar.setGravity(Gravity.CENTER_VERTICAL);
        homeStatusBar.setPadding(0, 0, 0, dp(8));

        tvHomeNet = monoText("", 11, true);
        tvHomeNet.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        tvHomeNotifPill = monoText("", 11, true);
        tvHomeNotifPill.setPadding(dp(6), dp(2), dp(6), dp(2));
        tvHomeNotifPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchScreen(SCREEN_NOTIFS);
            }
        });

        tvHomeInvPill = monoText("[INV]", 11, true);
        tvHomeInvPill.setPadding(dp(6), dp(2), dp(6), dp(2));
        LinearLayout.LayoutParams invLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        invLp.setMargins(dp(6), 0, 0, 0);
        tvHomeInvPill.setLayoutParams(invLp);
        tvHomeInvPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.setInverted(!prefs.isInverted());
                applyThemeAndRender();
            }
        });

        tvHomeBat = monoText("", 11, true);
        tvHomeBat.setPadding(dp(8), 0, 0, 0);

        homeStatusBar.addView(tvHomeNet);
        homeStatusBar.addView(tvHomeNotifPill);
        homeStatusBar.addView(tvHomeInvPill);
        homeStatusBar.addView(tvHomeBat);
        scrHome.addView(homeStatusBar);

        homeDiv1 = dividerView(2);
        scrHome.addView(homeDiv1);

        clockBlock = new LinearLayout(this);
        clockBlock.setOrientation(LinearLayout.VERTICAL);
        clockBlock.setPadding(0, dp(18), 0, dp(14));
        tvClockTime = monoText("00:00", 54, true);
        tvClockTime.setIncludeFontPadding(false);
        tvClockDate = monoText("", 13, true);
        tvClockDate.setPadding(0, dp(6), 0, 0);
        clockBlock.addView(tvClockTime);
        clockBlock.addView(tvClockDate);
        scrHome.addView(clockBlock);

        homeDiv2 = dividerView(1);
        scrHome.addView(homeDiv2);

        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.HORIZONTAL);
        sec.setPadding(0, dp(14), 0, dp(8));
        tvPinnedTitle = monoText("[ PINNED ]", 12, true);
        tvPinnedTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvPinnedHint = monoText("HOLD TO EDIT", 10, true);
        sec.addView(tvPinnedTitle);
        sec.addView(tvPinnedHint);
        scrHome.addView(sec);

        homeList = new LinearLayout(this);
        homeList.setOrientation(LinearLayout.VERTICAL);
        homeList.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        scrHome.addView(homeList);

        final GestureDetector lockDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                InkAccessibilityService.lockScreen(MainActivity.this);
                return true;
            }
        });
        View.OnTouchListener doubleTapLock = new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                lockDetector.onTouchEvent(event);
                return true;
            }
        };
        clockBlock.setOnTouchListener(doubleTapLock);
        homeList.setOnTouchListener(doubleTapLock);

        homeNav = buildBottomNav(homeNavBtns);
        scrHome.addView(homeNav);
    }

    private void buildAppsScreen() {
        appsTopBar = new LinearLayout(this);
        appsTopBar.setOrientation(LinearLayout.HORIZONTAL);
        appsTopBar.setPadding(0, 0, 0, dp(8));
        tvAppsTitle = monoText("[ ALL APPS ]", 12, true);
        tvAppsTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnAppsClose = monoText("[×]", 14, true);
        btnAppsClose.setPadding(dp(12), dp(2), dp(2), dp(2));
        btnAppsClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchScreen(SCREEN_HOME);
            }
        });
        appsTopBar.addView(tvAppsTitle);
        appsTopBar.addView(btnAppsClose);
        scrApps.addView(appsTopBar);

        appsDiv1 = dividerView(2);
        scrApps.addView(appsDiv1);

        searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbp.setMargins(0, dp(10), 0, dp(10));
        searchBox.setLayoutParams(sbp);
        searchBox.setPadding(dp(10), dp(8), dp(10), dp(8));

        tvSearchPrompt = monoText("> ", 14, true);
        etFilter = new EditText(this);
        etFilter.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        etFilter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        etFilter.setBackground(null);
        etFilter.setHint("filter apps...");
        etFilter.setSingleLine(true);
        etFilter.setImeOptions(EditorInfo.IME_ACTION_GO);
        etFilter.setPadding(0, 0, 0, 0);
        etFilter.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        etFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                drawerQuery = s != null ? s.toString() : "";
                currentPage = 0;
                renderDrawer();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        etFilter.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                List<AppRepository.AppItem> filtered = getFilteredDrawerApps();
                if (!filtered.isEmpty()) {
                    tryLaunchApp(filtered.get(0).packageName);
                    return true;
                }
                return false;
            }
        });
        searchBox.addView(tvSearchPrompt);
        searchBox.addView(etFilter);
        scrApps.addView(searchBox);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        drawerList = new LinearLayout(this);
        drawerList.setOrientation(LinearLayout.VERTICAL);
        drawerList.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        mid.addView(drawerList);

        azRail = new LinearLayout(this);
        azRail.setOrientation(LinearLayout.VERTICAL);
        azRail.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams azp = new LinearLayout.LayoutParams(
                dp(26), LinearLayout.LayoutParams.MATCH_PARENT);
        azp.setMargins(dp(8), 0, 0, 0);
        azRail.setLayoutParams(azp);
        mid.addView(azRail);

        scrApps.addView(mid);

        appsDiv2 = dividerView(2);
        scrApps.addView(appsDiv2);

        appsPager = new LinearLayout(this);
        appsPager.setOrientation(LinearLayout.HORIZONTAL);
        appsPager.setGravity(Gravity.CENTER_VERTICAL);
        appsPager.setPadding(0, dp(10), 0, 0);

        btnPrevPage = navButton("‹ PREV");
        btnPrevPage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentPage > 0) {
                    currentPage--;
                    renderDrawer();
                }
            }
        });
        tvPageLabel = monoText("PAGE 1 / 1", 12, true);
        tvPageLabel.setGravity(Gravity.CENTER);
        tvPageLabel.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnNextPage = navButton("NEXT ›");
        btnNextPage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int total = getTotalDrawerPages();
                if (currentPage + 1 < total) {
                    currentPage++;
                    renderDrawer();
                }
            }
        });

        appsPager.addView(btnPrevPage);
        appsPager.addView(tvPageLabel);
        appsPager.addView(btnNextPage);
        scrApps.addView(appsPager);
    }

    private void buildNotifsScreen() {
        notifsTopBar = new LinearLayout(this);
        notifsTopBar.setOrientation(LinearLayout.HORIZONTAL);
        notifsTopBar.setGravity(Gravity.CENTER_VERTICAL);
        notifsTopBar.setPadding(0, 0, 0, dp(8));

        tvNotifsTitle = monoText("[ NOTIFS ]", 12, true);
        tvNotifsTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnNotifsClear = monoText("[CLEAR]", 11, true);
        btnNotifsClear.setPadding(dp(8), dp(2), dp(8), dp(2));
        btnNotifsClear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                InkNotificationListener.dismissAllClearable();
            }
        });

        btnNotifsClose = monoText("[×]", 14, true);
        btnNotifsClose.setPadding(dp(8), dp(2), dp(2), dp(2));
        btnNotifsClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchScreen(SCREEN_HOME);
            }
        });

        notifsTopBar.addView(tvNotifsTitle);
        notifsTopBar.addView(btnNotifsClear);
        notifsTopBar.addView(btnNotifsClose);
        scrNotifs.addView(notifsTopBar);

        notifsDiv1 = dividerView(2);
        scrNotifs.addView(notifsDiv1);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        sv.setPadding(0, dp(10), 0, dp(10));

        notifsList = new LinearLayout(this);
        notifsList.setOrientation(LinearLayout.VERTICAL);
        sv.addView(notifsList);
        scrNotifs.addView(sv);

        notifsDiv2 = dividerView(2);
        scrNotifs.addView(notifsDiv2);

        notifsNav = buildBottomNav(notifsNavBtns);
        scrNotifs.addView(notifsNav);
    }

    private void buildRecentScreen() {
        recentTopBar = new LinearLayout(this);
        recentTopBar.setOrientation(LinearLayout.HORIZONTAL);
        recentTopBar.setGravity(Gravity.CENTER_VERTICAL);
        recentTopBar.setPadding(0, 0, 0, dp(8));

        tvRecentTitle = monoText("[ RECENT ]", 12, true);
        tvRecentTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnRecentClose = monoText("[×]", 14, true);
        btnRecentClose.setPadding(dp(8), dp(2), dp(2), dp(2));
        btnRecentClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchScreen(SCREEN_HOME);
            }
        });

        recentTopBar.addView(tvRecentTitle);
        recentTopBar.addView(btnRecentClose);
        scrRecent.addView(recentTopBar);

        recentDiv1 = dividerView(2);
        scrRecent.addView(recentDiv1);

        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setPadding(0, dp(12), 0, dp(8));
        tvRecentSubL = monoText("TAP TO SWITCH", 10, true);
        tvRecentSubL.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvRecentSubR = monoText("HOLD = PIN / APP INFO", 10, true);
        sub.addView(tvRecentSubL);
        sub.addView(tvRecentSubR);
        scrRecent.addView(sub);

        recentList = new LinearLayout(this);
        recentList.setOrientation(LinearLayout.VERTICAL);
        recentList.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        scrRecent.addView(recentList);

        recentDiv2 = dividerView(2);
        scrRecent.addView(recentDiv2);

        recentNav = buildBottomNav(recentNavBtns);
        scrRecent.addView(recentNav);
    }

    private void buildCfgScreen() {
        cfgTopBar = new LinearLayout(this);
        cfgTopBar.setOrientation(LinearLayout.HORIZONTAL);
        cfgTopBar.setPadding(0, 0, 0, dp(8));
        tvCfgTitle = monoText("[ SETTINGS ]", 12, true);
        tvCfgTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnCfgDone = monoText("[DONE]", 12, true);
        btnCfgDone.setPadding(dp(10), dp(2), 0, dp(2));
        btnCfgDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchScreen(SCREEN_HOME);
            }
        });
        cfgTopBar.addView(tvCfgTitle);
        cfgTopBar.addView(btnCfgDone);
        scrCfg.addView(cfgTopBar);

        cfgDiv1 = dividerView(2);
        scrCfg.addView(cfgDiv1);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        cfgList = new LinearLayout(this);
        cfgList.setOrientation(LinearLayout.VERTICAL);
        cfgList.setPadding(0, dp(12), 0, dp(8));

        // Quick Tools bar
        tvToolsLabel = monoText("[ QUICK TOOLS ]", 11, true);
        tvToolsLabel.setPadding(0, 0, 0, dp(6));
        cfgList.addView(tvToolsLabel);

        toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMargins(0, 0, 0, dp(12));
        toolsRow.setLayoutParams(tlp);

        btnToolLock = toolBtn("LOCK", new View.OnClickListener() {
            @Override public void onClick(View v) { InkAccessibilityService.lockScreen(MainActivity.this); }
        });
        btnToolTorch = toolBtn("TORCH", new View.OnClickListener() {
            @Override public void onClick(View v) { toggleTorch(); }
        });
        btnToolWifi = toolBtn("WIFI", new View.OnClickListener() {
            @Override public void onClick(View v) { openWifiPanel(); }
        });
        btnToolBt = toolBtn("BT", new View.OnClickListener() {
            @Override public void onClick(View v) { openBtSettings(); }
        });
        btnToolRing = toolBtn("RING", new View.OnClickListener() {
            @Override public void onClick(View v) { cycleRingerMode(); }
        });

        toolsRow.addView(btnToolLock);
        toolsRow.addView(btnToolTorch);
        toolsRow.addView(btnToolWifi);
        toolsRow.addView(btnToolBt);
        toolsRow.addView(btnToolRing);
        cfgList.addView(toolsRow);

        tvCfgThemeVal = monoText("", 11, true);
        rowCfgTheme = buildCfgRow("Ink Surface", tvCfgThemeVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setInverted(!prefs.isInverted());
                applyThemeAndRender();
            }
        });

        tvCfgStatusVal = monoText("", 11, true);
        rowCfgStatus = buildCfgRow("Android Status Bar", tvCfgStatusVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setHideStatusBar(!prefs.isHideStatusBar());
                applyThemeAndRender();
            }
        });

        tvCfgNavVal = monoText("", 11, true);
        rowCfgNav = buildCfgRow("Android Nav Bar", tvCfgNavVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setHideNavBar(!prefs.isHideNavBar());
                applyThemeAndRender();
            }
        });

        tvCfgIconsVal = monoText("", 11, true);
        rowCfgIcons = buildCfgRow("App Icons", tvCfgIconsVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setShowIcons(!prefs.isShowIcons());
                applyThemeAndRender();
            }
        });

        tvCfgClockVal = monoText("", 11, true);
        rowCfgClock = buildCfgRow("Header Clock", tvCfgClockVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setShowClock(!prefs.isShowClock());
                applyThemeAndRender();
            }
        });

        tvCfgSlotsVal = monoText("", 11, true);
        rowCfgSlots = buildCfgRow("Pinned Slots", tvCfgSlotsVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                int s = prefs.getPinnedSlots();
                int next = (s == 8) ? 6 : (s == 6 ? 5 : 8);
                prefs.setPinnedSlots(next);
                applyThemeAndRender();
            }
        });

        tvCfgHiddenVal = monoText("", 11, true);
        rowCfgHidden = buildCfgRow("Show Hidden Apps", tvCfgHiddenVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.setShowHidden(!prefs.isShowHidden());
                applyThemeAndRender();
            }
        });

        tvCfgLockVal = monoText("", 11, true);
        rowCfgLock = buildCfgRow("Double-Tap Lock", tvCfgLockVal, new View.OnClickListener() {
            @Override public void onClick(View v) {
                InkAccessibilityService.openSettings(MainActivity.this);
            }
        });

        cfgList.addView(rowCfgTheme);
        cfgList.addView(rowCfgStatus);
        cfgList.addView(rowCfgNav);
        cfgList.addView(rowCfgIcons);
        cfgList.addView(rowCfgClock);
        cfgList.addView(rowCfgSlots);
        cfgList.addView(rowCfgHidden);
        cfgList.addView(rowCfgLock);

        btnSetDefault = monoText("[ SET AS DEFAULT LAUNCHER ]", 13, true);
        btnSetDefault.setGravity(Gravity.CENTER);
        btnSetDefault.setPadding(dp(12), dp(14), dp(12), dp(14));
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ctaLp.setMargins(0, dp(6), 0, 0);
        btnSetDefault.setLayoutParams(ctaLp);
        btnSetDefault.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AppRepository.openDefaultLauncherSettings(MainActivity.this);
            }
        });
        cfgList.addView(btnSetDefault);

        sv.addView(cfgList);
        scrCfg.addView(sv);

        cfgDiv2 = dividerView(2);
        scrCfg.addView(cfgDiv2);
        cfgNav = buildBottomNav(cfgNavBtns);
        scrCfg.addView(cfgNav);
    }

    private TextView toolBtn(String label, View.OnClickListener click) {
        TextView tv = monoText(label, 11, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(6), dp(9), dp(6), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(0, 0, dp(6), 0);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private LinearLayout buildCfgRow(String label, TextView valView, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);

        TextView tvLbl = monoText(label, 13, true);
        tvLbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        valView.setPadding(dp(8), dp(4), dp(8), dp(4));

        row.addView(tvLbl);
        row.addView(valView);
        row.setOnClickListener(click);
        return row;
    }

    private void buildPauseScreen() {
        pauseTopBar = new LinearLayout(this);
        pauseTopBar.setOrientation(LinearLayout.HORIZONTAL);
        pauseTopBar.setPadding(0, 0, 0, dp(8));
        tvPauseTitle = monoText("[ MINDFUL CHECK ]", 12, true);
        tvPauseTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvPauseSec = monoText("3s", 12, true);
        pauseTopBar.addView(tvPauseTitle);
        pauseTopBar.addView(tvPauseSec);
        scrPause.addView(pauseTopBar);

        View spacer1 = new View(this);
        spacer1.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        scrPause.addView(spacer1);

        pauseBox = new LinearLayout(this);
        pauseBox.setOrientation(LinearLayout.VERTICAL);
        pauseBox.setPadding(dp(18), dp(20), dp(18), dp(20));
        tvPauseAppTitle = monoText("OPEN APP?", 18, true);
        tvPauseBody = monoText("You marked this app as distracting. Take a breath before continuing.", 13, false);
        tvPauseBody.setPadding(0, dp(10), 0, 0);
        pauseBox.addView(tvPauseAppTitle);
        pauseBox.addView(tvPauseBody);
        scrPause.addView(pauseBox);

        View spacer2 = new View(this);
        spacer2.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        scrPause.addView(spacer2);

        btnPauseHome = monoText("[ BACK TO HOME ]", 13, true);
        btnPauseHome.setGravity(Gravity.CENTER);
        btnPauseHome.setPadding(dp(12), dp(14), dp(12), dp(14));
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b1.setMargins(0, 0, 0, dp(10));
        btnPauseHome.setLayoutParams(b1);
        btnPauseHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closePause();
                switchScreen(SCREEN_HOME);
            }
        });

        btnPauseContinue = monoText("[ CONTINUE ANYWAY ]", 13, true);
        btnPauseContinue.setGravity(Gravity.CENTER);
        btnPauseContinue.setPadding(dp(12), dp(14), dp(12), dp(14));
        btnPauseContinue.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String pkg = pendingPausePkg;
                closePause();
                if (pkg != null) {
                    AppRepository.launchApp(MainActivity.this, pkg);
                }
            }
        });

        scrPause.addView(btnPauseHome);
        scrPause.addView(btnPauseContinue);
    }

    private LinearLayout buildBottomNav(TextView[] btnsOut) {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setPadding(0, dp(10), 0, 0);
        String[] labels = {"HOME", "APPS", "REC", "NOTIF", "CFG"};
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            TextView b = navButton(labels[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 4) lp.setMargins(0, 0, dp(5), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (idx == 0) switchScreen(SCREEN_HOME);
                    else if (idx == 1) switchScreen(SCREEN_APPS);
                    else if (idx == 2) switchScreen(SCREEN_RECENT);
                    else if (idx == 3) switchScreen(SCREEN_NOTIFS);
                    else if (idx == 4) switchScreen(SCREEN_CFG);
                }
            });
            btnsOut[i] = b;
            nav.addView(b);
        }
        return nav;
    }

    private TextView navButton(String text) {
        TextView tv = monoText(text, 11, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(4), dp(10), dp(4), dp(10));
        return tv;
    }

    // =========================================================================
    // NAVIGATION & RENDERING
    // =========================================================================
    private void switchScreen(int screen) {
        currentScreen = screen;
        scrHome.setVisibility(screen == SCREEN_HOME ? View.VISIBLE : View.GONE);
        scrApps.setVisibility(screen == SCREEN_APPS ? View.VISIBLE : View.GONE);
        scrRecent.setVisibility(screen == SCREEN_RECENT ? View.VISIBLE : View.GONE);
        scrNotifs.setVisibility(screen == SCREEN_NOTIFS ? View.VISIBLE : View.GONE);
        scrCfg.setVisibility(screen == SCREEN_CFG ? View.VISIBLE : View.GONE);

        if (screen != SCREEN_APPS) {
            hideKeyboard();
        } else {
            etFilter.setText("");
            drawerQuery = "";
            currentPage = 0;
            renderDrawer();
        }
        if (screen == SCREEN_HOME) {
            renderHome();
        } else if (screen == SCREEN_RECENT) {
            renderRecent();
        } else if (screen == SCREEN_NOTIFS) {
            renderNotifs();
        } else if (screen == SCREEN_CFG) {
            renderCfg();
        }
    }

    private void applyThemeAndRender() {
        boolean inv = prefs.isInverted();
        colBg = inv ? Color.BLACK : Color.WHITE;
        colFg = inv ? Color.WHITE : Color.BLACK;
        colMuted = inv ? 0xFF999999 : 0xFF555555;
        colDim = inv ? 0xFF333333 : 0xFFCCCCCC;

        rootFrame.setBackgroundColor(colBg);
        scrHome.setBackgroundColor(colBg);
        scrApps.setBackgroundColor(colBg);
        scrRecent.setBackgroundColor(colBg);
        scrNotifs.setBackgroundColor(colBg);
        scrCfg.setBackgroundColor(colBg);
        scrPause.setBackgroundColor(colBg);

        applySystemBars(inv);
        renderAll();
    }

    @SuppressWarnings("deprecation")
    private void applySystemBars(boolean darkBg) {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(colBg);
        }
        boolean hideStatus = prefs.isHideStatusBar();
        boolean hideNav = prefs.isHideNavBar();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController ctrl = w.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(darkBg ? 0 : mask, mask);
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (hideStatus) ctrl.hide(WindowInsets.Type.statusBars());
                else ctrl.show(WindowInsets.Type.statusBars());
                if (hideNav) ctrl.hide(WindowInsets.Type.navigationBars());
                else ctrl.show(WindowInsets.Type.navigationBars());
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (hideStatus) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN;
            if (hideNav) flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (hideStatus || hideNav) flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!darkBg) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                }
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
        if (rootFrame != null) {
            rootFrame.requestApplyInsets();
        }
    }

    private void renderAll() {
        updateStatusAndClock();
        renderHome();
        renderDrawer();
        renderRecent();
        renderNotifs();
        renderCfg();
        renderPauseTheme();
    }

    private void updateStatusAndClock() {
        Date now = new Date();
        tvClockTime.setText(new SimpleDateFormat("HH:mm", Locale.US).format(now));
        tvClockDate.setText(new SimpleDateFormat("EEE · MMM dd", Locale.US).format(now).toUpperCase(Locale.US));

        tvHomeNet.setText(getConnectivityLabel());
        tvHomeBat.setText(batteryPct >= 0 ? ("BAT " + batteryPct + "%") : "BAT --%");

        tvHomeNet.setTextColor(colFg);
        tvHomeBat.setTextColor(colFg);
        tvClockTime.setTextColor(colFg);
        tvClockDate.setTextColor(colMuted);

        updateNotifIndicators();
    }

    private void updateNotifIndicators() {
        int count = InkNotificationListener.getActiveNotificationsList().size();
        boolean granted = InkNotificationListener.isPermissionGranted(this);
        if (!granted) {
            tvHomeNotifPill.setText("[NOTIF: OFF]");
            tvHomeNotifPill.setTextColor(colMuted);
            tvHomeNotifPill.setBackgroundDrawable(null);
        } else if (count > 0) {
            tvHomeNotifPill.setText("[" + count + " NOTIF]");
            tvHomeNotifPill.setBackgroundDrawable(boxDrawable(colFg, colFg, 1));
            tvHomeNotifPill.setTextColor(colBg);
        } else {
            tvHomeNotifPill.setText("[0 NOTIF]");
            tvHomeNotifPill.setBackgroundDrawable(boxDrawable(colBg, colDim, 1));
            tvHomeNotifPill.setTextColor(colMuted);
        }

        tvHomeInvPill.setBackgroundDrawable(boxDrawable(colBg, colFg, 1));
        tvHomeInvPill.setTextColor(colFg);

        String navLabel = (granted && count > 0) ? ("NOTIF(" + count + ")") : "NOTIF";
        if (homeNavBtns[3] != null) homeNavBtns[3].setText(navLabel);
        if (recentNavBtns[3] != null) recentNavBtns[3].setText(navLabel);
        if (notifsNavBtns[3] != null) notifsNavBtns[3].setText(navLabel);
        if (cfgNavBtns[3] != null) cfgNavBtns[3].setText(navLabel);
    }

    private String getConnectivityLabel() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "INKOS";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
                if (nc == null) return "OFFLINE";
                if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "WIFI";
                if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "5G";
            }
        } catch (Throwable ignored) {
        }
        return "INKOS";
    }

    private void renderHome() {
        homeDiv1.setBackgroundColor(colFg);
        homeDiv2.setBackgroundColor(colFg);
        tvPinnedTitle.setTextColor(colFg);
        tvPinnedHint.setTextColor(colMuted);
        clockBlock.setVisibility(prefs.isShowClock() ? View.VISIBLE : View.GONE);
        homeDiv2.setVisibility(prefs.isShowClock() ? View.VISIBLE : View.GONE);

        homeList.removeAllViews();
        List<String> pinned = prefs.getPinnedPackages();
        int maxSlots = prefs.getPinnedSlots();
        int shown = 0;

        for (String pkg : pinned) {
            if (shown >= maxSlots) break;
            AppRepository.AppItem item = appMap.get(pkg);
            if (item == null) continue;
            shown++;
            String num = String.format(Locale.US, "%02d", shown);
            String right = prefs.getMindfulPackages().contains(pkg) ? "3s" : (shown == 1 ? "↵" : "");
            homeList.addView(createAppRow(num, item, right, shown == 1, true));
        }

        if (shown == 0) {
            TextView empty = monoText("No pinned apps. Open [APPS] and hold any app to pin.", 12, false);
            empty.setTextColor(colMuted);
            empty.setPadding(0, dp(16), 0, 0);
            homeList.addView(empty);
        }

        styleNavBar(homeNavBtns, 0);
    }

    private void renderDrawer() {
        appsDiv1.setBackgroundColor(colFg);
        appsDiv2.setBackgroundColor(colFg);
        tvAppsTitle.setTextColor(colFg);
        btnAppsClose.setTextColor(colFg);

        searchBox.setBackgroundDrawable(boxDrawable(colBg, colFg, 2));
        tvSearchPrompt.setTextColor(colFg);
        etFilter.setTextColor(colFg);
        etFilter.setHintTextColor(colMuted);

        List<AppRepository.AppItem> filtered = getFilteredDrawerApps();
        tvAppsTitle.setText("[ ALL APPS · " + filtered.size() + " ]");

        int totalPages = getTotalDrawerPages();
        if (currentPage >= totalPages) currentPage = Math.max(0, totalPages - 1);
        int start = currentPage * APPS_PER_PAGE;
        int end = Math.min(filtered.size(), start + APPS_PER_PAGE);

        drawerList.removeAllViews();
        List<String> pinned = prefs.getPinnedPackages();
        Set<String> hidden = prefs.getHiddenPackages();

        for (int i = start; i < end; i++) {
            AppRepository.AppItem item = filtered.get(i);
            String tag = hidden.contains(item.packageName) ? "HIDDEN"
                    : (pinned.contains(item.packageName) ? "PINNED" : "+");
            drawerList.addView(createAppRow(null, item, tag, false, false));
        }

        tvPageLabel.setText("PAGE " + (currentPage + 1) + " / " + totalPages);
        tvPageLabel.setTextColor(colFg);
        btnPrevPage.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        btnPrevPage.setTextColor(currentPage > 0 ? colFg : colDim);
        btnNextPage.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        btnNextPage.setTextColor(currentPage + 1 < totalPages ? colFg : colDim);

        azRail.removeAllViews();
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        for (int i = 0; i < letters.length(); i++) {
            final char ch = letters.charAt(i);
            TextView tv = monoText(String.valueOf(ch), 9, true);
            tv.setTextColor(colMuted);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    jumpToLetter(ch);
                }
            });
            azRail.addView(tv);
        }
    }

    private void renderNotifs() {
        notifsDiv1.setBackgroundColor(colFg);
        notifsDiv2.setBackgroundColor(colFg);
        tvNotifsTitle.setTextColor(colFg);
        btnNotifsClear.setTextColor(colFg);
        btnNotifsClose.setTextColor(colFg);

        notifsList.removeAllViews();

        if (!InkNotificationListener.isPermissionGranted(this)) {
            tvNotifsTitle.setText("[ NOTIFS · OFF ]");
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(16), dp(14), dp(16));
            box.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));

            TextView msg = monoText("Grant Notification Access so InkOS can display your notifications here in clean monochrome.", 12, false);
            msg.setTextColor(colFg);
            box.addView(msg);

            TextView grant = monoText("[ GRANT NOTIFICATION ACCESS ]", 12, true);
            grant.setGravity(Gravity.CENTER);
            grant.setPadding(dp(10), dp(12), dp(10), dp(12));
            grant.setBackgroundDrawable(boxDrawable(colFg, colFg, 2));
            grant.setTextColor(colBg);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.setMargins(0, dp(14), 0, 0);
            grant.setLayoutParams(glp);
            grant.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    } catch (Throwable ignored) {
                    }
                }
            });
            box.addView(grant);
            notifsList.addView(box);
            styleNavBar(notifsNavBtns, 3);
            return;
        }

        List<InkNotificationListener.NotifItem> items = InkNotificationListener.getActiveNotificationsList();
        tvNotifsTitle.setText("[ NOTIFS · " + items.size() + " ]");

        if (items.isEmpty()) {
            TextView empty = monoText("No active notifications.\n\n(All clear.)", 13, false);
            empty.setTextColor(colMuted);
            empty.setPadding(dp(4), dp(24), dp(4), 0);
            notifsList.addView(empty);
        } else {
            SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.US);
            for (final InkNotificationListener.NotifItem n : items) {
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(12), dp(10), dp(12), dp(10));
                card.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                clp.setMargins(0, 0, 0, dp(8));
                card.setLayoutParams(clp);

                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                TextView tvApp = monoText(n.appName.toUpperCase(Locale.US), 10, true);
                tvApp.setTextColor(colMuted);
                tvApp.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView tvTime = monoText(tf.format(new Date(n.postTime)), 10, true);
                tvTime.setTextColor(colMuted);
                top.addView(tvApp);
                top.addView(tvTime);
                card.addView(top);

                if (!n.title.isEmpty()) {
                    TextView tvT = monoText(n.title, 13, true);
                    tvT.setTextColor(colFg);
                    tvT.setPadding(0, dp(4), 0, 0);
                    card.addView(tvT);
                }
                if (!n.text.isEmpty()) {
                    TextView tvB = monoText(n.text, 12, false);
                    tvB.setTextColor(colFg);
                    tvB.setMaxLines(3);
                    tvB.setPadding(0, dp(2), 0, 0);
                    card.addView(tvB);
                }

                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            if (n.contentIntent != null) {
                                n.contentIntent.send();
                                return;
                            }
                        } catch (Throwable ignored) {
                        }
                        AppRepository.launchApp(MainActivity.this, n.packageName);
                    }
                });
                card.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        InkNotificationListener.dismiss(n.key);
                        return true;
                    }
                });
                notifsList.addView(card);
            }
        }
        styleNavBar(notifsNavBtns, 3);
    }

    private void renderRecent() {
        recentDiv1.setBackgroundColor(colFg);
        recentDiv2.setBackgroundColor(colFg);
        tvRecentTitle.setTextColor(colFg);
        btnRecentClose.setTextColor(colFg);
        tvRecentSubL.setTextColor(colMuted);
        tvRecentSubR.setTextColor(colMuted);

        recentList.removeAllViews();

        if (!AppRepository.hasUsageStatsPermission(this)) {
            tvRecentTitle.setText("[ RECENT · OFF ]");
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(16), dp(14), dp(16));
            box.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));

            TextView msg = monoText("Grant Usage Access so InkOS can show your recently active apps in clean monochrome.", 12, false);
            msg.setTextColor(colFg);
            box.addView(msg);

            TextView grant = monoText("[ GRANT USAGE ACCESS ]", 12, true);
            grant.setGravity(Gravity.CENTER);
            grant.setPadding(dp(10), dp(12), dp(10), dp(12));
            grant.setBackgroundDrawable(boxDrawable(colFg, colFg, 2));
            grant.setTextColor(colBg);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.setMargins(0, dp(14), 0, 0);
            grant.setLayoutParams(glp);
            grant.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AppRepository.openUsageAccessSettings(MainActivity.this);
                }
            });
            box.addView(grant);
            recentList.addView(box);
            styleNavBar(recentNavBtns, 2);
            return;
        }

        List<AppRepository.RecentItem> recents = AppRepository.loadRecentApps(this, appMap, 8);
        tvRecentTitle.setText("[ RECENT · " + recents.size() + " ]");

        if (recents.isEmpty()) {
            TextView empty = monoText("No recent app activity yet.\n\nOpen a few apps and come back here.", 12, false);
            empty.setTextColor(colMuted);
            empty.setPadding(dp(4), dp(16), dp(4), 0);
            recentList.addView(empty);
        } else {
            long now = System.currentTimeMillis();
            for (int i = 0; i < recents.size(); i++) {
                AppRepository.RecentItem r = recents.get(i);
                String num = String.format(Locale.US, "%02d", i + 1);
                long diffSec = Math.max(0, (now - r.lastTimeUsed) / 1000L);
                String ago;
                if (diffSec < 60) ago = "NOW";
                else if (diffSec < 3600) ago = (diffSec / 60) + "m";
                else ago = (diffSec / 3600) + "h";
                recentList.addView(createAppRow(num, r.app, ago, i == 0, false));
            }
        }
        styleNavBar(recentNavBtns, 2);
    }

    private void renderCfg() {
        cfgDiv1.setBackgroundColor(colFg);
        cfgDiv2.setBackgroundColor(colFg);
        tvCfgTitle.setTextColor(colFg);
        btnCfgDone.setTextColor(colFg);
        tvToolsLabel.setTextColor(colMuted);

        // Style Quick Tools
        btnToolLock.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        btnToolLock.setTextColor(colFg);

        btnToolTorch.setText(torchOn ? "TORCH:ON" : "TORCH");
        btnToolTorch.setBackgroundDrawable(boxDrawable(torchOn ? colFg : colBg, colFg, 1.5f));
        btnToolTorch.setTextColor(torchOn ? colBg : colFg);

        btnToolWifi.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        btnToolWifi.setTextColor(colFg);

        btnToolBt.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        btnToolBt.setTextColor(colFg);

        btnToolRing.setText(getRingerLabel());
        btnToolRing.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        btnToolRing.setTextColor(colFg);

        styleCfgRow(rowCfgTheme, tvCfgThemeVal, prefs.isInverted() ? "OLED BLACK" : "PAPER WHITE", true);
        styleCfgRow(rowCfgStatus, tvCfgStatusVal, prefs.isHideStatusBar() ? "HIDDEN" : "VISIBLE", prefs.isHideStatusBar());
        styleCfgRow(rowCfgNav, tvCfgNavVal, prefs.isHideNavBar() ? "HIDDEN" : "VISIBLE", prefs.isHideNavBar());
        styleCfgRow(rowCfgIcons, tvCfgIconsVal, prefs.isShowIcons() ? "1-BIT ICON" : "TEXT ONLY", prefs.isShowIcons());
        styleCfgRow(rowCfgClock, tvCfgClockVal, prefs.isShowClock() ? "SHOW" : "HIDE", prefs.isShowClock());
        styleCfgRow(rowCfgSlots, tvCfgSlotsVal, prefs.getPinnedSlots() + " APPS", false);
        styleCfgRow(rowCfgHidden, tvCfgHiddenVal, prefs.isShowHidden() ? "VISIBLE" : "HIDDEN (" + prefs.getHiddenPackages().size() + ")", prefs.isShowHidden());
        boolean lockReady = InkAccessibilityService.isEnabled(this);
        styleCfgRow(rowCfgLock, tvCfgLockVal, lockReady ? "READY" : "ENABLE", lockReady);

        btnSetDefault.setBackgroundDrawable(boxDrawable(colFg, colFg, 2));
        btnSetDefault.setTextColor(colBg);

        styleNavBar(cfgNavBtns, 4);
    }

    private void renderPauseTheme() {
        tvPauseTitle.setTextColor(colFg);
        tvPauseSec.setTextColor(colFg);
        pauseBox.setBackgroundDrawable(boxDrawable(colBg, colFg, 2));
        tvPauseAppTitle.setTextColor(colFg);
        tvPauseBody.setTextColor(colMuted);
        btnPauseHome.setBackgroundDrawable(boxDrawable(colFg, colFg, 2));
        btnPauseHome.setTextColor(colBg);
        btnPauseContinue.setBackgroundDrawable(boxDrawable(colBg, colFg, 2));
        btnPauseContinue.setTextColor(colFg);
    }

    private void styleCfgRow(LinearLayout row, TextView val, String text, boolean active) {
        row.setBackgroundDrawable(boxDrawable(colBg, colFg, 1.5f));
        TextView lbl = (TextView) row.getChildAt(0);
        lbl.setTextColor(colFg);
        val.setText(text);
        if (active) {
            val.setBackgroundDrawable(boxDrawable(colFg, colFg, 1));
            val.setTextColor(colBg);
        } else {
            val.setBackgroundDrawable(boxDrawable(colBg, colFg, 1));
            val.setTextColor(colFg);
        }
    }

    private void styleNavBar(TextView[] btns, int activeIdx) {
        for (int i = 0; i < btns.length; i++) {
            boolean on = (i == activeIdx);
            btns[i].setBackgroundDrawable(boxDrawable(on ? colFg : colBg, colFg, 1.5f));
            btns[i].setTextColor(on ? colBg : colFg);
        }
    }

    private View createAppRow(String num, final AppRepository.AppItem item, String rightTag, boolean highlighted, final boolean isHome) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(10), dp(11), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(7));
        row.setLayoutParams(lp);

        int bg = highlighted ? colFg : colBg;
        int fg = highlighted ? colBg : colFg;
        row.setBackgroundDrawable(boxDrawable(bg, colFg, 1.5f));

        if (num != null) {
            TextView tvNum = monoText(num + "  ", 11, true);
            tvNum.setTextColor(fg);
            tvNum.setAlpha(0.75f);
            row.addView(tvNum);
        }

        if (prefs.isShowIcons()) {
            String letter = item.label.length() > 0 ? item.label.substring(0, 1).toUpperCase(Locale.US) : "?";
            TextView ico = monoText(letter, 10, true);
            ico.setGravity(Gravity.CENTER);
            ico.setTextColor(fg);
            ico.setBackgroundDrawable(boxDrawable(bg, fg, 1.5f));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(20), dp(20));
            ilp.setMargins(0, 0, dp(10), 0);
            ico.setLayoutParams(ilp);
            row.addView(ico);
        }

        TextView tvName = monoText(item.label, 14, true);
        tvName.setTextColor(fg);
        tvName.setSingleLine(true);
        tvName.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tvName);

        if (rightTag != null && !rightTag.isEmpty()) {
            TextView tvTag = monoText(rightTag, 11, true);
            tvTag.setTextColor(fg);
            tvTag.setAlpha(0.75f);
            row.addView(tvTag);
        }

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tryLaunchApp(item.packageName);
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showAppOptions(item, isHome);
                return true;
            }
        });

        return row;
    }

    // =========================================================================
    // QUICK TOOLS
    // =========================================================================
    private void toggleTorch() {
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (hasFlash != null && hasFlash) {
                    torchOn = !torchOn;
                    cm.setTorchMode(id, torchOn);
                    renderCfg();
                    return;
                }
            }
        } catch (Throwable e) {
            Toast.makeText(this, "Torch unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void openWifiPanel() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startActivity(new Intent(Settings.Panel.ACTION_WIFI));
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
        } catch (Throwable ignored) {
        }
    }

    private void openBtSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Throwable ignored) {
        }
    }

    private String getRingerLabel() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int m = am.getRingerMode();
                if (m == AudioManager.RINGER_MODE_VIBRATE) return "VIBRATE";
                if (m == AudioManager.RINGER_MODE_SILENT) return "SILENT";
                return "RING";
            }
        } catch (Throwable ignored) {
        }
        return "RING";
    }

    private void cycleRingerMode() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (am == null) return;
            int cur = am.getRingerMode();
            int next = (cur == AudioManager.RINGER_MODE_NORMAL) ? AudioManager.RINGER_MODE_VIBRATE
                    : (cur == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL);
            if (next == AudioManager.RINGER_MODE_SILENT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                    && nm != null && !nm.isNotificationPolicyAccessGranted()) {
                next = AudioManager.RINGER_MODE_NORMAL;
            }
            am.setRingerMode(next);
            renderCfg();
        } catch (Throwable ignored) {
        }
    }

    // =========================================================================
    // ACTIONS, LAUNCH, MINDFUL PAUSE
    // =========================================================================
    private void tryLaunchApp(String pkg) {
        hideKeyboard();
        if (prefs.getMindfulPackages().contains(pkg)) {
            openPause(pkg);
            return;
        }
        AppRepository.launchApp(this, pkg);
    }

    private void openPause(String pkg) {
        AppRepository.AppItem item = appMap.get(pkg);
        String name = item != null ? item.label.toUpperCase(Locale.US) : pkg;
        pendingPausePkg = pkg;
        tvPauseAppTitle.setText("OPEN " + name + "?");
        renderPauseTheme();
        scrPause.setVisibility(View.VISIBLE);
        pauseCountdown = 3;
        handler.removeCallbacks(pauseTick);
        handler.post(pauseTick);
    }

    private void closePause() {
        handler.removeCallbacks(pauseTick);
        pendingPausePkg = null;
        scrPause.setVisibility(View.GONE);
    }

    private void showAppOptions(final AppRepository.AppItem item, final boolean isHome) {
        final String pkg = item.packageName;
        final boolean isPinned = prefs.getPinnedPackages().contains(pkg);
        final boolean isHidden = prefs.getHiddenPackages().contains(pkg);
        final boolean isMindful = prefs.getMindfulPackages().contains(pkg);

        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        if (isHome) {
            labels.add("Move Up");
            actions.add(new Runnable() { @Override public void run() { prefs.movePinned(pkg, -1); renderHome(); }});
            labels.add("Move Down");
            actions.add(new Runnable() { @Override public void run() { prefs.movePinned(pkg, +1); renderHome(); }});
        }

        labels.add(isPinned ? "Unpin from Home" : "Pin to Home");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.togglePin(pkg);
                renderAll();
            }
        });

        labels.add(isMindful ? "Disable Mindful Pause" : "Enable 3s Mindful Pause");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.toggleMindful(pkg);
                renderAll();
            }
        });

        labels.add(isHidden ? "Unhide App" : "Hide App from Drawer");
        actions.add(new Runnable() {
            @Override
            public void run() {
                prefs.toggleHidden(pkg);
                renderAll();
            }
        });

        labels.add("App Info");
        actions.add(new Runnable() {
            @Override
            public void run() {
                AppRepository.openAppInfo(MainActivity.this, pkg);
            }
        });

        new AlertDialog.Builder(this)
                .setTitle(item.label)
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        actions.get(which).run();
                    }
                })
                .show();
    }

    private List<AppRepository.AppItem> getFilteredDrawerApps() {
        List<AppRepository.AppItem> out = new ArrayList<>();
        Set<String> hidden = prefs.getHiddenPackages();
        boolean showHidden = prefs.isShowHidden();
        String q = drawerQuery.trim().toLowerCase(Locale.US);

        for (AppRepository.AppItem item : allApps) {
            if (!showHidden && hidden.contains(item.packageName)) continue;
            if (!q.isEmpty() && !item.label.toLowerCase(Locale.US).contains(q)) continue;
            out.add(item);
        }
        return out;
    }

    private int getTotalDrawerPages() {
        int count = getFilteredDrawerApps().size();
        return Math.max(1, (int) Math.ceil(count / (double) APPS_PER_PAGE));
    }

    private void jumpToLetter(char ch) {
        List<AppRepository.AppItem> filtered = getFilteredDrawerApps();
        char target = Character.toUpperCase(ch);
        for (int i = 0; i < filtered.size(); i++) {
            String lbl = filtered.get(i).label.toUpperCase(Locale.US);
            if (!lbl.isEmpty() && lbl.charAt(0) >= target) {
                currentPage = i / APPS_PER_PAGE;
                renderDrawer();
                return;
            }
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && etFilter != null) {
                imm.hideSoftInputFromWindow(etFilter.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
        }
    }

    // =========================================================================
    // HELPERS
    // =========================================================================
    private TextView monoText(String text, float sp, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return tv;
    }

    private View dividerView(int dpHeight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(dpHeight)));
        return v;
    }

    private GradientDrawable boxDrawable(int fill, int stroke, float strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setStroke(dp(strokeDp), stroke);
        gd.setCornerRadius(0f);
        return gd;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
