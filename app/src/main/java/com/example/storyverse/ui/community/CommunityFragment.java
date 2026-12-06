package com.example.storyverse.ui.community;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.EditText;
import android.text.InputType;
import androidx.appcompat.app.AlertDialog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.storyverse.R;
import com.example.storyverse.adapter.CommentAdapter;
import com.example.storyverse.data.local.entity.CommentEntity;
import com.example.storyverse.data.local.entity.NotificationEntity;
import com.example.storyverse.data.repository.CommentRepository;
import com.example.storyverse.data.remote.firebase.CommentFirestoreDataSource;
import com.example.storyverse.data.remote.firebase.FirestoreManager;
import com.example.storyverse.data.remote.firebase.NotificationFirestoreDataSource;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;
import java.util.UUID;

public class CommunityFragment extends Fragment {

    private CommentRepository commentRepository;
    private CommentAdapter commentAdapter;
    private RecyclerView rvComments;
    private TextView tvEmptyComments;
    private TextView tvCommunityError;
    private ProgressBar progressComments;
    private TextInputEditText etComment;
    private MaterialButton btnSendComment;
    private ListenerRegistration commentsListener;
    private CommentFirestoreDataSource firestoreDataSource;
    private NotificationFirestoreDataSource notificationDataSource;
    private String storyId;
    private String targetCommentId;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_community, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        rvComments = view.findViewById(R.id.rvComments);
        tvEmptyComments = view.findViewById(R.id.tvEmptyComments);
        tvCommunityError = view.findViewById(R.id.tvCommunityError);
        progressComments = view.findViewById(R.id.progressComments);
        etComment = view.findViewById(R.id.etComment);
        btnSendComment = view.findViewById(R.id.btnSendComment);
        ImageButton btnBack = view.findViewById(R.id.btnCommunityBack);

        Bundle arguments = getArguments();
        storyId = arguments == null ? null : arguments.getString("storyId");
        targetCommentId = arguments == null ? null : arguments.getString("targetCommentId");

        commentRepository = new CommentRepository(requireContext());
        firestoreDataSource = new CommentFirestoreDataSource();
        notificationDataSource = new NotificationFirestoreDataSource();
        commentAdapter = new CommentAdapter();
        commentAdapter.setInteractionListener(new CommentAdapter.InteractionListener() {
            @Override public void onLike(CommentEntity comment, boolean liked) {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null) {
                    commentAdapter.cancelLike(comment.getCommentId());
                    Toast.makeText(requireContext(), "Đăng nhập để tương tác với bình luận.", Toast.LENGTH_SHORT).show();
                    return;
                }
                firestoreDataSource.toggleLike(comment.getCommentId(), !liked,
                        new FirestoreManager.FirestoreCallback<Long>() {
                            @Override public void onSuccess(Long count) {
                                if (!isAdded() || commentAdapter == null) return;
                                commentAdapter.setLikeState(comment.getCommentId(), liked, count == null ? 0 : count);
                            }
                            @Override public void onFailure(Exception error) {
                                if (!isAdded()) return;
                                if (commentAdapter != null) commentAdapter.cancelLike(comment.getCommentId());
                                Toast.makeText(requireContext(), "Không cập nhật được lượt thích.", Toast.LENGTH_SHORT).show();
                            }
                        });
            }
            @Override public void onReply(CommentEntity comment) { showReplyDialog(comment); }
        });

        rvComments.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvComments.setAdapter(commentAdapter);

        btnSendComment.setOnClickListener(v -> sendComment());
        btnBack.setOnClickListener(v -> NavHostFragment.findNavController(this).navigateUp());

        if (storyId == null || storyId.trim().isEmpty()) {
            etComment.setEnabled(false);
            btnSendComment.setEnabled(false);
            showError("Không xác định được truyện để tải bình luận.");
            return;
        }
        loadComments();
    }

    private void sendComment() {
        submitComment(null);
    }

    private void submitComment(@Nullable CommentEntity parentComment) {
        if (etComment == null) return;

        String parentCommentId = parentComment == null ? null : parentComment.getCommentId();

        String content = etComment.getText() == null
                ? "" : etComment.getText().toString().trim();
        if (TextUtils.isEmpty(content)) {
            etComment.setError("Vui lòng nhập nội dung bình luận");
            etComment.requestFocus();
            return;
        }
        if (content.length() > 2000) {
            etComment.setError("Bình luận tối đa 2.000 ký tự");
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(requireContext(),
                    "Vui lòng đăng nhập để bình luận",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        long now = System.currentTimeMillis();
        CommentEntity comment = new CommentEntity(
                UUID.randomUUID().toString(),
                currentUser.getUid(),
                storyId.trim(),
                parentCommentId,
                content,
                null,
                0,
                "active",
                now,
                now
        );
        String userName = currentUser.getDisplayName();
        if (TextUtils.isEmpty(userName) && currentUser.getEmail() != null) {
            int atIndex = currentUser.getEmail().indexOf('@');
            userName = atIndex > 0
                    ? currentUser.getEmail().substring(0, atIndex)
                    : "Người đọc";
        }
        comment.setUserName(TextUtils.isEmpty(userName) ? "Người đọc" : userName.trim());

        btnSendComment.setEnabled(false);

        firestoreDataSource.addComment(comment,
                new FirestoreManager.FirestoreCallback<String>() {
                    @Override
                    public void onSuccess(String result) {
                        if (parentComment != null
                                && parentComment.getUserId() != null
                                && !parentComment.getUserId().equals(currentUser.getUid())
                                && notificationDataSource != null) {
                            String preview = content.length() > 80
                                    ? content.substring(0, 80) + "..."
                                    : content;
                            NotificationEntity replyNotification = new NotificationEntity(
                                    UUID.randomUUID().toString(),
                                    parentComment.getUserId(),
                                    "COMMENT_REPLY",
                                    "Có người trả lời bình luận của bạn",
                                    comment.getUserName() + " đã trả lời: " + preview,
                                    storyId.trim() + "|" + parentComment.getCommentId(),
                                    false,
                                    now
                            );
                            notificationDataSource.createNotification(replyNotification);
                        }
                        if (!isAdded() || getView() == null || commentRepository == null) return;
                        commentRepository.insertCommentAsync(comment, () -> {
                            if (!isAdded()) return;
                            requireActivity().runOnUiThread(() -> {
                                if (getView() == null) return;
                                btnSendComment.setEnabled(true);
                                etComment.setText("");
                                tvCommunityError.setVisibility(View.GONE);
                                Toast.makeText(requireContext(),
                                        parentCommentId == null ? "Đã gửi bình luận" : "Đã gửi trả lời",
                                        Toast.LENGTH_SHORT).show();
                            });
                        });
                    }

                    @Override
                    public void onFailure(Exception error) {
                        if (!isAdded()) return;
                        requireActivity().runOnUiThread(() -> {
                            if (getView() == null) return;
                            btnSendComment.setEnabled(true);
                            String detail = error != null && error.getMessage() != null
                                    ? error.getMessage() : "Lỗi không xác định";
                            showError("Không gửi được bình luận: " + detail);
                        });
                    }
                });
    }

    private void showReplyDialog(CommentEntity parent) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(requireContext(), "Đăng nhập để trả lời bình luận.", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = new EditText(requireContext());
        input.setHint("Viết câu trả lời…");
        input.setMinLines(2);
        input.setMaxLines(4);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);
        new AlertDialog.Builder(requireContext())
                .setTitle("Trả lời " + (TextUtils.isEmpty(parent.getUserName()) ? "người đọc" : parent.getUserName()))
                .setView(input)
                .setNegativeButton("Hủy", null)
                .setNeutralButton("Xem trả lời", (dialog, which) -> loadReplies(parent))
                .setPositiveButton("Gửi", (dialog, which) -> {
                    String content = input.getText().toString().trim();
                    if (content.isEmpty()) {
                        Toast.makeText(requireContext(), "Câu trả lời đang trống.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (etComment == null) return;
                    etComment.setText(content);
                    submitComment(parent);
                }).show();
    }

    private void loadReplies(CommentEntity parent) {
        firestoreDataSource.getReplies(parent.getCommentId(), new CommentFirestoreDataSource.CommentsCallback() {
            @Override public void onLoaded(List<CommentEntity> replies) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (replies == null || replies.isEmpty()) {
                        Toast.makeText(requireContext(), "Chưa có câu trả lời.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    StringBuilder text = new StringBuilder();
                    for (CommentEntity reply : replies) {
                        if (text.length() > 0) text.append("\n\n");
                        text.append(reply.getUserName() == null ? "Người đọc" : reply.getUserName())
                                .append(": ").append(reply.getContent() == null ? "" : reply.getContent());
                    }
                    new AlertDialog.Builder(requireContext()).setTitle("Trả lời bình luận")
                            .setMessage(text.toString()).setPositiveButton("Đóng", null).show();
                });
            }
            @Override public void onError(Exception error) {
                if (isAdded()) requireActivity().runOnUiThread(() -> Toast.makeText(requireContext(),
                        "Không tải được câu trả lời.", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void loadComments() {
        if (commentRepository == null || storyId == null) return;

        progressComments.setVisibility(View.VISIBLE);
        tvCommunityError.setVisibility(View.GONE);

        commentRepository.getRootCommentsByStoryAsync(storyId, comments -> {
            if (isAdded() && getView() != null) {
                requireActivity().runOnUiThread(() -> {
                    if (getView() != null) {
                        progressComments.setVisibility(View.GONE);
                        updateCommentList(comments);
                    }
                });
            }
        });

        if (commentsListener == null) {
            commentsListener = firestoreDataSource.observeRootComments(
                    storyId,
                    new CommentFirestoreDataSource.CommentsCallback() {
                        @Override
                        public void onLoaded(List<CommentEntity> comments) {
                            if (!isAdded() || getView() == null || commentRepository == null) return;
                            commentRepository.insertComments(comments);
                            requireActivity().runOnUiThread(() -> {
                                if (getView() == null) return;
                                progressComments.setVisibility(View.GONE);
                                tvCommunityError.setVisibility(View.GONE);
                                updateCommentList(comments);
                            });
                        }

                        @Override
                        public void onError(Exception error) {
                            if (isAdded()) {
                                requireActivity().runOnUiThread(() -> {
                                    if (getView() == null) return;
                                    progressComments.setVisibility(View.GONE);
                                    showError("Không thể đồng bộ bình luận lúc này. Những bình luận đã lưu trên thiết bị vẫn được giữ.");
                                });
                            }
                        }
                    }
            );
        }
    }

    private void updateCommentList(List<CommentEntity> comments) {
        commentAdapter.setComments(comments);
        boolean empty = comments == null || comments.isEmpty();
        rvComments.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvEmptyComments.setVisibility(empty ? View.VISIBLE : View.GONE);

        if (!empty && targetCommentId != null && !targetCommentId.trim().isEmpty()) {
            String target = targetCommentId.trim();
            for (int i = 0; i < comments.size(); i++) {
                CommentEntity item = comments.get(i);
                if (item != null && target.equals(item.getCommentId())) {
                    final int scrollIndex = i;
                    targetCommentId = null;
                    rvComments.post(() -> {
                        if (rvComments != null) {
                            rvComments.scrollToPosition(scrollIndex);
                        }
                        if (isAdded()) {
                            loadReplies(item);
                        }
                    });
                    break;
                }
            }
        }
    }

    private void showError(String message) {
        if (tvCommunityError == null) return;
        tvCommunityError.setText(message);
        tvCommunityError.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        if (commentsListener != null) {
            commentsListener.remove();
            commentsListener = null;
        }
        if (commentRepository != null) {
            commentRepository.close();
            commentRepository = null;
        }
        super.onDestroyView();
    }
}
