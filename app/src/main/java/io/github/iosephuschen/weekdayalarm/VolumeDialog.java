package io.github.iosephuschen.weekdayalarm;

import android.app.Activity;
import android.view.View;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * 系统「闹钟」音量条的对话框（2026-12-12 从引导页 / 设置页各一份收成一处）。
 *
 * <p>两份实现原来逐字相同，只有收尾回调不同——但左端刻度已经漂了：设置页在最小档为 0 时
 * 写「静音」，引导页直接拼百分比，同一台设备上两页显示「静音」和「0%」。这类不一致不会崩、
 * 不会红，只会让用户觉得数字不可信，正是「同一件事写两遍」最典型的代价。
 *
 * <p>量程取自系统（{@code getStreamMinVolume}~{@code getStreamMaxVolume}），滑块量的是档位；
 * 拖动过程中不写系统（连写会触发系统音量音效，听着像卡带），点「确定」才落盘。
 */
final class VolumeDialog {

    private VolumeDialog() {
    }

    /** 确认后的收尾：两个调用方各自刷新自己页面上那行文字。 */
    interface OnChanged {
        void onChanged();
    }

    /**
     * 弹音量条。
     *
     * @param after 点「确定」写入系统音量之后调用，可为 null
     */
    static void show(Activity a, OnChanged after) {
        View view = a.getLayoutInflater().inflate(R.layout.dialog_volume, null);
        SeekBar seek = view.findViewById(R.id.seek_volume);
        TextView value = view.findViewById(R.id.tv_volume_value);
        TextView floor = view.findViewById(R.id.tv_volume_floor);
        int min = AlarmVolume.min(a);
        seek.setMax(Math.max(1, AlarmVolume.max(a) - min));
        seek.setProgress(Math.max(0, AlarmVolume.level(a) - min));
        value.setText(AlarmVolume.percent(a) + "%");
        if (floor != null) floor.setText(floorText(a, AlarmVolume.minPercent(a)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                value.setText(AlarmVolume.percentOf(a, progress + AlarmVolume.min(a)) + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        new RoundedDialog.Builder(a)
                .setView(view)
                .setPositiveButton(a.getString(R.string.button_ok), (d, w) -> {
                    AlarmVolume.setLevel(a, seek.getProgress() + AlarmVolume.min(a));
                    if (after != null) after.onChanged();
                })
                .setNegativeButton(a.getString(R.string.button_cancel), null)
                .show();
    }

    /**
     * 左端刻度文案：最小档换算是 0 时写「静音」，不是「0%」。
     *
     * <p>纯函数（百分比从参数进），两件事靠它保证一致：对话框的左端刻度、设置页音量行的
     * 右端说明。单测直接钉 0 与非 0 两种输入。
     */
    static String floorText(android.content.Context c, int percent) {
        return percent == 0
                ? c.getString(R.string.settings_volume_floor_mute)
                : c.getString(R.string.settings_volume_floor, percent);
    }
}