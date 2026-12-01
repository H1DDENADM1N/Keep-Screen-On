package com.keepscreenon;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private ModuleConfig config;
    private TextView modeHint;
    private TextView brightnessLabel;
    private TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ConfigPublisher.register();
        config = ModuleConfig.load(this);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(buildContent());
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    private LinearLayout buildContent() {
        LinearLayout root = vertical();
        root.setPadding(dp(20), dp(16), dp(20), dp(24));

        TextView title = text("Keep-Screen-On", 26, true);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView subtitle = text("保持屏幕常亮 · 亮度手动调节 · 极限实验忽略锁屏与按键", 14, false);
        subtitle.setAlpha(0.75f);
        root.addView(subtitle);
        root.addView(space(12));

        TextView warning = text(
                "先在 LSPosed 中勾选本模块的作用域：「系统框架」负责常亮、亮度与按键拦截，「System UI」负责锁屏拦截，勾选后重启设备生效。所有开关与滑条调整会即时保存生效，无需额外保存。",
                14, false);
        warning.setBackgroundColor(0x22FFB74D);
        warning.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(warning);
        root.addView(space(16));

        root.addView(section("基础"));
        root.addView(switchRow("启用模块", config.enabled, (button, checked) -> {
            config.enabled = checked;
            persist();
        }));

        root.addView(space(8));
        root.addView(section("工作模式"));
        root.addView(spinnerRow(
                new String[]{"保持常亮（普通）", "极限实验（忽略锁屏信号与物理按键）"},
                config.mode, (parent, view, position, id) -> {
                    config.mode = position;
                    updateModeHint();
                    persist();
                }));

        modeHint = text("", 13, false);
        modeHint.setAlpha(0.76f);
        root.addView(modeHint);
        updateModeHint();

        root.addView(space(8));
        root.addView(section("屏幕亮度"));
        brightnessLabel = text("", 15, true);
        root.addView(brightnessLabel);
        SeekBar brightnessBar = new SeekBar(this);
        brightnessBar.setMax(100);
        brightnessBar.setProgress(Math.max(0, Math.min(100, config.brightnessPercent)));
        brightnessBar.setContentDescription("屏幕亮度");
        brightnessBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                config.brightnessPercent = progress;
                updateBrightnessLabel();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                persist();
            }
        });
        root.addView(brightnessBar);
        updateBrightnessLabel();

        TextView brightnessHint = text(
                "松开滑条后生效：0% 为最暗（屏幕接近全黑），100% 为屏幕最大亮度。启用期间会关闭系统自适应亮度并接管亮度，关闭模块后恢复原来的亮度设置。",
                13, false);
        brightnessHint.setAlpha(0.72f);
        root.addView(brightnessHint);

        root.addView(space(8));
        root.addView(section("极限实验选项"));
        root.addView(switchRow("忽略物理按键（电源 / 睡眠键）",
                config.ignoreKeys, (button, checked) -> {
                    config.ignoreKeys = checked;
                    persist();
                }));
        root.addView(switchRow("忽略锁屏信号（阻止锁屏界面出现）",
                config.ignoreLock, (button, checked) -> {
                    config.ignoreLock = checked;
                    persist();
                }));
        TextView extremeHint = text(
                "以上两项仅在「极限实验」模式下生效。亮屏时按下电源键将被吞掉；为防止卡死在黑屏，熄屏状态下电源键仍可点亮。",
                13, false);
        extremeHint.setAlpha(0.72f);
        root.addView(extremeHint);

        root.addView(space(16));
        statusView = text("", 13, false);
        statusView.setAlpha(0.8f);
        root.addView(statusView);
        updateStatus();

        TextView testHint = text(
                "测试顺序：普通模式下调短屏幕超时，确认不会息屏；拖动亮度滑条确认亮度随动；再切换到极限实验，按电源键确认屏幕保持点亮；最后确认锁屏界面不再弹出。",
                13, false);
        testHint.setAlpha(0.72f);
        root.addView(testHint);
        return root;
    }

    private void updateModeHint() {
        if (modeHint == null) {
            return;
        }
        if (config.mode == ModuleConfig.MODE_EXTREME) {
            modeHint.setText("极限实验：拦截所有息屏/锁屏信号，吞掉电源键，并在屏幕意外变暗后自动点亮。可能显著增加耗电。");
        } else {
            modeHint.setText("普通模式：阻止系统因超时息屏，电源键仍可正常熄屏；亮度由上方滑条手动设定。");
        }
    }

    private void updateBrightnessLabel() {
        if (brightnessLabel == null) {
            return;
        }
        brightnessLabel.setText("屏幕亮度：" + config.brightnessPercent
                + "%（0% 最暗 · 100% 最大）");
    }

    private void updateStatus() {
        if (statusView == null) {
            return;
        }
        if (ConfigPublisher.isConnected()) {
            statusView.setText("LSPosed 服务已连接，修改即时生效。");
        } else {
            statusView.setText("LSPosed 服务未连接：请在 LSPosed 中启用本模块，作用域勾选「系统框架」与「System UI」，然后重启设备。");
        }
    }

    private void persist() {
        ConfigPublisher.publish(this, config);
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView section(String value) {
        TextView textView = text(value, 18, true);
        textView.setTextColor(0xFF4C9AFF);
        textView.setPadding(0, dp(8), 0, dp(6));
        return textView;
    }

    private TextView text(String value, int sizeSp, boolean bold) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sizeSp);
        if (bold) {
            textView.setTypeface(textView.getTypeface(), Typeface.BOLD);
        }
        textView.setPadding(0, dp(5), 0, dp(5));
        return textView;
    }

    private View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return view;
    }

    private LinearLayout switchRow(String label, boolean checked, CompoundButtonChange listener) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        TextView textView = text(label, 15, false);
        textView.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(textView);

        CheckBox checkBox = new CheckBox(this);
        checkBox.setChecked(checked);
        checkBox.setOnCheckedChangeListener(
                (button, value) -> listener.onChanged(button, value));
        row.addView(checkBox);
        return row;
    }

    private LinearLayout spinnerRow(String[] entries, int selected, ItemSelected listener) {
        LinearLayout row = vertical();
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, entries);
        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0, Math.min(selected, entries.length - 1)));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                listener.onSelected(parent, view, position, id);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        row.addView(spinner);
        return row;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private interface CompoundButtonChange {
        void onChanged(CompoundButton button, boolean checked);
    }

    private interface ItemSelected {
        void onSelected(AdapterView<?> parent, View view, int position, long id);
    }
}
