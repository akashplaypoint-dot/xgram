package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Xgram Demo Mode.
 *
 * Lets friends explore Xgram's look and features without any account:
 * sample chats, a sample conversation, sample Reels, a sample Music list
 * and a feature showcase. Everything here is local, offline and fictional.
 * It never touches real account data and never bypasses Telegram login;
 * real messaging still needs the user's own free Telegram account.
 */
public class DemoActivity extends BaseFragment {

    private static final int INDIGO = 0xFF5B4BD6;
    private static final int DEEP_INDIGO = 0xFF4638B8;
    private static final int VIOLET = 0xFF7C3AED;
    private static final int CYAN = 0xFF22D3EE;
    private static final int BG_DARK = 0xFF10101E;
    private static final int CARD_DARK = 0xFF1C1C30;
    private static final int TEXT_MAIN = 0xFFFFFFFF;
    private static final int TEXT_SUB = 0xFFB9B9D6;

    private FrameLayout contentLayout;
    private LinearLayout bottomBar;
    private final TextView[] tabViews = new TextView[4];
    private int selectedTab = 0;
    private int accentColor = INDIGO;

    private int reelIndex = 0;
    private float reelTouchY;

    private int playingTrack = -1;
    private boolean trackPlaying = false;
    private int trackProgress = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable progressRunnable;
    private ProgressBar musicProgressBar;
    private TextView musicPlayButton;

    private static class DemoChat {
        String name;
        String message;
        String time;
        int unread;
        int color;

        DemoChat(String name, String message, String time, int unread, int color) {
            this.name = name;
            this.message = message;
            this.time = time;
            this.unread = unread;
            this.color = color;
        }
    }

    private final DemoChat[] demoChats = new DemoChat[]{
            new DemoChat("Rahim (Demo)", "Assalamu alaikum! Xgram demo te welcome \uD83D\uDC4B", "10:24", 2, INDIGO),
            new DemoChat("Fatema (Demo)", "Reels tab ta dekhecho? Darun!", "09:58", 1, VIOLET),
            new DemoChat("Xgram Friends (Demo)", "Karim: Ghost Mode on korechi \uD83D\uDC7B", "09:41", 5, 0xFF0EA5A4),
            new DemoChat("Tanvir (Demo)", "Music tab theke gaan shunchi \uD83C\uDFB5", "Yesterday", 0, 0xFFDB2777),
            new DemoChat("Study Group (Demo)", "Nusrat: kal exam, sobai ready?", "Yesterday", 12, 0xFFF59E0B),
            new DemoChat("Saved Messages (Demo)", "Demo note: ekhane nijer note rakha jay", "Mon", 0, CYAN)
    };

    private final String[][] demoReels = new String[][]{
            {"@akashexpress", "Xgram Reels demo \u2014 asol app e public channel theke video asbe \uD83C\uDFAC"},
            {"@xgram.demo", "Swipe kore porer reel dekho. Login korle real video cholbe!"},
            {"@demo.channel", "Ghost Mode, Music, Bangla translator \u2014 sob ek app e \u2728"}
    };

    private final String[][] demoTracks = new String[][]{
            {"Demo Song One", "Xgram Demo Artist", "3:24"},
            {"Bristi Bheja Mon (Demo)", "Demo Singer", "4:02"},
            {"Night Drive (Demo)", "Demo Band", "2:58"},
            {"Cholo Jai (Demo)", "Xgram Demo Artist", "3:41"}
    };

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(LocaleController.getString(R.string.DemoTitle));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(BG_DARK);

        contentLayout = new FrameLayout(context);
        root.addView(contentLayout, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP, 0, 0, 0, 72));

        bottomBar = new LinearLayout(context);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(CARD_DARK);
        barBg.setCornerRadius(AndroidUtilities.dp(28));
        bottomBar.setBackground(barBg);
        String[] tabs = new String[]{
                LocaleController.getString(R.string.DemoTabChats),
                LocaleController.getString(R.string.Reels),
                LocaleController.getString(R.string.DemoTabMusic),
                LocaleController.getString(R.string.DemoTabProfile)
        };
        String[] icons = new String[]{"\uD83D\uDCAC", "\u25B6", "\uD83C\uDFB5", "\uD83D\uDC64"};
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            TextView tab = new TextView(context);
            tab.setText(icons[i] + "\n" + tabs[i]);
            tab.setGravity(Gravity.CENTER);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            tab.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));
            tab.setOnClickListener(v -> selectTab(index));
            tabViews[i] = tab;
            bottomBar.addView(tab, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        }
        root.addView(bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 64, Gravity.BOTTOM, 12, 0, 12, 10));

        fragmentView = root;
        selectTab(0);
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        stopProgress();
        super.onFragmentDestroy();
    }

    private void selectTab(int index) {
        selectedTab = index;
        for (int i = 0; i < tabViews.length; i++) {
            if (tabViews[i] == null) {
                continue;
            }
            if (i == index) {
                GradientDrawable pill = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accentColor, VIOLET});
                pill.setCornerRadius(AndroidUtilities.dp(22));
                tabViews[i].setBackground(pill);
                tabViews[i].setTextColor(TEXT_MAIN);
                tabViews[i].setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                tabViews[i].setBackground(null);
                tabViews[i].setTextColor(TEXT_SUB);
                tabViews[i].setTypeface(Typeface.DEFAULT);
            }
        }
        Context context = getContext();
        if (context == null || contentLayout == null) {
            return;
        }
        contentLayout.removeAllViews();
        if (index == 0) {
            contentLayout.addView(buildChatsView(context), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        } else if (index == 1) {
            contentLayout.addView(buildReelsView(context), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        } else if (index == 2) {
            contentLayout.addView(buildMusicView(context), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        } else {
            contentLayout.addView(buildProfileView(context), LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        }
    }

    // ---------------------------------------------------------------- chats

    private View buildChatsView(Context context) {
        ScrollView scrollView = new ScrollView(context);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        scrollView.addView(list, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        list.addView(demoBanner(context));
        list.addView(promotedRow(context));
        for (DemoChat chat : demoChats) {
            list.addView(chatRow(context, chat));
        }
        list.addView(loginButton(context));
        return scrollView;
    }

    private View demoBanner(Context context) {
        TextView banner = new TextView(context);
        banner.setText(LocaleController.getString(R.string.DemoBanner));
        banner.setTextColor(TEXT_MAIN);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        banner.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{DEEP_INDIGO, VIOLET});
        bg.setCornerRadius(AndroidUtilities.dp(16));
        banner.setBackground(bg);
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(10);
        banner.setLayoutParams(lp);
        return banner;
    }

    private View promotedRow(Context context) {
        LinearLayout row = baseRow(context);
        row.addView(avatar(context, "A", INDIGO));
        LinearLayout texts = textColumn(context);
        TextView title = titleText(context, "Akash Express");
        TextView sub = subText(context, "@akashexpress");
        texts.addView(title);
        texts.addView(sub);
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        TextView badge = new TextView(context);
        badge.setText(LocaleController.getString(R.string.PromotedAdBadge));
        badge.setTextColor(TEXT_MAIN);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(3), AndroidUtilities.dp(8), AndroidUtilities.dp(3));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(VIOLET);
        badgeBg.setCornerRadius(AndroidUtilities.dp(8));
        badge.setBackground(badgeBg);
        row.addView(badge);
        return row;
    }

    private View chatRow(Context context, DemoChat chat) {
        LinearLayout row = baseRow(context);
        row.addView(avatar(context, chat.name.substring(0, 1), chat.color));
        LinearLayout texts = textColumn(context);
        texts.addView(titleText(context, chat.name));
        TextView msg = subText(context, chat.message);
        msg.setSingleLine(true);
        msg.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(msg);
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        LinearLayout right = new LinearLayout(context);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        right.addView(subText(context, chat.time));
        if (chat.unread > 0) {
            TextView badge = new TextView(context);
            badge.setText(String.valueOf(chat.unread));
            badge.setTextColor(TEXT_MAIN);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(AndroidUtilities.dp(7), AndroidUtilities.dp(2), AndroidUtilities.dp(7), AndroidUtilities.dp(2));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setColor(accentColor);
            badgeBg.setCornerRadius(AndroidUtilities.dp(10));
            badge.setBackground(badgeBg);
            LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            lp.topMargin = AndroidUtilities.dp(4);
            badge.setLayoutParams(lp);
            right.addView(badge);
        }
        row.addView(right);
        row.setOnClickListener(v -> openConversation(chat));
        return row;
    }

    private void openConversation(DemoChat chat) {
        Context context = getContext();
        if (context == null) {
            return;
        }
        contentLayout.removeAllViews();
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        TextView back = new TextView(context);
        back.setText("\u2190");
        back.setTextColor(TEXT_MAIN);
        back.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        back.setPadding(0, 0, AndroidUtilities.dp(12), 0);
        back.setOnClickListener(v -> selectTab(0));
        header.addView(back);
        header.addView(avatar(context, chat.name.substring(0, 1), chat.color));
        LinearLayout headerTexts = textColumn(context);
        headerTexts.addView(titleText(context, chat.name));
        headerTexts.addView(subText(context, LocaleController.getString(R.string.DemoSampleChat)));
        header.addView(headerTexts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        root.addView(header);

        ScrollView scrollView = new ScrollView(context);
        LinearLayout messages = new LinearLayout(context);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
        scrollView.addView(messages, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        messages.addView(bubble(context, chat.message, false));
        messages.addView(bubble(context, "Wow, Xgram er design ta to darun! \uD83D\uDE0D", true));
        messages.addView(bubble(context, "Hmm! Ghost Mode, Reels, Music sob ache. Login kore asol chat suru koro.", false));
        messages.addView(bubble(context, "Thik ache, ekhon e account khulchi \uD83D\uDE80", true));
        root.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        TextView composer = new TextView(context);
        composer.setText(LocaleController.getString(R.string.DemoComposerHint));
        composer.setTextColor(TEXT_SUB);
        composer.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        composer.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        GradientDrawable composerBg = new GradientDrawable();
        composerBg.setColor(CARD_DARK);
        composerBg.setCornerRadius(AndroidUtilities.dp(24));
        composer.setBackground(composerBg);
        LinearLayout.LayoutParams composerLp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        composerLp.setMargins(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        composer.setLayoutParams(composerLp);
        root.addView(composer);
        root.addView(loginButton(context));

        contentLayout.addView(root, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
    }

    private View bubble(Context context, String text, boolean outgoing) {
        TextView bubble = new TextView(context);
        bubble.setText(text);
        bubble.setTextColor(TEXT_MAIN);
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        bubble.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(9), AndroidUtilities.dp(14), AndroidUtilities.dp(9));
        GradientDrawable bg;
        if (outgoing) {
            bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accentColor, VIOLET});
        } else {
            bg = new GradientDrawable();
            bg.setColor(CARD_DARK);
        }
        bg.setCornerRadius(AndroidUtilities.dp(18));
        bubble.setBackground(bg);
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        lp.gravity = outgoing ? Gravity.END : Gravity.START;
        lp.bottomMargin = AndroidUtilities.dp(8);
        if (outgoing) {
            lp.leftMargin = AndroidUtilities.dp(48);
        } else {
            lp.rightMargin = AndroidUtilities.dp(48);
        }
        bubble.setLayoutParams(lp);
        return bubble;
    }

    // ---------------------------------------------------------------- reels

    private View buildReelsView(Context context) {
        FrameLayout root = new FrameLayout(context);
        int[][] gradients = new int[][]{
                {DEEP_INDIGO, VIOLET},
                {0xFF0F766E, CYAN},
                {0xFF9D174D, 0xFFF59E0B}
        };
        int[] colors = gradients[reelIndex % gradients.length];
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors);
        root.setBackground(bg);

        TextView play = new TextView(context);
        play.setText("\u25B6");
        play.setTextColor(0xCCFFFFFF);
        play.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 72);
        play.setGravity(Gravity.CENTER);
        root.addView(play, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16), AndroidUtilities.dp(16));
        TextView channel = titleText(context, demoReels[reelIndex][0]);
        channel.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        bottom.addView(channel);
        TextView caption = new TextView(context);
        caption.setText(demoReels[reelIndex][1]);
        caption.setTextColor(TEXT_MAIN);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        bottom.addView(caption);
        TextView hint = subText(context, LocaleController.getString(R.string.DemoReelsHint));
        bottom.addView(hint);
        root.addView(bottom, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        TextView counter = new TextView(context);
        counter.setText((reelIndex + 1) + " / " + demoReels.length);
        counter.setTextColor(TEXT_MAIN);
        counter.setTypeface(Typeface.DEFAULT_BOLD);
        counter.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        root.addView(counter, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP | Gravity.END));

        root.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                reelTouchY = event.getY();
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                float dy = event.getY() - reelTouchY;
                if (dy < -AndroidUtilities.dp(60) && reelIndex < demoReels.length - 1) {
                    reelIndex++;
                    selectTab(1);
                } else if (dy > AndroidUtilities.dp(60) && reelIndex > 0) {
                    reelIndex--;
                    selectTab(1);
                }
                return true;
            }
            return false;
        });
        return root;
    }

    // ---------------------------------------------------------------- music

    private View buildMusicView(Context context) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        ScrollView scrollView = new ScrollView(context);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        scrollView.addView(list, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        list.addView(demoBanner(context));
        for (int i = 0; i < demoTracks.length; i++) {
            final int index = i;
            LinearLayout row = baseRow(context);
            row.addView(avatar(context, "\uD83C\uDFB5", i == playingTrack ? accentColor : CARD_DARK));
            LinearLayout texts = textColumn(context);
            TextView title = titleText(context, demoTracks[i][0]);
            if (i == playingTrack) {
                title.setTextColor(CYAN);
            }
            texts.addView(title);
            texts.addView(subText(context, demoTracks[i][1]));
            row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            row.addView(subText(context, demoTracks[i][2]));
            row.setOnClickListener(v -> {
                playingTrack = index;
                trackPlaying = true;
                trackProgress = 0;
                selectTab(2);
                startProgress();
            });
            list.addView(row);
        }
        root.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        if (playingTrack >= 0) {
            LinearLayout nowPlaying = new LinearLayout(context);
            nowPlaying.setOrientation(LinearLayout.VERTICAL);
            nowPlaying.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
            GradientDrawable npBg = new GradientDrawable();
            npBg.setColor(CARD_DARK);
            npBg.setCornerRadius(AndroidUtilities.dp(20));
            nowPlaying.setBackground(npBg);
            nowPlaying.addView(titleText(context, demoTracks[playingTrack][0]));
            nowPlaying.addView(subText(context, LocaleController.getString(R.string.DemoMusicNote)));
            musicProgressBar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            musicProgressBar.setMax(100);
            musicProgressBar.setProgress(trackProgress);
            nowPlaying.addView(musicProgressBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            LinearLayout controls = new LinearLayout(context);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER);
            TextView prev = controlButton(context, "\u23EE");
            prev.setOnClickListener(v -> {
                playingTrack = (playingTrack + demoTracks.length - 1) % demoTracks.length;
                trackProgress = 0;
                trackPlaying = true;
                selectTab(2);
                startProgress();
            });
            musicPlayButton = controlButton(context, trackPlaying ? "\u23F8" : "\u25B6");
            musicPlayButton.setOnClickListener(v -> {
                trackPlaying = !trackPlaying;
                musicPlayButton.setText(trackPlaying ? "\u23F8" : "\u25B6");
                if (trackPlaying) {
                    startProgress();
                } else {
                    stopProgress();
                }
            });
            TextView next = controlButton(context, "\u23ED");
            next.setOnClickListener(v -> {
                playingTrack = (playingTrack + 1) % demoTracks.length;
                trackProgress = 0;
                trackPlaying = true;
                selectTab(2);
                startProgress();
            });
            controls.addView(prev);
            controls.addView(musicPlayButton);
            controls.addView(next);
            nowPlaying.addView(controls);
            LinearLayout.LayoutParams npLp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
            npLp.setMargins(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
            nowPlaying.setLayoutParams(npLp);
            root.addView(nowPlaying);
        }
        return root;
    }

    private TextView controlButton(Context context, String text) {
        TextView button = new TextView(context);
        button.setText(text);
        button.setTextColor(TEXT_MAIN);
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        button.setGravity(Gravity.CENTER);
        button.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(4), AndroidUtilities.dp(22), AndroidUtilities.dp(4));
        return button;
    }

    private void startProgress() {
        stopProgress();
        progressRunnable = new Runnable() {
            @Override
            public void run() {
                if (!trackPlaying) {
                    return;
                }
                trackProgress += 2;
                if (trackProgress >= 100) {
                    trackProgress = 0;
                    playingTrack = (playingTrack + 1) % demoTracks.length;
                    selectTab(2);
                }
                if (musicProgressBar != null) {
                    musicProgressBar.setProgress(trackProgress);
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.postDelayed(progressRunnable, 500);
    }

    private void stopProgress() {
        if (progressRunnable != null) {
            handler.removeCallbacks(progressRunnable);
            progressRunnable = null;
        }
    }

    // -------------------------------------------------------------- profile

    private View buildProfileView(Context context) {
        ScrollView scrollView = new ScrollView(context);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        scrollView.addView(list, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout profileHeader = baseRow(context);
        profileHeader.addView(avatar(context, "X", accentColor));
        LinearLayout texts = textColumn(context);
        texts.addView(titleText(context, LocaleController.getString(R.string.DemoGuestName)));
        texts.addView(subText(context, LocaleController.getString(R.string.DemoGuestSub)));
        profileHeader.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        list.addView(profileHeader);

        list.addView(featureCard(context, "\uD83D\uDC7B Ghost Mode",
                LocaleController.getString(R.string.DemoFeatureGhost)));
        list.addView(featureCard(context, "\uD83D\uDDD1 Keep Deleted Messages",
                LocaleController.getString(R.string.DemoFeatureAntiDelete)));
        list.addView(featureCard(context, "\uD83C\uDF10 Bangla Translator",
                LocaleController.getString(R.string.DemoFeatureTranslator)));
        list.addView(featureCard(context, "\uD83C\uDFAC Reels + \uD83C\uDFB5 Music",
                LocaleController.getString(R.string.DemoFeatureReelsMusic)));

        TextView themeTitle = titleText(context, LocaleController.getString(R.string.DemoThemeTitle));
        themeTitle.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(14), 0, AndroidUtilities.dp(8));
        list.addView(themeTitle);
        LinearLayout swatches = new LinearLayout(context);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        int[] colors = new int[]{INDIGO, VIOLET, CYAN, 0xFFDB2777, 0xFF0EA5A4};
        for (int color : colors) {
            final int chosen = color;
            TextView swatch = new TextView(context);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(color);
            if (color == accentColor) {
                bg.setStroke(AndroidUtilities.dp(3), TEXT_MAIN);
            }
            swatch.setBackground(bg);
            LinearLayout.LayoutParams lp = LayoutHelper.createLinear(48, 48);
            lp.rightMargin = AndroidUtilities.dp(12);
            swatch.setLayoutParams(lp);
            swatch.setOnClickListener(v -> {
                accentColor = chosen;
                selectTab(3);
            });
            swatches.addView(swatch);
        }
        list.addView(swatches);
        list.addView(loginButton(context));
        return scrollView;
    }

    private View featureCard(Context context, String title, String subtitle) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(AndroidUtilities.dp(16));
        card.setBackground(bg);
        LinearLayout texts = textColumn(context);
        texts.addView(titleText(context, title));
        texts.addView(subText(context, subtitle));
        card.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        final boolean[] on = new boolean[]{false};
        TextView toggle = new TextView(context);
        toggle.setText("OFF");
        toggle.setTextColor(TEXT_SUB);
        toggle.setTypeface(Typeface.DEFAULT_BOLD);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        toggle.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(5), AndroidUtilities.dp(10), AndroidUtilities.dp(5));
        GradientDrawable toggleBg = new GradientDrawable();
        toggleBg.setColor(0xFF2A2A44);
        toggleBg.setCornerRadius(AndroidUtilities.dp(14));
        toggle.setBackground(toggleBg);
        toggle.setOnClickListener(v -> {
            on[0] = !on[0];
            toggle.setText(on[0] ? "ON" : "OFF");
            toggle.setTextColor(on[0] ? TEXT_MAIN : TEXT_SUB);
            GradientDrawable newBg = new GradientDrawable();
            newBg.setColor(on[0] ? accentColor : 0xFF2A2A44);
            newBg.setCornerRadius(AndroidUtilities.dp(14));
            toggle.setBackground(newBg);
        });
        card.addView(toggle);
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        lp.topMargin = AndroidUtilities.dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    // --------------------------------------------------------------- helpers

    private LinearLayout baseRow(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_DARK);
        bg.setCornerRadius(AndroidUtilities.dp(16));
        row.setBackground(bg);
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private LinearLayout textColumn(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(8), 0);
        return column;
    }

    private TextView avatar(Context context, String letter, int color) {
        TextView avatar = new TextView(context);
        avatar.setText(letter);
        avatar.setTextColor(TEXT_MAIN);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{color, VIOLET});
        bg.setShape(GradientDrawable.OVAL);
        avatar.setBackground(bg);
        avatar.setLayoutParams(LayoutHelper.createLinear(52, 52));
        return avatar;
    }

    private TextView titleText(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(TEXT_MAIN);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        return view;
    }

    private TextView subText(Context context, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(TEXT_SUB);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        return view;
    }

    private View loginButton(Context context) {
        TextView button = new TextView(context);
        button.setText(LocaleController.getString(R.string.DemoLoginCta));
        button.setTextColor(TEXT_MAIN);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        button.setGravity(Gravity.CENTER);
        button.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accentColor, VIOLET});
        bg.setCornerRadius(AndroidUtilities.dp(26));
        button.setBackground(bg);
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        lp.topMargin = AndroidUtilities.dp(14);
        lp.bottomMargin = AndroidUtilities.dp(8);
        button.setLayoutParams(lp);
        button.setOnClickListener(v -> finishFragment());
        return button;
    }
}
