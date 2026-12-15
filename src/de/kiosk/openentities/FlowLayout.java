// SPDX-License-Identifier: Apache-2.0
package de.kiosk.openentities;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Legt Kinder nebeneinander an und bricht in die nächste Zeile um. */
final class FlowLayout extends ViewGroup {
    private final int hGap;
    private final int vGap;

    FlowLayout(Context context, int hGap, int vGap) {
        super(context);
        this.hGap = hGap;
        this.vGap = vGap;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        boolean unbounded = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED;
        int maxW = unbounded ? Integer.MAX_VALUE : MeasureSpec.getSize(widthSpec);
        int n = getChildCount();
        int[] w = new int[n];
        int[] h = new int[n];
        for (int i = 0; i < n; i++) {
            View child = getChildAt(i);
            child.measure(
                    MeasureSpec.makeMeasureSpec(unbounded ? 0 : maxW, unbounded ? MeasureSpec.UNSPECIFIED : MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            w[i] = child.getMeasuredWidth();
            h[i] = child.getMeasuredHeight();
        }
        FlowMath.Result r = FlowMath.compute(w, h, maxW, hGap, vGap);
        setMeasuredDimension(resolveSize(r.width, widthSpec), resolveSize(r.height, heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int n = getChildCount();
        int[] w = new int[n];
        int[] h = new int[n];
        for (int i = 0; i < n; i++) {
            w[i] = getChildAt(i).getMeasuredWidth();
            h[i] = getChildAt(i).getMeasuredHeight();
        }
        FlowMath.Result res = FlowMath.compute(w, h, r - l, hGap, vGap);
        for (int i = 0; i < n; i++) {
            getChildAt(i).layout(res.x[i], res.y[i], res.x[i] + w[i], res.y[i] + h[i]);
        }
    }
}
