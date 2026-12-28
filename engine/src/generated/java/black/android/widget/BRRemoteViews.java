package black.android.widget;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRemoteViews {
  public static RemoteViewsStatic getWithException() {
    return CloneReflection.create(RemoteViewsStatic.class, null, true);
  }

  public static RemoteViewsStatic get() {
    return CloneReflection.create(RemoteViewsStatic.class, null, false);
  }

  public static RemoteViewsContext getWithException(final Object caller) {
    return CloneReflection.create(RemoteViewsContext.class, caller, true);
  }

  public static RemoteViewsContext get(final Object caller) {
    return CloneReflection.create(RemoteViewsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RemoteViewsContext.class);
  }
}
