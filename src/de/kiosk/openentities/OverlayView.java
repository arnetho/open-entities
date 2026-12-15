// SPDX-License-Identifier: Apache-2.0
package de.kiosk.openentities;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import me.jxl.kiosk.plugins.KsTheme;

/** Baut den Inhalt des Overlays aus Android-Views. Läuft immer auf dem Main-Thread. */
final class OverlayView {
    private OverlayView() {}

    /** "#RRGGBB" + Deckkraft in Prozent -> ARGB-Farbwert. */
    static int argb(String hex, int percent) {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        int alpha = Math.round(Math.max(0, Math.min(100, percent)) * 255f / 100f);
        return (alpha << 24) | rgb;
    }

    /** Füllt das Wurzel-Layout neu. Wird bei jeder Änderung der Treffer oder Einstellungen aufgerufen. */
    static void populate(LinearLayout root, KsTheme theme, OpenEntitiesPlugin.Model model) {
        OpenEntitiesPlugin.Config c = model.config;
        float k = c.size / 100f;
        Context ctx = root.getContext();
        root.removeAllViews();
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(c.horizontal.equals("Links") ? Gravity.START
                : c.horizontal.equals("Rechts") ? Gravity.END : Gravity.CENTER_HORIZONTAL);

        GradientDrawable background = new GradientDrawable();
        background.setColor(argb(c.widgetColor, c.widgetOpacity));
        background.setCornerRadius(theme.px(18 * k));
        root.setBackground(background);
        int pad = theme.px(16 * k);
        root.setPadding(pad, pad, pad, pad);

        Typeface light = theme.typeface(300);
        Typeface regular = theme.typeface(400);
        int textColor = argb(c.textColor, 100);
        int accent = argb(c.accentColor, 100);

        if (!c.title.isEmpty()) {
            root.addView(text(ctx, c.title.toUpperCase(), 13 * k, light, argb(c.textColor, 70)), params(0));
        }
        int total = OpenEntitiesPlugin.total(model.sections);
        if (total == 0) {
            root.addView(text(ctx, c.emptyText, 18 * k, light, argb(c.textColor, 60)), params(theme.px(8 * k)));
            return;
        }
        for (OpenEntitiesPlugin.Section sec : model.sections) {
            if (sec.items.isEmpty()) continue;
            int top = theme.px(12 * k);
            if (!sec.label.isEmpty()) {
                SpannableStringBuilder heading = new SpannableStringBuilder(sec.label);
                int start = heading.length();
                heading.append("  ").append(String.valueOf(sec.items.size()));
                heading.setSpan(new ForegroundColorSpan(accent), start, heading.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                root.addView(text(ctx, heading, 15 * k, light, textColor), params(top));
                top = theme.px(6 * k);
            }
            FlowLayout flow = new FlowLayout(ctx, theme.px(8 * k), theme.px(8 * k));
            for (String item : sec.items) {
                TextView chip = text(ctx, item, 16 * k, regular, textColor);
                GradientDrawable border = new GradientDrawable();
                border.setColor(0);
                border.setCornerRadius(theme.px(100));
                border.setStroke(Math.max(1, theme.px(1.5f * k)), accent);
                chip.setBackground(border);
                chip.setPadding(theme.px(12 * k), theme.px(6 * k), theme.px(12 * k), theme.px(6 * k));
                flow.addView(chip);
            }
            root.addView(flow, params(top));
        }
    }

    private static TextView text(Context ctx, CharSequence s, float sp, Typeface typeface, int color) {
        TextView v = new TextView(ctx);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (typeface != null) v.setTypeface(typeface);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        return v;
    }

    private static LinearLayout.LayoutParams params(int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        return lp;
    }
}
