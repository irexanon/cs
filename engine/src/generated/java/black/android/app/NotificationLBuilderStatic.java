package black.android.app;

import android.app.Notification;
import android.content.Context;
import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.app.Notification$Builder")
public interface NotificationLBuilderStatic {
  @BMethodCheckNotProcess
  Method _check_rebuild(Context Context0, Notification Notification1);

  Notification rebuild(Context Context0, Notification Notification1);
}
