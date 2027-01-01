package io.m55.oneioslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final String BASE = "/data/local/tmp/oneios-m55";
    private static final String SCRIPT_EXP4 = BASE + "/drv-736fa0b/start-fd644-overlap.sh";
    private static final String SCRIPT_0018 = BASE + "/drv-0755b9a/start-test-0018.sh";
    private static final String ROOT = BASE + "/ios/root";
    private static final String REIMS_BUNDLE = ROOT + "/System/Library/Extensions/reims-graphics.bundle";
    private static final String VGPU_SO = BASE + "/rt/lib/libreims_vgpu.so";
    private static final String DISABLED_PLIST = ROOT + "/private/var/db/com.apple.xpc.launchd/disabled.plist";
    private static final String LOCK_DIR = BASE + "/session/m55-launcher.lock";

    private Spinner drvSpinner;
    private Spinner gpuSpinner;
    private Spinner timeoutSpinner;
    private CheckBox lockCheck;
    private CheckBox diagCheck;
    private TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0E1116"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(36), pad, dp(28));

        TextView title = new TextView(this);
        title.setText("OneiOS M55");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Standalone iKernel takeover for SM-M558B (SM7450, 720p)\nEmergency return: hold Volume Up + Volume Down\nHard reset if frozen: Power + Volume Down for 7 s");
        sub.setTextColor(Color.parseColor("#9AA5B4"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        LinearLayout card = makeCard();
        drvSpinner = addOption(card, "Driver profile", new String[]{
            "drv-736fa0b (EXP4 default, 720p)",
            "drv-0755b9a (Mesa 0018, 720p + overrides)"
        });
        gpuSpinner = addOption(card, "GPU mode", new String[]{
            "EXP4 GMEM+UBWC (nocb, overlap, raster=all)",
            "Safe no-UBWC (nocb,noubwc — 0018 only)"
        });
        timeoutSpinner = addOption(card, "Auto-return timer", new String[]{
            "300 s (5 min)",
            "120 s (2 min)",
            "180 s (3 min)",
            "600 s (10 min)",
            "1800 s (30 min)"
        });

        lockCheck = new CheckBox(this);
        lockCheck.setText("Enable Lock Screen (override SBDontLockEver)");
        lockCheck.setTextColor(Color.WHITE);
        lockCheck.setChecked(true);
        lockCheck.setPadding(0, dp(8), 0, dp(2));
        card.addView(lockCheck);

        diagCheck = new CheckBox(this);
        diagCheck.setText("Enable FD644 diag logs (0018 only)");
        diagCheck.setTextColor(Color.WHITE);
        diagCheck.setChecked(false);
        diagCheck.setPadding(0, dp(2), 0, dp(4));
        card.addView(diagCheck);

        drvSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                boolean is0018 = pos == 1;
                if (!is0018) {
                    gpuSpinner.setSelection(0);
                    diagCheck.setChecked(false);
                }
                gpuSpinner.setEnabled(is0018);
                gpuSpinner.setAlpha(is0018 ? 1.0f : 0.5f);
                diagCheck.setEnabled(is0018);
                diagCheck.setAlpha(is0018 ? 1.0f : 0.5f);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        root.addView(card);

        Button launchBtn = makeButton("Launch OneiOS", "#2563EB");
        launchBtn.setOnClickListener(v -> confirmLaunch());
        root.addView(launchBtn, marginParams(dp(16), 0));

        Button checkBtn = makeButton("Check Status & Last Log", "#1F2937");
        checkBtn.setOnClickListener(v -> runCheck());
        root.addView(checkBtn, marginParams(dp(10), 0));

        Button fixBtn = makeButton("Stop Leftover OneiOS Processes", "#374151");
        fixBtn.setOnClickListener(v -> runCleanup());
        root.addView(fixBtn, marginParams(dp(10), 0));

        TextView logHeader = new TextView(this);
        logHeader.setText("Status / Log");
        logHeader.setTextColor(Color.parseColor("#9AA5B4"));
        logHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        logHeader.setPadding(0, dp(18), 0, dp(6));
        root.addView(logHeader);

        statusView = new TextView(this);
        statusView.setBackgroundColor(Color.parseColor("#161B22"));
        statusView.setTextColor(Color.parseColor("#D1D9E6"));
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusView.setTypeface(Typeface.MONOSPACE);
        statusView.setTextIsSelectable(true);
        int sp = dp(12);
        statusView.setPadding(sp, sp, sp, sp);
        statusView.setText("Tap 'Check Status & Last Log' to verify root access.");
        root.addView(statusView);

        scroll.addView(root);
        setContentView(scroll);
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Color.parseColor("#161B22"));
        int p = dp(14);
        card.setPadding(p, p, p, p);
        return card;
    }

    private Spinner addOption(LinearLayout parent, String label, String[] items) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.parseColor("#C9D1D9"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setPadding(0, dp(6), 0, dp(2));
        parent.addView(tv);

        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, items);
        sp.setAdapter(ad);
        parent.addView(sp);
        return sp;
    }

    private Button makeButton(String text, String colorHex) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setBackgroundColor(Color.parseColor(colorHex));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(14), dp(12), dp(14));
        return b;
    }

    private LinearLayout.LayoutParams marginParams(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        return lp;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()
        );
    }

    private void confirmLaunch() {
        boolean is0018 = drvSpinner.getSelectedItemPosition() == 1;
        String drvLabel = is0018 ? "drv-0755b9a (Mesa 0018)" : "drv-736fa0b (EXP4 default)";
        String script = is0018 ? SCRIPT_0018 : SCRIPT_EXP4;
        String tuDebug = (is0018 && gpuSpinner.getSelectedItemPosition() == 1) ? "nocb,noubwc" : "nocb";
        String feedback = "overlap";
        String raster = "all";
        boolean diag = is0018 && diagCheck.isChecked();
        int[] timeouts = {300, 120, 180, 600, 1800};
        int timeout = timeouts[timeoutSpinner.getSelectedItemPosition()];
        String lockEnv = lockCheck.isChecked() ? "1" : "0";
        String diagEnv = diag ? "1" : "0";

        String summary = "Resolution: 720p (fixed)"
            + "\nDriver: " + drvLabel
            + "\nTU_DEBUG: " + tuDebug
            + "\nFEEDBACK_PRIM_MODE: " + feedback
            + "\nRASTER_ORDER: " + raster
            + "\nFD644 diag: " + (diag ? "ON" : "OFF")
            + "\nAuto-return: " + timeout + " s"
            + "\nLock screen override: " + (lockCheck.isChecked() ? "ON" : "OFF")
            + "\n\nOne UI will pause while iOS runs. Hold Volume Up + Volume Down to return to Android.";

        new AlertDialog.Builder(this)
            .setTitle("Launch OneiOS?")
            .setMessage(summary)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Launch", (d, w) -> launch(script, is0018, timeout, tuDebug, diagEnv, lockEnv))
            .show();
    }

    private void launch(String script, boolean is0018, int timeout, String tuDebug, String diagEnv, String lockEnv) {
        String envPart = is0018
            ? "TU_DEBUG_OVERRIDE=" + tuDebug + " FEEDBACK_OVERRIDE=overlap RASTER_OVERRIDE=all ONEIOS_FD644_DIAG=" + diagEnv + " LOCKSCREEN=" + lockEnv
            : "LOCKSCREEN=" + lockEnv;
        String label = is0018 ? "drv-0755b9a" : "drv-736fa0b";
        String cmd = "if [ ! -x " + script + " ]; then echo 'ERROR: missing " + script + "'; exit 1; fi; "
            + "if [ -d " + LOCK_DIR + " ]; then echo 'ERROR: lock held at " + LOCK_DIR + "'; exit 1; fi; "
            + "setsid env " + envPart
            + " sh " + script + " " + timeout
            + " >/dev/null 2>&1 </dev/null & "
            + "echo 'LAUNCHED drv=" + label + " timeout=" + timeout + "s tu=" + tuDebug + " fb=overlap raster=all diag=" + diagEnv + "'";
        runRootAsync(cmd);
    }

    private void runCheck() {
        String cmd = "echo \"root: $(id -u)\"; "
            + "echo -n 'standalone rootfs: '; "
            + "([ -d " + ROOT + "/System ] && [ -d " + ROOT + "/private/var ] && echo OK || echo MISSING); "
            + "echo -n 'reims bundle: '; "
            + "([ -f " + REIMS_BUNDLE + "/wire-version-3 ] && [ -f " + REIMS_BUNDLE + "/reims-graphics ] && echo OK || echo MISSING); "
            + "echo -n 'libreims_vgpu.so: '; "
            + "(if [ -f " + VGPU_SO + " ]; then h=$(sha256sum " + VGPU_SO + " | cut -c1-12); s=$(stat -c%s " + VGPU_SO + "); echo \"$h ($s B)\"; else echo MISSING; fi); "
            + "echo -n 'drv-736fa0b (EXP4): '; "
            + "([ -x " + SCRIPT_EXP4 + " ] && [ -f " + BASE + "/drv-736fa0b/libvulkan_freedreno.so ] && echo OK || echo MISSING); "
            + "echo -n 'drv-0755b9a (0018): '; "
            + "([ -x " + SCRIPT_0018 + " ] && [ -f " + BASE + "/drv-0755b9a/libvulkan_freedreno.so ] && echo OK || echo MISSING); "
            + "echo -n 'disabled.plist: '; "
            + "(if [ -f " + DISABLED_PLIST + " ]; then h=$(sha256sum " + DISABLED_PLIST + " | cut -c1-12); s=$(stat -c%s " + DISABLED_PLIST + "); echo \"$h ($s B)\"; else echo MISSING; fi); "
            + "echo -n 'lockscreen plist: '; "
            + "([ -f " + BASE + "/sb-managed-nolock.plist ] && echo READY || echo not-prepared); "
            + "echo -n 'session lock: '; "
            + "([ -d " + LOCK_DIR + " ] && echo HELD || echo clear); "
            + "echo \"swappiness: $(cat /proc/sys/vm/swappiness 2>/dev/null || echo ?)\"; "
            + "if [ -r /sys/class/power_supply/battery/temp ]; then "
            + "bt=$(cat /sys/class/power_supply/battery/temp 2>/dev/null || echo 0); "
            + "echo \"battery temp: $((bt / 10)).$((bt % 10)) C\"; fi; "
            + "echo '--- last log ---'; "
            + "(grep -E 'start-takeover|exited with|restore complete|restore NOT verified|GPU presents.*ok|passes over|diag clear:|diag restarts:|diag fb_miss' "
            + BASE + "/takeover.log 2>/dev/null | tail -n 16 || echo '(no log)')";
        runRootAsync(cmd);
    }

    private void runCleanup() {
        String cmd = "for d in /proc/[0-9]*; do "
            + "[ -L \"$d/exe\" ] || continue; "
            + "exe=$(readlink \"$d/exe\" 2>/dev/null || true); "
            + "case \"$exe\" in "
            + BASE + "/rt/bin/xnuhost|" + BASE + "/rt/bin/ikernel-gpuhost|" + BASE + "/rt/bin/ikernel) "
            + "pid=${d#/proc/}; kill -TERM \"$pid\" 2>/dev/null || true; echo \"stopped $pid\" ;; "
            + "esac; done; "
            + "sleep 1; "
            + "for d in /proc/[0-9]*; do "
            + "[ -L \"$d/exe\" ] || continue; "
            + "exe=$(readlink \"$d/exe\" 2>/dev/null || true); "
            + "case \"$exe\" in "
            + BASE + "/rt/bin/xnuhost|" + BASE + "/rt/bin/ikernel-gpuhost|" + BASE + "/rt/bin/ikernel) "
            + "pid=${d#/proc/}; kill -KILL \"$pid\" 2>/dev/null || true; echo \"killed $pid\" ;; "
            + "esac; done; "
            + "echo -n 'session lock: '; "
            + "([ -d " + LOCK_DIR + " ] && echo 'HELD (check before removing)' || echo clear); "
            + "echo 'Cleanup done.'";
        runRootAsync(cmd);
    }

    private void runRootAsync(String shellCmd) {
        statusView.setText("Running as root...");
        new Thread(() -> {
            String result;
            try {
                Process p = new ProcessBuilder("su", "-c", shellCmd)
                    .redirectErrorStream(true)
                    .start();
                String out = readAll(p.getInputStream());
                int rc = p.waitFor();
                result = out.trim() + (rc != 0 ? "\n[exit " + rc + "]" : "");
            } catch (Exception e) {
                result = "Root (su) unavailable: " + e.getMessage()
                    + "\n\nRe-enable KernelSU temporary root first.";
            }
            final String shown = result.isEmpty() ? "(no output)" : result;
            runOnUiThread(() -> statusView.setText(shown));
        }).start();
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
