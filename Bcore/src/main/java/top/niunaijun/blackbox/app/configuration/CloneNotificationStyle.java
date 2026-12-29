package top.niunaijun.blackbox.app.configuration;

import android.content.Intent;
import android.graphics.Bitmap;

/** Come presentare le notifiche di un clone; lo decide l'app ospite. */
public class CloneNotificationStyle {
    /** Nome del clone, per capire quale istanza ha notificato. */
    public CharSequence label;
    /** Vero per i cloni mascherati, nascosti o bloccati: non si mostra il contenuto. */
    public boolean hideContent;
    /** Testo al posto del contenuto nascosto. */
    public CharSequence hiddenText;
    public Bitmap icon;
    public int color;
    /** Se presente sostituisce l'azione al tocco (es. per chiedere l'impronta). */
    public Intent openIntent;
}
