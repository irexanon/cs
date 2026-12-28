package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadAppBindData {
  public static ActivityThreadAppBindDataStatic getWithException() {
    return CloneReflection.create(ActivityThreadAppBindDataStatic.class, null, true);
  }

  public static ActivityThreadAppBindDataStatic get() {
    return CloneReflection.create(ActivityThreadAppBindDataStatic.class, null, false);
  }

  public static ActivityThreadAppBindDataContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadAppBindDataContext.class, caller, true);
  }

  public static ActivityThreadAppBindDataContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadAppBindDataContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadAppBindDataContext.class);
  }
}
