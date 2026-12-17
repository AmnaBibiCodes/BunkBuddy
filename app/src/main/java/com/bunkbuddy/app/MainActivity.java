package com.bunkbuddy.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private final int ink = Color.rgb(36, 27, 47);
    private final int paper = Color.rgb(250, 247, 242);
    private final int accent = Color.rgb(197, 107, 75);
    private EditText attended, held, required;
    private TextView result;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(ink);
        getWindow().setNavigationBarColor(ink);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(paper);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(28), dp(22), dp(30));
        scroll.addView(page);

        page.addView(text("BunkBuddy", 30, ink, true));
        gap(page, 6);
        page.addView(text("Your attendance, without the guesswork.", 14, Color.rgb(105,97,110), false));

        LinearLayout hero = card();
        hero.setBackground(bg(ink, 22));
        hero.addView(text("YOUR CAMPUS COMPANION", 11, Color.rgb(225,190,170), true));
        gap(hero, 12);
        hero.addView(text("Stay in control\nof your attendance.", 25, Color.WHITE, true));
        gap(hero, 10);
        hero.addView(text("Set up your timetable and track every class. Your dashboard starts here.", 14, Color.rgb(232,224,236), false));
        gap(page, 24); page.addView(hero);

        gap(page, 25); page.addView(text("Quick attendance check", 20, ink, true));
        gap(page, 6);
        page.addView(text("Try the calculator with one subject. Your official university policy may differ.", 13, Color.rgb(105,97,110), false));
        LinearLayout form = card();
        gap(page, 14); page.addView(form);
        attended = field(form, "Classes attended", "e.g. 18");
        held = field(form, "Classes held so far", "e.g. 20");
        required = field(form, "Required attendance (%)", "e.g. 75");
        Button check = new Button(this);
        check.setText("Can I skip the next class?");
        check.setAllCaps(false); check.setTextColor(Color.WHITE); check.setTextSize(15);
        check.setBackground(bg(accent, 14));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(52));
        bp.topMargin = dp(16); form.addView(check, bp);
        result = text("Your result will appear here.", 14, ink, true);
        result.setPadding(dp(14),dp(14),dp(14),dp(14));
        result.setBackground(bg(Color.rgb(246,239,232),14));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1,-2);
        rp.topMargin = dp(12); form.addView(result,rp);
        check.setOnClickListener(v -> calculate());

        gap(page,25); page.addView(text("Coming next", 20, ink, true));
        feature(page, "01", "Timetable import", "Upload your department Excel timetable.");
        feature(page, "02", "Attendance tracking", "Mark attended or missed classes and review history.");
        feature(page, "03", "AI risk prediction", "Estimate whether you may fall below the required threshold.");
        gap(page,22);
        TextView footer=text("BUNKBUDDY  •  FIRST BUILD 0.1.0",10,Color.rgb(130,120,133),true);
        footer.setGravity(Gravity.CENTER); page.addView(footer);
        setContentView(scroll);
    }

    private void calculate() {
        try {
            int a=Integer.parseInt(attended.getText().toString().trim());
            int h=Integer.parseInt(held.getText().toString().trim());
            double r=Double.parseDouble(required.getText().toString().trim());
            if(h<=0 || a<0 || a>h || r<=0 || r>100) throw new IllegalArgumentException();
            double after=100.0*a/(h+1.0);
            if(after+1e-9>=r) result.setText(String.format("You can miss one more class and remain at %.1f%% (required: %.1f%%).",after,r));
            else result.setText(String.format("Skipping the next class would drop you to %.1f%%. Required: %.1f%%.",after,r));
        } catch(Exception ex) {
            result.setText("Enter valid numbers. Attended classes must be between 0 and classes held; required attendance must be 1–100.");
        }
    }
    private EditText field(LinearLayout parent,String label,String hint) {
        TextView l=text(label,13,ink,true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10); parent.addView(l,lp);
        EditText e=new EditText(this); e.setSingleLine(true); e.setTextSize(15);
        e.setHint(hint); e.setInputType(2); e.setPadding(dp(12),0,dp(12),0);
        e.setBackground(bg(Color.rgb(250,247,242),10));
        LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,dp(48));
        ep.topMargin=dp(6); parent.addView(e,ep); return e;
    }
    private void feature(LinearLayout p,String n,String title,String desc) {
        LinearLayout c=card(); c.setOrientation(LinearLayout.HORIZONTAL);
        TextView num=text(n,13,accent,true); num.setGravity(Gravity.CENTER);
        num.setBackground(bg(Color.rgb(246,239,232),12));
        c.addView(num,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout col=new LinearLayout(this); col.setOrientation(1);
        col.setPadding(dp(12),0,0,0); col.addView(text(title,15,ink,true));
        col.addView(text(desc,12,Color.rgb(105,97,110),false));
        c.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
        cp.topMargin=dp(10); p.addView(c,cp);
    }
    private LinearLayout card() {
        LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(17),dp(17),dp(17),dp(17)); l.setBackground(bg(Color.WHITE,18)); return l;
    }
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    private void gap(LinearLayout p,int h) { View v=new View(this); p.addView(v,new LinearLayout.LayoutParams(1,dp(h))); }
    private GradientDrawable bg(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private int dp(int v) { return (int)(v*getResources().getDisplayMetrics().density+0.5f); }
}
