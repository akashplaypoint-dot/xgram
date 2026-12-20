package org.telegram.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.VideoPlayer;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;

/**
 * Xgram Reels: a Facebook-style vertical video feed.
 *
 * Videos are loaded from public Telegram channels (recent channel history,
 * filtered to video messages) and played full-screen, one per page, with
 * vertical swipe paging, autoplay and looping.
 */
public class ReelsActivity extends BaseFragment {

    // =====================================================================
    // XGRAM REELS SOURCE CHANNELS
    // Akash: edit this list to change where Reels videos come from.
    // Put public channel usernames here (without the @ sign).
    // Channels that cannot be resolved or have no videos are skipped.
    // =====================================================================
    private static final String[] CHANNEL_USERNAMES = new String[]{
            "telegram",
            "durov",
            "tginfoen",
            "bbcsport",
            "cnn"
    };

    private static final int HISTORY_LIMIT = 50;

    private static class ReelItem {
        MessageObject messageObject;
        long dialogId;
        String username;
        String channelTitle;
    }

    private final ArrayList<ReelItem> items = new ArrayList<>();
    private final HashMap<String, Integer> nextOffsetByChannel = new HashMap<>();
    private final HashSet<String> exhaustedChannels = new HashSet<>();
    private final HashSet<VideoPlayer> createdPlayers = new HashSet<>();

    private RecyclerView listView;
    private LinearLayoutManager layoutManager;
    private ReelsAdapter adapter;
    private FrameLayout loadingView;
    private FrameLayout emptyView;

    private boolean hasMainTabs;
    private boolean resumed;

    public ReelsActivity() {
        super();
    }

    public ReelsActivity(Bundle args) {
        super(args);
    }

    private int pendingRequests;
    private boolean loading;
    private boolean loadingMore;
    private boolean muted;
    private int currentPosition = -1;

    @Override
    public View createView(Context context) {
        hasMainTabs = arguments != null && arguments.getBoolean("hasMainTabs", false);
        if (!hasMainTabs) {
            // Standalone screen (opened as its own fragment): show a back button.
            // As a bottom-bar tab there is nowhere to go back to, so no back button.
            actionBar.setBackButtonImage(R.drawable.ic_ab_back);
            actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    }
                }
            });
        }
        actionBar.setTitle(LocaleController.getString(R.string.Reels));

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Color.BLACK);
        fragmentView = frameLayout;

        listView = new RecyclerView(context);
        listView.setLayoutManager(layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter = new ReelsAdapter());
        listView.setItemAnimator(null);
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        PagerSnapHelper snapHelper = new PagerSnapHelper();
        snapHelper.attachToRecyclerView(listView);
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    View snapView = snapHelper.findSnapView(layoutManager);
                    if (snapView != null) {
                        int position = layoutManager.getPosition(snapView);
                        if (position != RecyclerView.NO_POSITION && position != currentPosition) {
                            setCurrentPosition(position);
                        }
                    }
                }
            }

            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                int lastVisible = layoutManager.findLastVisibleItemPosition();
                if (lastVisible >= items.size() - 3) {
                    loadMore();
                }
            }
        });

        loadingView = new FrameLayout(context);
        loadingView.setBackgroundColor(Color.BLACK);
        ProgressBar progressBar = new ProgressBar(context);
        loadingView.addView(progressBar, LayoutHelper.createFrame(48, 48, Gravity.CENTER, 0, 0, 0, 40));
        TextView loadingText = new TextView(context);
        loadingText.setText(LocaleController.getString(R.string.ReelsLoading));
        loadingText.setTextColor(Color.WHITE);
        loadingText.setTextSize(15);
        loadingView.addView(loadingText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 40, 0, 0));
        frameLayout.addView(loadingView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyView = new FrameLayout(context);
        emptyView.setBackgroundColor(Color.BLACK);
        emptyView.setVisibility(View.GONE);
        TextView emptyText = new TextView(context);
        emptyText.setText(LocaleController.getString(R.string.ReelsEmpty));
        emptyText.setTextColor(Color.WHITE);
        emptyText.setTextSize(15);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(AndroidUtilities.dp(32), 0, AndroidUtilities.dp(32), 0);
        emptyView.addView(emptyText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 0, 0, 60));
        TextView retryButton = new TextView(context);
        retryButton.setText(LocaleController.getString(R.string.Retry));
        retryButton.setTextColor(Color.WHITE);
        retryButton.setTextSize(15);
        retryButton.setGravity(Gravity.CENTER);
        retryButton.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(10), AndroidUtilities.dp(24), AndroidUtilities.dp(10));
        GradientDrawable retryBackground = new GradientDrawable();
        retryBackground.setColor(0xFF5B4BD6);
        retryBackground.setCornerRadius(AndroidUtilities.dp(20));
        retryButton.setBackground(retryBackground);
        retryButton.setOnClickListener(v -> loadReels(true));
        emptyView.addView(retryButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 40, 0, 0));
        frameLayout.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        loadReels(true);
        return fragmentView;
    }

    private void loadReels(boolean reset) {
        if (loading) {
            return;
        }
        loading = true;
        if (reset) {
            items.clear();
            nextOffsetByChannel.clear();
            exhaustedChannels.clear();
            currentPosition = -1;
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        }
        if (loadingView != null) {
            loadingView.setVisibility(View.VISIBLE);
        }
        if (emptyView != null) {
            emptyView.setVisibility(View.GONE);
        }
        pendingRequests = CHANNEL_USERNAMES.length;
        if (pendingRequests == 0) {
            onLoadFinished();
            return;
        }
        for (String username : CHANNEL_USERNAMES) {
            loadChannel(username, 0, true);
        }
    }

    private void loadMore() {
        if (loading || loadingMore || items.isEmpty()) {
            return;
        }
        ArrayList<String> channels = new ArrayList<>();
        for (String username : CHANNEL_USERNAMES) {
            if (!exhaustedChannels.contains(username) && nextOffsetByChannel.containsKey(username)) {
                channels.add(username);
            }
        }
        if (channels.isEmpty()) {
            return;
        }
        loadingMore = true;
        pendingRequests = channels.size();
        for (String username : channels) {
            loadChannel(username, nextOffsetByChannel.get(username), false);
        }
    }

    private void loadChannel(final String username, final int offsetId, final boolean initial) {
        MessagesController.getInstance(currentAccount).getUserNameResolver().resolve(username, peerId -> {
            if (peerId == null || peerId == Long.MAX_VALUE || peerId >= 0) {
                // Only public channels/groups (negative dialog id) are used as sources.
                exhaustedChannels.add(username);
                onChannelLoaded(initial);
                return;
            }
            final long dialogId = peerId;
            TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
            req.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
            req.offset_id = offsetId;
            req.limit = HISTORY_LIMIT;
            ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                if (response instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
                    MessagesController.getInstance(currentAccount).putUsers(res.users, false);
                    MessagesController.getInstance(currentAccount).putChats(res.chats, false);

                    TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
                    String title = chat != null && !TextUtils.isEmpty(chat.title) ? chat.title : username;

                    int oldestId = offsetId;
                    int added = 0;
                    for (TLRPC.Message message : res.messages) {
                        oldestId = message.id;
                        MessageObject messageObject = new MessageObject(currentAccount, message, false, true);
                        if (messageObject.isVideo() && messageObject.getDocument() != null) {
                            ReelItem item = new ReelItem();
                            item.messageObject = messageObject;
                            item.dialogId = dialogId;
                            item.username = username;
                            item.channelTitle = title;
                            if (!containsMessage(dialogId, message.id)) {
                                items.add(item);
                                added++;
                            }
                        }
                    }
                    if (res.messages.size() < HISTORY_LIMIT) {
                        exhaustedChannels.add(username);
                    } else {
                        nextOffsetByChannel.put(username, oldestId);
                    }
                    if (!initial && added > 0 && adapter != null) {
                        adapter.notifyDataSetChanged();
                    }
                } else {
                    exhaustedChannels.add(username);
                }
                onChannelLoaded(initial);
            }));
        });
    }

    private boolean containsMessage(long dialogId, int messageId) {
        for (ReelItem item : items) {
            if (item.dialogId == dialogId && item.messageObject.getId() == messageId) {
                return true;
            }
        }
        return false;
    }

    private void onChannelLoaded(boolean initial) {
        pendingRequests--;
        if (pendingRequests > 0) {
            return;
        }
        if (initial) {
            // Newest videos first, mixed across channels.
            Collections.sort(items, (a, b) -> Integer.compare(
                    b.messageObject.messageOwner.date, a.messageObject.messageOwner.date));
            loading = false;
            onLoadFinished();
        } else {
            loadingMore = false;
        }
    }

    private void onLoadFinished() {
        if (loadingView != null) {
            loadingView.setVisibility(View.GONE);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (items.isEmpty()) {
            if (emptyView != null) {
                emptyView.setVisibility(View.VISIBLE);
            }
        } else {
            if (emptyView != null) {
                emptyView.setVisibility(View.GONE);
            }
            listView.post(() -> setCurrentPosition(0));
        }
    }

    private void setCurrentPosition(int position) {
        if (position < 0 || position >= items.size()) {
            return;
        }
        int previous = currentPosition;
        currentPosition = position;
        if (previous >= 0 && previous != position) {
            ReelHolder previousHolder = findHolder(previous);
            if (previousHolder != null) {
                previousHolder.pause();
            }
        }
        ReelHolder holder = findHolder(position);
        if (holder != null && resumed) {
            holder.play();
        }
    }

    private ReelHolder findHolder(int position) {
        if (listView == null) {
            return null;
        }
        RecyclerView.ViewHolder holder = listView.findViewHolderForAdapterPosition(position);
        return holder instanceof ReelHolder ? (ReelHolder) holder : null;
    }

    @Override
    public void onPause() {
        super.onPause();
        resumed = false;
        ReelHolder holder = findHolder(currentPosition);
        if (holder != null) {
            holder.pause();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        resumed = true;
        ReelHolder holder = findHolder(currentPosition);
        if (holder != null) {
            holder.play();
        }
    }

    @Override
    public void onFragmentDestroy() {
        for (VideoPlayer player : createdPlayers) {
            player.releasePlayer(false);
        }
        createdPlayers.clear();
        super.onFragmentDestroy();
    }

    private class ReelsAdapter extends RecyclerView.Adapter<ReelHolder> {

        @NonNull
        @Override
        public ReelHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ReelHolder(parent.getContext());
        }

        @Override
        public void onBindViewHolder(@NonNull ReelHolder holder, int position) {
            holder.bind(items.get(position), position);
        }

        @Override
        public void onViewRecycled(@NonNull ReelHolder holder) {
            holder.recycle();
            super.onViewRecycled(holder);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private class ReelHolder extends RecyclerView.ViewHolder {
        private final BackupImageView thumbView;
        private final TextureView textureView;
        private final ImageView playIcon;
        private final BackupImageView avatarView;
        private final TextView channelView;
        private final TextView captionView;
        private final ImageView muteButton;

        private ReelItem item;
        private int boundPosition = -1;
        private VideoPlayer player;
        private boolean prepared;

        ReelHolder(Context context) {
            super(new FrameLayout(context));
            FrameLayout root = (FrameLayout) itemView;
            root.setBackgroundColor(Color.BLACK);
            root.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            thumbView = new BackupImageView(context);
            root.addView(thumbView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

            textureView = new TextureView(context);
            root.addView(textureView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            textureView.setOnClickListener(v -> togglePlayPause());

            View gradient = new View(context);
            GradientDrawable gradientDrawable = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Color.TRANSPARENT, 0xCC000000});
            gradient.setBackground(gradientDrawable);
            root.addView(gradient, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 220, Gravity.BOTTOM));

            playIcon = new ImageView(context);
            playIcon.setImageResource(R.drawable.ic_play);
            playIcon.setColorFilter(Color.WHITE);
            playIcon.setVisibility(View.GONE);
            root.addView(playIcon, LayoutHelper.createFrame(72, 72, Gravity.CENTER));

            LinearLayout bottomLayout = new LinearLayout(context);
            bottomLayout.setOrientation(LinearLayout.VERTICAL);
            LinearLayout channelRow = new LinearLayout(context);
            channelRow.setOrientation(LinearLayout.HORIZONTAL);
            channelRow.setGravity(Gravity.CENTER_VERTICAL);
            avatarView = new BackupImageView(context);
            avatarView.setRoundRadius(AndroidUtilities.dp(18));
            channelRow.addView(avatarView, LayoutHelper.createLinear(36, 36, 0, 0, 0, 0));
            channelView = new TextView(context);
            channelView.setTextColor(Color.WHITE);
            channelView.setTextSize(16);
            channelView.setTypeface(AndroidUtilities.bold());
            channelView.setSingleLine(true);
            channelView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams channelParams = LayoutHelper.createLinear(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0);
            channelParams.leftMargin = AndroidUtilities.dp(10);
            channelRow.addView(channelView, channelParams);
            bottomLayout.addView(channelRow, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0));

            captionView = new TextView(context);
            captionView.setTextColor(Color.WHITE);
            captionView.setTextSize(14);
            captionView.setMaxLines(3);
            captionView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams captionParams = LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0);
            captionParams.topMargin = AndroidUtilities.dp(8);
            bottomLayout.addView(captionView, captionParams);
            root.addView(bottomLayout, LayoutHelper.createFrame(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 16, 0, 84,
                    hasMainTabs ? 24 + DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 24));

            LinearLayout actionsLayout = new LinearLayout(context);
            actionsLayout.setOrientation(LinearLayout.VERTICAL);
            actionsLayout.setGravity(Gravity.CENTER_HORIZONTAL);

            muteButton = createActionButton(context, muted ? R.drawable.media_mute : R.drawable.media_unmute);
            muteButton.setOnClickListener(v -> {
                muted = !muted;
                if (player != null) {
                    player.setMute(muted);
                }
                muteButton.setImageResource(muted ? R.drawable.media_mute : R.drawable.media_unmute);
            });
            actionsLayout.addView(muteButton, LayoutHelper.createLinear(48, 48, 0, 0, 0, 0));

            ImageView shareButton = createActionButton(context, R.drawable.filled_share);
            shareButton.setOnClickListener(v -> shareCurrent());
            LinearLayout.LayoutParams shareParams = LayoutHelper.createLinear(48, 48, 0, 0, 0, 0);
            shareParams.topMargin = AndroidUtilities.dp(18);
            actionsLayout.addView(shareButton, shareParams);

            TextView openButton = new TextView(context);
            openButton.setText(LocaleController.getString(R.string.ReelsOpenPost));
            openButton.setTextColor(Color.WHITE);
            openButton.setTextSize(13);
            openButton.setGravity(Gravity.CENTER);
            GradientDrawable openBackground = new GradientDrawable();
            openBackground.setColor(0xFF5B4BD6);
            openBackground.setCornerRadius(AndroidUtilities.dp(16));
            openButton.setBackground(openBackground);
            openButton.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(7), AndroidUtilities.dp(10), AndroidUtilities.dp(7));
            openButton.setOnClickListener(v -> openCurrentPost());
            LinearLayout.LayoutParams openParams = LayoutHelper.createLinear(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0);
            openParams.topMargin = AndroidUtilities.dp(18);
            actionsLayout.addView(openButton, openParams);

            root.addView(actionsLayout, LayoutHelper.createFrame(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.RIGHT, 0, 0, 12,
                    hasMainTabs ? 24 + DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 24));
        }

        private ImageView createActionButton(Context context, int drawableRes) {
            ImageView button = new ImageView(context);
            button.setImageResource(drawableRes);
            button.setColorFilter(Color.WHITE);
            button.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10),
                    AndroidUtilities.dp(10), AndroidUtilities.dp(10));
            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            background.setColor(0x66000000);
            button.setBackground(background);
            return button;
        }

        void bind(ReelItem reelItem, int position) {
            item = reelItem;
            boundPosition = position;
            prepared = false;
            playIcon.setVisibility(View.GONE);
            muteButton.setImageResource(muted ? R.drawable.media_mute : R.drawable.media_unmute);

            channelView.setText(item.channelTitle);
            String caption = item.messageObject.messageOwner.message;
            captionView.setText(caption);
            captionView.setVisibility(TextUtils.isEmpty(caption) ? View.GONE : View.VISIBLE);

            TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-item.dialogId);
            if (chat != null) {
                avatarView.setForUserOrChat(chat, new AvatarDrawable(chat));
            }

            TLRPC.Document document = item.messageObject.getDocument();
            if (document != null) {
                TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 720);
                if (thumb != null) {
                    thumbView.setImage(ImageLocation.getForDocument(thumb, document),
                            "720_1280", null, item.messageObject);
                } else {
                    thumbView.clearImage();
                }
            } else {
                thumbView.clearImage();
            }
            textureView.post(this::applyCenterCrop);

            if (position == currentPosition && resumed) {
                play();
            }
        }

        private void applyCenterCrop() {
            if (item == null || textureView.getWidth() == 0 || textureView.getHeight() == 0) {
                return;
            }
            int videoWidth = 0;
            int videoHeight = 0;
            TLRPC.Document document = item.messageObject.getDocument();
            if (document != null) {
                for (TLRPC.DocumentAttribute attribute : document.attributes) {
                    if (attribute instanceof TLRPC.TL_documentAttributeVideo) {
                        videoWidth = attribute.w;
                        videoHeight = attribute.h;
                        break;
                    }
                }
            }
            if (videoWidth <= 0 || videoHeight <= 0) {
                return;
            }
            float viewRatio = (float) textureView.getWidth() / textureView.getHeight();
            float videoRatio = (float) videoWidth / videoHeight;
            Matrix matrix = new Matrix();
            float scaleX = 1f;
            float scaleY = 1f;
            if (videoRatio > viewRatio) {
                scaleX = videoRatio / viewRatio;
            } else {
                scaleY = viewRatio / videoRatio;
            }
            matrix.setScale(scaleX, scaleY, textureView.getWidth() / 2f, textureView.getHeight() / 2f);
            textureView.setTransform(matrix);
        }

        void play() {
            if (item == null) {
                return;
            }
            if (player == null) {
                player = new VideoPlayer();
                createdPlayers.add(player);
            }
            if (!prepared) {
                prepare();
            }
            player.setMute(muted);
            player.play();
            playIcon.setVisibility(View.GONE);
        }

        private void prepare() {
            MessageObject messageObject = item.messageObject;
            TLRPC.Document document = messageObject.getDocument();
            if (document == null) {
                return;
            }
            player.setTextureView(textureView);
            player.setLooping(true);

            File file = FileLoader.getInstance(currentAccount).getPathToAttach(document, false);
            if (file == null || !file.exists()) {
                file = FileLoader.getInstance(currentAccount).getPathToAttach(document, true);
            }
            if (file != null && file.exists()) {
                player.preparePlayer(Uri.fromFile(file), "other");
                prepared = true;
                return;
            }
            ArrayList<TLRPC.Document> altDocuments = new ArrayList<>();
            if (messageObject.messageOwner.media != null
                    && messageObject.messageOwner.media.alt_documents != null) {
                altDocuments.addAll(messageObject.messageOwner.media.alt_documents);
            }
            int reference = FileLoader.getInstance(currentAccount).getFileReference(messageObject);
            ArrayList<VideoPlayer.Quality> qualities = VideoPlayer.getQualities(
                    currentAccount, document, altDocuments, reference, false);
            if (qualities != null && !qualities.isEmpty()) {
                player.preparePlayer(qualities, VideoPlayer.getSavedQuality(qualities, messageObject));
                prepared = true;
            } else {
                // Fallback: download the file; the thumbnail stays visible meanwhile.
                FileLoader.getInstance(currentAccount).loadFile(
                        document, messageObject, FileLoader.PRIORITY_NORMAL, 0);
            }
        }

        void pause() {
            if (player != null) {
                player.pause();
            }
        }

        private void togglePlayPause() {
            if (player != null && player.isPlaying()) {
                player.pause();
                playIcon.setVisibility(View.VISIBLE);
            } else {
                play();
            }
        }

        private void shareCurrent() {
            if (item == null) {
                return;
            }
            String link = "https://t.me/" + item.username + "/" + item.messageObject.getId();
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TEXT, link);
            Context context = getParentActivity();
            if (context != null) {
                context.startActivity(Intent.createChooser(intent, LocaleController.getString(R.string.Reels)));
            }
        }

        private void openCurrentPost() {
            if (item == null) {
                return;
            }
            pause();
            Bundle args = new Bundle();
            args.putLong("dialog_id", item.dialogId);
            args.putInt("message_id", item.messageObject.getId());
            presentFragment(new ChatActivity(args));
        }

        void recycle() {
            if (player != null) {
                player.releasePlayer(false);
                createdPlayers.remove(player);
                player = null;
            }
            prepared = false;
            item = null;
            boundPosition = -1;
        }
    }
}
