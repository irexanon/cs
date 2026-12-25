package black.android.app;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BField;

@BClassName("android.app.Notification")
public interface NotificationO {
    @BField
    String mChannelId();

    @BField
    String mGroupKey();
}
