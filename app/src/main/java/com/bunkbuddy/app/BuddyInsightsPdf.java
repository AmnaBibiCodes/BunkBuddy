package com.bunkbuddy.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;

public final class BuddyInsightsPdf {
    private static final int NAVY = 0xFF243447;
    private static final int GREEN = 0xFF39806B;
    private static final int RED = 0xFFC94F55;
    private static final int AMBER = 0xFFE3A13B;
    private static final int PALE = 0xFFF5F4EF;
    private static final int LIGHT_GREEN = 0xFFE7F2EC;
    private static final int LIGHT_RED = 0xFFFBEAEC;
    private static final int GREY = 0xFF737B82;

    public static final class SubjectRow {
        public final String name;
        public final int attended;
        public final int held;
        public final double percent;
        public final double required;

        public SubjectRow(String name, int attended, int held, double percent, double required) {
            this.name = name;
            this.attended = attended;
            this.held = held;
            this.percent = percent;
            this.required = required;
        }
        public int skipped() { return Math.max(0, held - attended); }
        public boolean needsAttention() { return held > 0 && percent + 1e-9 < required; }
    }

    private BuddyInsightsPdf() { }

    public static void write(Context context, Uri uri, String studentName,
            String semesterLabel, int totalAttended, int totalHeld,
            List<SubjectRow> subjects) throws IOException {
        PdfDocument document = new PdfDocument();
        try {
            drawCover(document, studentName, semesterLabel, totalAttended, totalHeld, subjects);
            drawDetails(document, studentName, semesterLabel, subjects);
            OutputStream output = context.getContentResolver().openOutputStream(uri);
            if (output == null) throw new IOException("Could not open the selected folder.");
            try (OutputStream stream = output) {
                document.writeTo(stream);
            }
        } finally {
            document.close();
        }
    }

    private static Paint paint(int color, float size, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(bold ? Typeface.create("sans-serif", Typeface.BOLD)
                           : Typeface.create("sans-serif", Typeface.NORMAL));
        return p;
    }

    private static void rounded(Canvas c, float l, float t, float r, float b,
            float radius, int color) {
        Paint p = paint(color, 12, false);
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, p);
    }

    private static void line(Canvas c, float x1, float y1, float x2, float y2, int color) {
        Paint p = paint(color, 1, false);
        p.setStrokeWidth(1);
        c.drawLine(x1, y1, x2, y2, p);
    }

    private static void label(Canvas c, String value, float x, float y, int color, float size, boolean bold) {
        c.drawText(value, x, y, paint(color, size, bold));
    }

    private static String shortName(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, Math.max(1, max - 1)) + "…";
    }

    private static int statusColor(SubjectRow row) {
        return row.needsAttention() ? RED : GREEN;
    }

    private static void drawCover(PdfDocument doc, String name, String semester,
            int attended, int held, List<SubjectRow> rows) {
        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(595, 842, 1).create();
        PdfDocument.Page page = doc.startPage(info);\n        Canvas c = page.getCanvas();
        c.drawColor(PALE);
        rounded(c, 28, 28, 567, 215, 24, NAVY);
        label(c, "BUNKBUDDY  •  BUDDY INSIGHTS", 52, 66, 0xFFBFE2D2, 11, true);
        label(c, "Hey " + shortName(name, 24) + "!  ☺", 52, 112, 0xFFFFFFFF, 29, true);
        label(c, "Here's your attendance check-in.", 52, 143, 0xFFE8F0ED, 14, false);
        label(c, semester, 52, 180, 0xFFD6E8DF, 11, true);

        int attention = 0;
        for (SubjectRow row : rows) if (row.needsAttention()) attention++;
        double overall = held > 0 ? attended * 100.0 / held : 100.0;
        rounded(c, 28, 235, 567, 345, 18, 0xFFFFFFFF);
        label(c, "YOUR SEMESTER AT A GLANCE", 48, 266, GREY, 10, true);
        label(c, String.format(Locale.US, "%.1f%%", overall), 48, 315,
                attention > 0 ? RED : GREEN, 34, true);
        label(c, "Overall attendance", 48, 337, GREY, 10, false);
        line(c, 220, 282, 220, 330, 0xFFE6E8E5);
        label(c, String.valueOf(rows.size()), 252, 315, NAVY, 29, true);
        label(c, "Subjects", 252, 337, GREY, 10, false);
        line(c, 370, 282, 370, 330, 0xFFE6E8E5);
        label(c, String.valueOf(attention), 402, 315, attention > 0 ? RED : GREEN, 29, true);
        label(c, "Need attention", 402, 337, GREY, 10, false);
        rounded(c, 48, 359, 547, 405, 12, attention > 0 ? LIGHT_RED : LIGHT_GREEN);
        label(c, attention > 0
                ? attention + " subject(s) are below their required attendance."
                : "Nice work! All recorded subjects meet their requirement.",
                62, 386, attention > 0 ? RED : GREEN, 10, true);

        rounded(c, 28, 365 + 55, 567, 766, 18, 0xFFFFFFFF);
        label(c, "SUBJECT ATTENDANCE", 48, 450, NAVY, 13, true);
        label(c, "A quick visual check against each subject's requirement", 48, 470, GREY, 9, false);
        int count = Math.min(rows.size(), 8);
        float top = 500;
        for (int i = 0; i < count; i++) {
            SubjectRow row = rows.get(i);
            float y = top + i * 30;
            label(c, shortName(row.name, 22), 48, y + 10, NAVY, 9, true);
            float left = 205, right = 485, barY = y + 2;
            rounded(c, left, barY, right, barY + 10, 5, 0xFFE9ECE8);
            float ratio = (float)Math.max(0, Math.min(1, row.percent / 100.0));
            rounded(c, left, barY, left + (right - left) * ratio, barY + 10, 5, statusColor(row));
            label(c, String.format(Locale.US, "%.1f%%", row.percent), 495, y + 10,
                    statusColor(row), 9, true);
        }
        if (rows.size() > 8) label(c, "+ " + (rows.size() - 8) + " more subjects listed on page 2",
                48, 748, GREY, 9, false);
        label(c, "A little progress every week adds up. Keep going!", 48, 790, GREEN, 10, true);
        label(c, "BunkBuddy  •  1 / 2", 475, 818, GREY, 8, false);
        doc.finishPage(page);
    }

    private static void drawDetails(PdfDocument doc, String name, String semester,
            List<SubjectRow> rows) {
        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(595, 842, 2).create();
        PdfDocument.Page page = doc.startPage(info);
        Canvas c = page.getCanvas();
        c.drawColor(PALE);
        rounded(c, 28, 28, 567, 130, 20, NAVY);
        label(c, "YOUR SUBJECT-BY-SUBJECT BREAKDOWN", 50, 66, 0xFFBFE2D2, 10, true);
        label(c, "The details, " + shortName(name, 22) + ".", 50, 103, 0xFFFFFFFF, 22, true);
        label(c, semester, 50, 120, 0xFFD6E8DF, 9, false);

        int visible = Math.min(rows.size(), 11);\n        float tableBottom = 220 + visible * 25;\n        rounded(c, 28, 148, 567, tableBottom, 16, 0xFFFFFFFF);
        label(c, "ATTENDANCE TABLE", 46, 175, NAVY, 11, true);
        label(c, "Subject", 46, 202, GREY, 8, true);
        label(c, "Att. / Held", 248, 202, GREY, 8, true);
        label(c, "Skipped", 340, 202, GREY, 8, true);
        label(c, "Current", 410, 202, GREY, 8, true);
        label(c, "Required", 492, 202, GREY, 8, true);
        line(c, 44, 211, 550, 211, 0xFFE5E8E4);
        int visible = Math.min(rows.size(), 10);
        for (int i = 0; i < visible; i++) {
            SubjectRow row = rows.get(i);
            float y = 233 + i * 25;
            label(c, shortName(row.name, 30), 46, y, NAVY, 8.5f, true);
            label(c, row.attended + " / " + row.held, 248, y, NAVY, 8.5f, false);
            label(c, String.valueOf(row.skipped()), 350, y, NAVY, 8.5f, false);
            label(c, String.format(Locale.US, "%.1f%%", row.percent), 410, y,
                    statusColor(row), 8.5f, true);
            label(c, String.format(Locale.US, "%.0f%%", row.required), 500, y, NAVY, 8.5f, false);
            if (i < visible - 1) line(c, 44, y + 8, 550, y + 8, 0xFFF0F1EE);
        }
        if (rows.size() > 10) {
            label(c, "Showing first 10 subjects. Open BunkBuddy for the complete live list.",
                    46, 485, GREY, 8, false);
        }

        float noteTop = rows.size() > 10 ? 510 : 475;
        rounded(c, 28, noteTop, 567, noteTop + 245, 18, 0xFFFFFFFF);
        label(c, "A NOTE FROM YOUR BUDDY", 48, noteTop + 32, GREEN, 11, true);
        int attention = 0;
        SubjectRow lowest = null;
        for (SubjectRow row : rows) {
            if (row.needsAttention()) attention++;
            if (lowest == null || row.percent < lowest.percent) lowest = row;
        }
        String first = attention == 0
                ? "You're meeting the attendance requirement in all recorded subjects. Nice work!"
                : "You have " + attention + " subject(s) below the required attendance. Start with the subjects marked in red.";
        label(c, first, 48, noteTop + 62, NAVY, 10, false);
        if (lowest != null) {
            String second = lowest.needsAttention()
                    ? "Your lowest subject is " + shortName(lowest.name, 28) + " at "
                        + String.format(Locale.US, "%.1f%%", lowest.percent)
                        + ". Focus on attending its upcoming classes."
                    : "Your lowest subject is " + shortName(lowest.name, 28) + ". Keep your attendance steady.";
            label(c, second, 48, noteTop + 94, NAVY, 10, false);
        }
        label(c, "Tip: Check BunkBuddy regularly so you can act before a subject becomes urgent.",
                48, noteTop + 140, GREEN, 9, true);
        label(c, "This report reflects the attendance recorded in BunkBuddy at the time it was generated.",
                48, noteTop + 177, GREY, 8, false);
        label(c, "BunkBuddy  •  2 / 2", 475, 818, GREY, 8, false);
        doc.finishPage(page);
    }
}
