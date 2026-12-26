package org.nekit.ttproplus.gui;

import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentPagerAdapter;
import androidx.preference.PreferenceManager;
import androidx.viewpager.widget.ViewPager;
import java.util.ArrayList;
import java.util.List;
import org.nekit.ttproplus.R;
import org.nekit.ttproplus.data.Preferences;

public class WelcomeActivity extends AppCompatActivity {
    private static final int PAGE_GREETING = 0;
    private static final int PAGE_NICKNAME = 1;
    private static final int PAGE_COUNT = 2;
    private static final int PERM_REQUEST_CODE = 1001;

    private WelcomePagerAdapter adapter;
    private LinearLayout dotsContainer;
    private Button nextBtn;
    private SharedPreferences prefs;
    private Button skipBtn;
    private ViewPager viewPager;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        ThemeHelper.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);
        this.prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
        this.viewPager = findViewById(R.id.welcome_pager);
        this.dotsContainer = findViewById(R.id.welcome_dots_container);
        if (this.dotsContainer != null) {
            this.dotsContainer.setVisibility(View.GONE);
            this.dotsContainer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        this.skipBtn = findViewById(R.id.welcome_skip_btn);
        this.nextBtn = findViewById(R.id.welcome_next_btn);
        this.adapter = new WelcomePagerAdapter(getSupportFragmentManager());
        this.viewPager.setAdapter(this.adapter);
        this.viewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                if (nextBtn != null) {
                    nextBtn.setText(position == PAGE_NICKNAME ? R.string.welcome_finish : R.string.welcome_next);
                }
            }
        });
        this.skipBtn.setOnClickListener(v -> finishWelcome());
        this.nextBtn.setOnClickListener(v -> onNextClicked());
    }

    private void onNextClicked() {
        int current = this.viewPager.getCurrentItem();
        if (current == PAGE_GREETING) {
            List<String> needed = getNeededPermissions();
            if (!needed.isEmpty()) {
                ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), PERM_REQUEST_CODE);
            } else {
                this.viewPager.setCurrentItem(PAGE_NICKNAME, true);
            }
        } else {
            saveBasicSettings();
            finishWelcome();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERM_REQUEST_CODE && this.viewPager != null) {
            this.viewPager.setCurrentItem(PAGE_NICKNAME, true);
        }
    }

    private List<String> getNeededPermissions() {
        List<String> needed = new ArrayList<>();
        String[] possiblePermissions = {
                "android.permission.RECORD_AUDIO",
                "android.permission.READ_PHONE_STATE",
                Build.VERSION.SDK_INT >= 31 ? "android.permission.BLUETOOTH_CONNECT" : "android.permission.BLUETOOTH",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.READ_MEDIA_AUDIO",
                "android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO",
                "android.permission.READ_EXTERNAL_STORAGE",
                "android.permission.WRITE_EXTERNAL_STORAGE"
        };
        for (String p : possiblePermissions) {
            if (p == null || p.isEmpty()) continue;
            if (Build.VERSION.SDK_INT < 33 && (p.equals("android.permission.READ_MEDIA_AUDIO")
                    || p.equals("android.permission.READ_MEDIA_IMAGES")
                    || p.equals("android.permission.READ_MEDIA_VIDEO")
                    || p.equals("android.permission.POST_NOTIFICATIONS"))) {
                continue;
            }
            if (Build.VERSION.SDK_INT >= 33 && (p.equals("android.permission.READ_EXTERNAL_STORAGE")
                    || p.equals("android.permission.WRITE_EXTERNAL_STORAGE"))) {
                continue;
            }
            if (Build.VERSION.SDK_INT >= 29 && p.equals("android.permission.WRITE_EXTERNAL_STORAGE")) {
                continue;
            }
            if (Build.VERSION.SDK_INT < 31 && p.equals("android.permission.BLUETOOTH_CONNECT")) {
                continue;
            }
            if (ContextCompat.checkSelfPermission(this, p) != 0 && !needed.contains(p)) {
                needed.add(p);
            }
        }
        return needed;
    }

    private void saveBasicSettings() {
        SettingsFragment settingsFragment = this.adapter.getSettingsFragment();
        if (settingsFragment != null) {
            settingsFragment.saveSettings(this.prefs);
        }
    }

    private void finishWelcome() {
        this.prefs.edit().putBoolean(Preferences.PREF_WELCOME_SHOWN, true).apply();
        finish();
    }

    @Override
    public void onBackPressed() {
        int current = this.viewPager != null ? this.viewPager.getCurrentItem() : 0;
        if (current > 0) {
            this.viewPager.setCurrentItem(current - 1, true);
        } else {
            this.prefs.edit().putBoolean(Preferences.PREF_WELCOME_SHOWN, true).apply();
            super.onBackPressed();
        }
    }

    public static class GreetingFragment extends Fragment {
        @Override
        public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            return inflater.inflate(R.layout.fragment_welcome_greeting, container, false);
        }
    }

    public static class SettingsFragment extends Fragment {
        private EditText nicknameEdit;

        @Override
        public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            View view = inflater.inflate(R.layout.fragment_welcome_settings, container, false);
            this.nicknameEdit = view.findViewById(R.id.welcome_nickname);
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(getActivity());
            this.nicknameEdit.setText(prefs.getString(Preferences.PREF_GENERAL_NICKNAME, ""));
            return view;
        }

        public void saveSettings(SharedPreferences prefs) {
            if (this.nicknameEdit == null) {
                return;
            }
            String nickname = this.nicknameEdit.getText().toString().trim();
            prefs.edit().putString(Preferences.PREF_GENERAL_NICKNAME, nickname).apply();
        }
    }

    public class WelcomePagerAdapter extends FragmentPagerAdapter {
        private SettingsFragment settingsFragment;

        public WelcomePagerAdapter(FragmentManager fm) {
            super(fm, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT);
        }

        @Override
        public Fragment getItem(int position) {
            if (position == PAGE_NICKNAME) {
                this.settingsFragment = new SettingsFragment();
                return this.settingsFragment;
            }
            return new GreetingFragment();
        }

        @Override
        public int getCount() {
            return PAGE_COUNT;
        }

        public SettingsFragment getSettingsFragment() {
            return this.settingsFragment;
        }
    }
}
