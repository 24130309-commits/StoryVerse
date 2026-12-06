
package com.example.storyverse.ui.auth;

import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;

import com.example.storyverse.R;
import com.example.storyverse.data.remote.firebase.FirebaseAuthManager;
import com.example.storyverse.utils.UserSessionManager;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;

public class LoginFragment extends Fragment {

    private EditText etEmail;
    private EditText etPassword;
    private Button btnLogin;
    private TextView tvRegister;
    private TextView tvForgotPassword;

    private FirebaseAuthManager authManager;

    public LoginFragment() {
    }

    @Override
    public View onCreateView(
            LayoutInflater inflater,
            ViewGroup container,
            Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_login, container, false);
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
            e.printStackTrace();
        }

        etEmail = view.findViewById(R.id.etEmail);
        etPassword = view.findViewById(R.id.etPassword);
        btnLogin = view.findViewById(R.id.btnLogin);
        tvRegister = view.findViewById(R.id.tvRegister);
        tvForgotPassword = view.findViewById(R.id.tvForgotPassword);

        btnLogin.setOnClickListener(v -> handleLogin());
        etPassword.setOnEditorActionListener((field, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_UP);
            if (submit) {
                handleLogin();
                return true;
            }
            return false;
        });

        tvRegister.setOnClickListener(v ->
                Navigation.findNavController(v)
                        .navigate(R.id.action_loginFragment_to_registerFragment)
        );
        tvForgotPassword.setOnClickListener(v -> sendPasswordReset());
        view.findViewById(R.id.btnContinueAsGuest).setOnClickListener(v -> {
            UserSessionManager.beginGuestSession(requireContext());
            NavOptions options = new NavOptions.Builder()
                    .setPopUpTo(R.id.loginFragment, true)
                    .build();
            Navigation.findNavController(v).navigate(
                    R.id.action_loginFragment_to_homeFragment2,
                    null,
                    options
            );
        });
    }

    private void sendPasswordReset() {
        String email = etEmail.getText().toString().trim();
        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Nhập email để nhận liên kết đặt lại mật khẩu");
            etEmail.requestFocus();
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Email không đúng định dạng");
            etEmail.requestFocus();
            return;
        }

        tvForgotPassword.setEnabled(false);
        authManager.getAuth().sendPasswordResetEmail(email)
                .addOnCompleteListener(task -> {
                    if (!isAdded()) return;
                    tvForgotPassword.setEnabled(true);
                    Toast.makeText(requireContext(), task.isSuccessful()
                                    ? "Nếu tài khoản tồn tại, liên kết đặt lại đã được gửi đến email của bạn."
                                    : "Không thể gửi liên kết. Kiểm tra kết nối và thử lại.",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void handleLogin() {

        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Vui lòng nhập email");
            etEmail.requestFocus();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Email không đúng định dạng");
            etEmail.requestFocus();
            return;
        }

        if (TextUtils.isEmpty(password)) {
            etPassword.setError("Vui lòng nhập mật khẩu");
            etPassword.requestFocus();
            return;
        }

        if (password.length() < 6) {
            etPassword.setError("Mật khẩu phải có ít nhất 6 ký tự");
            etPassword.requestFocus();
            return;
        }

        if (authManager == null) {
            Toast.makeText(
                    requireContext(),
                    "Lỗi kết nối Firebase!",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        btnLogin.setEnabled(false);
        btnLogin.setText("Đang xác thực…");

        authManager.login(email, password, task -> {

            if (!isAdded()) {
                return;
            }

            btnLogin.setEnabled(true);
            btnLogin.setText("Đăng nhập");

            if (task.isSuccessful()) {

                Toast.makeText(
                        requireContext(),
                        "Đăng nhập thành công!",
                        Toast.LENGTH_SHORT
                ).show();

                NavOptions navOptions = new NavOptions.Builder()
                        .setPopUpTo(R.id.loginFragment, true)
                        .build();

                if (getView() != null) {
                    Navigation.findNavController(getView())
                            .navigate(
                                    R.id.action_loginFragment_to_homeFragment2,
                                    null,
                                    navOptions
                            );
                }

            } else {

                Exception e = task.getException();

                if (e instanceof FirebaseAuthInvalidUserException) {

                    etEmail.setError("Email này chưa được đăng ký!");
                    etEmail.requestFocus();

                    Toast.makeText(
                            requireContext(),
                            "Tài khoản không tồn tại!",
                            Toast.LENGTH_LONG
                    ).show();

                } else if (e instanceof FirebaseAuthInvalidCredentialsException) {

                    etPassword.setError("Sai email hoặc mật khẩu!");
                    etPassword.requestFocus();

                    Toast.makeText(
                            requireContext(),
                            "Sai email hoặc mật khẩu!",
                            Toast.LENGTH_LONG
                    ).show();

                } else {

                    String msg = e != null
                            ? e.getMessage()
                            : "Đăng nhập thất bại!";

                    Toast.makeText(
                            requireContext(),
                            "Đăng nhập thất bại: " + msg,
                            Toast.LENGTH_LONG
                    ).show();
                }
            }
        });
    }
}
