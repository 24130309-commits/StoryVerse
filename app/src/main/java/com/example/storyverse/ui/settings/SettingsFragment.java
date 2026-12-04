package com.example.storyverse.ui.settings;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.storyverse.R;
import com.example.storyverse.MainActivity;
import com.example.storyverse.data.remote.firebase.FirebaseAuthManager;
import com.example.storyverse.data.remote.firebase.FirebaseMessagingManager;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class SettingsFragment extends Fragment {

    private SwitchMaterial switchDarkMode;
    private SwitchMaterial switchNotification;
    private Button btnChangePassword;
    private Button btnAbout;
    private boolean restoringNotificationSwitch;
    private boolean requestingNotificationPermission;
    private SharedPreferences preferences;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    public SettingsFragment() {
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    requestingNotificationPermission = false;
                    if (!isAdded() || switchNotification == null) return;
                    if (granted) {
                        restoringNotificationSwitch = true;
                        switchNotification.setChecked(true);
                        restoringNotificationSwitch = false;
                        updateNotificationSubscription(true, true);
                    } else {
                        restoringNotificationSwitch = true;
                        switchNotification.setChecked(false);
                        restoringNotificationSwitch = false;
                        preferences.edit().putBoolean(MainActivity.KEY_NOTIFICATION, false).apply();
                        Toast.makeText(requireContext(), "Để nhận thông báo, hãy cho phép StoryVerse gửi thông báo.", Toast.LENGTH_LONG).show();
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        switchDarkMode = view.findViewById(R.id.switchDarkMode);
        switchNotification = view.findViewById(R.id.switchNotification);
        btnChangePassword = view.findViewById(R.id.btnChangePassword);
        btnAbout = view.findViewById(R.id.btnAbout);

        preferences = requireContext()
                .getSharedPreferences(MainActivity.SETTINGS_PREFS, android.content.Context.MODE_PRIVATE);
        switchDarkMode.setChecked(preferences.getBoolean(MainActivity.KEY_DARK_MODE, false));
        switchNotification.setChecked(preferences.getBoolean(MainActivity.KEY_NOTIFICATION, false));

        if (switchDarkMode != null) {
            switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                    Toast.makeText(getContext(), "Đã bật Chế độ tối", Toast.LENGTH_SHORT).show();
                } else {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                    Toast.makeText(getContext(), "Đã tắt Chế độ tối", Toast.LENGTH_SHORT).show();
                }
                preferences.edit().putBoolean(MainActivity.KEY_DARK_MODE, isChecked).apply();
            });
        }

        if (switchNotification != null) {
            switchNotification.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (restoringNotificationSwitch || requestingNotificationPermission) return;
                if (isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    requestingNotificationPermission = true;
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                    return;
                }
                updateNotificationSubscription(isChecked, true);
            });
        }

        if (switchNotification.isChecked() && !hasNotificationPermission()) {
            restoringNotificationSwitch = true;
            switchNotification.setChecked(false);
            restoringNotificationSwitch = false;
            preferences.edit().putBoolean(MainActivity.KEY_NOTIFICATION, false).apply();
        } else if (switchNotification.isChecked()) {
            updateNotificationSubscription(true, false);
        }

        if (btnChangePassword != null) {
            btnChangePassword.setOnClickListener(v -> sendPasswordReset());
        }

        if (btnAbout != null) {
            btnAbout.setOnClickListener(v ->
                    Toast.makeText(getContext(), "StoryVerse v1.0 - App đọc truyện", Toast.LENGTH_LONG).show()
            );
        }
    }

    private void updateNotificationSubscription(boolean enabled, boolean showFeedback) {
        switchNotification.setEnabled(false);
        FirebaseMessagingManager manager = new FirebaseMessagingManager();
        FirebaseMessagingManager.MessagingCallback callback = new FirebaseMessagingManager.MessagingCallback() {
            @Override
            public void onSuccess() {
                if (!isAdded()) return;
                preferences.edit().putBoolean(MainActivity.KEY_NOTIFICATION, enabled).apply();
                switchNotification.setEnabled(true);
                if (showFeedback) {
                    Toast.makeText(requireContext(), enabled
                            ? "Đã bật thông báo truyện mới."
                            : "Đã tắt thông báo truyện mới.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Exception exception) {
                if (!isAdded()) return;
                boolean restoredValue = showFeedback && !enabled;
                restoringNotificationSwitch = true;
                switchNotification.setChecked(restoredValue);
                restoringNotificationSwitch = false;
                switchNotification.setEnabled(true);
                preferences.edit().putBoolean(MainActivity.KEY_NOTIFICATION, restoredValue).apply();
                if (showFeedback || enabled) {
                    Toast.makeText(requireContext(), "Không thể cập nhật thông báo. Kiểm tra kết nối và thử lại.", Toast.LENGTH_LONG).show();
                }
            }
        };
        if (enabled) {
            manager.subscribeToTopic("story_updates", callback);
        } else {
            manager.unsubscribeFromTopic("story_updates", callback);
        }
    }

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void sendPasswordReset() {
        FirebaseUser user = new FirebaseAuthManager().getCurrentUser();
        if (user == null || user.getEmail() == null || user.getEmail().trim().isEmpty()) {
            Toast.makeText(requireContext(), "Đăng nhập để đặt lại mật khẩu.", Toast.LENGTH_LONG).show();
            return;
        }
        btnChangePassword.setEnabled(false);
        new FirebaseAuthManager().getAuth().sendPasswordResetEmail(user.getEmail().trim())
                .addOnCompleteListener(task -> {
                    if (!isAdded()) return;
                    btnChangePassword.setEnabled(true);
                    Toast.makeText(requireContext(), task.isSuccessful()
                            ? "Đã gửi liên kết đặt lại mật khẩu đến email của bạn."
                            : "Không thể gửi email đặt lại mật khẩu. Vui lòng thử lại.", Toast.LENGTH_LONG).show();
                });
    }
}
