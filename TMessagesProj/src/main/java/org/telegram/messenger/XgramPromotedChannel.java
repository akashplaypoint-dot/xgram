package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;

/**
 * Xgram promoted channel slot: a clearly labeled "AD" row at the top of the
 * chat list (like Nicegram). This is Xgram's own monetization slot — Akash
 * can promote his own channel for free, or later sell the slot to another
 * channel. It must stay honestly labeled and must not interfere with
 * Telegram's official sponsored messages inside channels.
 */
public class XgramPromotedChannel {

    // =====================================================================
    // XGRAM PROMOTED CHANNEL CONFIGURATION
    // Akash: edit these values to change the promoted channel.
    // - PROMOTED_ENABLED: false hides the AD row completely.
    // - PROMOTED_CHANNEL_USERNAME: public channel username, without @.
    // - CUSTOM_TITLE / CUSTOM_SUBTITLE: leave empty to use the channel's
    //   real title and "@username • subscribers" from Telegram.
    // =====================================================================
    public static final boolean PROMOTED_ENABLED = true;
    public static final String PROMOTED_CHANNEL_USERNAME = "akashexpress";
    public static final String CUSTOM_TITLE = "";
    public static final String CUSTOM_SUBTITLE = "";

    /** How long the row stays hidden after the user taps the close (x) button. */
    public static final int DISMISS_HOURS = 24;

    private static long resolvedDialogId;
    private static boolean resolving;
    private static boolean resolveFailed;

    private XgramPromotedChannel() {
    }

    public static boolean isEnabled() {
        return PROMOTED_ENABLED && !TextUtils.isEmpty(PROMOTED_CHANNEL_USERNAME);
    }

    public static boolean isDismissed() {
        try {
            SharedPreferences preferences = ApplicationLoader.applicationContext
                    .getSharedPreferences("xgramconfig", Activity.MODE_PRIVATE);
            long until = preferences.getLong(dismissKey(), 0);
            return System.currentTimeMillis() < until;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Hides the promoted row for DISMISS_HOURS. Future hook: Xgram Premium
     * users should not see the row at all (check premium status here).
     */
    public static void dismiss() {
        try {
            SharedPreferences preferences = ApplicationLoader.applicationContext
                    .getSharedPreferences("xgramconfig", Activity.MODE_PRIVATE);
            preferences.edit()
                    .putLong(dismissKey(), System.currentTimeMillis() + DISMISS_HOURS * 60L * 60L * 1000L)
                    .apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static String dismissKey() {
        return "promoted_dismissed_until_" + PROMOTED_CHANNEL_USERNAME;
    }

    public static long getDialogId() {
        return resolvedDialogId;
    }

    public static TLRPC.Chat getChat(int currentAccount) {
        if (resolvedDialogId == 0) {
            return null;
        }
        return MessagesController.getInstance(currentAccount).getChat(-resolvedDialogId);
    }

    /**
     * Resolves the promoted channel username in the background. Calls
     * onReady on the UI thread once the channel is known. Fails silently:
     * if the channel cannot be resolved, the row simply never appears.
     */
    public static void ensureResolved(int currentAccount, Runnable onReady) {
        if (!isEnabled() || isDismissed() || resolveFailed) {
            return;
        }
        if (resolvedDialogId != 0) {
            if (onReady != null) {
                onReady.run();
            }
            return;
        }
        if (resolving) {
            return;
        }
        resolving = true;
        MessagesController.getInstance(currentAccount).getUserNameResolver().resolve(PROMOTED_CHANNEL_USERNAME, peerId -> {
            resolving = false;
            if (peerId == null || peerId == Long.MAX_VALUE || peerId >= 0) {
                // Only public channels/groups (negative dialog id) can be promoted.
                resolveFailed = true;
                return;
            }
            resolvedDialogId = peerId;
            AndroidUtilities.runOnUIThread(() -> {
                if (onReady != null) {
                    onReady.run();
                }
            });
        });
    }

    public static String getTitle(TLRPC.Chat chat) {
        if (!TextUtils.isEmpty(CUSTOM_TITLE)) {
            return CUSTOM_TITLE;
        }
        if (chat != null && !TextUtils.isEmpty(chat.title)) {
            return chat.title;
        }
        return "@" + PROMOTED_CHANNEL_USERNAME;
    }

    public static String getSubtitle(TLRPC.Chat chat) {
        if (!TextUtils.isEmpty(CUSTOM_SUBTITLE)) {
            return CUSTOM_SUBTITLE;
        }
        StringBuilder subtitle = new StringBuilder("@").append(PROMOTED_CHANNEL_USERNAME);
        if (chat != null && chat.participants_count > 0) {
            subtitle.append(" • ")
                    .append(LocaleController.formatPluralStringComma("Subscribers", chat.participants_count));
        }
        return subtitle.toString();
    }
}
