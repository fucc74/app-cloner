package top.niunaijun.blackbox.core.system.notification;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;

import androidx.annotation.RequiresApi;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.configuration.CloneNotificationStyle;
import top.niunaijun.blackbox.core.env.BEnvironment;
import top.niunaijun.blackbox.utils.Slog;

/**
 * Ricostruisce a nome dell'app ospite la notifica di un clone. L'originale punta a icone, layout e
 * canali che il sistema non sa risolvere, quindi rischia di essere scartata in silenzio.
 */
@RequiresApi(api = Build.VERSION_CODES.O)
final class CloneNotifications {
    private static final String TAG = "CloneNotifications";
    private static final int ICON_SIZE = 96;

    private CloneNotifications() {
    }

    static Notification rebuild(Notification original, String packageName, int userId) {
        Context context = BlackBoxCore.getContext();
        CloneNotificationStyle style = BlackBoxCore.get().getNotificationStyle(packageName, userId);
        if (style == null) style = new CloneNotificationStyle();
        CharSequence label = style.label != null ? style.label : appLabel(context, packageName);

        Bundle extras = original.extras != null ? original.extras : new Bundle();
        CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence longText = longText(extras);
        if (text == null) text = longText;

        boolean ongoing = (original.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        // I riepiloghi di gruppo senza contenuto diventerebbero notifiche vuote.
        if ((original.flags & Notification.FLAG_GROUP_SUMMARY) != 0 && title == null && text == null) {
            return null;
        }

        Notification.Builder builder = new Notification.Builder(context, channel(context, packageName, userId, label, ongoing))
                .setWhen(original.when > 0 ? original.when : System.currentTimeMillis())
                .setShowWhen(true)
                .setOngoing(ongoing)
                .setOnlyAlertOnce((original.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0)
                .setAutoCancel((original.flags & Notification.FLAG_AUTO_CANCEL) != 0)
                .setCategory(original.category);
        if (style.color != 0) builder.setColor(style.color);

        if (style.hideContent) {
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(label)
                    .setContentText(style.hiddenText)
                    .setVisibility(Notification.VISIBILITY_PRIVATE);
            if (style.icon != null) builder.setLargeIcon(style.icon);
        } else {
            builder.setSmallIcon(smallIcon(context, original, packageName))
                    .setContentTitle(title != null ? title : label)
                    .setContentText(text)
                    .setSubText(label);
            if (longText != null) builder.setStyle(new Notification.BigTextStyle().bigText(longText));
            Icon large = original.getLargeIcon();
            Bitmap largeBitmap = large != null ? toBitmap(load(context, large, packageName)) : null;
            if (largeBitmap != null) builder.setLargeIcon(largeBitmap);
            else if (style.icon != null) builder.setLargeIcon(style.icon);
        }

        int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX);
        boolean indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE);
        if (max > 0 || indeterminate) {
            builder.setProgress(max, extras.getInt(Notification.EXTRA_PROGRESS), indeterminate);
        }

        builder.setContentIntent(contentIntent(context, original, style, packageName, userId));
        if (original.deleteIntent != null) builder.setDeleteIntent(original.deleteIntent);
        return builder.build();
    }

    private static PendingIntent contentIntent(Context context, Notification original,
                                               CloneNotificationStyle style, String packageName, int userId) {
        if (style.openIntent == null) return original.contentIntent;
        Intent intent = new Intent(style.openIntent)
                .setData(Uri.parse("clone://" + userId + "/" + packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Un canale per clone: dalle impostazioni di sistema si può silenziare ognuno separatamente. */
    private static String channel(Context context, String packageName, int userId, CharSequence label, boolean quiet) {
        String id = "clone_" + userId + "_" + packageName + (quiet ? "_quiet" : "");
        NotificationChannel channel = new NotificationChannel(id, label,
                quiet ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_HIGH);
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
        return id;
    }

    private static CharSequence longText(Bundle extras) {
        Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (messages != null && messages.length > 0) {
            StringBuilder lines = new StringBuilder();
            for (Parcelable message : messages) {
                if (!(message instanceof Bundle)) continue;
                CharSequence sender = ((Bundle) message).getCharSequence("sender");
                CharSequence body = ((Bundle) message).getCharSequence("text");
                if (body == null) continue;
                if (lines.length() > 0) lines.append('\n');
                if (sender != null) lines.append(sender).append(": ");
                lines.append(body);
            }
            if (lines.length() > 0) return lines;
        }
        CharSequence[] textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (textLines != null && textLines.length > 0) {
            StringBuilder lines = new StringBuilder();
            for (CharSequence line : textLines) {
                if (lines.length() > 0) lines.append('\n');
                lines.append(line);
            }
            return lines;
        }
        return extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
    }

    private static Icon smallIcon(Context context, Notification original, String packageName) {
        Icon icon = original.getSmallIcon();
        Bitmap bitmap = icon != null ? toBitmap(load(context, icon, packageName)) : null;
        return bitmap != null ? Icon.createWithBitmap(bitmap)
                : Icon.createWithResource(context, android.R.drawable.ic_dialog_info);
    }

    private static Drawable load(Context context, Icon icon, String packageName) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && icon.getType() == Icon.TYPE_RESOURCE) {
                if (context.getPackageName().equals(icon.getResPackage())) return null;
                // L'app potrebbe non essere installata sul telefono: le risorse si leggono dalla copia.
                Resources resources = guestResources(context, packageName);
                if (resources != null) return resources.getDrawable(icon.getResId(), null);
            }
            return icon.loadDrawable(context);
        } catch (Exception e) {
            Slog.w(TAG, "Cannot load notification icon: " + e);
            return null;
        }
    }

    private static ApplicationInfo guestInfo(Context context, String packageName) {
        String apk = BEnvironment.getBaseApkDir(packageName).getAbsolutePath();
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(apk, 0);
        if (info == null) return null;
        info.applicationInfo.sourceDir = apk;
        info.applicationInfo.publicSourceDir = apk;
        return info.applicationInfo;
    }

    private static Resources guestResources(Context context, String packageName) {
        PackageManager pm = context.getPackageManager();
        try {
            return pm.getResourcesForApplication(packageName);
        } catch (PackageManager.NameNotFoundException notInstalled) {
            try {
                ApplicationInfo info = guestInfo(context, packageName);
                return info == null ? null : pm.getResourcesForApplication(info);
            } catch (PackageManager.NameNotFoundException e) {
                return null;
            }
        }
    }

    private static CharSequence appLabel(Context context, String packageName) {
        ApplicationInfo info = guestInfo(context, packageName);
        return info == null ? packageName : context.getPackageManager().getApplicationLabel(info);
    }

    private static Bitmap toBitmap(Drawable drawable) {
        if (drawable == null) return null;
        Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }
}
