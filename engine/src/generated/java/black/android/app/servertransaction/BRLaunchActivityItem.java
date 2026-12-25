package black.android.app.servertransaction;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLaunchActivityItem {
  public static LaunchActivityItemStatic getWithException() {
    return CloneReflection.create(LaunchActivityItemStatic.class, null, true);
  }

  public static LaunchActivityItemStatic get() {
    return CloneReflection.create(LaunchActivityItemStatic.class, null, false);
  }

  public static LaunchActivityItemContext getWithException(final Object caller) {
    return CloneReflection.create(LaunchActivityItemContext.class, caller, true);
  }

  public static LaunchActivityItemContext get(final Object caller) {
    return CloneReflection.create(LaunchActivityItemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LaunchActivityItemContext.class);
  }
}
