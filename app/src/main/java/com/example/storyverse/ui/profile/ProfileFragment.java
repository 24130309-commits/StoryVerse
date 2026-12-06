
package com.example.storyverse.ui.profile;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;
import androidx.navigation.fragment.NavHostFragment;

import com.example.storyverse.R;
import com.example.storyverse.data.local.entity.FavoriteEntity;
import com.example.storyverse.data.local.entity.ReadingHistoryEntity;
import com.example.storyverse.data.repository.FavoriteRepository;
import com.example.storyverse.data.repository.ReadingRepository;
import com.example.storyverse.data.remote.firebase.FirebaseAuthManager;
import com.example.storyverse.utils.UserSessionManager;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ProfileFragment extends Fragment {

    private TextView tvAvatar;
    private TextView tvName;
    private TextView tvEmail;

    private TextView tvStoryCount;
    private TextView tvChapterCount;
    private TextView tvFavoriteCount;

    private TextView tvEditProfile;
    private TextView tvFavorites;
    private TextView tvHistory;
    private TextView tvNotifications;
    private TextView tvSettings;
    private TextView tvHelp;
    private TextView tvLogout;

    private FirebaseAuthManager authManager;
    private ExecutorService statsExecutor;

    public ProfileFragment() {
    }

    @Override
    public View onCreateView(
            LayoutInflater inflater,
            ViewGroup container,
            Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {
        super.onViewCreated(view, savedInstanceState);

        try {
            authManager = new FirebaseAuthManager(requireContext());
        } catch (Exception e) {
            authManager = new FirebaseAuthManager();
        }

        initViews(view);
        loadUserProfile();
        setupClickListeners(view);
        loadReadingStats();
    }

    private void initViews(View view) {
        tvAvatar = view.findViewById(R.id.tv_profile_avatar);
        tvName = view.findViewById(R.id.tv_profile_name);
        tvEmail = view.findViewById(R.id.tv_profile_email);

        tvStoryCount = view.findViewById(R.id.tv_profile_story_count);
        tvChapterCount = view.findViewById(R.id.tv_profile_chapter_count);
        tvFavoriteCount = view.findViewById(R.id.tv_profile_favorite_count);

        tvEditProfile = view.findViewById(R.id.tv_edit_profile);
        tvFavorites = view.findViewById(R.id.tv_profile_favorites);
        tvHistory = view.findViewById(R.id.tv_profile_history);
        tvNotifications = view.findViewById(R.id.tv_profile_notifications);
        tvSettings = view.findViewById(R.id.tv_profile_settings);
        tvHelp = view.findViewById(R.id.tv_profile_help);
        tvLogout = view.findViewById(R.id.tv_profile_logout);
    }

    private void loadUserProfile() {
        FirebaseUser user = authManager.getCurrentUser();

        if (user == null) {
            tvName.setText("Khách");
            tvEmail.setText("Chưa đăng nhập");
            tvAvatar.setText("?");
            tvEditProfile.setText("Đăng nhập để đồng bộ tiến độ");
            tvLogout.setText("Thoát chế độ khách");

            showUnavailableStats();
            return;
        }

        tvEditProfile.setText("Chỉnh sửa hồ sơ");
        tvLogout.setText("Đăng xuất");

        String displayName = user.getDisplayName();
        String email = user.getEmail();

        if (TextUtils.isEmpty(displayName)) {
            displayName = !TextUtils.isEmpty(email)
                    ? email.substring(0, email.indexOf("@"))
                    : "Người dùng";
        }

        tvName.setText(displayName);
        tvEmail.setText(email != null ? email : "");

        String initial = displayName.trim().isEmpty()
                ? "S"
                : displayName.trim().substring(0, 1).toUpperCase(Locale.getDefault());

        tvAvatar.setText(initial);

        showUnavailableStats();
    }

    private void showUnavailableStats() {
        tvStoryCount.setText("—");
        tvChapterCount.setText("—");
        tvFavoriteCount.setText("—");
    }

    private void loadReadingStats() {
        Context appContext = requireContext().getApplicationContext();
        String userId = UserSessionManager.getCurrentUserId(appContext);
        statsExecutor = Executors.newSingleThreadExecutor();
        statsExecutor.execute(() -> {
            try {
                List<ReadingHistoryEntity> history =
                        new ReadingRepository(appContext).getHistoryByUserId(userId);
                List<FavoriteEntity> favorites =
                        new FavoriteRepository(appContext).getFavoritesByUserId(userId);

                Set<String> storyIds = new HashSet<>();
                Set<String> chapterIds = new HashSet<>();
                if (history != null) {
                    for (ReadingHistoryEntity entry : history) {
                        if (entry == null) continue;
                        if (entry.getStoryId() != null && !entry.getStoryId().trim().isEmpty()) {
                            storyIds.add(entry.getStoryId());
                        }
                        if (entry.getChapterId() != null && !entry.getChapterId().trim().isEmpty()) {
                            chapterIds.add(entry.getChapterId());
                        }
                    }
                }
                int favoriteCount = favorites == null ? 0 : favorites.size();
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        if (getView() == null) return;
                        tvStoryCount.setText(String.valueOf(storyIds.size()));
                        tvChapterCount.setText(String.valueOf(chapterIds.size()));
                        tvFavoriteCount.setText(String.valueOf(favoriteCount));
                    });
                }
            } catch (Exception exception) {
                if (isAdded()) {
                    requireActivity().runOnUiThread(() -> {
                        if (getView() != null) showUnavailableStats();
                    });
                }
            }
        });
    }

    private void setupClickListeners(View view) {

        tvEditProfile.setOnClickListener(v -> {
            if (authManager.getCurrentUser() == null) {
                Navigation.findNavController(v).navigate(
                        R.id.action_profileFragment_to_loginFragment
                );
            } else {
                showEditProfileDialog();
            }
        });

        tvFavorites.setOnClickListener(v -> openLibrary(v, 0));

        tvHistory.setOnClickListener(v -> openLibrary(v, 2));

        tvNotifications.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(
                        R.id.action_profileFragment_to_notificationFragment
                )
        );

        tvSettings.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(
                        R.id.action_profileFragment_to_settingsFragment
                )
        );

        tvHelp.setOnClickListener(v -> showHelpDialog());

        tvLogout.setOnClickListener(v -> showLogoutConfirmation(view));
    }

    private void openLibrary(View source, int tab) {
        Bundle args = new Bundle();
        args.putInt("libraryTab", tab);
        NavHostFragment.findNavController(this).navigate(R.id.libraryFragment, args);
    }

    private void showHelpDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Trợ giúp StoryVerse")
                .setMessage("Bạn có thể tìm truyện trong Khám phá, lưu truyện vào Yêu thích và xem tiến độ trong Thư viện. Nếu gặp lỗi, hãy thử tải lại khi có kết nối mạng.")
                .setPositiveButton("Đã hiểu", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void showEditProfileDialog() {
        FirebaseUser user = authManager.getCurrentUser();

        if (user == null) {
            Toast.makeText(
                    requireContext(),
                    "Bạn chưa đăng nhập.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        android.widget.EditText editText = new android.widget.EditText(requireContext());
        editText.setSingleLine(true);
        editText.setHint("Nhập họ và tên");

        String currentName = user.getDisplayName();
        if (!TextUtils.isEmpty(currentName)) {
            editText.setText(currentName);
            editText.setSelection(currentName.length());
        }

        editText.setPadding(48, 24, 48, 24);

        new AlertDialog.Builder(requireContext())
                .setTitle("Chỉnh sửa hồ sơ")
                .setMessage("Cập nhật tên hiển thị của bạn")
                .setView(editText)
                .setNegativeButton("Hủy", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Lưu", (dialog, which) ->
                        updateProfileName(editText.getText().toString())
                )
                .show();
    }

    private void updateProfileName(String name) {
        name = name.trim();

        if (TextUtils.isEmpty(name)) {
            Toast.makeText(
                    requireContext(),
                    "Họ và tên không được để trống.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        FirebaseUser user = authManager.getCurrentUser();

        if (user == null) {
            Toast.makeText(
                    requireContext(),
                    "Phiên đăng nhập không còn hợp lệ.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        final String updatedName = name;

        UserProfileChangeRequest profileUpdates =
                new UserProfileChangeRequest.Builder()
                        .setDisplayName(updatedName)
                        .build();

        user.updateProfile(profileUpdates)
                .addOnCompleteListener(task -> {
                    if (!isAdded()) return;

                    if (task.isSuccessful()) {
                        tvName.setText(updatedName);
                        tvAvatar.setText(
                                updatedName.substring(0, 1).toUpperCase(Locale.getDefault())
                        );

                        Toast.makeText(
                                requireContext(),
                                "Cập nhật thông tin thành công!",
                                Toast.LENGTH_SHORT
                        ).show();
                    } else {
                        String error = task.getException() != null
                                ? task.getException().getMessage()
                                : "Không thể cập nhật thông tin.";

                        Toast.makeText(
                                requireContext(),
                                error,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void showLogoutConfirmation(View view) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Đăng xuất")
                .setMessage("Bạn có chắc chắn muốn đăng xuất khỏi StoryVerse?")
                .setNegativeButton("Hủy", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Đăng xuất", (dialog, which) ->
                        logout(view)
                )
                .show();
    }

    private void logout(View view) {
        authManager.signOut();
        UserSessionManager.endGuestSession(requireContext());

        NavOptions navOptions = new NavOptions.Builder()
                .setPopUpTo(R.id.nav_graph, false)
                .build();

        Navigation.findNavController(view).navigate(
                R.id.loginFragment,
                null,
                navOptions
        );
    }

    @Override
    public void onDestroyView() {
        if (statsExecutor != null) {
            statsExecutor.shutdownNow();
            statsExecutor = null;
        }
        super.onDestroyView();
    }
}
