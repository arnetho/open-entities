// SPDX-License-Identifier: Apache-2.0
package de.kiosk.openentities;

/** Reine Rechenlogik für den Zeilenumbruch der Treffer-Chips (ohne Android-Klassen, daher testbar). */
final class FlowMath {
    /** Positionen (links oben) aller Elemente und die Gesamtgröße. */
    static final class Result {
        final int[] x;
        final int[] y;
        final int width;
        final int height;

        Result(int[] x, int[] y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private FlowMath() {}

    /** Ordnet Elemente zeilenweise an und bricht um, sobald die nächste Breite nicht mehr passt. */
    static Result compute(int[] w, int[] h, int maxWidth, int hGap, int vGap) {
        int n = w.length;
        int[] x = new int[n];
        int[] y = new int[n];
        int lineW = 0;
        int lineH = 0;
        int totalW = 0;
        int cursorY = 0;
        for (int i = 0; i < n; i++) {
            int gap = lineW > 0 ? hGap : 0;
            if (lineW > 0 && lineW + gap + w[i] > maxWidth) {
                totalW = Math.max(totalW, lineW);
                cursorY += lineH + vGap;
                lineW = 0;
                lineH = 0;
                gap = 0;
            }
            x[i] = lineW + gap;
            y[i] = cursorY;
            lineW += gap + w[i];
            lineH = Math.max(lineH, h[i]);
        }
        totalW = Math.max(totalW, lineW);
        return new Result(x, y, totalW, n == 0 ? 0 : cursorY + lineH);
    }
}
