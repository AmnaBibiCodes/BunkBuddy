package com.bunkbuddy.app;

import android.content.ContentResolver;
import android.net.Uri;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class XlsxTimetableReader {
    static final class Sheet {
        final String name;
        final ArrayList<LinkedHashMap<String, String>> rows = new ArrayList<>();
        Sheet(String name) { this.name = name; }
    }

    static final class Workbook {
        final ArrayList<Sheet> sheets = new ArrayList<>();
        final LinkedHashSet<String> sections = new LinkedHashSet<>();
    }

    static final class TimetableSlot {
        final String day;
        final String time;
        final String subject;
        TimetableSlot(String day, String time, String subject) {
            this.day = day; this.time = time; this.subject = subject;
        }
    }

    private static final String[] PERIOD_COLUMNS = {"E", "F", "G", "H", "J", "K"};
    private static final String[] PERIOD_TIMES = {
        "09:15–10:05", "10:05–10:55", "10:55–11:45",
        "11:45–12:35", "12:45–13:35", "13:35–14:25"
    };

    static Workbook read(ContentResolver resolver, Uri uri) throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        InputStream opened = resolver.openInputStream(uri);
        if (opened == null) throw new IllegalArgumentException("Could not open the selected file.");
        try (InputStream source = opened; ZipInputStream zip = new ZipInputStream(source)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = zip.read(buffer)) > 0) out.write(buffer, 0, n);
                    files.put(entry.getName(), out.toByteArray());
                }
            }
        }
        ArrayList<String> shared = readSharedStrings(files.get("xl/sharedStrings.xml"));
        Map<String, String> relationships = readRelationships(files.get("xl/_rels/workbook.xml.rels"));
        byte[] workbookXml = files.get("xl/workbook.xml");
        if (workbookXml == null) throw new IllegalArgumentException("This does not look like a valid .xlsx workbook.");
        Workbook workbook = new Workbook();
        XmlPullParser parser = parser(workbookXml);
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "sheet".equals(parser.getName())) {
                String name = attr(parser, "name");
                String rel = parser.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
                String path = relationships.get(rel);
                if (path == null) continue;
                byte[] xml = files.get(path);
                if (xml == null) continue;
                Sheet sheet = new Sheet(name == null ? path : name);
                readSheet(xml, shared, sheet);
                workbook.sheets.add(sheet);
                for (LinkedHashMap<String, String> row : sheet.rows) {
                    String section = sectionFrom(row.get("D"));
                    if (section != null) workbook.sections.add(section);
                }
            }
        }
        if (workbook.sheets.isEmpty()) throw new IllegalArgumentException("No readable worksheets were found in this Excel file.");
        return workbook;
    }

    private static ArrayList<String> readSharedStrings(byte[] xml) throws Exception {
        ArrayList<String> result = new ArrayList<>();
        if (xml == null) return result;
        XmlPullParser p = parser(xml);
        StringBuilder current = null;
        int event;
        while ((event = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "si".equals(p.getName())) current = new StringBuilder();
            else if (event == XmlPullParser.START_TAG && "t".equals(p.getName()) && current != null) current.append(p.nextText());
            else if (event == XmlPullParser.END_TAG && "si".equals(p.getName()) && current != null) {
                result.add(current.toString()); current = null;
            }
        }
        return result;
    }

    private static Map<String, String> readRelationships(byte[] xml) throws Exception {
        Map<String, String> result = new LinkedHashMap<>();
        XmlPullParser p = parser(xml);
        int event;
        while ((event = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "Relationship".equals(p.getName())) {
                String id = attr(p, "Id"), target = attr(p, "Target");
                if (id != null && target != null) {
                    String path = target.startsWith("/") ? target.substring(1) : "xl/" + target;
                    path = path.replace("xl/worksheets/../", "xl/");
                    result.put(id, path);
                }
            }
        }
        return result;
    }

    private static void readSheet(byte[] xml, ArrayList<String> shared, Sheet sheet) throws Exception {
        XmlPullParser p = parser(xml);
        LinkedHashMap<String, String> row = null;
        String cellRef = null, cellType = null, value = null;
        StringBuilder inline = null;
        int event;
        while ((event = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                String tag = p.getName();
                if ("row".equals(tag)) row = new LinkedHashMap<>();
                else if ("c".equals(tag)) {
                    cellRef = attr(p, "r"); cellType = attr(p, "t"); value = null; inline = null;
                } else if ("v".equals(tag) && cellRef != null) value = p.nextText();
                else if ("is".equals(tag) && cellRef != null) inline = new StringBuilder();
                else if ("t".equals(tag) && inline != null) inline.append(p.nextText());
            } else if (event == XmlPullParser.END_TAG) {
                String tag = p.getName();
                if ("c".equals(tag) && row != null && cellRef != null) {
                    String text = value == null ? (inline == null ? "" : inline.toString()) : value;
                    if ("s".equals(cellType)) {
                        try { text = shared.get(Integer.parseInt(text)); } catch (Exception ignored) { text = ""; }
                    }
                    row.put(columnOf(cellRef), text);
                    cellRef = null;
                } else if ("row".equals(tag) && row != null) {
                    sheet.rows.add(row); row = null;
                } else if ("is".equals(tag)) inline = null;
            }
        }
    }

    static ArrayList<String> sectionsFor(Sheet sheet) {
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (LinkedHashMap<String, String> row : sheet.rows) {
            String section = sectionFrom(row.get("D"));
            if (section != null) found.add(section);
        }
        return new ArrayList<>(found);
    }

    static ArrayList<String> subjectsFor(Sheet sheet, String selectedSection) {
        LinkedHashSet<String> subjects = new LinkedHashSet<>();
        String activeDay = "";
        for (LinkedHashMap<String, String> row : sheet.rows) {
            String day = row.get("C");
            if (day != null && isDay(day)) activeDay = day.trim();
            String sectionCell = row.get("D");
            if (sectionCell == null || !sameSection(sectionCell, selectedSection)) continue;
            for (String col : PERIOD_COLUMNS) {
                String raw = row.get(col);
                String subject = subjectWithType(raw);
                if (subject != null) subjects.add(subject);
            }
        }
        return new ArrayList<>(subjects);
    }

    static ArrayList<TimetableSlot> timetableFor(Sheet sheet, String selectedSection) {
        ArrayList<TimetableSlot> slots = new ArrayList<>();
        String activeDay = "";
        for (LinkedHashMap<String, String> row : sheet.rows) {
            String day = row.get("C");
            if (day != null && isDay(day)) activeDay = day.trim();
            String sectionCell = row.get("D");
            if (sectionCell == null || !sameSection(sectionCell, selectedSection)) continue;
            for (int i = 0; i < PERIOD_COLUMNS.length; i++) {
                String subject = subjectWithType(row.get(PERIOD_COLUMNS[i]));
                if (subject != null && !activeDay.isEmpty())
                    slots.add(new TimetableSlot(activeDay, PERIOD_TIMES[i], subject));
            }
        }
        return slots;
    }

    static String previewFor(Sheet sheet, String selectedSection) {
        StringBuilder out = new StringBuilder();
        String activeDay = "";
        int count = 0;
        for (LinkedHashMap<String, String> row : sheet.rows) {
            String day = row.get("C");
            if (day != null && isDay(day)) activeDay = day.trim();
            String sectionCell = row.get("D");
            if (sectionCell == null || !sameSection(sectionCell, selectedSection)) continue;
            for (int i = 0; i < PERIOD_COLUMNS.length; i++) {
                String raw = row.get(PERIOD_COLUMNS[i]);
                String subject = subjectWithType(raw);
                if (subject != null) {
                    if (count++ < 35) out.append(activeDay.isEmpty() ? "Class" : activeDay)
                        .append(" • ").append(PERIOD_TIMES[i]).append("\n")
                        .append(subject).append("\n");
                }
            }
        }
        if (count == 0) return "No class entries were detected for this section. Choose another worksheet or section.";
        if (count > 35) out.append("…and ").append(count - 35).append(" more period entries.");
        return out.toString();
    }

    // Read the class marker before removing room/teacher details.
    // CL / CS Lab / Lab = practical; R = theory. Unknown formats remain unsuffixed.
    private static String subjectWithType(String raw) {
        String subject = cleanSubject(raw);
        if (subject == null) return null;
        subject = canonicalSubject(subject);
        String type = classType(raw);
        return type == null ? subject : subject + " (" + type + ")";
    }

    // The timetable uses several shortened spellings for the same course on different days.
    // Normalize those labels so one course does not appear as multiple subjects.
    private static String canonicalSubject(String subject) {
        String key = subject.toLowerCase(java.util.Locale.ROOT)
            .replaceAll("[^a-z0-9]+", " ").trim();
        if (key.equals("app of ict") || key.equals("appl of ict")
            || key.equals("application of ict") || key.equals("ict"))
            return "Application of ICT";
        if (key.equals("calc anlyt geo") || key.equals("cal anlyt geo")
            || key.equals("calc analytical geo") || key.equals("cal analytical geo"))
            return "Calculus & Analytical Geometry";
        if (key.equals("discrete strs") || key.equals("discrete stru")
            || key.equals("discrete structures"))
            return "Discrete Structures";
        if (key.equals("prog fund") || key.equals("prog fundamentals")
            || key.equals("programming fundamentals"))
            return "Programming Fundamentals";
        if (key.equals("func eng") || key.equals("functional english"))
            return "Functional English";
        if (key.equals("financial acc") || key.equals("financial accounting"))
            return "Financial Accounting";
        if (key.equals("data str") || key.equals("data structures"))
            return "Data Structures";
        if (key.equals("info sec") || key.equals("information security"))
            return "Information Security";
        if (key.equals("comp n w") || key.equals("computer networks"))
            return "Computer Networks";
        if (key.equals("ai ci")) return "AI";
        return subject;
    }

    private static String classType(String raw) {
        if (raw == null) return null;
        String value = raw.replace('\n', ' ').replace('\r', ' ');
        if (java.util.regex.Pattern.compile("(?i)\\b(CL|CS\\s*Lab|Lab)\\s*#?\\s*\\d+\\b").matcher(value).find())
            return "Lab";
        if (java.util.regex.Pattern.compile("(?i)\\bR\\s*#\\s*\\d+\\b").matcher(value).find()
            || java.util.regex.Pattern.compile("(?i)\\bR\\s+\\d+\\b").matcher(value).find())
            return "Theory";
        return null;
    }

    private static String cleanSubject(String raw) {
        if (raw == null) return null;
        String s = raw.replace('\n', ' ').replace('\r', ' ').trim();
        if (s.isEmpty()) return null;
        String lower = s.toLowerCase();
        if (lower.contains("room") || lower.contains("period") || lower.contains("time table") ||
            lower.equals("subject") || lower.equals("course") || lower.matches("p\\s*\\d+")) return null;
        s = s.replaceAll("\\([^)]*\\)", " ");
        s = s.replaceAll("(?i)\\b(CS\\s*Lab|CL|Lab|R)\\s*#?\\s*\\d+\\b", " ");
        s = s.replaceAll("(?i)\\b(P|C)\\s*\\d+\\b", " ");
        s = s.replaceAll("\\s+", " ").replaceAll("^[\\s,;:/-]+|[\\s,;:/-]+$", "").trim();
        if (s.length() < 2 || s.matches("(?i)^(lab|lecture|tutorial|recitation|class|break|jumma break|lunch)$")) return null;
        return s;
    }

    private static String sectionFrom(String value) {
        if (value == null) return null;
        // Match the longest Roman semester first (VIII before VII, III before II).
        // The separator accepts formats such as "BSCS I-A", "BSCS I- A", and "BSCS I - A".
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
            "(?i)\\b(BSCS|BSIT|BSE|BBA|MSCS|MSIT)\\s*(VIII|VII|VI|V|IV|III|II|I|[1-8])(?:\\s*-\\s*|\\s+)?([A-Z])?\\b"
        ).matcher(value.trim());
        if (!m.find()) return null;
        String semester = m.group(1).toUpperCase() + " " + m.group(2).toUpperCase();
        return m.group(3) == null ? semester : semester + "-" + m.group(3).toUpperCase();
    }

    private static boolean sameSection(String value, String selected) {
        String a = sectionFrom(value);
        return a != null && a.equalsIgnoreCase(selected);
    }
    private static boolean isDay(String s) {
        String x = s.trim().toLowerCase();
        return x.startsWith("mon") || x.startsWith("tue") || x.startsWith("wed") ||
            x.startsWith("thu") || x.startsWith("fri") || x.startsWith("sat") || x.startsWith("sun");
    }
    private static String columnOf(String ref) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ref.length(); i++) {
            char c = ref.charAt(i);
            if (Character.isLetter(c)) b.append(c);
            else break;
        }
        return b.toString();
    }
    private static XmlPullParser parser(byte[] xml) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");
        return p;
    }
    private static String attr(XmlPullParser p, String name) {
        return p.getAttributeValue(null, name);
    }
}
