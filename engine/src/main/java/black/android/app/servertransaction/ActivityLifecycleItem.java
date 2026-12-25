package black.android.app.servertransaction;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BMethod;

@BClassName("android.app.servertransaction.ActivityLifecycleItem")
public interface ActivityLifecycleItem {
    @BMethod
    Integer getTargetState();
}
