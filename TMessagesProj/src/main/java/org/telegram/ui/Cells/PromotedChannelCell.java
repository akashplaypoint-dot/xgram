package org.telegram.ui.Cells;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.XgramPromotedChannel;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Xgram promoted channel row shown at the top of the chat list.
 * Always labeled with an "AD" badge so it is never disguised as a chat.
 */
public class PromotedChannelCell extends FrameLayout {

    public interface PromotedChannelCellDelegate {
        void onPromotedCloseClicked();
    }

    private final BackupImageView avatarView;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView badgeView;
    private final TextView closeView;
    private final android.view.View dividerView;
    private PromotedChannelCellDelegate delegate;

    public PromotedChannelCell(Context context) {
        super(context);

        avatarView = new BackupImageView(context);
        avatarView.setRoundRadius(AndroidUtilities.dp(26));
        addView(avatarView, LayoutHelper.createFrame(52, 52, Gravity.LEFT | Gravity.CENTER_VERTICAL, 10, 0, 0, 0));

        titleView = new TextView(context);
        titleView.setTextSize(16);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        addView(titleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP, 74, 12, 84, 0));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(14);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        addView(subtitleView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                Gravity.LEFT | Gravity.TOP, 74, 38, 16, 0));

        badgeView = new TextView(context);
        badgeView.setText(LocaleController.getString(R.string.PromotedAdBadge));
        badgeView.setTextColor(Color.WHITE);
        badgeView.setTextSize(10);
        badgeView.setTypeface(AndroidUtilities.bold());
        badgeView.setGravity(Gravity.CENTER);
        badgeView.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(2), AndroidUtilities.dp(6), AndroidUtilities.dp(2));
        GradientDrawable badgeBackground = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF5B4BD6, 0xFF7C3AED});
        badgeBackground.setCornerRadius(AndroidUtilities.dp(6));
        badgeView.setBackground(badgeBackground);
        addView(badgeView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                Gravity.RIGHT | Gravity.TOP, 0, 14, 44, 0));

        closeView = new TextView(context);
        closeView.setText("×");
        closeView.setTextSize(20);
        closeView.setGravity(Gravity.CENTER);
        closeView.setContentDescription(LocaleController.getString(R.string.PromotedHide));
        closeView.setOnClickListener(v -> {
            if (delegate != null) {
                delegate.onPromotedCloseClicked();
            }
        });
        addView(closeView, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.TOP, 0, 6, 2, 0));

        dividerView = new android.view.View(context);
        addView(dividerView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 1,
                Gravity.LEFT | Gravity.BOTTOM, 74, 0, 0, 0));

        updateColors();
    }

    public void setDelegate(PromotedChannelCellDelegate delegate) {
        this.delegate = delegate;
    }

    public void setData(TLRPC.Chat chat) {
        titleView.setText(XgramPromotedChannel.getTitle(chat));
        subtitleView.setText(XgramPromotedChannel.getSubtitle(chat));
        if (chat != null) {
            avatarView.setForUserOrChat(chat, new AvatarDrawable(chat));
        } else {
            avatarView.clearImage();
        }
        updateColors();
    }

    public void updateColors() {
        setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        closeView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        dividerView.setBackgroundColor(Theme.getColor(Theme.key_divider));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(
                MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(70), MeasureSpec.EXACTLY));
    }
}
