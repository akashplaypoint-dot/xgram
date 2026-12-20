package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

/**
 * Xgram Music: a music tab like the reference UI Akash asked for.
 *
 * Tracks are loaded from public Telegram channels (recent channel history,
 * filtered to music/audio messages, voice messages excluded) and played with
 * Telegram's own MediaController, so background playback, the playback
 * notification and lock-screen controls work like in normal chats.
 */
public class MusicActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {

    // =====================================================================
    // XGRAM MUSIC SOURCE CHANNELS
    // Akash: edit this list to change where Music tracks come from.
    // Put public channel usernames here (without the @ sign).
    // Channels that cannot be resolved or have no music are skipped.
    // =====================================================================
    private static final String[] CHANNEL_USERNAMES = new String[]{
            "Songs",
            "Music_mp3_latest_Songs",
            "Hindi_Bollywood_Songs_MP3",
            "Classical_and_Instrumental_Music",
            "kpopsongs"
    };

    private static final int HISTORY_LIMIT = 50;

    private static class TrackItem {
        MessageObject messageObject;
        long dialogId;
        String username;
        String channelTitle;
    }

    private final ArrayList<TrackItem> items = new ArrayList<>();
    private final HashMap<String, Integer> nextOffsetByChannel = new HashMap<>();
    private final HashSet<String> exhaustedChannels = new HashSet<>();

    private RecyclerView listView;
    private LinearLayoutManager layoutManager;
    private MusicAdapter adapter;
    private FrameLayout loadingView;
    private FrameLayout emptyView;

    private LinearLayout nowPlayingView;
    private BackupImageView nowPlayingCover;
    private TextView nowPlayingTitle;
    private TextView nowPlayingSubtitle;
    private ImageView nowPlayingPlayPause;
    private SeekBar seekBar;
    private boolean userSeeking;

    private boolean hasMainTabs;
    private int pendingRequests;
    private boolean loading;
    private boolean loadingMore;
    private int currentIndex = -1;

    private NotificationCenter.ObserversGroup observersGroup;

    public MusicActivity() {
        super();
    }

    public MusicActivity(Bundle args) {
        super(args);
    }

    @Override
    public boolean onFragmentCreate() {
        observersGroup = NotificationCenter.getInstance(currentAccount)
                .createObserversGroup(this)
                .add(NotificationCenter.messagePlayingDidStart)
                .add(NotificationCenter.messagePlayingPlayStateChanged)
                .add(NotificationCenter.messagePlayingProgressDidChanged)
                .add(NotificationCenter.messagePlayingDidReset);
        return super.onFragmentCreate();
    }

    @Override
    public void onFragmentDestroy() {
        if (observersGroup != null) {
            observersGroup.removeAllObservers();
            observersGroup = null;
        }
        // Playback intentionally keeps going in the background through
        // MediaController, exactly like music started from a chat.
        super.onFragmentDestroy();
    }

    @Override
    public View createView(Context context) {
        hasMainTabs = arguments != null && arguments.getBoolean("hasMainTabs", false);
        if (!hasMainTabs) {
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
        actionBar.setTitle(LocaleController.getString(R.string.Music));

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        fragmentView = frameLayout;

        listView = new RecyclerView(context);
        listView.setLayoutManager(layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter = new MusicAdapter());
        listView.setItemAnimator(null);
        listView.setClipToPadding(false);
        listView.setPadding(0, 0, 0, AndroidUtilities.dp(96
                + (hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0)));
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                int lastVisible = layoutManager.findLastVisibleItemPosition();
                if (lastVisible >= items.size() - 5) {
                    loadMore();
                }
            }
        });

        loadingView = new FrameLayout(context);
        loadingView.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        ProgressBar progressBar = new ProgressBar(context);
        loadingView.addView(progressBar, LayoutHelper.createFrame(48, 48, Gravity.CENTER, 0, 0, 0, 40));
        TextView loadingText = new TextView(context);
        loadingText.setText(LocaleController.getString(R.string.MusicLoading));
        loadingText.setTextColor(getThemedColor(Theme.key_dialogTextGray));
        loadingText.setTextSize(15);
        loadingView.addView(loadingText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 40, 0, 0));
        frameLayout.addView(loadingView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyView = new FrameLayout(context);
        emptyView.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        emptyView.setVisibility(View.GONE);
        TextView emptyText = new TextView(context);
        emptyText.setText(LocaleController.getString(R.string.MusicEmpty));
        emptyText.setTextColor(getThemedColor(Theme.key_dialogTextGray));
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
        retryButton.setOnClickListener(v -> loadMusic(true));
        emptyView.addView(retryButton, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 40, 0, 0));
        frameLayout.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        createNowPlayingView(context, frameLayout);

        loadMusic(true);
        refreshNowPlaying();
        return fragmentView;
    }

    private void createNowPlayingView(Context context, FrameLayout frameLayout) {
        nowPlayingView = new LinearLayout(context);
        nowPlayingView.setOrientation(LinearLayout.VERTICAL);
        nowPlayingView.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6),
                AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF4638B8, 0xFF7C3AED});
        background.setCornerRadius(AndroidUtilities.dp(20));
        nowPlayingView.setBackground(background);
        nowPlayingView.setVisibility(View.GONE);

        seekBar = new SeekBar(context);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                userSeeking = false;
                MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
                if (playing != null) {
                    MediaController.getInstance().seekToProgress(playing, bar.getProgress() / 1000f);
                }
            }
        });
        nowPlayingView.addView(seekBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        nowPlayingCover = new BackupImageView(context);
        nowPlayingCover.setRoundRadius(AndroidUtilities.dp(10));
        row.addView(nowPlayingCover, LayoutHelper.createLinear(46, 46));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        nowPlayingTitle = new TextView(context);
        nowPlayingTitle.setTextColor(Color.WHITE);
        nowPlayingTitle.setTextSize(15);
        nowPlayingTitle.setTypeface(AndroidUtilities.bold());
        nowPlayingTitle.setSingleLine(true);
        nowPlayingTitle.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(nowPlayingTitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        nowPlayingSubtitle = new TextView(context);
        nowPlayingSubtitle.setTextColor(0xCCFFFFFF);
        nowPlayingSubtitle.setTextSize(13);
        nowPlayingSubtitle.setSingleLine(true);
        nowPlayingSubtitle.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(nowPlayingSubtitle, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        LinearLayout.LayoutParams textsParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f);
        textsParams.leftMargin = AndroidUtilities.dp(12);
        row.addView(texts, textsParams);

        ImageView previousButton = createControlButton(context, R.drawable.ic_action_previous);
        previousButton.setOnClickListener(v -> playRelative(-1));
        row.addView(previousButton, LayoutHelper.createLinear(44, 44));

        nowPlayingPlayPause = createControlButton(context, R.drawable.ic_action_pause);
        nowPlayingPlayPause.setOnClickListener(v -> togglePlayPause());
        row.addView(nowPlayingPlayPause, LayoutHelper.createLinear(52, 52));

        ImageView nextButton = createControlButton(context, R.drawable.ic_action_next);
        nextButton.setOnClickListener(v -> playRelative(1));
        row.addView(nextButton, LayoutHelper.createLinear(44, 44));

        nowPlayingView.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        int bottomMargin = 8 + (hasMainTabs ? DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS : 0);
        frameLayout.addView(nowPlayingView, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM, 10, 0, 10, bottomMargin));
    }

    private ImageView createControlButton(Context context, int drawableRes) {
        ImageView button = new ImageView(context);
        button.setImageResource(drawableRes);
        button.setColorFilter(Color.WHITE);
        button.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8),
                AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        return button;
    }

    private void loadMusic(boolean reset) {
        if (loading) {
            return;
        }
        loading = true;
        if (reset) {
            items.clear();
            nextOffsetByChannel.clear();
            exhaustedChannels.clear();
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
                        if (messageObject.isMusic() && messageObject.getDocument() != null) {
                            TrackItem item = new TrackItem();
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
        for (TrackItem item : items) {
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
            // Newest tracks first, mixed across channels.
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
        if (emptyView != null) {
            emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void playTrack(int index) {
        if (index < 0 || index >= items.size()) {
            return;
        }
        currentIndex = index;
        MediaController.getInstance().playMessage(items.get(index).messageObject);
        refreshNowPlaying();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void playRelative(int delta) {
        if (items.isEmpty()) {
            return;
        }
        int index = currentIndex + delta;
        if (index < 0) {
            index = items.size() - 1;
        } else if (index >= items.size()) {
            index = 0;
        }
        playTrack(index);
    }

    private void togglePlayPause() {
        MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        if (playing == null) {
            if (!items.isEmpty()) {
                playTrack(currentIndex >= 0 ? currentIndex : 0);
            }
            return;
        }
        if (MediaController.getInstance().isMessagePaused()) {
            MediaController.getInstance().playMessage(playing);
        } else {
            MediaController.getInstance().pauseMessage(playing);
        }
        refreshNowPlaying();
    }

    private void refreshNowPlaying() {
        if (nowPlayingView == null) {
            return;
        }
        MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        if (playing == null || !playing.isMusic()) {
            nowPlayingView.setVisibility(View.GONE);
            return;
        }
        nowPlayingView.setVisibility(View.VISIBLE);
        nowPlayingTitle.setText(playing.getMusicTitle());
        String author = playing.getMusicAuthor(false);
        nowPlayingSubtitle.setText(!TextUtils.isEmpty(author) ? author : "");
        nowPlayingPlayPause.setImageResource(MediaController.getInstance().isMessagePaused()
                ? R.drawable.ic_action_play : R.drawable.ic_action_pause);
        setCover(nowPlayingCover, playing);
        if (!userSeeking && seekBar != null) {
            seekBar.setProgress((int) (playing.audioProgress * 1000));
        }
        // Keep the list selection in sync when playback moves on its own
        // (for example MediaController auto-advancing inside a channel).
        for (int i = 0; i < items.size(); i++) {
            TrackItem item = items.get(i);
            if (item.dialogId == playing.getDialogId() && item.messageObject.getId() == playing.getId()) {
                currentIndex = i;
                break;
            }
        }
    }

    private void setCover(BackupImageView imageView, MessageObject messageObject) {
        TLRPC.Document document = messageObject.getDocument();
        if (document != null) {
            TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 100);
            if (thumb != null) {
                imageView.setImage(ImageLocation.getForDocument(thumb, document),
                        "100_100", null, messageObject);
                return;
            }
        }
        imageView.clearImage();
        GradientDrawable placeholder = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF5B4BD6, 0xFF22D3EE});
        placeholder.setCornerRadius(AndroidUtilities.dp(10));
        imageView.setBackground(placeholder);
    }

    private static String formatDuration(double seconds) {
        int total = (int) Math.round(seconds);
        if (total <= 0) {
            return "";
        }
        return String.format(Locale.US, "%d:%02d", total / 60, total % 60);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.messagePlayingProgressDidChanged) {
            if (!userSeeking && seekBar != null && args.length > 1 && args[1] instanceof Float) {
                seekBar.setProgress((int) ((Float) args[1] * 1000));
            }
            return;
        }
        AndroidUtilities.runOnUIThread(() -> {
            refreshNowPlaying();
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        });
    }

    private class MusicAdapter extends RecyclerView.Adapter<TrackHolder> {

        @NonNull
        @Override
        public TrackHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new TrackHolder(parent.getContext());
        }

        @Override
        public void onBindViewHolder(@NonNull TrackHolder holder, int position) {
            holder.bind(items.get(position), position);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private class TrackHolder extends RecyclerView.ViewHolder {
        private final BackupImageView coverView;
        private final TextView titleView;
        private final TextView subtitleView;
        private final ImageView stateIcon;

        private TrackItem item;
        private int boundPosition = -1;

        TrackHolder(Context context) {
            super(new LinearLayout(context));
            LinearLayout root = (LinearLayout) itemView;
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER_VERTICAL);
            root.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8),
                    AndroidUtilities.dp(16), AndroidUtilities.dp(8));
            root.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.setOnClickListener(v -> {
                if (item == null || boundPosition < 0) {
                    return;
                }
                MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
                if (playing != null && playing.getDialogId() == item.dialogId
                        && playing.getId() == item.messageObject.getId()) {
                    togglePlayPause();
                } else {
                    playTrack(boundPosition);
                }
            });

            coverView = new BackupImageView(context);
            coverView.setRoundRadius(AndroidUtilities.dp(10));
            root.addView(coverView, LayoutHelper.createLinear(52, 52));

            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            titleView = new TextView(context);
            titleView.setTextSize(15);
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            subtitleView = new TextView(context);
            subtitleView.setTextSize(13);
            subtitleView.setTextColor(getThemedColor(Theme.key_dialogTextGray));
            subtitleView.setSingleLine(true);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            LinearLayout.LayoutParams textsParams = LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f);
            textsParams.leftMargin = AndroidUtilities.dp(12);
            root.addView(texts, textsParams);

            stateIcon = new ImageView(context);
            stateIcon.setColorFilter(0xFF5B4BD6);
            stateIcon.setVisibility(View.INVISIBLE);
            root.addView(stateIcon, LayoutHelper.createLinear(28, 28));
        }

        void bind(TrackItem trackItem, int position) {
            item = trackItem;
            boundPosition = position;
            MessageObject messageObject = item.messageObject;

            MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
            boolean isCurrent = playing != null && playing.getDialogId() == item.dialogId
                    && playing.getId() == messageObject.getId();

            titleView.setText(messageObject.getMusicTitle());
            titleView.setTextColor(isCurrent ? 0xFF5B4BD6 : getThemedColor(Theme.key_dialogTextBlack));
            titleView.setTypeface(isCurrent ? AndroidUtilities.bold() : null);

            String author = messageObject.getMusicAuthor(false);
            StringBuilder subtitle = new StringBuilder();
            if (!TextUtils.isEmpty(author)) {
                subtitle.append(author).append(" • ");
            }
            subtitle.append(item.channelTitle);
            String duration = formatDuration(messageObject.getDuration());
            if (!TextUtils.isEmpty(duration)) {
                subtitle.append(" • ").append(duration);
            }
            subtitleView.setText(subtitle.toString());

            setCover(coverView, messageObject);

            if (isCurrent) {
                stateIcon.setVisibility(View.VISIBLE);
                stateIcon.setImageResource(MediaController.getInstance().isMessagePaused()
                        ? R.drawable.ic_action_play : R.drawable.ic_action_pause);
            } else {
                stateIcon.setVisibility(View.INVISIBLE);
            }
        }
    }
}
