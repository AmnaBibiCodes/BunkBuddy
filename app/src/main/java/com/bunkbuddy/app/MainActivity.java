package com.bunkbuddy.app;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.widget.ProgressBar;
import android.widget.ImageView;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;

import com.google.android.material.color.DynamicColors;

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
import java.util.LinkedHashMap;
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
    private int ink;
    private int paper;
    private int accent;
    private int muted;
    private int surface;
    private int softSurface;
    private boolean darkMode;
    private SharedPreferences prefs;

    private void applyThemePalette() {
        darkMode = prefs != null && prefs.getBoolean("dark_mode", false);
        if (darkMode) {
            ink = Color.rgb(235, 240, 237);
            paper = Color.rgb(18, 27, 23);
            accent = Color.rgb(112, 190, 145);
            muted = Color.rgb(166, 181, 172);
            surface = Color.rgb(31, 43, 36);
            softSurface = Color.rgb(43, 57, 48);
        } else {
            ink = Color.rgb(36, 52, 71);
            paper = Color.rgb(246, 245, 241);
            accent = Color.rgb(58, 128, 107);
            muted = Color.rgb(111, 119, 125);
            surface = Color.WHITE;
            softSurface = Color.rgb(229, 235, 231);
        }
        if (getWindow() != null) {
            int systemBar = darkMode ? Color.rgb(12, 20, 16) : Color.rgb(36, 52, 71);
            getWindow().setStatusBarColor(systemBar);
            getWindow().setNavigationBarColor(systemBar);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getWindow().setNavigationBarContrastEnforced(false);
            }
        }
    }
    private FirebaseAuth firebaseAuth;
    private final ArrayList<Subject> subjects = new ArrayList<>();
    private final ArrayList<String> history = new ArrayList<>();
    private final ArrayList<XlsxTimetableReader.TimetableSlot> timetableSlots = new ArrayList<>();
    private LinearLayout page;
    private RecyclerView subjectList, historyList;
    private SubjectAdapter subjectAdapter;
    private HistoryAdapter historyAdapter;
    private TextView subjectEmptyMessage, historyEmptyMessage;
    private TextView overall, statsSummary;
    private EditText searchField;
    private boolean sortLowestFirst = false;
    private int currentSubjectIndex = -1;
    private final ArrayList<Integer> selectedHistoryIndices = new ArrayList<>();
    private boolean historySelectionMode = false;
    private boolean historyPageOpen = false;
    private boolean accountPageOpen = false;
    private boolean insightsPageOpen = false;
    private LinearLayout historyActions;
    private TextView historySelectionLabel;
    private Button selectAllHistoryButton;
    private Button deleteSelectedHistoryButton;
    private static final int PICK_TIMETABLE = 4107;
    private static final int CREATE_ATTENDANCE_XLSX = 4108;
    private static final int PICK_PROFILE_IMAGE = 4109;
    private static final int CREATE_BUDDY_INSIGHTS_PDF = 4110;
    private static final int REQUEST_POST_NOTIFICATIONS = 4120;
    private XlsxTimetableReader.Workbook importedWorkbook;
    private Interpreter riskInterpreter;
    private ArrayList<BuddyInsightsPdf.SubjectRow> pendingBuddyRows = new ArrayList<>();
    private String pendingBuddyName = "";
    private String pendingBuddySemester = "";
    private int pendingBuddyAttended = 0;
    private int pendingBuddyHeld = 0;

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            DynamicColors.applyToActivityIfAvailable(this);
        }
        prefs = getSharedPreferences("bunkbuddy_data", MODE_PRIVATE);
        applyThemePalette();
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

    @Override
    public void onBackPressed() {
        if (historyPageOpen || currentSubjectIndex >= 0 || accountPageOpen || insightsPageOpen) {
            render();
            return;
        }
        super.onBackPressed();
    }

    private void showSplash() {
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setGravity(Gravity.CENTER);
        splash.setPadding(dp(28), dp(28), dp(28), dp(28));
        splash.setBackgroundColor(paper);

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
        google.setBackground(bg(surface, 14));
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
            String activeSection = prefs.getString("timetable_section", "");
            String savedSubjects = activeSection.isEmpty()
                ? prefs.getString("subjects", "[]")
                : prefs.getString(sectionStorageKey(activeSection), prefs.getString("subjects", "[]"));
            JSONArray saved = new JSONArray(savedSubjects);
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

    private String sectionStorageKey(String section) {
        return "subjects_section_" + section.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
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
            SmartNotificationAssistant.scheduleNext(this);
            String activeSection = prefs.getString("timetable_section", "");
            if (!activeSection.isEmpty())
                prefs.edit().putString(sectionStorageKey(activeSection), saved.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void render() {
        currentSubjectIndex = -1;
        historyPageOpen = false;
        accountPageOpen = false;
        insightsPageOpen = false;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(28));
        scroll.addView(page);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.addView(text("BunkBuddy", 29, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        ImageView profile = new ImageView(this);
        profile.setScaleType(ImageView.ScaleType.CENTER_CROP);
        profile.setBackground(bg(surface, 50));
        profile.setClipToOutline(true);
        String profilePhoto = prefs.getString("profile_photo_uri", "");
        boolean hasProfilePhoto = false;
        if (!profilePhoto.isEmpty()) {
            try {
                profile.setImageURI(Uri.parse(profilePhoto));
                hasProfilePhoto = profile.getDrawable() != null;
            } catch (Exception ignored) { }
        }
        if (!hasProfilePhoto) {
            profile.setImageResource(android.R.drawable.ic_menu_myplaces);
            profile.setScaleType(ImageView.ScaleType.CENTER);
            profile.setPadding(dp(10), dp(10), dp(10), dp(10));
        }
        profile.setBackground(bg(Color.WHITE, 50));
        profile.setElevation(dp(2));
        LinearLayout themeControl = new LinearLayout(this);
        themeControl.setGravity(Gravity.CENTER);
        themeControl.setOrientation(LinearLayout.HORIZONTAL);
        TextView sunIcon = text("☀", 19, darkMode ? muted : accent, true);
        themeControl.addView(sunIcon);
        android.widget.Switch themeSwitch = new android.widget.Switch(this);
        themeSwitch.setShowText(false);
        themeSwitch.setChecked(darkMode);
        themeSwitch.setContentDescription("Toggle dark mode");
        themeSwitch.setThumbTintList(new android.content.res.ColorStateList(
            new int[][] { new int[] { android.R.attr.state_checked }, new int[] {} },
            new int[] { accent, Color.rgb(190, 198, 192) }));
        themeSwitch.setTrackTintList(new android.content.res.ColorStateList(
            new int[][] { new int[] { android.R.attr.state_checked }, new int[] {} },
            new int[] { softSurface, Color.rgb(210, 216, 211) }));
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(-2, -2);
        switchLp.leftMargin = dp(3);
        switchLp.rightMargin = dp(3);
        themeControl.addView(themeSwitch, switchLp);
        TextView moonIcon = text("☾", 20, darkMode ? accent : muted, true);
        themeControl.addView(moonIcon);
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(-2, dp(46));
        themeLp.rightMargin = dp(10);
        topBar.addView(themeControl, themeLp);
        themeSwitch.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean("dark_mode", checked).apply();
            applyThemePalette();
            render();
        });

        topBar.addView(profile, new LinearLayout.LayoutParams(dp(46), dp(46)));
        profile.setOnClickListener(v -> showProfileMenu());
        page.addView(topBar);
        gap(page, 3);
        page.addView(text("Your subjects at a glance", 14, muted, false));

        Button tools = smallButton("☰   Timetable & attendance tools");
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(-1, dp(48));
        toolsLp.topMargin = dp(14);
        page.addView(tools, toolsLp);
        tools.setOnClickListener(v -> showHomeMenu());

        Button buddyInsights = smallButton("Buddy Insights & Report");
        LinearLayout.LayoutParams buddyInsightsLp = new LinearLayout.LayoutParams(-1, dp(48));
        buddyInsightsLp.topMargin = dp(9);
        page.addView(buddyInsights, buddyInsightsLp);
        buddyInsights.setOnClickListener(v -> showBuddyInsights());

        Button notifications = smallButton("Smart Notifications");
        LinearLayout.LayoutParams notificationsLp = new LinearLayout.LayoutParams(-1, dp(48));
        notificationsLp.topMargin = dp(9);
        page.addView(notifications, notificationsLp);
        notifications.setOnClickListener(v -> showNotificationSettings());

        LinearLayout summary = card();
        summary.setPadding(dp(15), dp(13), dp(15), dp(13));
        summary.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout summaryLeft = new LinearLayout(this);
        summaryLeft.setOrientation(LinearLayout.VERTICAL);
        summaryLeft.addView(text("Overall attendance", 12, muted, false));
        overall = text("—", 27, ink, true);
        summaryLeft.addView(overall);
        summary.addView(summaryLeft, new LinearLayout.LayoutParams(0, -2, 1));
        statsSummary = text("0 subjects", 12, muted, false);
        statsSummary.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        summary.addView(statsSummary);
        LinearLayout.LayoutParams summaryLp = new LinearLayout.LayoutParams(-1, -2);
        summaryLp.topMargin = dp(16);
        page.addView(summary, summaryLp);

        LinearLayout subjectHeader = new LinearLayout(this);
        subjectHeader.setGravity(Gravity.CENTER_VERTICAL);
        subjectHeader.addView(text("My subjects", 20, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button add = smallButton("+ Add");
        subjectHeader.addView(add);
        add.setOnClickListener(v -> showAddSubject());
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.topMargin = dp(22);
        page.addView(subjectHeader, headerLp);

        searchField = dialogField("Search subjects", InputType.TYPE_CLASS_TEXT);
        searchField.setPadding(dp(13), dp(9), dp(13), dp(9));
        searchField.setBackground(bg(surface, 12));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-1, -2);
        searchLp.topMargin = dp(10);
        page.addView(searchField, searchLp);
        subjectList = new RecyclerView(this);
        subjectList.setLayoutManager(new GridLayoutManager(this, 2));
        subjectList.setNestedScrollingEnabled(true);
        subjectList.setClipToPadding(false);
        subjectAdapter = new SubjectAdapter();
        subjectList.setAdapter(subjectAdapter);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(-1, dp(420));
        listLp.topMargin = dp(10);
        page.addView(subjectList, listLp);
        subjectEmptyMessage = emptyMessage("No subjects yet. Tap + Add to create your first subject or use More to import your timetable.");
        page.addView(subjectEmptyMessage);
        subjectEmptyMessage.setVisibility(View.GONE);
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { refreshContent(); }
            @Override public void afterTextChanged(Editable value) { }
        });
        TextView footer = text("Tap a subject to manage its attendance.", 12, muted, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, -2);
        footerLp.topMargin = dp(18);
        page.addView(footer, footerLp);
        setContentView(scroll);
        SmartNotificationAssistant.scheduleNext(this);
        refreshContent();
    }


    private String buddyStudentName() {
        FirebaseUser user = firebaseAuth.getCurrentUser();
        String name = user == null ? "" : user.getDisplayName();
        if (name == null || name.trim().isEmpty()) {
            String email = user == null ? "" : user.getEmail();
            name = email == null || !email.contains("@") ? "there" : email.substring(0, email.indexOf("@"));
        }
        name = name.trim();
        int space = name.indexOf(' ');
        return space > 0 ? name.substring(0, space) : name;
    }

    private String buddySemesterLabel() {
        String start = prefs.getString("semester_start_date", "");
        String end = prefs.getString("semester_end_date", "");
        if (start.isEmpty() || end.isEmpty()) return "Semester dates not set";
        try {
            SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date startDate = parser.parse(start);
            Date endDate = parser.parse(end);
            Date today = new Date();
            SimpleDateFormat display = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
            if (startDate != null && today.before(startDate))
                return "Semester starts " + display.format(startDate);
            if (endDate != null && today.after(endDate))
                return "Semester completed • ended " + display.format(endDate);
            return "Semester in progress • ends " + display.format(endDate);
        } catch (Exception ignored) {
            return "Semester dates not set";
        }
    }

    private void showBuddyInsights() {
        if (subjects.isEmpty()) {
            showMessage("Add or import your subjects first, then Buddy can prepare your report.");
            return;
        }
        insightsPageOpen = true;
        historyPageOpen = false;
        accountPageOpen = false;
        currentSubjectIndex = -1;

        LinearLayout loading = new LinearLayout(this);
        loading.setOrientation(LinearLayout.VERTICAL);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(dp(28), dp(24), dp(28), dp(24));
        loading.setBackgroundColor(paper);
        ProgressBar spinner = new ProgressBar(this);
        loading.addView(spinner, new LinearLayout.LayoutParams(dp(48), dp(48)));
        gap(loading, 18);
        loading.addView(text("Buddy is checking your semester…", 19, ink, true));
        gap(loading, 7);
        loading.addView(text("Reviewing attendance across all your subjects and recorded classes.", 13, muted, false));
        setContentView(loading);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (insightsPageOpen) buildBuddyInsightsPage();
        }, 1100);
    }

    private void buildBuddyInsightsPage() {
        pendingBuddyRows = new ArrayList<>();
        int totalAttended = 0;
        int totalHeld = 0;
        int attention = 0;
        ArrayList<BuddyInsightsPdf.SubjectRow> ordered = new ArrayList<>();
        for (Subject subject : subjects) {
            BuddyInsightsPdf.SubjectRow row = new BuddyInsightsPdf.SubjectRow(
                subject.name, subject.attended, subject.held, subject.percent(), subject.threshold
            );
            ordered.add(row);
            totalAttended += subject.attended;
            totalHeld += subject.held;
            if (row.needsAttention()) attention++;
        }
        Collections.sort(ordered, (a, b) -> Double.compare(a.percent, b.percent));
        pendingBuddyRows.addAll(ordered);
        pendingBuddyName = buddyStudentName();
        pendingBuddySemester = buddySemesterLabel();
        pendingBuddyAttended = totalAttended;
        pendingBuddyHeld = totalHeld;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(root);

        TextView back = text("‹ Back to dashboard", 14, accent, true);
        back.setPadding(0, dp(5), 0, dp(8));
        back.setOnClickListener(v -> render());
        root.addView(back);
        gap(root, 14);
        root.addView(text("Hey " + pendingBuddyName + "! 👋", 27, ink, true));
        gap(root, 5);
        root.addView(text("Here's your attendance check-in. No pressure, just a little plan to help you stay on track.", 13, muted, false));
        gap(root, 7);
        root.addView(text(pendingBuddySemester, 12, accent, true));
        gap(root, 18);

        LinearLayout summary = card();
        summary.addView(text("YOUR SEMESTER AT A GLANCE", 11, muted, true));
        gap(summary, 8);
        double overallPercent = totalHeld > 0 ? totalAttended * 100.0 / totalHeld : 0.0;
        summary.addView(text(totalHeld > 0
                ? String.format(Locale.getDefault(), "%.1f%%", overallPercent) : "—",
            34, attention > 0 ? Color.rgb(190, 65, 65) : accent, true));
        summary.addView(text(totalHeld > 0
                ? totalAttended + " attended out of " + totalHeld + " held periods"
                : "No classes have been marked yet.", 12, muted, false));
        gap(summary, 12);
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.addView(statColumn("Subjects", String.valueOf(subjects.size())),
            new LinearLayout.LayoutParams(0, -2, 1));
        statusRow.addView(statColumn("Need attention", String.valueOf(attention)),
            new LinearLayout.LayoutParams(0, -2, 1));
        summary.addView(statusRow);
        root.addView(summary);
        gap(root, 16);

        root.addView(text("Subjects to keep an eye on", 18, ink, true));
        gap(root, 7);
        if (attention == 0) {
            LinearLayout good = card();
            good.setBackground(bg(Color.rgb(231, 242, 236), 16));
            good.addView(text("You're on track in all recorded subjects. Nice work! Keep showing up and protecting that progress.", 13, Color.rgb(48, 119, 91), false));
            root.addView(good);
        } else {
            int shown = 0;
            for (BuddyInsightsPdf.SubjectRow row : ordered) {
                if (!row.needsAttention()) continue;
                LinearLayout alert = card();
                alert.setBackground(bg(Color.rgb(251, 234, 236), 14));
                alert.addView(text("⚠  " + row.name, 15, Color.rgb(177, 55, 61), true));
                gap(alert, 4);
                alert.addView(text(String.format(Locale.getDefault(),
                    "You're at %.1f%%, below your %.1f%% requirement. Try to attend your upcoming classes consistently.",
                    row.percent, row.required), 12, ink, false));
                root.addView(alert);
                gap(root, 8);
                shown++;
                if (shown == 5) break;
            }
            if (attention > shown) {
                root.addView(text("And " + (attention - shown) + " more subject(s) to review in the detailed report.", 12, muted, false));
            }
        }
        gap(root, 14);
        LinearLayout note = card();
        note.addView(text("A little note from your Buddy 💚", 15, accent, true));
        gap(note, 6);
        String noteText = attention == 0
            ? "You're meeting the attendance requirements in your recorded subjects. Keep your routine steady!"
            : "A few subjects need some attention, but you still have a chance to improve wherever classes remain. Check the detailed report for your full breakdown.";
        note.addView(text(noteText, 13, ink, false));
        root.addView(note);
        gap(root, 18);

        Button download = smallButton("⬇  Download detailed PDF report");
        download.setTextColor(Color.WHITE);
        download.setBackground(bg(accent, 14));
        root.addView(download, new LinearLayout.LayoutParams(-1, dp(50)));
        download.setOnClickListener(v -> createBuddyInsightsPdf());
        gap(root, 8);
        root.addView(text("Your detailed PDF includes colourful charts, a subject table, skipped-class counts and a personal note from Buddy.", 11, muted, false));
        setContentView(scroll);
    }

    private void createBuddyInsightsPdf() {
        String safeName = pendingBuddyName.replaceAll("[^A-Za-z0-9_-]", "_");
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType("application/pdf");
        create.putExtra(Intent.EXTRA_TITLE, "BunkBuddy_Buddy_Insights_" + safeName + ".pdf");
        startActivityForResult(create, CREATE_BUDDY_INSIGHTS_PDF);
    }

    private void showHomeMenu() {
        String[] options = {"Upload Excel timetable", "View weekly timetable",
            "Semester dates & holidays", "Export attendance report", "Undo last attendance"};
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Timetable & attendance")
            .setItems(options, (dialog, which) -> {
                switch (which) {
                    case 0: chooseTimetable(); break;
                    case 1: showWeeklyTimetable(); break;
                    case 2: showSemesterSetupDialog(); break;
                    case 3: exportReport(); break;
                    case 4: undoLastAttendance(); break;
                }
            }).setNegativeButton("Close", null));
    }

    private void showNotificationSettings() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), 0);
        form.addView(text("Choose which reminders BunkBuddy can send. Class reminders use your saved weekly timetable. Attendance alerts use your recorded class totals.", 13, muted, false));
        gap(form, 12);
        CheckBox classReminders = new CheckBox(this);
        classReminders.setText("Remind me before each class");
        classReminders.setTextColor(ink);
        classReminders.setTextSize(14);
        classReminders.setChecked(prefs.getBoolean("class_reminders_enabled", false));
        form.addView(classReminders);
        RadioGroup leadGroup = new RadioGroup(this);
        leadGroup.setOrientation(RadioGroup.HORIZONTAL);
        int savedLead = prefs.getInt("class_reminder_minutes", 10);
        for (int minutes : new int[]{5, 10, 15}) {
            RadioButton option = new RadioButton(this);
            option.setId(minutes);
            option.setText(minutes + " min");
            option.setTextSize(12);
            option.setTextColor(ink);
            leadGroup.addView(option);
        }
        leadGroup.check(savedLead == 5 || savedLead == 15 ? savedLead : 10);
        LinearLayout leadWrap = new LinearLayout(this);
        leadWrap.setOrientation(LinearLayout.VERTICAL);
        leadWrap.setPadding(dp(28), 0, 0, 0);
        leadWrap.addView(text("Reminder time", 12, muted, true));
        leadWrap.addView(leadGroup);
        form.addView(leadWrap);
        gap(form, 8);
        CheckBox attendanceAlerts = new CheckBox(this);
        attendanceAlerts.setText("Alert me when attendance gets close to the required limit");
        attendanceAlerts.setTextColor(ink);
        attendanceAlerts.setTextSize(14);
        attendanceAlerts.setChecked(prefs.getBoolean("attendance_alerts_enabled", false));
        form.addView(attendanceAlerts);
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Smart Notifications")
            .setView(form).setNegativeButton("Cancel", null)
            .setPositiveButton("Save settings", (d, w) -> {
                boolean classes = classReminders.isChecked();
                boolean alerts = attendanceAlerts.isChecked();
                int lead = leadGroup.getCheckedRadioButtonId();
                if (lead != 5 && lead != 15) lead = 10;
                if (Build.VERSION.SDK_INT >= 33 && (classes || alerts)
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    prefs.edit().putBoolean("pending_class_reminders", classes)
                        .putBoolean("pending_attendance_alerts", alerts)
                        .putInt("pending_class_reminder_minutes", lead).apply();
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_POST_NOTIFICATIONS);
                } else {
                    saveNotificationSettings(classes, alerts, lead);
                }
            }));
    }

    private void saveNotificationSettings(boolean classes, boolean alerts, int lead) {
        prefs.edit().putBoolean("class_reminders_enabled", classes)
            .putBoolean("attendance_alerts_enabled", alerts)
            .putInt("class_reminder_minutes", lead).apply();
        SmartNotificationAssistant.scheduleNext(this);
        showMessage(classes || alerts ? "Notification settings saved." : "Smart notifications are turned off.");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_POST_NOTIFICATIONS) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            boolean classes = granted && prefs.getBoolean("pending_class_reminders", false);
            boolean alerts = granted && prefs.getBoolean("pending_attendance_alerts", false);
            int lead = prefs.getInt("pending_class_reminder_minutes", 10);
            prefs.edit().remove("pending_class_reminders").remove("pending_attendance_alerts")
                .remove("pending_class_reminder_minutes").apply();
            saveNotificationSettings(classes, alerts, lead);
            if (!granted) showMessage("Notifications are disabled. You can allow them later in your phone's app notification settings.");
        }
    }

    private void showProfileMenu() {
        String[] options = {"Account settings", "Log out"};
        showThemedDialog(new AlertDialog.Builder(this).setTitle("My profile")
            .setItems(options, (dialog, which) -> {
                if (which == 0) showAccountPage();
                else showThemedDialog(new AlertDialog.Builder(this)
                    .setTitle("Log out")
                    .setMessage("Are you sure you want to log out of BunkBuddy?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Log out", (d, w) -> logout()));
            }).setNegativeButton("Close", null));
    }

    private void showAccountPage() {
        accountPageOpen = true;
        historyPageOpen = false;
        currentSubjectIndex = -1;
        FirebaseUser user = firebaseAuth.getCurrentUser();
        if (user == null) {
            showMessage("No signed-in account was found.");
            return;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("‹ Back", 15, accent, true);
        back.setPadding(0, dp(6), dp(16), dp(6));
        top.addView(back);
        top.addView(text("Account settings", 20, ink, true));
        back.setOnClickListener(v -> render());
        root.addView(top);

        gap(root, 24);
        LinearLayout profileCard = card();
        profileCard.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(bg(softSurface, 60));
        avatar.setClipToOutline(true);
        String savedPhoto = prefs.getString("profile_photo_uri", "");
        boolean hasSavedPhoto = false;
        if (!savedPhoto.isEmpty()) {
            try {
                avatar.setImageURI(Uri.parse(savedPhoto));
                hasSavedPhoto = avatar.getDrawable() != null;
            } catch (Exception ignored) { }
        }
        if (hasSavedPhoto) {
            profileCard.addView(avatar, new LinearLayout.LayoutParams(dp(112), dp(112)));
        } else {
            TextView initials = text("👤", 38, ink, true);
            initials.setGravity(Gravity.CENTER);
            initials.setBackground(bg(Color.rgb(229, 235, 231), 60));
            profileCard.addView(initials, new LinearLayout.LayoutParams(dp(112), dp(112)));
        }
        gap(profileCard, 10);
        LinearLayout photoActions = new LinearLayout(this);
        photoActions.setOrientation(LinearLayout.HORIZONTAL);
        photoActions.setGravity(Gravity.CENTER);
        Button photoButton = smallButton("Change picture");
        Button removePhotoButton = smallButton("Remove picture");
        removePhotoButton.setTextColor(Color.rgb(190, 55, 55));
        photoActions.addView(photoButton, new LinearLayout.LayoutParams(0, dp(46), 1));
        View photoGap = new View(this);
        photoActions.addView(photoGap, new LinearLayout.LayoutParams(dp(8), 1));
        photoActions.addView(removePhotoButton, new LinearLayout.LayoutParams(0, dp(46), 1));
        LinearLayout.LayoutParams photoActionsLp = new LinearLayout.LayoutParams(-1, -2);
        photoActionsLp.topMargin = dp(10);
        profileCard.addView(photoActions, photoActionsLp);
        photoButton.setOnClickListener(v -> chooseProfilePicture());
        final boolean canRemovePhoto = hasSavedPhoto;
        removePhotoButton.setEnabled(canRemovePhoto);
        removePhotoButton.setAlpha(canRemovePhoto ? 1.0f : 0.45f);
        removePhotoButton.setOnClickListener(v -> {
            if (canRemovePhoto) confirmRemoveProfilePicture();
        });
        root.addView(profileCard);

        gap(root, 20);
        LinearLayout details = card();
        details.addView(text("NAME", 11, muted, true));
        gap(details, 6);
        EditText name = dialogField("Enter your name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setText(user.getDisplayName() == null ? "" : user.getDisplayName());
        details.addView(name);
        gap(details, 18);
        details.addView(text("EMAIL", 11, muted, true));
        gap(details, 6);
        details.addView(text(user.getEmail() == null ? "Not available" : user.getEmail(), 15, ink, false));
        gap(details, 18);
        Button save = smallButton("Save");
        details.addView(save, new LinearLayout.LayoutParams(-1, dp(46)));
        save.setOnClickListener(v -> {
            String displayName = name.getText().toString().trim();
            if (displayName.isEmpty()) {
                showMessage("Please enter your name.");
                return;
            }
            com.google.firebase.auth.UserProfileChangeRequest update =
                new com.google.firebase.auth.UserProfileChangeRequest.Builder()
                    .setDisplayName(displayName).build();
            save.setEnabled(false);
            user.updateProfile(update).addOnCompleteListener(this, task -> {
                save.setEnabled(true);
                if (task.isSuccessful()) {
                    showMessage("Your name has been updated.");
                }
                else showMessage("Couldn't update your name. Please try again.");
            });
        });
        root.addView(details);

        gap(root, 24);
        Button delete = new Button(this);
        delete.setText("Delete account");
        delete.setAllCaps(false);
        delete.setTextSize(14);
        delete.setTextColor(Color.rgb(190, 55, 55));
        delete.setBackground(bg(surface, 12));
        root.addView(delete, new LinearLayout.LayoutParams(-1, dp(48)));
        delete.setOnClickListener(v -> confirmDeleteAccount());
        setContentView(scroll);
    }

    private void confirmRemoveProfilePicture() {
        showThemedDialog(new AlertDialog.Builder(this)
            .setTitle("Remove profile picture?")
            .setMessage("Your profile picture will be removed and the default profile icon will be shown.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove", (dialog, which) -> {
                prefs.edit().remove("profile_photo_uri").apply();
                showAccountPage();
                showMessage("Profile picture removed.");
            }));
    }

    private void chooseProfilePicture() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick, PICK_PROFILE_IMAGE);
    }

    private void confirmDeleteAccount() {
        showThemedDialog(new AlertDialog.Builder(this)
            .setTitle("Delete account?")
            .setMessage("This permanently deletes your BunkBuddy sign-in account and clears the attendance data stored on this device. This cannot be undone.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete account", (dialog, which) -> deleteCurrentAccount()));
    }

    private void deleteCurrentAccount() {
        FirebaseUser user = firebaseAuth.getCurrentUser();
        if (user == null) {
            showMessage("No signed-in account was found.");
            return;
        }
        user.delete().addOnCompleteListener(this, task -> {
            if (!task.isSuccessful()) {
                showMessage("Account deletion failed. For security, Firebase may require you to log in again before deleting your account. Please log out, log in, and try again.");
                return;
            }
            prefs.edit().clear().apply();
            subjects.clear();
            history.clear();
            timetableSlots.clear();
            firebaseAuth.signOut();
            showAuthScreen(false);
            showMessage("Your BunkBuddy account and this device's saved app data have been deleted.");
        });
    }

    private void showSubjectDetails(int index) {
        if (index < 0 || index >= subjects.size()) { render(); return; }
        currentSubjectIndex = index;
        Subject subject = subjects.get(index);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("‹ Back");
        back.setTextSize(14);
        back.setTextColor(accent);
        back.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(0, dp(4), dp(10), dp(4));
        back.setBackgroundColor(Color.TRANSPARENT);
        top.addView(back);
        top.addView(text("Subject details", 17, ink, true),
            new LinearLayout.LayoutParams(0, -2, 1));
        TextView more = text("⋮", 27, ink, true);
        more.setGravity(Gravity.CENTER);
        more.setPadding(dp(8), 0, 0, 0);
        top.addView(more, new LinearLayout.LayoutParams(-2, -2));
        back.setOnClickListener(v -> render());
        more.setOnClickListener(v -> showSubjectMenu(index));
        root.addView(top);
        gap(root, 20);

        root.addView(text(subject.name, 25, ink, true));
        gap(root, 5);
        TextView status = text(subjectStatus(subject), 13, statusColor(subject), true);
        root.addView(status);
        gap(root, 16);

        LinearLayout overview = card();
        overview.addView(text("CURRENT ATTENDANCE", 11, muted, true));
        gap(overview, 5);
        overview.addView(text(String.format(Locale.getDefault(), "%.1f%%", subject.percent()), 36, ink, true));
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress((int)Math.round(Math.max(0, Math.min(100, subject.percent()))));
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(-1, dp(8));
        progressLp.topMargin = dp(8);
        overview.addView(progress, progressLp);
        gap(overview, 12);
        LinearLayout counts = new LinearLayout(this);
        counts.setOrientation(LinearLayout.HORIZONTAL);
        counts.addView(statColumn("Attended", String.valueOf(subject.attended)), new LinearLayout.LayoutParams(0, -2, 1));
        counts.addView(statColumn("Held", String.valueOf(subject.held)), new LinearLayout.LayoutParams(0, -2, 1));
        counts.addView(statColumn("Skipped", String.valueOf(Math.max(0, subject.held - subject.attended))), new LinearLayout.LayoutParams(0, -2, 1));
        counts.addView(statColumn("Required", formatThreshold(subject.threshold) + "%"), new LinearLayout.LayoutParams(0, -2, 1));
        overview.addView(counts);
        root.addView(overview);

        int weekly = weeklyPeriodsFor(subject);
        if (weekly > 0) {
            gap(root, 10);
            root.addView(text("Weekly timetable: " + weekly + " periods", 12, muted, false));
        }
        gap(root, 22);
        root.addView(text("Attendance actions", 18, ink, true));
        gap(root, 10);
        Button mark = smallButton("Mark a period");
        root.addView(mark, new LinearLayout.LayoutParams(-1, dp(48)));
        mark.setOnClickListener(v -> showMarkDialog(index));
        gap(root, 8);
        Button skip = smallButton("Can I skip?");
        root.addView(skip, new LinearLayout.LayoutParams(-1, dp(48)));
        skip.setOnClickListener(v -> showSkipDialog(index));
        gap(root, 8);
        Button ai = smallButton("AI attendance risk");
        root.addView(ai, new LinearLayout.LayoutParams(-1, dp(48)));
        ai.setOnClickListener(v -> showAiRiskDialog(index));

        gap(root, 24);
        LinearLayout historyHeader = new LinearLayout(this);
        historyHeader.setGravity(Gravity.CENTER_VERTICAL);
        historyHeader.addView(text("Recent activity", 18, ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        Button historyTools = smallButton("History tools");
        historyHeader.addView(historyTools);
        historyTools.setOnClickListener(v -> showSubjectHistoryTools(index));
        root.addView(historyHeader);
        int shown = 0;
        for (int i = history.size() - 1; i >= 0 && shown < 5; i--) {
            String entry = history.get(i);
            if (entry.contains("• " + subject.name + " •") || entry.endsWith("for " + subject.name)) {
                TextView item = text(entry, 12, muted, false);
                item.setPadding(dp(12), dp(10), dp(12), dp(10));
                item.setBackground(bg(surface, 10));
                LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(-1, -2);
                itemLp.topMargin = dp(6);
                root.addView(item, itemLp);
                shown++;
            }
        }
        if (shown == 0) {
            gap(root, 6);
            root.addView(emptyMessage("No attendance activity recorded for this subject yet."));
        }
        setContentView(scroll);
    }

    private LinearLayout statColumn(String label, String value) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(text(label, 11, muted, false));
        column.addView(text(value, 17, ink, true));
        return column;
    }

    private String subjectStatus(Subject subject) {
        if (subject.held == 0) return "No periods recorded yet";
        if (subject.percent() + 1e-9 < subject.threshold) return "Below required attendance";
        if (subject.percent() < subject.threshold + 5) return "Close to the requirement";
        return "On track";
    }

    private int statusColor(Subject subject) {
        if (subject.held > 0 && subject.percent() + 1e-9 < subject.threshold) return Color.rgb(190, 55, 55);
        if (subject.held > 0 && subject.percent() < subject.threshold + 5) return accent;
        return Color.rgb(22, 131, 74);
    }

    private void showSubjectMenu(int index) {
        String[] options = {"Edit subject", "Reset attendance", "Delete subject", "View weekly timetable"};
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Manage subject")
            .setItems(options, (dialog, which) -> {
                if (which == 0) showEditSubject(index);
                else if (which == 1) confirmResetSubject(index);
                else if (which == 2) confirmDeleteSubject(index);
                else showWeeklyTimetable();
            }).setNegativeButton("Close", null));
    }

    private void showSubjectHistoryTools(int index) {
        showHistoryPage();
    }

    private void showHistoryPage() {
        historyPageOpen = true;
        currentSubjectIndex = -1;
        selectedHistoryIndices.clear();
        historySelectionMode = false;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(paper);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(28));
        scroll.addView(root);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text("‹ Back", 15, accent, true);
        header.addView(back);
        header.addView(text("Attendance history", 20, ink, true));
        back.setOnClickListener(v -> render());
        root.addView(header);
        historySelectionLabel = text("Long-press an entry to select it.", 12, muted, false);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(12);
        root.addView(historySelectionLabel, labelLp);
        historyActions = new LinearLayout(this);
        historyActions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(10);
        root.addView(historyActions, actionsLp);
        selectAllHistoryButton = smallButton("Select all");
        deleteSelectedHistoryButton = smallButton("Delete selected");
        Button deleteAll = smallButton("Delete all");
        historyActions.addView(selectAllHistoryButton, new LinearLayout.LayoutParams(0, dp(42), 1));
        View gapOne = new View(this);
        historyActions.addView(gapOne, new LinearLayout.LayoutParams(dp(5), 1));
        historyActions.addView(deleteSelectedHistoryButton, new LinearLayout.LayoutParams(0, dp(42), 1));
        View gapTwo = new View(this);
        historyActions.addView(gapTwo, new LinearLayout.LayoutParams(dp(5), 1));
        historyActions.addView(deleteAll, new LinearLayout.LayoutParams(0, dp(42), 1));
        selectAllHistoryButton.setOnClickListener(v -> toggleSelectAllHistory());
        deleteSelectedHistoryButton.setOnClickListener(v -> confirmDeleteSelectedHistory());
        deleteAll.setOnClickListener(v -> confirmDeleteAllHistory());
        historyList = new RecyclerView(this);
        historyList.setLayoutManager(new LinearLayoutManager(this));
        historyList.setNestedScrollingEnabled(true);
        historyAdapter = new HistoryAdapter();
        historyList.setAdapter(historyAdapter);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(-1, dp(500));
        listLp.topMargin = dp(12);
        root.addView(historyList, listLp);
        historyEmptyMessage = emptyMessage("No attendance history yet.");
        root.addView(historyEmptyMessage);
        historyEmptyMessage.setVisibility(View.GONE);
        setContentView(scroll);
        refreshHistoryPage();
    }

    private void refreshHistoryPage() {
        if (!historyPageOpen || historyList == null) return;
        historySelectionLabel.setText(historySelectionMode
            ? selectedHistoryIndices.size() + " selected" : "Long-press an entry to select it.");
        selectAllHistoryButton.setText(!history.isEmpty()
            && selectedHistoryIndices.size() == history.size() ? "Clear selection" : "Select all");
        deleteSelectedHistoryButton.setEnabled(!selectedHistoryIndices.isEmpty());
        boolean empty = history.isEmpty();
        historyList.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (historyEmptyMessage != null)
            historyEmptyMessage.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (historyAdapter != null) historyAdapter.notifyDataSetChanged();
    }

    private void confirmDeleteAllHistory() {
        if (history.isEmpty()) return;
        showThemedDialog(new AlertDialog.Builder(this)
            .setTitle("Delete all history?")
            .setMessage("All history entries will be deleted, and recorded attended/missed periods will be removed from subject totals.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete all", (dialog, which) -> {
                for (int i = history.size() - 1; i >= 0; i--)
                    reverseAttendanceForDeletedEntry(history.get(i));
                history.clear();
                selectedHistoryIndices.clear();
                historySelectionMode = false;
                prefs.edit().remove("undo_entry").remove("undo_index")
                    .remove("undo_name").remove("undo_attended").remove("undo_held").apply();
                saveData();
                refreshHistoryPage();
            }));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;

        Uri uri = data.getData();
        try {
            if (requestCode == PICK_TIMETABLE) {
                importedWorkbook = XlsxTimetableReader.read(getContentResolver(), uri);
                chooseSheet(sheetNames());
            } else if (requestCode == CREATE_ATTENDANCE_XLSX) {
                writeAttendanceWorkbook(uri);
                showMessage("Attendance report exported successfully.");
            } else if (requestCode == PICK_PROFILE_IMAGE) {
                try {
                    getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) { }
                prefs.edit().putString("profile_photo_uri", uri.toString()).apply();
                showAccountPage();
            } else if (requestCode == CREATE_BUDDY_INSIGHTS_PDF) {
                BuddyInsightsPdf.write(this, uri, pendingBuddyName, pendingBuddySemester,
                    pendingBuddyAttended, pendingBuddyHeld, pendingBuddyRows);
                showMessage("Buddy Insights PDF saved successfully.");
            }
        } catch (Exception ex) {
            String detail = ex.getMessage() == null ? "Unknown error." : ex.getMessage();
            showMessage("The requested file operation could not be completed. " + detail);
        }
    }

    private void chooseTimetable() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(pick, PICK_TIMETABLE);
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
                // Save the currently selected section before switching to another one.
                saveData();

                ArrayList<Subject> savedForTarget = new ArrayList<>();
                try {
                    JSONArray sectionSaved = new JSONArray(prefs.getString(sectionStorageKey(section), "[]"));
                    for (int i = 0; i < sectionSaved.length(); i++) {
                        JSONObject o = sectionSaved.getJSONObject(i);
                        Subject old = new Subject(o.getString("name"), o.getInt("attended"), o.getInt("held"));
                        old.threshold = o.optDouble("threshold", 85.0);
                        if (Math.abs(old.threshold - 75.0) < 0.0001) old.threshold = 85.0;
                        savedForTarget.add(old);
                    }
                } catch (Exception ignored) { }

                // Replace the visible subject list with this section's subjects only.
                // Restore attendance if this section was imported before.
                subjects.clear();
                int added = 0;
                for (String name : extracted) {
                    Subject restored = null;
                    for (Subject old : savedForTarget) {
                        if (old.name.equalsIgnoreCase(name)) { restored = old; break; }
                    }
                    if (restored != null) {
                        subjects.add(restored);
                    } else {
                        subjects.add(new Subject(name, 0, 0));
                        added++;
                    }
                }

                timetableSlots.clear();
                timetableSlots.addAll(extractedSlots);
                addHistory("Imported " + added + " new subjects and " + extractedSlots.size() + " class periods from " + sheet.name + " • " + section);
                prefs.edit().putString("timetable_section", section).putString("timetable_sheet", sheet.name).apply();
                currentSubjectIndex = -1;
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
        if (currentSubjectIndex >= 0) {
            showSubjectDetails(currentSubjectIndex);
            return;
        }
        if (overall == null || statsSummary == null || subjectList == null) return;
        double total = 0;
        int attendedTotal = 0, heldTotal = 0;
        for (Subject subject : subjects) {
            total += subject.percent();
            attendedTotal += subject.attended;
            heldTotal += subject.held;
        }
        overall.setText(subjects.isEmpty() ? "—" :
            String.format(Locale.getDefault(), "%.1f%%", total / subjects.size()));
        statsSummary.setText(subjects.size() + " subjects\n" + attendedTotal + " attended • " +
            (heldTotal - attendedTotal) + " missed");
        String query = searchField == null ? "" :
            searchField.getText().toString().trim().toLowerCase(Locale.getDefault());
        ArrayList<Integer> visible = new ArrayList<>();
        for (int index : orderedSubjectIndices()) {
            if (subjects.get(index).name.toLowerCase(Locale.getDefault()).contains(query))
                visible.add(index);
        }
        if (subjectAdapter != null) subjectAdapter.setItems(visible);
        boolean empty = visible.isEmpty();
        subjectList.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (subjectEmptyMessage != null) {
            subjectEmptyMessage.setText(subjects.isEmpty()
                ? "No subjects yet. Tap + Add to create your first subject or use More to import your timetable."
                : "No subjects match your search.");
            subjectEmptyMessage.setVisibility(empty ? View.VISIBLE : View.GONE);
        }
    }

    private ArrayList<Integer> orderedSubjectIndices() {
        LinkedHashMap<String, ArrayList<Integer>> groups = new LinkedHashMap<>();
        ArrayList<Integer> standalone = new ArrayList<>();
        for (int i = 0; i < subjects.size(); i++) {
            String name = subjects.get(i).name.trim();
            String lower = name.toLowerCase(Locale.ROOT);
            String base = null;
            if (lower.endsWith("(lab)")) base = name.substring(0, name.length() - 5).trim();
            else if (lower.endsWith("(theory)")) base = name.substring(0, name.length() - 8).trim();
            if (base == null || base.isEmpty()) {
                standalone.add(i);
            } else {
                String key = base.toLowerCase(Locale.ROOT);
                if (!groups.containsKey(key)) groups.put(key, new ArrayList<Integer>());
                groups.get(key).add(i);
            }
        }
        ArrayList<Integer> result = new ArrayList<>();
        for (ArrayList<Integer> group : groups.values()) {
            Collections.sort(group, (a, b) -> {
                String first = subjects.get(a).name.toLowerCase(Locale.ROOT);
                String second = subjects.get(b).name.toLowerCase(Locale.ROOT);
                int firstType = first.endsWith("(lab)") ? 0 : 1;
                int secondType = second.endsWith("(lab)") ? 0 : 1;
                return Integer.compare(firstType, secondType);
            });
            result.addAll(group);
        }
        result.addAll(standalone);
        return result;
    }

    private void toggleHistorySelection(int index) {
        if (selectedHistoryIndices.contains(index)) selectedHistoryIndices.remove(Integer.valueOf(index));
        else selectedHistoryIndices.add(index);
        if (selectedHistoryIndices.isEmpty()) historySelectionMode = false;
        if (historyPageOpen) refreshHistoryPage(); else refreshContent();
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
        if (historyPageOpen) refreshHistoryPage(); else refreshContent();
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
        if (historyPageOpen) refreshHistoryPage(); else refreshContent();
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

    private class SubjectAdapter extends RecyclerView.Adapter<SubjectAdapter.SubjectViewHolder> {
        private final ArrayList<Integer> items = new ArrayList<>();

        void setItems(ArrayList<Integer> updated) {
            items.clear();
            items.addAll(updated);
            notifyDataSetChanged();
        }

        @Override
        public SubjectViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout item = card();
            item.setPadding(dp(11), dp(12), dp(11), dp(12));
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, -2);
            params.setMargins(dp(4), dp(3), dp(4), dp(6));
            item.setLayoutParams(params);
            return new SubjectViewHolder(item);
        }

        @Override
        public void onBindViewHolder(SubjectViewHolder holder, int position) {
            int subjectIndex = items.get(position);
            if (subjectIndex < 0 || subjectIndex >= subjects.size()) return;
            Subject subject = subjects.get(subjectIndex);
            LinearLayout item = holder.item;
            item.removeAllViews();

            String displayName = subject.name.replace(" (Lab)", "\nLab")
                .replace(" (Theory)", "\nTheory");
            TextView name = text(displayName, 14, ink, true);
            name.setMaxLines(2);
            item.addView(name);
            gap(item, 7);
            TextView percent = text(String.format(Locale.getDefault(), "%.1f%%", subject.percent()),
                19, statusColor(subject), true);
            item.addView(percent);
            item.addView(text(subject.attended + "/" + subject.held + " attended", 10, muted, false));

            ProgressBar progress = new ProgressBar(MainActivity.this, null,
                android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            progress.setProgress((int)Math.round(Math.max(0, Math.min(100, subject.percent()))));
            LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(-1, dp(5));
            progressLp.topMargin = dp(9);
            item.addView(progress, progressLp);
            item.setOnClickListener(v -> showSubjectDetails(subjectIndex));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class SubjectViewHolder extends RecyclerView.ViewHolder {
            final LinearLayout item;
            SubjectViewHolder(LinearLayout view) {
                super(view);
                item = view;
            }
        }
    }

    private class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder> {
        @Override
        public HistoryViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            TextView item = new TextView(MainActivity.this);
            item.setTextSize(13);
            item.setPadding(dp(13), dp(13), dp(13), dp(13));
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, -2);
            params.bottomMargin = dp(7);
            item.setLayoutParams(params);
            return new HistoryViewHolder(item);
        }

        @Override
        public void onBindViewHolder(HistoryViewHolder holder, int position) {
            int index = history.size() - 1 - position;
            if (index < 0 || index >= history.size()) return;
            boolean selected = selectedHistoryIndices.contains(index);
            TextView item = holder.item;
            item.setText((selected ? "✓  " : "") + history.get(index));
            item.setTextColor(selected ? accent : ink);
            item.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
            item.setBackground(bg(selected ? softSurface : surface, 12));
            item.setOnLongClickListener(v -> {
                historySelectionMode = true;
                if (!selectedHistoryIndices.contains(index)) selectedHistoryIndices.add(index);
                refreshHistoryPage();
                return true;
            });
            item.setOnClickListener(v -> {
                if (historySelectionMode) toggleHistorySelection(index);
            });
        }

        @Override
        public int getItemCount() {
            return history.size();
        }

        class HistoryViewHolder extends RecyclerView.ViewHolder {
            final TextView item;
            HistoryViewHolder(TextView view) {
                super(view);
                item = view;
            }
        }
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
                currentSubjectIndex = -1;
                saveData();
                render();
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
        saveData();
        SmartNotificationAssistant.notifyAttendanceRisk(this, prefs, s.name, s.percent(), s.threshold, !attended);
        refreshContent();
    }

    private RecentAttendance recentAttendanceFor(Subject subject) {
        RecentAttendance recent = new RecentAttendance();
        String attendedPrefix = "Attended • " + subject.name + " • ";
        String missedPrefix = "Missed • " + subject.name + " • ";
        for (int i = history.size() - 1; i >= 0; i--) {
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
            "The estimate uses your recorded attendance history, required attendance, and the number of periods remaining.",
            13, muted, false
        ));
        gap(form, 12);
        form.addView(text("Estimated periods remaining", 13, ink, true));
        gap(form, 4);
        form.addView(text(
            "Enter the number of periods you expect to remain in the semester.",
            11, muted, false
        ));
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
                    if (remaining < 0) {
                        showMessage("Enter zero or a positive number of remaining periods.");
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
                    showMessage("Enter a valid whole number of remaining periods.");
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
                ? "Recorded absence rate: " + String.format(Locale.getDefault(), "%.1f%%", recentAbsenceRate * 100.0)
                    + " (all " + recentSamples + " recorded periods)."
                : (subject.held > 0
                    ? "No individual attendance entries are recorded; the overall subject absence rate was used."
                    : "No attendance history is recorded; the absence rate is assumed to be 0%.");
            double projectedIfAttendAll = subject.held + remaining == 0
                ? subject.percent()
                : 100.0 * (subject.attended + remaining) / (subject.held + remaining);
            String skipGuidance;
            if (remaining == 0) {
                skipGuidance = "Classes remaining: 0. No future classes are available to skip.";
            } else if (projectedIfAttendAll + 1e-9 < subject.threshold) {
                skipGuidance = String.format(
                    Locale.getDefault(),
                    "Safe skips: 0. Even if you attend all %d remaining classes, your projected attendance is %.1f%%, below the %.1f%% requirement.",
                    remaining, projectedIfAttendAll, subject.threshold
                );
            } else {
                int safeSkips = maximumSemesterSkips(subject, subject.threshold, remaining);
                int classesToAttend = remaining - safeSkips;
                double projectedAtSafeLimit = 100.0 * (subject.attended + classesToAttend)
                    / (subject.held + remaining);
                String extraMissNote = safeSkips < remaining
                    ? String.format(
                        Locale.getDefault(),
                        "\nIf you miss %d classes instead, projected attendance becomes %.1f%%.",
                        safeSkips + 1,
                        100.0 * (subject.attended + remaining - safeSkips - 1)
                            / (subject.held + remaining)
                    )
                    : "";
                skipGuidance = String.format(
                    Locale.getDefault(),
                    "Safe skips: %d out of %d remaining classes. You must attend at least %d.\nProjected attendance at this limit: %.1f%%.%s",
                    safeSkips, remaining, classesToAttend, projectedAtSafeLimit, extraMissNote
                );
            }
            String message = String.format(
                Locale.getDefault(),
                "Risk level: %s\nEstimated chance of finishing below %.1f%% attendance: %.1f%%\n\n",
                riskLabel, subject.threshold, probability * 100.0f
            ) + historyNote + "\n\n" + skipGuidance;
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
                    int total = totalSemesterPeriods(s);
                    int remaining = remainingScheduledPeriods(s);
                    if (total < 0 || remaining < 0) {
                        showMessage("Set both semester dates and import a weekly timetable to calculate the semester periods.");
                        return;
                    }
                    int alreadyHeld = s.held;
                    if (remaining == 0) {
                        showMessage(String.format(Locale.getDefault(),
                            "Total semester periods: %d\nAlready held: %d\nPeriods left: 0\n\nThere are no remaining periods in the semester schedule. Current attendance: %.1f%%.",
                            total, alreadyHeld, s.percent()));
                        return;
                    }
                    double projectedIfAttendAll = 100.0 * (s.attended + remaining) / (s.held + remaining);
                    int maxSkips = maximumSemesterSkips(s, required, remaining);
                    double projectedIfSkipOne = 100.0 * (s.attended + remaining - 1) / (s.held + remaining);
                    String message = String.format(Locale.getDefault(),
                        "Current: %.1f%%\nRequired: %.1f%%\nTotal semester periods: %d\nAlready held: %d\nPeriods left: %d\n\nAttend all: %.1f%%\nMiss one: %.1f%%\n\nSafe skips: %d\n\nRemaining periods = total semester timetable periods minus classes already held.",
                        s.percent(), required, total, alreadyHeld, remaining, projectedIfAttendAll, projectedIfSkipOne, maxSkips);
                    showMessage(message);
                } catch (Exception ex) { showMessage("Enter a valid requirement between 1 and 100."); }
            }));
    }

    private void showSemesterSetupDialog() {
        EditText startDate = dialogField("DD/MM/YYYY", InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        EditText endDate = dialogField("DD/MM/YYYY", InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        String savedStart = prefs.getString("semester_start_date", "");
        String savedEnd = prefs.getString("semester_end_date", "");
        try {
            if (!savedStart.isEmpty()) {
                Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(savedStart);
                startDate.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(date));
            }
            if (!savedEnd.isEmpty()) {
                Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(savedEnd);
                endDate.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(date));
            }
        } catch (Exception ignored) { }
        EditText exclusions = dialogField("DD/MM/YYYY, DD/MM/YYYY", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        exclusions.setSingleLine(false);
        exclusions.setMinLines(2);
        exclusions.setText(prefs.getString("semester_excluded_dates_display", ""));
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        form.addView(text("BunkBuddy counts all timetable periods between these dates, then subtracts the periods you have already recorded as held.", 12, muted, false));
        gap(form, 12);
        form.addView(text("Semester start date", 13, ink, true));
        gap(form, 5);
        form.addView(startDate);
        gap(form, 12);
        form.addView(text("Semester end date", 13, ink, true));
        gap(form, 5);
        form.addView(endDate);
        gap(form, 12);
        form.addView(text("Holidays / cancelled days to exclude (optional)", 13, ink, true));
        gap(form, 5);
        form.addView(exclusions);
        gap(form, 6);
        form.addView(text("Enter dates as DD/MM/YYYY, separated by commas or new lines.", 12, muted, false));
        showThemedDialog(new AlertDialog.Builder(this).setTitle("Semester planning")
            .setView(form).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                try {
                    Date start = parseStudentDate(startDate.getText().toString().trim());
                    Date end = parseStudentDate(endDate.getText().toString().trim());
                    Calendar startCalendar = Calendar.getInstance();
                    Calendar endCalendar = Calendar.getInstance();
                    startCalendar.setTime(start);
                    endCalendar.setTime(end);
                    clearTime(startCalendar);
                    clearTime(endCalendar);
                    if (endCalendar.before(startCalendar)) throw new IllegalArgumentException("The semester end date must be after its start date.");
                    ArrayList<String> excluded = new ArrayList<>();
                    String raw = exclusions.getText().toString().trim();
                    if (!raw.isEmpty()) {
                        String[] parts = raw.split("[,\\n;]+");
                        for (String part : parts) {
                            if (part.trim().isEmpty()) continue;
                            excluded.add(new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(parseStudentDate(part.trim())));
                        }
                    }
                    SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                    prefs.edit().putString("semester_start_date", dateFormat.format(start))
                        .putString("semester_end_date", dateFormat.format(end))
                        .putString("semester_excluded_dates", android.text.TextUtils.join(",", excluded))
                        .putString("semester_excluded_dates_display", raw).apply();
                    showMessage("Semester dates saved. Remaining periods = total timetable periods minus classes already held.");
                } catch (Exception ex) {
                    showMessage(ex.getMessage() == null ? "Enter valid semester start and end dates in DD/MM/YYYY format." : ex.getMessage());
                }
            })
            .setNeutralButton("Clear dates", (d, w) -> prefs.edit()
                .remove("semester_start_date").remove("semester_end_date")
                .remove("semester_excluded_dates").remove("semester_excluded_dates_display").apply()));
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

    private int totalSemesterPeriods(Subject subject) {
        String savedStart = prefs.getString("semester_start_date", "");
        String savedEnd = prefs.getString("semester_end_date", "");
        if (savedStart.isEmpty() || savedEnd.isEmpty() || timetableSlots.isEmpty()) return -1;
        try {
            Calendar start = Calendar.getInstance();
            start.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(savedStart));
            clearTime(start);
            Calendar end = Calendar.getInstance();
            end.setTime(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(savedEnd));
            clearTime(end);
            if (end.before(start)) return -1;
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
                    for (XlsxTimetableReader.TimetableSlot slot : timetableSlots) {
                        if (slot.subject.equalsIgnoreCase(subject.name)
                            && slot.day.toLowerCase(Locale.ROOT).startsWith(day.toLowerCase(Locale.ROOT)))
                            count++;
                    }
                }
                cursor.add(Calendar.DAY_OF_YEAR, 1);
            }
            return count;
        } catch (Exception ex) { return -1; }
    }

    private int remainingScheduledPeriods(Subject subject) {
        int total = totalSemesterPeriods(subject);
        if (total < 0) return -1;
        return Math.max(0, total - subject.held);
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
            dialog.getWindow().setBackgroundDrawable(bg(surface, 22));
            android.widget.ListView optionsList = dialog.getListView();
            if (optionsList != null) {
                optionsList.setBackgroundColor(surface);
                optionsList.post(() -> {
                    for (int i = 0; i < optionsList.getChildCount(); i++) {
                        View item = optionsList.getChildAt(i);
                        if (item instanceof TextView) ((TextView) item).setTextColor(ink);
                    }
                });
            }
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
            message.setTextColor(muted);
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
        t.setPadding(dp(14), dp(16), dp(14), dp(16)); t.setBackground(bg(surface, 14)); return t;
    }
    private EditText dialogField(String hint, int inputType) {        EditText e = new EditText(this); e.setHint(hint); e.setInputType(inputType);
        e.setSingleLine(true); e.setTextSize(15); e.setTextColor(ink); e.setHintTextColor(muted); return e;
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
        l.setPadding(dp(16), dp(16), dp(16), dp(16)); l.setBackground(bg(surface, 17)); return l;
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