package io.m55.oneioslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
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
    private static final String SCRIPT = BASE + "/start-takeover-m55.sh";
    private static final String ROOT = "/data/user/0/dev.idroid.panel/files/root";
    private static final String FILES = "/data/user/0/dev.idroid.panel/files";
    private static final String REIMS_DST = ROOT + "/System/Library/Extensions/reims-graphics.bundle";
    private static final String APP_CTX = "u:object_r:app_data_file:s0:c152,c257,c512,c768";

    private Spinner resSpinner;
    private Spinner drvSpinner;
    private Spinner gpuSpinner;
    private Spinner timeoutSpinner;
    private CheckBox lockCheck;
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
        sub.setText("Standalone iKernel takeover for SM-M558B (SM7450)\nEmergency return: hold Power + Volume Down for 7 s");
        sub.setTextColor(Color.parseColor("#9AA5B4"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        LinearLayout card = makeCard();
        resSpinner = addOption(card, "Resolution", new String[]{"720p (faster)", "1080p (native)"});
        drvSpinner = addOption(card, "Turnip driver", new String[]{"m55 (Mesa 27)", "appbind (Mesa 26.3)"});
        gpuSpinner = addOption(card, "GPU debug mode", new String[]{
            "Safe (nocb,noubwc)",
            "Fast (noubwc)",
            "No GMEM (sysmem,nocb,noubwc)"
        });
        timeoutSpinner = addOption(card, "Auto-return timer", new String[]{"300 s (5 min)", "180 s (3 min)", "600 s (10 min)", "1800 s (30 min)"});

        lockCheck = new CheckBox(this);
        lockCheck.setText("Enable Lock Screen (override SBDontLockEver)");
        lockCheck.setTextColor(Color.WHITE);
        lockCheck.setChecked(true);
        lockCheck.setPadding(0, dp(8), 0, dp(4));
        card.addView(lockCheck);
        root.addView(card);

        Button launchBtn = makeButton("Launch OneiOS", "#2563EB");
        launchBtn.setOnClickListener(v -> confirmLaunch());
        root.addView(launchBtn, marginParams(dp(16), 0));

        Button checkBtn = makeButton("Check Status & Last Log", "#1F2937");
        checkBtn.setOnClickListener(v -> runCheck());
        root.addView(checkBtn, marginParams(dp(10), 0));

        Button fixBtn = makeButton("Cleanup Mount & Fix Permissions", "#374151");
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
        String res = resSpinner.getSelectedItemPosition() == 0 ? "720p" : "native";
        String drv = drvSpinner.getSelectedItemPosition() == 0 ? "m55" : "appbind";
        int gpuIdx = gpuSpinner.getSelectedItemPosition();
        String tuDebug = gpuIdx == 0 ? "nocb,noubwc" : (gpuIdx == 1 ? "noubwc" : "sysmem,nocb,noubwc");
        int[] timeouts = {300, 180, 600, 1800};
        int timeout = timeouts[timeoutSpinner.getSelectedItemPosition()];
        String lockEnv = lockCheck.isChecked() ? "1" : "0";

        String summary = "Resolution: " + res
            + "\nDriver: " + drv
            + "\nTU_DEBUG: " + tuDebug
            + "\nAuto-return: " + timeout + " s"
            + "\nLock screen override: " + (lockCheck.isChecked() ? "ON" : "OFF")
            + "\n\nOne UI will pause while iOS runs. Hold Power + VolDown for 7 s to force-return.";

        new AlertDialog.Builder(this)
            .setTitle("Launch OneiOS?")
            .setMessage(summary)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Launch", (d, w) -> launch(timeout, drv, res, tuDebug, lockEnv))
            .show();
    }

    private void launch(int timeout, String drv, String res, String tuDebug, String lockEnv) {
        String cmd = "if [ ! -x " + SCRIPT + " ]; then echo 'ERROR: missing " + SCRIPT + "'; exit 1; fi; "
            + "setsid env TU_DEBUG=" + tuDebug + " FEEDBACK=off LOCKSCREEN=" + lockEnv
            + " sh " + SCRIPT + " " + timeout + " " + drv + " " + res
            + " >/dev/null 2>&1 </dev/null & echo 'LAUNCHED timeout=" + timeout + "s drv=" + drv + " res=" + res + "'";
        runRootAsync(cmd);
    }

    private void runCheck() {
        String cmd = "echo \"root: $(id -u)\"; "
            + "echo -n 'reims-mount: '; "
            + "(nsenter -t 1 -m -- grep -q reims-graphics /proc/1/mountinfo && echo MOUNTED || echo unmounted); "
            + "echo -n 'non-10408 files: '; "
            + "(find " + ROOT + "/private ! -user 10408 2>/dev/null | wc -l); "
            + "echo -n 'lockscreen backup: '; "
            + "([ -f " + BASE + "/sb-managed-nolock.plist ] && echo READY || echo not-prepared); "
            + "echo -n 'script: '; "
            + "([ -x " + SCRIPT + " ] && echo OK || echo MISSING); "
            + "echo '--- last log ---'; "
            + "(grep -E 'start-takeover|exited with|restore complete|audio link ended|GPU presents.*ok|passes over' "
            + BASE + "/takeover.log 2>/dev/null | tail -n 10 || echo '(no log)')";
        runRootAsync(cmd);
    }

    private void runCleanup() {
        String cmd = "while nsenter -t 1 -m -- grep -q ' " + REIMS_DST + " ' /proc/1/mountinfo; do "
            + "nsenter -t 1 -m -- umount -l " + REIMS_DST + " || break; done; "
            + "find " + ROOT + "/private ! -user 10408 -exec chown -h 10408:10408 {} + 2>/dev/null || true; "
            + "chown -h 10408:10408 " + FILES + "/volume.sock " + FILES + "/display-mode 2>/dev/null || true; "
            + "chcon " + APP_CTX + " " + FILES + "/display-mode 2>/dev/null || true; "
            + "restorecon -FR " + ROOT + "/private/etc " + ROOT + "/private/var/db " + ROOT + "/private/var/run "
            + ROOT + "/private/var/log " + ROOT + "/private/var/containers/Shared/SystemGroup 2>/dev/null || true; "
            + "echo -n 'reims-mount: '; "
            + "(nsenter -t 1 -m -- grep -q reims-graphics /proc/1/mountinfo && echo MOUNTED || echo unmounted); "
            + "echo -n 'non-10408 files: '; "
            + "(find " + ROOT + "/private ! -user 10408 2>/dev/null | wc -l); "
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
