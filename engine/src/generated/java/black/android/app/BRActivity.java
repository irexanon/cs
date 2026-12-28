package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivity {
  public static ActivityStatic getWithException() {
    return CloneReflection.create(ActivityStatic.class, null, true);
  }

  public static ActivityStatic get() {
    return CloneReflection.create(ActivityStatic.class, null, false);
  }

  public static ActivityContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityContext.class, caller, true);
  }

  public static ActivityContext get(final Object caller) {
    return CloneReflection.create(ActivityContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityContext.class);
  }
}
