package black.android.app.servertransaction;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityLifecycleItem {
  public static ActivityLifecycleItemStatic getWithException() {
    return CloneReflection.create(ActivityLifecycleItemStatic.class, null, true);
  }

  public static ActivityLifecycleItemStatic get() {
    return CloneReflection.create(ActivityLifecycleItemStatic.class, null, false);
  }

  public static ActivityLifecycleItemContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityLifecycleItemContext.class, caller, true);
  }

  public static ActivityLifecycleItemContext get(final Object caller) {
    return CloneReflection.create(ActivityLifecycleItemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityLifecycleItemContext.class);
  }
}
