package com.newtube.mobile.ui.meetune;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.Haptics;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

/**
 * MÜZİKTUBE: how long music played in the last seven days, a bar a day; a tapped day shows its hours.
 * Counted on this phone only, in a prefs file of its own (one number an hour): nothing is sent.
 */
final class MeeTuneListening extends View {
    private static final int DAYS = 7;

    // ------------------------------------------------------------------------------ store

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("muziktube_listening", Context.MODE_PRIVATE);
    }

    /** An hour's key, "2026122419" in the phone's time. */
    private static String key(Calendar time) {
        return String.format(Locale.US, "%04d%02d%02d%02d", time.get(Calendar.YEAR), time.get(Calendar.MONTH) + 1,
                time.get(Calendar.DAY_OF_MONTH), time.get(Calendar.HOUR_OF_DAY));
    }

    /** The first hour of the day {@code ago} days back. */
    private static Calendar day(int ago) {
        Calendar day = Calendar.getInstance();
        day.add(Calendar.DAY_OF_MONTH, -ago);
        day.set(Calendar.HOUR_OF_DAY, 0);
        return day;
    }

    /** Main thread: {@code seconds} of music just played. */
    static void add(Context c, int seconds) {
        SharedPreferences prefs = prefs(c);
        String now = key(Calendar.getInstance());
        SharedPreferences.Editor edit = prefs.edit();
        if (!prefs.contains(now)) { // a new hour: what fell out of the week goes
            String oldest = key(day(DAYS - 1));
            for (String hour : prefs.getAll().keySet()) if (hour.compareTo(oldest) < 0) edit.remove(hour);
        }
        edit.putInt(now, prefs.getInt(now, 0) + seconds).apply();
    }

    static boolean any(Context c) {
        return !prefs(c).getAll().isEmpty();
    }

    // ------------------------------------------------------------------------------ card

    /** Seconds by day (the last is today) and hour. */
    private final int[][] mHours = new int[DAYS][24];
    private final int[] mDays = new int[DAYS];
    private final String[] mNames = new String[DAYS];
    private int mTotal;
    /** The tapped day, or -1 for the week. */
    private int mPicked = -1;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int mInk;
    private final int mSoft;
    private final int mAccent;

    MeeTuneListening(Context context) {
        super(context);
        mInk = ContextCompat.getColor(context, R.color.mobile_color_on_surface);
        mSoft = ContextCompat.getColor(context, R.color.mobile_color_on_surface_secondary);
        mAccent = ContextCompat.getColor(context, R.color.mobile_color_link);
        Map<String, ?> all = prefs(context).getAll();
        SimpleDateFormat name = new SimpleDateFormat("EEE", getResources().getConfiguration().getLocales().get(0));
        for (int d = 0; d < DAYS; d++) {
            Calendar time = day(DAYS - 1 - d);
            mNames[d] = name.format(time.getTime());
            String date = key(time).substring(0, 8);
            for (int h = 0; h < 24; h++) {
                Object seconds = all.get(date + String.format(Locale.US, "%02d", h));
                mHours[d][h] = seconds instanceof Integer ? (Integer) seconds : 0;
                mDays[d] += mHours[d][h];
            }
            mTotal += mDays[d];
        }
        describe();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, value,
                getResources().getDisplayMetrics());
    }

    private String title() {
        return mPicked < 0 ? getContext().getString(R.string.muziktube_week) : mNames[mPicked];
    }

    private String time() {
        int minutes = (mPicked < 0 ? mTotal : mDays[mPicked]) / 60;
        return minutes < 60 ? getContext().getString(R.string.muziktube_minutes, minutes)
                : getContext().getString(R.string.muziktube_hours, minutes / 60, minutes % 60);
    }

    private void describe() {
        setContentDescription(title() + ", " + time());
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.round(dp(150) + sp(52)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float side = dp(16);
        float pad = dp(18);
        float left = side + pad;
        float right = getWidth() - side - pad;
        mPaint.setTextAlign(Paint.Align.LEFT);
        mPaint.setColor(mInk);
        mPaint.setAlpha(18);
        canvas.drawRoundRect(side, dp(6), getWidth() - side, getHeight() - dp(10), dp(26), dp(26), mPaint);

        float y = dp(20) + sp(13);
        text(canvas, title(), left, y, 13, mSoft, false);
        y += dp(6) + sp(22);
        text(canvas, time(), left, y, 22, mInk, true);

        int[] values = mPicked < 0 ? mDays : mHours[mPicked];
        int most = 1;
        for (int value : values) most = Math.max(most, value);
        float labels = getHeight() - dp(24);
        float bottom = labels - sp(11) - dp(6);
        float top = y + dp(14);
        float slot = (right - left) / values.length;
        float bar = Math.min(slot * 0.62f, dp(26));
        mPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < values.length; i++) {
            float x = left + slot * (i + 0.5f);
            float height = Math.max(dp(3), (bottom - top) * values[i] / most);
            mPaint.setColor(values[i] > 0 ? mAccent : mSoft);
            if (values[i] == 0) mPaint.setAlpha(70);
            float round = Math.min(bar / 2, dp(7));
            canvas.drawRoundRect(x - bar / 2, bottom - height, x + bar / 2, bottom, round, round, mPaint);
            if (mPicked < 0) text(canvas, mNames[i], x, labels, 11, mSoft, false);
            else if (i % 6 == 0) text(canvas, String.format(Locale.US, "%02d", i), x, labels, 11, mSoft, false);
        }
    }

    private void text(Canvas canvas, String text, float x, float y, float size, int color, boolean bold) {
        mPaint.setColor(color);
        mPaint.setTextSize(sp(size));
        mPaint.setFakeBoldText(bold);
        canvas.drawText(text, x, y, mPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float left = dp(34);
            int day = (int) Math.floor((event.getX() - left) / ((getWidth() - 2 * left) / DAYS));
            // a day opens its hours; the next tap, anywhere, is the week again
            mPicked = mPicked >= 0 || day < 0 || day >= DAYS ? -1 : day;
            Haptics.click(this);
            describe();
            performClick();
            invalidate();
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
