package com.micharge.tracker.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.micharge.tracker.R;
import com.micharge.tracker.data.ChargeDatabaseHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 轻量级原生 Canvas 柱状图（展示每日充电时长或充电次数）
 */
public class ChargeBarChartView extends View {

    public static final int MODE_DURATION = 0;
    public static final int MODE_COUNT = 1;

    private final List<ChargeDatabaseHelper.DailyStat> data = new ArrayList<>();
    private int mode = MODE_DURATION;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public ChargeBarChartView(Context context) {
        super(context);
        init(context);
    }

    public ChargeBarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public ChargeBarChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;

        barPaint.setColor(ContextCompat.getColor(context, R.color.mi_green));
        barPaint.setStyle(Paint.Style.FILL);

        barBgPaint.setColor(ContextCompat.getColor(context, R.color.chart_bar_bg));
        barBgPaint.setStyle(Paint.Style.FILL);

        gridPaint.setColor(ContextCompat.getColor(context, R.color.divider_subtle));
        gridPaint.setStrokeWidth(density);

        labelPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        labelPaint.setTextSize(10f * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        valPaint.setColor(ContextCompat.getColor(context, R.color.text_primary));
        valPaint.setTextSize(10f * density);
        valPaint.setTextAlign(Paint.Align.CENTER);
        valPaint.setFakeBoldText(true);
    }

    public void setChartData(List<ChargeDatabaseHelper.DailyStat> items, int chartMode) {
        data.clear();
        if (items != null) data.addAll(items);
        mode = chartMode;
        barPaint.setColor(ContextCompat.getColor(
                getContext(),
                mode == MODE_COUNT ? R.color.mi_blue : R.color.mi_green
        ));
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || data.isEmpty()) return;

        float density = getResources().getDisplayMetrics().density;
        float padTop = 22f * density;
        float padBottom = 24f * density;
        float padSide = 8f * density;
        float chartW = w - padSide * 2;
        float chartH = h - padTop - padBottom;

        // 水平参考线
        canvas.drawLine(padSide, padTop, w - padSide, padTop, gridPaint);
        canvas.drawLine(padSide, padTop + chartH * 0.5f, w - padSide, padTop + chartH * 0.5f, gridPaint);
        canvas.drawLine(padSide, padTop + chartH, w - padSide, padTop + chartH, gridPaint);

        float maxVal = 0f;
        for (ChargeDatabaseHelper.DailyStat d : data) {
            float v = mode == MODE_COUNT ? d.count : (d.durationMs / 60000f);
            if (v > maxVal) maxVal = v;
        }
        if (maxVal <= 0f) maxVal = 1f;

        int n = data.size();
        float colW = chartW / n;
        float barW = Math.min(26f * density, colW * (n <= 7 ? 0.52f : 0.65f));
        float radius = Math.min(6f * density, barW / 2f);
        int labelStep = n > 14 ? 5 : 1;

        for (int i = 0; i < n; i++) {
            ChargeDatabaseHelper.DailyStat d = data.get(i);
            float v = mode == MODE_COUNT ? d.count : (d.durationMs / 60000f);
            float cx = padSide + i * colW + colW / 2f;

            // 背景轨道
            rect.set(cx - barW / 2f, padTop, cx + barW / 2f, padTop + chartH);
            canvas.drawRoundRect(rect, radius, radius, barBgPaint);

            // 柱子
            if (v > 0f) {
                float barH = Math.max(4f * density, (v / maxVal) * chartH);
                rect.set(cx - barW / 2f, padTop + chartH - barH, cx + barW / 2f, padTop + chartH);
                canvas.drawRoundRect(rect, radius, radius, barPaint);

                // 柱顶数字（7 天模式全部显示，30 天模式只标峰值）
                if (n <= 7 || v >= maxVal * 0.99f) {
                    String txt = mode == MODE_COUNT
                            ? (d.count + "次")
                            : (v >= 60f ? String.format(Locale.US, "%.1fh", v / 60f) : String.format(Locale.US, "%.0fm", Math.max(1f, v)));
                    canvas.drawText(txt, cx, padTop + chartH - barH - 5f * density, valPaint);
                }
            }

            // 底部日期刻度
            boolean showLabel = (n <= 10) || i == 0 || i == n - 1 || ((i + 1) % labelStep == 0 && i < n - 2);
            if (showLabel) {
                canvas.drawText(d.label, cx, h - 6f * density, labelPaint);
            }
        }
    }
}
