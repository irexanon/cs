package black.android.app;

import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticField;
import com.silospace.reflection.annotation.BStaticMethod;

@BClassName("android.app.ActivityTaskManager")
public interface ActivityTaskManager {

    @BStaticMethod
    Object getService();

    @BStaticField
    Object IActivityTaskManagerSingleton();
}
