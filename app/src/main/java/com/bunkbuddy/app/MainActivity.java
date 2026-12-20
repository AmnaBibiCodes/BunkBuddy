package com.bunkbuddy.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.widget.ProgressBar;
import android.widget.ImageView;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.GoogleAuthProvider;

import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import java.util.Collections;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.tensorflow.lite.Interpreter;

public class MainActivity extends Activity {
    private final int ink = Color.rgb(36, 52, 71);
    private final int paper = Color.rgb(246, 245, 241);
    private final int accent = Color.rgb(58, 128, 107);
    private final int muted = Color.rgb(111, 119, 125);
    private SharedPreferences prefs;
    private FirebaseAuth firebaseAuth;
    private final ArrayList<Subject> subjects = new ArrayList<>();
    private final ArrayList<String> history = new ArrayList<>();
    private final ArrayList<XlsxTimetableReader.TimetableSlot> timetableSlots = new ArrayList<>();
    private LinearLayout page, subjectList, historyList;
    private TextView overall, statsSummary;
    private EditText searchField;
    private boolean sortLowestFirst = false;
    private final ArrayList<Integer> selectedHistoryIndices = new ArrayList<>();
    private boolean historySelectionMode = false;
    private LinearLayout historyActions;
    private TextView historySelectionLabel;
    private Button selectAllHistoryButton;
    private Button deleteSelectedHistoryButton;
    private static final int PICK_TIMETABLE = 4107;
    private static final int CREATE_ATTENDANCE_XLSX = 4108;
    private XlsxTimetableReader.Workbook importedWorkbook;
    private Interpreter riskInterpreter;

    private static class Subject {
        String name;
        int attended;
        int held;
        double threshold = 85.0;
        Subject(String name, int attended, int held) {
            this.name = name; this.attended = attended; this.held = held;
        }
        double percent() { return held == 0 ? 100.0 : attended * 100.0 / held; }
    }

    private static class RecentAttendance {
        int count;
        int missed;
        double rate() {
            return count > 0 ? missed / (double) count : 0.0;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(36, 52, 71));
        getWindow().setNavigationBarColor(Color.rgb(36, 52, 71));
        prefs = getSharedPreferences("bunkbuddy_data", MODE_PRIVATE);
        firebaseAuth = FirebaseAuth.getInstance();
        loadData();
        showSplash();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            FirebaseUser user = firebaseAuth.getCurrentUser();
            if (user != null && user.isEmailVerified()) {
                prefs.edit().putString("active_user", user.getEmail()).apply();
                render();
            } else {
                if (user != null) firebaseAuth.signOut();
                prefs.edit().remove("active_user").apply();
                showAuthScreen(false);
            }
        }, 1250);
    }

    private void showSplash() {
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setGravity(Gravity.CENTER);
        splash.setPadding(dp(28), dp(28), dp(28), dp(28));
        splash.setBackgroundColor(Color.rgb(246, 245, 241));

        ImageView owl = new ImageView(this);
        owl.setImageResource(R.drawable.bunkbuddy_owl);
        owl.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(220), dp(220));
        splash.addView(owl, logoLp);

        TextView name = text("BunkBuddy", 34, ink, true);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(12);
        splash.addView(name, nameLp);

        TextView tagline = text("Track. Attend. Excel.", 15, muted, false);
        tagline.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams taglineLp = new LinearLayout.LayoutParams(-1, -2);        taglineLp.topMargin = dp(5);
        splash.addView(tagline, taglineLp);
        setContentView(splash);
    }


    private void showAuthScreen(boolean signup) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(26), dp(24), dp(26), dp(28));
        scroll.addView(root);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.bunkbuddy_owl);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(logo, new LinearLayout.LayoutParams(dp(112), dp(112)));
        TextView heading = text(signup ? "Create your account" : "Welcome back!", 27, ink, true);
        heading.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(-1, -2);
        headingLp.topMargin = dp(10);
        root.addView(heading, headingLp);
        TextView subtitle = text(signup ? "Create your BunkBuddy account securely." : "Sign in to continue to BunkBuddy.", 14, muted, false);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(6);
        root.addView(subtitle, subtitleLp);

        LinearLayout form = card();
        LinearLayout.LayoutParams formLp = new LinearLayout.LayoutParams(-1, -2);
        formLp.topMargin = dp(24);
        root.addView(form, formLp);
        EditText email = authField("Enter your email address", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        form.addView(email);
        gap(form, 10);
        EditText password = authField("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        addPasswordRow(form, password);

        if (signup) {
            gap(form, 10);
            EditText confirm = authField("Confirm password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            addPasswordRow(form, confirm);
            gap(form, 15);
            Button create = smallButton("Create account");
            form.addView(create, new LinearLayout.LayoutParams(-1, dp(48)));
            create.setOnClickListener(v -> {
                String address = email.getText().toString().trim().toLowerCase(Locale.ROOT);
                String pass = password.getText().toString();
                String repeated = confirm.getText().toString();
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                    showMessage("Enter a valid email address."); return;
                }
                if (pass.length() < 8) {
                    showMessage("Use a password with at least 8 characters."); return;
                }
                if (!pass.equals(repeated)) {
                    showMessage("The passwords do not match."); return;
                }
                create.setEnabled(false);
                firebaseAuth.createUserWithEmailAndPassword(address, pass)
                    .addOnCompleteListener(this, task -> {
                        create.setEnabled(true);
                        if (!task.isSuccessful()) {
                            showMessage("Couldn't create account: " +
                                (task.getException() == null ? "Please try again." : task.getException().getLocalizedMessage()));
                            return;
                        }
                        FirebaseUser user = firebaseAuth.getCurrentUser();
                        if (user == null) {
                            showMessage("Account created, but we couldn't open the new account. Please log in.");
                            return;
                        }
                        user.sendEmailVerification().addOnCompleteListener(this, verification -> {
                            firebaseAuth.signOut();
                            prefs.edit().remove("active_user").apply();
                            showAuthScreen(false);
                            showMessage(verification.isSuccessful()
                                ? "Account created! We sent a verification link to " + address +
                                    ". Open that email, verify your address, then log in."
                                : "Your account was created, but the verification email could not be sent. Log in to try again or check your internet connection.");
                        });
                    });
            });
        } else {
            gap(form, 15);
            Button login = smallButton("Log in");
            form.addView(login, new LinearLayout.LayoutParams(-1, dp(48)));
            login.setOnClickListener(v -> {
                String address = email.getText().toString().trim().toLowerCase(Locale.ROOT);
                String pass = password.getText().toString();
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches() || pass.isEmpty()) {
                    showMessage("Enter your email address and password."); return;
                }
                login.setEnabled(false);
                firebaseAuth.signInWithEmailAndPassword(address, pass)
                    .addOnCompleteListener(this, task -> {
                        login.setEnabled(true);
                        if (!task.isSuccessful()) {
                            showMessage("Couldn't log in: " +
                                (task.getException() == null ? "Check your email and password." : task.getException().getLocalizedMessage()));
                            return;
                        }
                        FirebaseUser user = firebaseAuth.getCurrentUser();
                        if (user == null) {
                            firebaseAuth.signOut();
                            showMessage("Couldn't load your account. Please try again.");
                            return;
                        }
                        if (!user.isEmailVerified()) {
                            showThemedDialog(new AlertDialog.Builder(this)
                                .setTitle("Verify your email")
                                .setMessage("Please verify " + address + " before logging in.")
                                .setPositiveButton("Resend verification email", (dialog, which) ->
                                    user.sendEmailVerification().addOnCompleteListener(this, sent -> {
                                        firebaseAuth.signOut();
                                        showAuthScreen(false);
                                        showMessage(sent.isSuccessful()
                                            ? "A new verification link has been sent to " + address + "."
                                            : "We couldn't send the email. Please try again later.");
                                    }))
                                .setNegativeButton("OK", (dialog, which) -> {
                                    firebaseAuth.signOut();
                                    showAuthScreen(false);
                                })
                                .setOnCancelListener(dialog -> {
                                    firebaseAuth.signOut();
                                    showAuthScreen(false);
                                })
                                );
                            return;
                        }
                        prefs.edit().putString("active_user", user.getEmail()).apply();
                        render();
                    });
            });
            gap(form, 8);
            TextView reset = text("Forgot password?", 13, accent, true);
            reset.setGravity(Gravity.CENTER);
            form.addView(reset, new LinearLayout.LayoutParams(-1, dp(38)));
            reset.setOnClickListener(v -> {
                String address = email.getText().toString().trim().toLowerCase(Locale.ROOT);
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
                    showMessage("Enter your email address above first."); return;
                }
                firebaseAuth.sendPasswordResetEmail(address).addOnCompleteListener(this, task ->
                    showMessage(task.isSuccessful()
                        ? "Password reset email sent to " + address + "."                        : "Couldn't send reset email. " +
                            (task.getException() == null ? "Please try again." : task.getException().getLocalizedMessage())));
            });
        }

        gap(root, 16);
        TextView or = text("OR", 12, muted, true);
        or.setGravity(Gravity.CENTER);
        root.addView(or, new LinearLayout.LayoutParams(-1, -2));
        gap(root, 12);
        Button google = new Button(this);
        google.setText("G   Continue with Google");
        google.setAllCaps(false);
        google.setTextSize(15);
        google.setTextColor(ink);
        google.setBackground(bg(Color.WHITE, 14));
        root.addView(google, new LinearLayout.LayoutParams(-1, dp(50)));
        google.setOnClickListener(v -> signInWithGoogle(google));
        gap(root, 18);
        LinearLayout switchRow = new LinearLayout(this);
        switchRow.setGravity(Gravity.CENTER);
        TextView prompt = text(signup ? "Already have an account? " : "New to BunkBuddy? ", 14, muted, false);
        TextView action = text(signup ? "Log in" : "Create account", 14, accent, true);
        switchRow.addView(prompt);
        switchRow.addView(action);
        action.setOnClickListener(v -> showAuthScreen(!signup));
        root.addView(switchRow);
        setContentView(scroll);
    }

    private void signInWithGoogle(Button googleButton) {
        googleButton.setEnabled(false);

        try {
            GetGoogleIdOption googleOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(getString(R.string.default_web_client_id))
                .setAutoSelectEnabled(false)
                .build();

            GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build();

            CredentialManager credentialManager = CredentialManager.create(this);
            credentialManager.getCredentialAsync(
                this,
                request,
                null,
                getMainExecutor(),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        Credential credential = result.getCredential();

                        if (credential instanceof CustomCredential
                            && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(
                                ((CustomCredential) credential).getType())) {
                            try {
                                GoogleIdTokenCredential googleCredential =
                                    GoogleIdTokenCredential.createFrom(((CustomCredential) credential).getData());
                                String idToken = googleCredential.getIdToken();
                                AuthCredential firebaseCredential =
                                    GoogleAuthProvider.getCredential(idToken, null);

                                firebaseAuth.signInWithCredential(firebaseCredential)
                                    .addOnCompleteListener(MainActivity.this, task -> {
                                        googleButton.setEnabled(true);
                                        if (!task.isSuccessful()) {
                                            showMessage("Google sign-in failed: " +
                                                (task.getException() == null
                                                    ? "Please try again."
                                                    : task.getException().getLocalizedMessage()));
                                            return;
                                        }

                                        FirebaseUser user = firebaseAuth.getCurrentUser();
                                        if (user == null) {
                                            showMessage("Google account was signed in, but we couldn't load your profile.");
                                            return;
                                        }

                                        prefs.edit().putString("active_user", user.getEmail()).apply();
                                        render();
                                    });
                            } catch (Exception ex) {
                                googleButton.setEnabled(true);
                                showMessage("Couldn't read your Google account credentials. Please try again.");
                            }
                        } else {
                            googleButton.setEnabled(true);
                            showMessage("Please choose a Google account to continue.");
                        }
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        googleButton.setEnabled(true);
                        showMessage("Google sign-in cancelled or unavailable: " +
                            (e.getLocalizedMessage() == null
                                ? "Please try again."
                                : e.getLocalizedMessage()));
                    }
                }
            );
        } catch (Exception ex) {
            googleButton.setEnabled(true);
            showMessage("Google sign-in couldn't start: " +
                (ex.getLocalizedMessage() == null ? "Please try again." : ex.getLocalizedMessage()));
        }
    }

    private EditText authField(String hint, int type) {
        EditText field = dialogField(hint, type);
        field.setTextColor(ink);
        field.setHintTextColor(muted);
        field.setPadding(dp(14), dp(12), dp(14), dp(12));
        field.setBackground(bg(paper, 12));
        return field;
    }

    private void addPasswordRow(LinearLayout parent, EditText password) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(password, new LinearLayout.LayoutParams(0, dp(50), 1));
        Button eye = new Button(this);
        eye.setText("Show");
        eye.setAllCaps(false);
        eye.setTextSize(12);
        eye.setTextColor(accent);
        eye.setBackgroundColor(Color.TRANSPARENT);
        row.addView(eye, new LinearLayout.LayoutParams(dp(62), dp(48)));
        eye.setOnClickListener(v -> {
            boolean showing = (password.getInputType() & InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
            password.setInputType(showing
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            password.setSelection(password.getText().length());
            eye.setText(showing ? "Show" : "Hide");
        });
        parent.addView(row);
    }

    private String passwordHash(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(("BunkBuddy-local-demo:" + password).getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte value : bytes) result.append(String.format(Locale.US, "%02x", value));
            return result.toString();        } catch (Exception ex) { return ""; }
    }

    private void logout() {
        firebaseAuth.signOut();
        prefs.edit().remove("active_user").apply();
        showAuthScreen(false);
    }

    private void loadData() {
        subjects.clear(); history.clear();
        try {
            JSONArray saved = new JSONArray(prefs.getString("subjects", "[]"));
            for (int i = 0; i < saved.length(); i++) {
                JSONObject o = saved.getJSONObject(i);
                Subject subject = new Subject(o.getString("name"), o.getInt("attended"), o.getInt("held"));
                subject.threshold = o.optDouble("threshold", 85.0);
                if (Math.abs(subject.threshold - 75.0) < 0.0001) subject.threshold = 85.0;
                subjects.add(subject);
            }
            JSONArray logs = new JSONArray(prefs.getString("history", "[]"));
            for (int i = 0; i < logs.length(); i++) history.add(logs.getString(i));
            JSONArray savedSlots = new JSONArray(prefs.getString("timetable_slots", "[]"));
            for (int i = 0; i < savedSlots.length(); i++) {
                JSONObject slot = savedSlots.getJSONObject(i);
                timetableSlots.add(new XlsxTimetableReader.TimetableSlot(
                    slot.getString("day"), slot.getString("time"), slot.getString("subject")));
            }
        } catch (Exception ignored) { }
    }

    private void saveData() {
        try {
            JSONArray saved = new JSONArray();
            for (Subject s : subjects) {
                JSONObject o = new JSONObject();
                o.put("name", s.name); o.put("attended", s.attended); o.put("held", s.held);
                o.put("threshold", s.threshold);
                saved.put(o);
            }
            JSONArray logs = new JSONArray();
            for (String item : history) logs.put(item);
            JSONArray slots = new JSONArray();
            for (XlsxTimetableReader.TimetableSlot slot : timetableSlots) {
                JSONObject item = new JSONObject();
                item.put("day", slot.day); item.put("time", slot.time); item.put("subject", slot.subject);
                slots.put(item);
            }
            prefs.edit().putString("subjects", saved.toString())
                .putString("history", logs.toString())
                .putString("timetable_slots", slots.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void render() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(25), dp(20), dp(30));
        scroll.addView(page);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.addView(text("BunkBuddy", 30, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button logout = smallButton("Log out");
        topBar.addView(logout);
        logout.setOnClickListener(v -> logout());
        page.addView(topBar);
        gap(page, 4);
        page.addView(text("Your attendance, without the guesswork.", 14, muted, false));
        Button importTimetable = smallButton("Upload Excel timetable");
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(-1, dp(46));
        importLp.topMargin = dp(15);
        page.addView(importTimetable, importLp);
        importTimetable.setOnClickListener(v -> chooseTimetable());
        Button viewTimetable = smallButton("View weekly timetable");
        LinearLayout.LayoutParams viewTimetableLp = new LinearLayout.LayoutParams(-1, dp(44));
        viewTimetableLp.topMargin = dp(8);
        page.addView(viewTimetable, viewTimetableLp);
        viewTimetable.setOnClickListener(v -> showWeeklyTimetable());
        Button semesterSettings = smallButton("Semester dates & holidays");
        LinearLayout.LayoutParams semesterSettingsLp = new LinearLayout.LayoutParams(-1, dp(42));
        semesterSettingsLp.topMargin = dp(8);
        page.addView(semesterSettings, semesterSettingsLp);
        semesterSettings.setOnClickListener(v -> showSemesterSetupDialog());

        LinearLayout hero = card();
        hero.setBackground(bg(ink, 20));
        hero.addView(text("YOUR ATTENDANCE OVERVIEW", 11, Color.rgb(226, 190, 145), true));
        gap(hero, 9);
        overall = text("0%", 34, Color.WHITE, true);
        hero.addView(overall);
        hero.addView(text("Average attendance across your subjects", 13, Color.rgb(230, 234, 237), false));
        gap(hero, 8);
        statsSummary = text("0 subjects  •  0 periods attended  •  0 missed", 12, Color.rgb(230, 234, 237), false);
        hero.addView(statsSummary);
        gap(page, 20); page.addView(hero);

        LinearLayout subjectHeader = new LinearLayout(this);
        subjectHeader.setGravity(Gravity.CENTER_VERTICAL);
        subjectHeader.addView(text("My subjects", 20, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button add = smallButton("Add subject");
        subjectHeader.addView(add); add.setOnClickListener(v -> showAddSubject());
        gap(page, 20); page.addView(subjectHeader);

        searchField = dialogField("Search subjects...", InputType.TYPE_CLASS_TEXT);
        searchField.setPadding(dp(12), dp(8), dp(12), dp(8));
        searchField.setBackground(bg(Color.WHITE, 12));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-1, -2);
        searchLp.topMargin = dp(10); page.addView(searchField, searchLp);
        Button sortButton = smallButton("Sort: default order");
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(-2, dp(40));
        sortLp.topMargin = dp(7); page.addView(sortButton, sortLp);
        sortButton.setOnClickListener(v -> {
            sortLowestFirst = !sortLowestFirst;
            sortButton.setText(sortLowestFirst ? "Sort: lowest attendance first" : "Sort: default order");
            refreshContent();
        });
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { refreshContent(); }
            @Override public void afterTextChanged(Editable value) { }
        });
        subjectList = new LinearLayout(this); subjectList.setOrientation(1);
        gap(page, 10); page.addView(subjectList);

        LinearLayout historyHeader = new LinearLayout(this);
        historyHeader.setGravity(Gravity.CENTER_VERTICAL);
        historyHeader.addView(text("Attendance history", 20, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button undo = smallButton("Undo last"); historyHeader.addView(undo);
        Button export = smallButton("Export Excel");
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(-2, -2);
        exportLp.leftMargin = dp(6); historyHeader.addView(export, exportLp);
        undo.setOnClickListener(v -> undoLastAttendance());
        export.setOnClickListener(v -> exportReport());
        gap(page, 22); page.addView(historyHeader);

        historyActions = new LinearLayout(this);
        historyActions.setGravity(Gravity.CENTER_VERTICAL);
        historySelectionLabel = text("Hold an entry to select it", 12, muted, false);
        historyActions.addView(historySelectionLabel, new LinearLayout.LayoutParams(0, -2, 1));
        selectAllHistoryButton = smallButton("Select all");
        historyActions.addView(selectAllHistoryButton);
        deleteSelectedHistoryButton = smallButton("Delete selected");
        LinearLayout.LayoutParams deleteHistoryLp = new LinearLayout.LayoutParams(-2, dp(40));
        deleteHistoryLp.leftMargin = dp(7);
        historyActions.addView(deleteSelectedHistoryButton, deleteHistoryLp);
        selectAllHistoryButton.setOnClickListener(v -> toggleSelectAllHistory());
        deleteSelectedHistoryButton.setOnClickListener(v -> confirmDeleteSelectedHistory());
        gap(page, 8); page.addView(historyActions);

        historyList = new LinearLayout(this); historyList.setOrientation(1);
        gap(page, 8); page.addView(historyList);
        gap(page, 18);
        TextView note = text("Signed in as " + prefs.getString("active_user", "student") + ". This demo account and attendance data are stored on this phone only.", 12, muted, false);
        page.addView(note);
        setContentView(scroll);
        refreshContent();
    }


    private void chooseTimetable() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(pick, PICK_TIMETABLE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == CREATE_ATTENDANCE_XLSX) {
            try {
                writeAttendanceWorkbook(uri);
                showMessage("Excel attendance report saved successfully.");
            } catch (Exception ex) {
                showMessage("Couldn't save the Excel report. Details: " + ex.getMessage());
            }
            return;
        }
        if (requestCode != PICK_TIMETABLE) return;
        try {
            importedWorkbook = XlsxTimetableReader.read(getContentResolver(), uri);
            ArrayList<String> names = new ArrayList<>();
            for (XlsxTimetableReader.Sheet sheet : importedWorkbook.sheets) names.add(sheet.name);
            chooseSheet(names);
        } catch (Exception ex) {
            showMessage("Couldn't read this Excel file. Please choose a valid .xlsx timetable. Details: " + ex.getMessage());
        }
    }

    private void chooseSheet(ArrayList<String> names) {
        String[] options = names.toArray(new String[0]);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Choose timetable worksheet")
            .setItems(options, (dialog, which) -> {
                XlsxTimetableReader.Sheet selected = importedWorkbook.sheets.get(which);
                ArrayList<String> sections = XlsxTimetableReader.sectionsFor(selected);
                if (sections.isEmpty()) {
                    showMessage("I couldn't detect degree/semester/section labels in this worksheet. Please choose a timetable sheet that includes labels such as BSCS V-A.");
                    return;
                }
                chooseSemester(selected, sections);
            }).setNegativeButton("Cancel", null));
    }

    private void chooseSemester(XlsxTimetableReader.Sheet sheet, ArrayList<String> sections) {
        ArrayList<String> semesters = new ArrayList<>();
        for (String section : sections) {
            int dash = section.lastIndexOf('-');
            String semester = dash > 0 ? section.substring(0, dash).trim() : section;
            if (!semesters.contains(semester)) semesters.add(semester);
        }
        String[] options = semesters.toArray(new String[0]);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Choose degree and semester")
            .setItems(options, (dialog, which) -> chooseSection(sheet, sections, semesters.get(which)))
            .setNegativeButton("Back", (dialog, which) -> chooseSheet(sheetNames())));
    }

    private void chooseSection(XlsxTimetableReader.Sheet sheet, ArrayList<String> sections, String semester) {
        ArrayList<String> matching = new ArrayList<>();
        for (String section : sections)
            if (section.equals(semester) || section.startsWith(semester + "-")) matching.add(section);
        String[] options = matching.toArray(new String[0]);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Choose section")
            .setItems(options, (dialog, which) -> previewImport(sheet, matching.get(which)))
            .setNegativeButton("Back", (dialog, which) -> chooseSemester(sheet, sections)));
    }

    private ArrayList<String> sheetNames() {
        ArrayList<String> names = new ArrayList<>();
        if (importedWorkbook != null)
            for (XlsxTimetableReader.Sheet sheet : importedWorkbook.sheets) names.add(sheet.name);
        return names;
    }

    private void previewImport(XlsxTimetableReader.Sheet sheet, String section) {
        ArrayList<String> extracted = XlsxTimetableReader.subjectsFor(sheet, section);
        ArrayList<XlsxTimetableReader.TimetableSlot> extractedSlots = XlsxTimetableReader.timetableFor(sheet, section);
        String preview = XlsxTimetableReader.previewFor(sheet, section);
        int theoryPeriods = 0, labPeriods = 0;
        for (XlsxTimetableReader.TimetableSlot slot : extractedSlots) {
            if (slot.subject.endsWith("(Lab)")) labPeriods++;
            else if (slot.subject.endsWith("(Theory)")) theoryPeriods++;
        }
        double detectedCreditHours = theoryPeriods + labPeriods / 3.0;
        if (extracted.isEmpty() || extractedSlots.isEmpty()) {
            showMessage("No subjects could be extracted for " + section + ". Try another section.");
            return;
        }
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Preview • " + section)
            .setMessage("Worksheet: " + sheet.name + "\nDetected subjects: " + extracted.size() + "\nClass periods: " + extractedSlots.size() + "\n\n" + preview +
                "\nWeekly periods: " + extractedSlots.size() +
                "\nDetected theory periods: " + theoryPeriods + " • Lab periods: " + labPeriods +
                "\nEstimated credit hours: " + formatCreditHours(detectedCreditHours) +
                "\n\nCredit-hour estimate: 1 per theory period and 1 per 3 lab periods. Check it before importing.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Import subjects", (dialog, which) -> {
                int added = 0;
                for (String name : extracted) {
                    boolean exists = false;
                    for (Subject s : subjects) if (s.name.equalsIgnoreCase(name)) { exists = true; break; }
                    if (!exists) {
                        subjects.add(new Subject(name, 0, 0));
                        added++;
                    }
                }
                timetableSlots.clear();
                timetableSlots.addAll(extractedSlots);
                addHistory("Imported " + added + " subjects and " + extractedSlots.size() + " class periods from " + sheet.name + " • " + section);
                prefs.edit().putString("timetable_section", section).putString("timetable_sheet", sheet.name).apply();
                saveData();
                refreshContent();
                showSemesterSetupDialog();
            }));
    }

    private void showWeeklyTimetable() {
        if (timetableSlots.isEmpty()) {
            showMessage("No weekly timetable saved yet. Upload your Excel timetable and import your section first.");
            return;
        }
        String section = prefs.getString("timetable_section", "Selected section");
        String sheet = prefs.getString("timetable_sheet", "");
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(10));
        content.addView(text(section, 18, ink, true));
        if (!sheet.isEmpty()) content.addView(text(sheet, 12, muted, false));
        String[] days = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (String day : days) {
            ArrayList<XlsxTimetableReader.TimetableSlot> daily = new ArrayList<>();
            for (XlsxTimetableReader.TimetableSlot slot : timetableSlots)
                if (slot.day.toLowerCase(Locale.ROOT).startsWith(day.substring(0, 3).toLowerCase(Locale.ROOT)))
                    daily.add(slot);
            if (daily.isEmpty()) continue;
            gap(content, 12);
            content.addView(text(day, 16, accent, true));
            for (XlsxTimetableReader.TimetableSlot slot : daily) {
                LinearLayout item = card();
                item.setPadding(dp(12), dp(10), dp(12), dp(10));
                item.addView(text(slot.time, 12, muted, true));
                gap(item, 3);
                item.addView(text(slot.subject, 15, ink, true));
                LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
                itemLp.topMargin = dp(6);
                content.addView(item, itemLp);
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);        showThemedDialog(new AlertDialog.Builder(this).setTitle("My weekly timetable")
            .setView(scroll).setPositiveButton("Close", null)
            .setNeutralButton("Replace timetable", (dialog, which) -> chooseTimetable()));
    }

    private void refreshContent() {
        double total = 0; int count = 0;
        for (Subject s : subjects) { total += s.percent(); count++; }
        overall.setText(count == 0 ? "—" : String.format(Locale.getDefault(), "%.1f%%", total / count));
        int attendedTotal = 0, heldTotal = 0;
        for (Subject subject : subjects) { attendedTotal += subject.attended; heldTotal += subject.held; }
        statsSummary.setText(subjects.size() + " subjects  •  " + attendedTotal + " periods attended  •  " +
            (heldTotal - attendedTotal) + " periods missed");

        subjectList.removeAllViews();
        if (subjects.isEmpty()) subjectList.addView(emptyMessage("No subjects yet. Tap Add subject to create your first one."));
        else {
            ArrayList<Integer> visible = new ArrayList<>();
            String query = searchField == null ? "" : searchField.getText().toString().trim().toLowerCase(Locale.getDefault());
            for (int i = 0; i < subjects.size(); i++)
                if (subjects.get(i).name.toLowerCase(Locale.getDefault()).contains(query)) visible.add(i);
            if (sortLowestFirst) Collections.sort(visible, (a, b) ->
                Double.compare(subjects.get(a).percent(), subjects.get(b).percent()));
            if (visible.isEmpty()) subjectList.addView(emptyMessage("No subjects match your search."));
            else for (int index : visible) addSubjectCard(index);
        }

        historyList.removeAllViews();
        if (history.isEmpty()) {
            historyList.addView(emptyMessage("Your class activity will appear here."));
            historyActions.setVisibility(View.GONE);
            historySelectionMode = false;
            selectedHistoryIndices.clear();
        } else {
            historyActions.setVisibility(View.VISIBLE);
            historySelectionLabel.setText(historySelectionMode
                ? selectedHistoryIndices.size() + " selected"
                : "Hold an entry to select it");
            selectAllHistoryButton.setText(
                selectedHistoryIndices.size() == history.size() ? "Deselect all" : "Select all");
            deleteSelectedHistoryButton.setEnabled(!selectedHistoryIndices.isEmpty());
            deleteSelectedHistoryButton.setAlpha(selectedHistoryIndices.isEmpty() ? 0.5f : 1.0f);
            for (int i = history.size() - 1; i >= 0; i--) {
                final int historyIndex = i;
                boolean selected = selectedHistoryIndices.contains(i);
                TextView item = text((selected ? "✓  " : "") + history.get(i), 12,
                    selected ? ink : muted, selected);
                item.setPadding(dp(12), dp(13), dp(12), dp(13));
                item.setBackground(bg(selected ? Color.rgb(232, 239, 235) : Color.WHITE, 10));
                item.setOnLongClickListener(v -> {
                    if (!historySelectionMode) historySelectionMode = true;
                    toggleHistorySelection(historyIndex);
                    return true;
                });
                item.setOnClickListener(v -> {
                    if (historySelectionMode) toggleHistorySelection(historyIndex);
                    else {
                        historySelectionMode = true;
                        toggleHistorySelection(historyIndex);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = dp(6);
                historyList.addView(item, lp);
            }
        }
    }

    private void toggleHistorySelection(int index) {
        if (selectedHistoryIndices.contains(index)) selectedHistoryIndices.remove(Integer.valueOf(index));
        else selectedHistoryIndices.add(index);
        if (selectedHistoryIndices.isEmpty()) historySelectionMode = false;
        refreshContent();
    }

    private void toggleSelectAllHistory() {
        if (selectedHistoryIndices.size() == history.size()) {
            selectedHistoryIndices.clear();
            historySelectionMode = false;
        } else {
            selectedHistoryIndices.clear();
            for (int i = 0; i < history.size(); i++) selectedHistoryIndices.add(i);
            historySelectionMode = true;
        }
        refreshContent();
    }

    private void confirmDeleteSelectedHistory() {
        if (selectedHistoryIndices.isEmpty()) return;
        int count = selectedHistoryIndices.size();
        showThemedDialog(new AlertDialog.Builder(this)
            .setTitle("Delete " + count + " history entr" + (count == 1 ? "y" : "ies") + "?")
            .setMessage("Selected attendance entries will also be removed from the subject totals. Other history items will only be deleted from the activity list.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete", (dialog, which) -> deleteSelectedHistory()));
    }

    private void deleteSelectedHistory() {
        ArrayList<Integer> indices = new ArrayList<>(selectedHistoryIndices);
        Collections.sort(indices, Collections.reverseOrder());
        String undoEntry = prefs.getString("undo_entry", null);
        for (int index : indices) {
            if (index < 0 || index >= history.size()) continue;
            String entry = history.get(index);
            reverseAttendanceForDeletedEntry(entry);
            if (entry.equals(undoEntry)) prefs.edit().remove("undo_entry").apply();
            history.remove(index);
        }
        selectedHistoryIndices.clear();
        historySelectionMode = false;
        saveData();
        refreshContent();
    }

    private void reverseAttendanceForDeletedEntry(String entry) {
        boolean attended = entry.startsWith("Attended • ");
        boolean missed = entry.startsWith("Missed • ");
        if (!attended && !missed) return;
        int marker = entry.lastIndexOf(" • ");
        if (marker <= 0) return;
        String prefix = attended ? "Attended • " : "Missed • ";
        String subjectName = entry.substring(prefix.length(), marker);
        for (Subject subject : subjects) {
            if (subject.name.equals(subjectName)) {
                if (subject.held > 0) subject.held--;
                if (attended && subject.attended > 0) subject.attended--;
                break;
            }
        }
    }

    private void addSubjectCard(int index) {
        Subject s = subjects.get(index);
        LinearLayout c = card();
        c.addView(text(s.name, 17, ink, true));
        gap(c, 5);
        c.addView(text(String.format(Locale.getDefault(), "%d / %d periods attended  •  %.1f%%", s.attended, s.held, s.percent()), 13, muted, false));
        int weeklyPeriods = weeklyPeriodsFor(s);
        if (weeklyPeriods > 0) {
            String creditLabel = s.name.endsWith("(Lab)") ? "Estimated credit hours: " + formatCreditHours(weeklyPeriods / 3.0)
                : (s.name.endsWith("(Theory)") ? "Estimated credit hours: " + formatCreditHours(weeklyPeriods)
                : "Credit hours: class type not identified");
            c.addView(text("Weekly timetable: " + weeklyPeriods + " periods  •  " + creditLabel, 12, muted, false));
        }
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress((int)Math.round(Math.min(100, Math.max(0, s.percent()))));
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(-1, dp(8));
        progressLp.topMargin = dp(9); c.addView(progress, progressLp);
        gap(c, 5);
        int projectedRemaining = remainingScheduledPeriods(s);
        int displayedSafeSkips = projectedRemaining >= 0
            ? maximumSemesterSkips(s, s.threshold, projectedRemaining)
            : safeSkips(s, s.threshold);
        c.addView(text((projectedRemaining >= 0 ? "Potential semester skips: " : "Safe skips from recorded periods: ") + displayedSafeSkips, 12, accent, true));
        gap(c, 4);
        String status = s.held == 0 ? "No classes recorded yet" :
            (s.percent() + 1e-9 < s.threshold ? "Below requirement" :
            (s.percent() < s.threshold + 5 ? "At risk" : "On track"));
        int statusColor = status.equals("Below requirement") ? Color.rgb(190, 55, 55) :
            (status.equals("At risk") ? accent : Color.rgb(22, 131, 74));        c.addView(text("Status: " + status + "  •  Required: " + formatThreshold(s.threshold) + "%", 12, statusColor, true));
        gap(c, 12);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button mark = smallButton("Mark a period");
        Button skip = smallButton("Can I skip?");
        actions.addView(mark, new LinearLayout.LayoutParams(0, dp(44), 1));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, dp(44), 1);
        sp.leftMargin = dp(8); actions.addView(skip, sp);
        c.addView(actions);
        Button aiRisk = smallButton("Check AI attendance risk");
        LinearLayout.LayoutParams aiRiskLp = new LinearLayout.LayoutParams(-1, dp(42));
        aiRiskLp.topMargin = dp(7);
        c.addView(aiRisk, aiRiskLp);
        LinearLayout manage = new LinearLayout(this);
        manage.setOrientation(LinearLayout.HORIZONTAL);
        Button edit = smallButton("Edit subject");
        Button reset = smallButton("Reset");
        Button delete = smallButton("Delete");
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, dp(42), 1);
        mp.topMargin = dp(7); manage.addView(edit, mp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(42), 1);
        rp.leftMargin = dp(6); rp.topMargin = dp(7); manage.addView(reset, rp);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, dp(42), 1);
        dp.leftMargin = dp(6); dp.topMargin = dp(7); manage.addView(delete, dp);
        c.addView(manage);
        mark.setOnClickListener(v -> showMarkDialog(index));
        skip.setOnClickListener(v -> showSkipDialog(index));
        aiRisk.setOnClickListener(v -> showAiRiskDialog(index));
        edit.setOnClickListener(v -> showEditSubject(index));
        reset.setOnClickListener(v -> confirmResetSubject(index));
        delete.setOnClickListener(v -> confirmDeleteSubject(index));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.bottomMargin = dp(10); subjectList.addView(c, cp);
    }

    private void showAddSubject() {
        LinearLayout form = new LinearLayout(this);
        form.setPadding(dp(18), dp(8), dp(18), 0);
        form.setOrientation(1);
        EditText name = dialogField("Enter subject name", InputType.TYPE_CLASS_TEXT);
        EditText attended = dialogField("", InputType.TYPE_CLASS_NUMBER);
        EditText held = dialogField("", InputType.TYPE_CLASS_NUMBER);
        EditText threshold = dialogField("", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        attended.setText("0");
        held.setText("0");
        threshold.setText("85");
        form.addView(name);
        gap(form, 10);
        form.addView(text("Periods attended so far", 13, ink, true));
        form.addView(attended);
        gap(form, 8);
        form.addView(text("Periods held so far", 13, ink, true));
        form.addView(held);
        gap(form, 8);
        form.addView(text("Required attendance (%)", 13, ink, true));
        form.addView(threshold);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Add a subject").setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String n = name.getText().toString().trim();
                try {
                    int a = Integer.parseInt(attended.getText().toString().trim());
                    int h = Integer.parseInt(held.getText().toString().trim());
                    double r = Double.parseDouble(threshold.getText().toString().trim());
                    if (n.isEmpty() || a < 0 || h < 0 || a > h || r <= 0 || r > 100) throw new Exception();
                    Subject added = new Subject(n, a, h);
                    added.threshold = r;
                    subjects.add(added);
                    addHistory("Added subject: " + n);
                    saveData(); refreshContent();
                } catch (Exception ex) { showMessage("Please enter a subject name and valid class counts (attended cannot exceed held)."); }
            }));
    }

    private int safeSkips(Subject s, double required) {
        if (s.held == 0 || required <= 0) return 0;
        double possible = (s.attended * 100.0 / required) - s.held;
        return Math.max(0, (int)Math.floor(possible + 1e-9));
    }

    private void showEditSubject(int index) {
        Subject s = subjects.get(index);
        LinearLayout form = new LinearLayout(this);
        form.setPadding(dp(18), dp(8), dp(18), 0);
        form.setOrientation(1);
        EditText name = dialogField("Enter subject name", InputType.TYPE_CLASS_TEXT);
        EditText attended = dialogField("", InputType.TYPE_CLASS_NUMBER);
        EditText held = dialogField("", InputType.TYPE_CLASS_NUMBER);
        EditText threshold = dialogField("", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        name.setText(s.name);
        attended.setText(String.valueOf(s.attended));
        held.setText(String.valueOf(s.held));
        threshold.setText(formatThreshold(s.threshold));
        form.addView(name);
        gap(form, 10);
        form.addView(text("Classes attended so far", 13, ink, true));
        form.addView(attended);
        gap(form, 8);
        form.addView(text("Classes held so far", 13, ink, true));
        form.addView(held);
        gap(form, 8);
        form.addView(text("Required attendance (%)", 13, ink, true));
        form.addView(threshold);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Edit subject")
            .setView(form).setNegativeButton("Cancel", null)
            .setPositiveButton("Save changes", (d, w) -> {
                String n = name.getText().toString().trim();
                try {
                    int a = Integer.parseInt(attended.getText().toString().trim());
                    int h = Integer.parseInt(held.getText().toString().trim());
                    double r = Double.parseDouble(threshold.getText().toString().trim());
                    if (n.isEmpty() || a < 0 || h < 0 || a > h || r <= 0 || r > 100) throw new Exception();
                    String oldName = s.name;
                    s.name = n; s.attended = a; s.held = h; s.threshold = r;
                    addHistory("Edited subject: " + oldName);
                    saveData(); refreshContent();
                } catch (Exception ex) {
                    showMessage("Enter a subject name, valid class counts, and a requirement between 1 and 100%.");
                }
            }));
    }

    private void confirmResetSubject(int index) {
        Subject subject = subjects.get(index);
        String subjectName = subject.name;
        showThemedDialog(new AlertDialog.Builder(this)
            .setTitle("Reset attendance for " + subjectName + "?")
            .setMessage("This will set attended and held classes to 0, show attendance as 100%, and remove this subject's attendance records from history. Your required attendance setting will stay the same. This cannot be undone.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Reset attendance", (d, w) -> {
                subject.attended = 0;
                subject.held = 0;
                String attendedPrefix = "Attended • " + subjectName + " • ";
                String missedPrefix = "Missed • " + subjectName + " • ";
                String undoEntry = prefs.getString("undo_entry", null);
                for (int i = history.size() - 1; i >= 0; i--) {
                    String entry = history.get(i);
                    if (entry.startsWith(attendedPrefix) || entry.startsWith(missedPrefix)) {
                        if (entry.equals(undoEntry)) prefs.edit().remove("undo_entry").apply();
                        history.remove(i);
                    }
                }
                addHistory("Reset attendance for " + subjectName);
                saveData();
                refreshContent();
            }));
    }

    private void confirmDeleteSubject(int index) {
        Subject s = subjects.get(index);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Delete " + s.name + "?")
            .setMessage("This removes the subject and its attendance totals from this phone. Existing history entries will remain.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete", (d, w) -> {
                String removed = s.name;
                subjects.remove(index);
                addHistory("Deleted subject: " + removed);
                saveData(); refreshContent();
            }));
    }

    private void showMarkDialog(int index) {
        Subject s = subjects.get(index);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Record " + s.name)
            .setMessage("What happened in this class period?")
            .setPositiveButton("Attended", (d, w) -> recordClass(index, true))
            .setNegativeButton("Missed", (d, w) -> recordClass(index, false))
            .setNeutralButton("Cancel", null));
    }

    private void recordClass(int index, boolean attended) {
        Subject s = subjects.get(index);
        int previousAttended = s.attended;
        int previousHeld = s.held;
        s.held++;
        if (attended) s.attended++;
        String stamp = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date());
        String entry = (attended ? "Attended" : "Missed") + " • " + s.name + " • " + stamp;
        addHistory(entry);
        prefs.edit().putInt("undo_index", index).putString("undo_name", s.name)
            .putInt("undo_attended", previousAttended).putInt("undo_held", previousHeld)
            .putString("undo_entry", entry).apply();
        saveData(); refreshContent();
    }

    private RecentAttendance recentAttendanceFor(Subject subject) {
        RecentAttendance recent = new RecentAttendance();
        String attendedPrefix = "Attended • " + subject.name + " • ";
        String missedPrefix = "Missed • " + subject.name + " • ";
        for (int i = history.size() - 1; i >= 0 && recent.count < 5; i--) {
            String entry = history.get(i);
            if (entry.startsWith(attendedPrefix)) {
                recent.count++;
            } else if (entry.startsWith(missedPrefix)) {
                recent.count++;
                recent.missed++;
            }
        }
        return recent;    }

    private void showAiRiskDialog(int index) {
        Subject subject = subjects.get(index);
        EditText remainingField = dialogField(
            "",
            InputType.TYPE_CLASS_NUMBER
        );
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(text(
            "The model uses your attendance totals, required percentage, recent attendance history, and your estimate of remaining classes.",
            13, muted, false
        ));
        gap(form, 12);
        form.addView(text("Estimated periods remaining (5–60)", 13, ink, true));
        gap(form, 5);
        form.addView(remainingField);

        showThemedDialog(new AlertDialog.Builder(this)
            .setTitle("AI risk • " + subject.name)
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Estimate risk", (dialog, which) -> {
                try {
                    int remaining = Integer.parseInt(
                        remainingField.getText().toString().trim()
                    );
                    if (remaining < 5 || remaining > 60) {
                        showMessage("Enter an estimate between 5 and 60 remaining periods.");
                        return;
                    }
                    RecentAttendance recent = recentAttendanceFor(subject);
                    double recentRate = recent.count > 0
                        ? recent.rate()
                        : (subject.held > 0
                            ? (subject.held - subject.attended) / (double) subject.held
                            : 0.0);
                    runAiRiskEstimate(subject, remaining, recentRate, recent.count);
                } catch (NumberFormatException ex) {
                    showMessage("Enter how many periods you expect to remain (5–60).");
                }
            })
            );
    }

    private void runAiRiskEstimate(
        Subject subject, int remaining, double recentAbsenceRate, int recentSamples
    ) {
        try {
            Interpreter interpreter = getRiskInterpreter();
            float[][] input = new float[][] {{
                (float) subject.attended,
                (float) (subject.held - subject.attended),
                (float) remaining,
                (float) subject.threshold,
                (float) recentAbsenceRate
            }};
            float[][] output = new float[1][1];
            interpreter.run(input, output);
            float probability = Math.max(0.0f, Math.min(1.0f, output[0][0]));
            String riskLabel = probability >= 0.5f ? "Higher risk" : "Lower risk";
            String historyNote = recentSamples > 0
                ? "Recent absence rate: " + String.format(Locale.getDefault(), "%.1f%%", recentAbsenceRate * 100.0)
                    + " (latest " + recentSamples + " recorded classes)."
                : "No individual period entries were found, so the overall absence rate was used instead.";
            String message = String.format(
                Locale.getDefault(),
                "%s\nEstimated risk score: %.1f%%\n\n",
                riskLabel, probability * 100.0f
            ) + historyNote
                + "\n\nThis is an experimental model trained on synthetic attendance data. It is a prototype estimate, not a verified prediction of your real-world result.";
            showMessage(message);
        } catch (Exception ex) {
            showMessage("The AI model could not run. Check that bunkbuddy_attendance_risk.tflite is in app/src/main/assets. Details: "
                + (ex.getMessage() == null ? "Unknown model error." : ex.getMessage()));
        }
    }

    private Interpreter getRiskInterpreter() throws IOException {
        if (riskInterpreter != null) return riskInterpreter;

        byte[] modelBytes;
        try (InputStream input = getAssets().open("bunkbuddy_attendance_risk.tflite");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            modelBytes = output.toByteArray();
        }

        ByteBuffer modelBuffer = ByteBuffer
            .allocateDirect(modelBytes.length)
            .order(ByteOrder.nativeOrder());
        modelBuffer.put(modelBytes);
        modelBuffer.rewind();

        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(2);
        riskInterpreter = new Interpreter(modelBuffer, options);
        return riskInterpreter;
    }

    @Override protected void onDestroy() {
        if (riskInterpreter != null) {
            riskInterpreter.close();
            riskInterpreter = null;
        }
        super.onDestroy();
    }

    private void showSkipDialog(int index) {
        Subject s = subjects.get(index);
        EditText threshold = dialogField("", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        threshold.setText(formatThreshold(s.threshold));
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(text("Required attendance (%)", 13, ink, true));
        gap(form, 5);
        form.addView(threshold);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Can I skip a period of " + s.name + "?").setView(form)
            .setNegativeButton("Close", null)
            .setNeutralButton("Semester settings", (d, w) -> showSemesterSetupDialog())
            .setPositiveButton("Calculate", (d, w) -> {
                try {
                    double required = Double.parseDouble(threshold.getText().toString().trim());
                    if (required <= 0 || required > 100 || s.held < 0) throw new Exception();
                    s.threshold = required;
                    saveData();
                    int remaining = remainingScheduledPeriods(s);
                    if (remaining < 0) {
                        showMessage("Set a future semester end date and import a weekly timetable to get a semester-aware skip calculation.");
                        return;
                    }
                    if (remaining == 0) {
                        showMessage("No future periods were found for this subject before the semester end date. Check your semester date and holiday exclusions.");
                        return;
                    }
                    double projectedIfAttendAll = 100.0 * (s.attended + remaining) / (s.held + remaining);
                    int maxSkips = maximumSemesterSkips(s, required, remaining);
                    double projectedIfSkipOne = 100.0 * (s.attended + remaining - 1) / (s.held + remaining);
                    String decision = maxSkips >= 1
                        ? "You can potentially miss 1 more period and still meet your requirement."
                        : "You should not miss another period if you want to meet your requirement.";
                    String message = String.format(Locale.getDefault(),
                        "Current attendance: %.1f%%\nRequired attendance: %.1f%%\nRemaining scheduled periods: %d\n\nProjected attendance if you attend every remaining period: %.1f%%\nProjected attendance if you miss one period and attend the rest: %.1f%%\n\nMaximum additional periods you can potentially miss: %d\n\n%s\n\nThis is an estimate based on your timetable and saved holiday exclusions. Only manually recorded classes change your actual attendance.",
                        s.percent(), required, remaining, projectedIfAttendAll, projectedIfSkipOne, maxSkips, decision);
                    showMessage(message);
                } catch (Exception ex) { showMessage("Enter a valid requirement between 1 and 100."); }
            }));
    }

    private void showSemesterSetupDialog() {
        EditText endDate = dialogField("DD/MM/YYYY", InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        String savedEnd = prefs.getString("semester_end_date", "");
        if (!savedEnd.isEmpty()) {
            try {
                Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(savedEnd);
                endDate.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(date));
            } catch (Exception ignored) { }
        }
        EditText exclusions = dialogField("DD/MM/YYYY, DD/MM/YYYY", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        exclusions.setSingleLine(false);
        exclusions.setMinLines(2);
        exclusions.setText(prefs.getString("semester_excluded_dates_display", ""));
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(text("Set your semester end date so Can I Skip? can estimate the remaining periods from your timetable. Attendance itself will still change only when you manually record a class.", 12, muted, false));
        gap(form, 12);
        form.addView(text("Expected semester end date", 13, ink, true));
        gap(form, 5);
        form.addView(endDate);
        gap(form, 12);
        form.addView(text("Holidays / cancelled days to exclude (optional)", 13, ink, true));
        gap(form, 5);
        form.addView(exclusions);
        gap(form, 6);
        form.addView(text("Enter dates as DD/MM/YYYY, separated by commas or new lines.", 12, muted, false));
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Import complete • Semester planning")
            .setView(form).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                try {
                    Date end = parseStudentDate(endDate.getText().toString().trim());
                    Calendar today = Calendar.getInstance();
                    Calendar endCalendar = Calendar.getInstance();
                    endCalendar.setTime(end);
                    clearTime(today);
                    clearTime(endCalendar);
                    if (!endCalendar.after(today)) throw new IllegalArgumentException("The semester end date must be in the future.");
                    ArrayList<String> excluded = new ArrayList<>();
                    String raw = exclusions.getText().toString().trim();
                    if (!raw.isEmpty()) {
                        String[] parts = raw.split("[,\\n;]+");
                        for (String part : parts) {
                            if (part.trim().isEmpty()) continue;
                            excluded.add(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parseStudentDate(part.trim())));
                        }
                    }
                    String canonicalEnd = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(end);
                    prefs.edit().putString("semester_end_date", canonicalEnd)
                        .putString("semester_excluded_dates", android.text.TextUtils.join(",", excluded))
                        .putString("semester_excluded_dates_display", raw).apply();
                    showMessage("Semester dates saved. Can I Skip? will estimate remaining periods from your timetable, excluding these dates.");
                } catch (Exception ex) {
                    showMessage(ex.getMessage() == null ? "Enter a valid semester end date and holiday dates in DD/MM/YYYY format." : ex.getMessage());
                }
            })
            .setNeutralButton("Clear dates", (d, w) -> prefs.edit()
                .remove("semester_end_date").remove("semester_excluded_dates")
                .remove("semester_excluded_dates_display").apply()));
    }

    private Date parseStudentDate(String value) throws Exception {
        SimpleDateFormat parser = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        parser.setLenient(false);
        Date parsed = parser.parse(value);
        if (parsed == null) throw new IllegalArgumentException("Use DD/MM/YYYY for dates.");
        return parsed;
    }

    private void clearTime(Calendar calendar) {
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
    }

    private int weeklyPeriodsFor(Subject subject) {
        int count = 0;
        for (XlsxTimetableReader.TimetableSlot slot : timetableSlots)
            if (slot.subject.equalsIgnoreCase(subject.name)) count++;
        return count;
    }

    private String formatCreditHours(double value) {
        return Math.abs(value - Math.rint(value)) < 0.0001
            ? String.valueOf((int)Math.round(value))
            : String.format(Locale.getDefault(), "%.2f", value);
    }

    private int remainingScheduledPeriods(Subject subject) {
        String savedEnd = prefs.getString("semester_end_date", "");
        if (savedEnd.isEmpty() || timetableSlots.isEmpty()) return -1;
        try {
            Calendar now = Calendar.getInstance();
            Calendar start = (Calendar) now.clone();
            clearTime(start);
            Calendar end = Calendar.getInstance();
            end.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(savedEnd));
            clearTime(end);
            if (end.before(start)) return 0;
            Set<String> excluded = new HashSet<>();
            String savedExcluded = prefs.getString("semester_excluded_dates", "");
            if (!savedExcluded.isEmpty())
                Collections.addAll(excluded, savedExcluded.split(","));
            SimpleDateFormat keyFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat dayFormat = new SimpleDateFormat("EEE", Locale.US);
            int count = 0;
            Calendar cursor = (Calendar) start.clone();
            while (!cursor.after(end)) {
                String key = keyFormat.format(cursor.getTime());
                if (!excluded.contains(key)) {
                    String day = dayFormat.format(cursor.getTime());
                    boolean isToday = cursor.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                        && cursor.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR);
                    for (XlsxTimetableReader.TimetableSlot slot : timetableSlots) {
                        if (slot.subject.equalsIgnoreCase(subject.name)
                            && slot.day.toLowerCase(Locale.ROOT).startsWith(day.toLowerCase(Locale.ROOT))
                            && (!isToday || isPeriodStillUpcoming(slot, cursor, now)))
                            count++;
                    }
                }
                cursor.add(Calendar.DAY_OF_YEAR, 1);
            }
            return count;
        } catch (Exception ex) { return -1; }
    }

    private boolean isPeriodStillUpcoming(XlsxTimetableReader.TimetableSlot slot, Calendar date, Calendar now) {
        try {
            String startText = slot.time.split("–")[0].trim();
            Date parsedTime = new SimpleDateFormat("HH:mm", Locale.US).parse(startText);
            Calendar scheduled = (Calendar) date.clone();
            Calendar time = Calendar.getInstance();
            time.setTime(parsedTime);
            scheduled.set(Calendar.HOUR_OF_DAY, time.get(Calendar.HOUR_OF_DAY));
            scheduled.set(Calendar.MINUTE, time.get(Calendar.MINUTE));
            return scheduled.after(now);
        } catch (Exception ex) {
            return false;
        }
    }

    private int maximumSemesterSkips(Subject subject, double required, int remaining) {
        double allowed = subject.attended + remaining
            - (required / 100.0) * (subject.held + remaining);
        return Math.max(0, Math.min(remaining, (int)Math.floor(allowed + 1e-9)));
    }

    private void exportReport() {
        if (subjects.isEmpty() && history.isEmpty()) {
            showMessage("There is no attendance data to export yet.");
            return;
        }
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        create.putExtra(Intent.EXTRA_TITLE, "BunkBuddy_Attendance.xlsx");
        startActivityForResult(create, CREATE_ATTENDANCE_XLSX);
    }

    private void writeAttendanceWorkbook(Uri uri) throws IOException {
        ArrayList<ArrayList<Object>> summaryRows = new ArrayList<>();
        summaryRows.add(row("Subject", "Attended periods", "Missed periods", "Held periods", "Attendance %", "Required %", "Safe Skips"));
        for (Subject subject : subjects) {
            summaryRows.add(row(subject.name, subject.attended, Math.max(0, subject.held - subject.attended),                subject.held, String.format(Locale.US, "%.2f", subject.percent()),
                String.format(Locale.US, "%.2f", subject.threshold), safeSkips(subject, subject.threshold)));
        }

        ArrayList<ArrayList<Object>> historyRows = new ArrayList<>();
        historyRows.add(row("No.", "Activity"));
        for (int i = 0; i < history.size(); i++) historyRows.add(row(i + 1, history.get(i)));

        OutputStream output = getContentResolver().openOutputStream(uri);
        if (output == null) throw new IOException("The selected file could not be opened.");
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            addZipEntry(zip, "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "</Types>");
            addZipEntry(zip, "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>");
            addZipEntry(zip, "xl/workbook.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Attendance Summary\" sheetId=\"1\" r:id=\"rId1\"/>"
                + "<sheet name=\"Activity History\" sheetId=\"2\" r:id=\"rId2\"/></sheets></workbook>");
            addZipEntry(zip, "xl/_rels/workbook.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>"
                + "</Relationships>");
            addZipEntry(zip, "xl/worksheets/sheet1.xml", worksheetXml(summaryRows));
            addZipEntry(zip, "xl/worksheets/sheet2.xml", worksheetXml(historyRows));
        }
    }

    private ArrayList<Object> row(Object... values) {
        ArrayList<Object> result = new ArrayList<>();
        Collections.addAll(result, values);
        return result;
    }

    private void addZipEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String worksheetXml(ArrayList<ArrayList<Object>> rows) {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        xml.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        for (int r = 0; r < rows.size(); r++) {
            xml.append("<row r=\"").append(r + 1).append("\">");
            ArrayList<Object> cells = rows.get(r);
            for (int c = 0; c < cells.size(); c++) {
                Object value = cells.get(c);
                String ref = excelColumn(c + 1) + (r + 1);
                if (value instanceof Number) {
                    xml.append("<c r=\"").append(ref).append("\"><v>").append(value).append("</v></c>");
                } else {
                    xml.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(xmlEscape(String.valueOf(value))).append("</t></is></c>");
                }
            }
            xml.append("</row>");
        }
        return xml.append("</sheetData></worksheet>").toString();
    }

    private String excelColumn(int number) {
        StringBuilder column = new StringBuilder();
        while (number > 0) {
            int remainder = (number - 1) % 26;
            column.insert(0, (char)('A' + remainder));
            number = (number - 1) / 26;
        }
        return column.toString();
    }

    private String xmlEscape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private void undoLastAttendance() {
        String entry = prefs.getString("undo_entry", null);
        if (entry == null || history.isEmpty() || !entry.equals(history.get(history.size() - 1))) {
            showMessage("There is no latest attendance entry available to undo. Undo works only for the most recent history action.");
            return;
        }
        int index = prefs.getInt("undo_index", -1);
        String name = prefs.getString("undo_name", "");
        if (index < 0 || index >= subjects.size() || !subjects.get(index).name.equals(name)) {
            showMessage("The subject for that entry is no longer available, so it cannot be undone.");
            return;
        }
        Subject s = subjects.get(index);
        s.attended = prefs.getInt("undo_attended", s.attended);
        s.held = prefs.getInt("undo_held", s.held);
        history.remove(history.size() - 1);
        prefs.edit().remove("undo_entry").apply();
        addHistory("Undid last class entry for " + name);
        saveData(); refreshContent();
    }
    private String formatThreshold(double value) {
        return value == Math.floor(value) ? String.valueOf((int)value) :
            String.format(Locale.getDefault(), "%.1f", value);
    }
    private void addHistory(String item) { history.add(item); }
    private void showMessage(String message) {
        showThemedDialog(new AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK", null));
    }

    private void showThemedDialog(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(bg(Color.rgb(255, 255, 255), 22));
            dialog.getWindow().setDimAmount(0.48f);
        }
        int titleId = getResources().getIdentifier("alertTitle", "id", "android");
        TextView title = dialog.findViewById(titleId);
        if (title != null) {
            title.setTextColor(ink);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextSize(19);
        }
        int messageId = getResources().getIdentifier("message", "id", "android");
        TextView message = dialog.findViewById(messageId);
        if (message != null) {
            message.setTextColor(Color.rgb(83, 94, 101));
            message.setTextSize(14);
        }
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (positive != null) positive.setTextColor(accent);
        if (negative != null) negative.setTextColor(muted);
        if (neutral != null) neutral.setTextColor(muted);
    }
    private TextView emptyMessage(String message) {
        TextView t = text(message, 13, muted, false);
        t.setPadding(dp(14), dp(16), dp(14), dp(16)); t.setBackground(bg(Color.WHITE, 14)); return t;
    }
    private EditText dialogField(String hint, int inputType) {        EditText e = new EditText(this); e.setHint(hint); e.setInputType(inputType);
        e.setSingleLine(true); e.setTextSize(15); return e;
    }
    private void rowTitle(LinearLayout parent, String title, String action, Runnable callback) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(title, 20, ink, true);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        if (action != null) {
            Button b = smallButton(action); row.addView(b);
            b.setOnClickListener(v -> callback.run());
        }
        gap(parent, 22); parent.addView(row);
    }
    private Button smallButton(String label) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false);
        b.setTextSize(12); b.setTextColor(Color.WHITE); b.setPadding(dp(8), 0, dp(8), 0);
        b.setBackground(bg(accent, 12)); return b;
    }
    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(16), dp(16), dp(16)); l.setBackground(bg(Color.WHITE, 17)); return l;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private void gap(LinearLayout p, int height) {
        View v = new View(this); p.addView(v, new LinearLayout.LayoutParams(1, dp(height)));
    }
    private GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
}